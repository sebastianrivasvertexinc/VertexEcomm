package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

final class SandboxStoreInvoice {
    private static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String CEC = "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2";
    private static final String VRBL = "urn:vertexinc:vrbl:ExtensionComponent:1";

    record Draft(byte[] xml, String buyerReference) { }

    private SandboxStoreInvoice() {
    }

    static String sellerVat(Route route, MerchantStore store, String vatOverride) {
        boolean hasOverride = StringUtils.isNotBlank(vatOverride);
        String value = hasOverride ? vatOverride : store.getVatNumber();
        String vat = StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT);
        if (route == Route.POLAND_B2B) {
            return polishNip(value, "seller");
        }
        if (route == Route.CROATIA_B2B) {
            return "HR" + croatianOib(value, "seller");
        }
        if (hasOverride && route == Route.SLOVAKIA_B2B && vat.matches("[0-9]{10}")) {
            vat = "SK" + vat;
        }
        boolean validVat = switch (route.country()) {
            case "DE" -> GermanyInvoice.germanVat(vat);
            case "BE" -> BelgiumInvoice.validVat(vat);
            case "FR" -> vat.matches("FR[A-Z0-9]{2}[0-9]{9}");
            case "SK" -> SlovakiaInvoice.validVat(vat);
            default -> false;
        };
        if (!validVat) {
            throw new IllegalArgumentException("Enter a valid " + route.country() + " seller VAT ID for this test or in Store Details.");
        }
        return vat;
    }

    static Draft build(byte[] template, Route route, MerchantStore store, JsonNode profile, String sender, String vat)
            throws IOException {
        requireSeller(route, store);
        String country = route.country();
        String sellerScheme = profile.path("SenderEndpointIDSchemeID").asText();
        String sellerEndpoint = profile.path("SenderEndpointID").asText();
        String buyerScheme = profile.path("ReceiverEndpointIDSchemeID").asText();
        String buyerEndpoint = profile.path("ReceiverEndpointID").asText();
        if (!GermanyInvoice.validEndpoint(sellerScheme, sellerEndpoint) || !GermanyInvoice.validEndpoint(buyerScheme, buyerEndpoint)) {
            throw new IllegalArgumentException("The End2End profile needs a sandbox seller and buyer endpoint for this country.");
        }

        Element invoice = InvoiceRestCall.parse(template);
        boolean slovak = route == Route.SLOVAKIA_B2B;
        if (slovak) {
            set(invoice, "CustomizationID", SlovakiaInvoice.CUSTOMIZATION);
            remove(invoice, "UUID");
        }
        String sequence = Long.toUnsignedString(UUID.randomUUID().getLeastSignificantBits());
        String buyerReference = switch (route) {
            case GERMANY_B2G -> profile.path("LeitwegId").asText("99000000-18188-18");
            case BELGIUM_B2G -> "BE-SYNTHETIC-PUBLIC-PO-" + sequence;
            default -> sequence;
        };
        if (route == Route.GERMANY_B2G && !GermanyInvoice.validLeitwegId(buyerReference)) {
            throw new IllegalArgumentException("Enter a valid sandbox Leitweg-ID in the German test recipient settings.");
        }
        set(invoice, "ID", country + "-" + country + "_TEST-" + sequence);
        var extension = routeInvoice(invoice, route, store, sender);
        set(invoice, "OrderReference/ID", sequence);
        var reference = invoice.getOwnerDocument().createElementNS(CBC, "cbc:BuyerReference");
        reference.setTextContent(buyerReference);
        invoice.insertBefore(reference, at(invoice, "OrderReference"));

        var seller = populateSeller(invoice, store, country, vat);
        endpoint(seller, sellerScheme, sellerEndpoint);

        var buyer = at(invoice, "AccountingCustomerParty/Party");
        endpoint(buyer, buyerScheme, buyerEndpoint);
        if (route == Route.FRANCE_PEPPOL) {
            set(extension, "RoutingDetails/ReceiverDetails", buyerScheme + ":" + buyerEndpoint);
            set(seller, "PartyLegalEntity/CompanyID", vat.substring(4));
        } else {
            clearTemplateFields(invoice, extension, seller, buyer);
            boolean german = route.germany();
            String name = route.authority() ? "Synthetic Public Authority" : "Synthetic Business Buyer";
            populateBuyer(buyer, name, country, slovak ? "2 Testovacia" : german ? "2 Musterweg" : "2 Teststraat",
                    slovak ? "Bratislava" : german ? "Berlin" : "Brussels",
                    slovak ? "811 02" : german ? "10115" : "1000");
            if (route.authority() || slovak) {
                remove(buyer, "PartyTaxScheme");
            } else {
                set(buyer, "PartyTaxScheme/CompanyID", german ? "DE123456788" : "BE0999000228");
            }
            var payment = at(invoice, "PaymentMeans");
            set(payment, "PaymentMeansCode", "58");
            add(payment, "PaymentID", sequence);
            var account = invoice.getOwnerDocument().createElementNS(CAC, "cac:PayeeFinancialAccount");
            add(account, "ID", slovak ? profile.path("PayeeIban").asText()
                    : german ? "DE89370400440532013000" : "BE03999000000126");
            add(account, "Name", store.getStorename());
            payment.appendChild(account);
            updateTax(invoice, slovak ? "23" : german ? "19" : "21");
        }
        return new Draft(serialize(invoice), buyerReference);
    }

    static Draft buildPoland(byte[] template, MerchantStore store, String sender, String sellerNip, String buyerTaxId)
            throws IOException {
        var route = Route.POLAND_B2B;
        requireSeller(route, store);
        String buyerNip = polishNip(buyerTaxId, "sandbox buyer");
        Element invoice = InvoiceRestCall.parse(template);
        String invoiceId = "PL-TEST-" + UUID.randomUUID();
        set(invoice, "ID", invoiceId);
        set(invoice, "CustomizationID", "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-PL-B2B-3p0");
        set(invoice, "DocumentCurrencyCode", "PLN");
        remove(invoice, "UUID");
        var extension = routeInvoice(invoice, route, store, sender);
        var seller = populateSeller(invoice, store, route.country(), "PL" + sellerNip);
        var buyer = at(invoice, "AccountingCustomerParty/Party");
        clearTemplateFields(invoice, extension, seller, buyer);
        remove(seller, "EndpointID");
        remove(buyer, "EndpointID");
        addPolishPartyIdentification(seller, sellerNip);
        addPolishPartyIdentification(buyer, buyerNip);
        populateBuyer(buyer, "Synthetic Business Buyer", "PL", "ul. Testowa 2", "Warszawa", "00-001");
        set(buyer, "PartyTaxScheme/CompanyID", buyerNip);
        set(invoice, "PaymentMeans/PaymentMeansCode", "VRBL:PL:02");

        var elements = invoice.getElementsByTagName("*");
        for (int i = 0; i < elements.getLength(); i++) {
            var element = (Element) elements.item(i);
            if (element.hasAttribute("currencyID")) element.setAttribute("currencyID", "PLN");
        }
        set(invoice, "TaxTotal/TaxSubtotal/TaxCategory/ID", "VRBL:PL:01");
        set(invoice, "InvoiceLine/ID", "1");
        set(invoice, "InvoiceLine/TaxTotal/TaxSubtotal/TaxCategory/ID", "VRBL:PL:01");
        set(invoice, "InvoiceLine/Item/ClassifiedTaxCategory/ID", "VRBL:PL:01");
        updateTax(invoice, "23");
        return new Draft(serialize(invoice), invoiceId);
    }

    private static void addPolishPartyIdentification(Element party, String nip) throws IOException {
        var identification = party.getOwnerDocument().createElementNS(CAC, "cac:PartyIdentification");
        add(identification, "ID", nip).setAttribute("schemeID", "VRBL:PL:TAX");
        party.insertBefore(identification, at(party, "PartyName"));
    }

    static Draft buildCroatia(byte[] template, MerchantStore store, String sender, String sellerVat, String buyerTaxId)
            throws IOException {
        String invoiceId = Long.toUnsignedString(UUID.randomUUID().getLeastSignificantBits()) + "/TEST/1";
        return buildCroatia(template, store, sender, sellerVat, buyerTaxId, invoiceId, List.of(
                new CroatiaCheckoutInvoice.Line(null, "Synthetic IT support service", null, "62.90.90", BigDecimal.ONE,
                        "C62", new BigDecimal("10.00"), new BigDecimal("10.00"), 25, new BigDecimal("2.50"))));
    }

    static Draft buildCroatia(byte[] template, MerchantStore store, String sender, String sellerVat, String buyerTaxId,
                             String invoiceId, List<CroatiaCheckoutInvoice.Line> lines) throws IOException {
        var route = Route.CROATIA_B2B;
        requireSeller(route, store);
        String sellerOib = croatianOib(sellerVat, "seller");
        String buyerOib = croatianOib(buyerTaxId, "sandbox buyer");
        if (sellerOib.equals(buyerOib)) {
            throw new IllegalArgumentException("Use different OIBs for the seller and sandbox buyer.");
        }
        var invoice = InvoiceRestCall.parse(template);
        set(invoice, "ID", invoiceId);
        set(invoice, "CustomizationID", "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-HR-CIUS-1p0");
        remove(invoice, "UUID");
        var extension = routeInvoice(invoice, route, store, sender);
        var seller = populateSeller(invoice, store, "HR", sellerVat);
        var buyer = at(invoice, "AccountingCustomerParty/Party");
        clearTemplateFields(invoice, extension, seller, buyer);
        insert(extension, VRBL, "vrbl:InvoiceSubtypeCode", "VRBL:HR:P1", at(extension, "ProcessDetails"));
        endpoint(seller, "9934", sellerOib);
        endpoint(buyer, "9934", buyerOib);
        var identification = insert(seller, CAC, "cac:PartyIdentification", "", at(seller, "PartyName"));
        add(identification, "ID", sellerOib).setAttribute("schemeID", "VRBL:HR:TAX");
        var supplier = at(invoice, "AccountingSupplierParty");
        insert(supplier, CBC, "cbc:AdditionalAccountID", sellerOib, seller).setAttribute("schemeID", "VRBL:HR:OIB");
        insert(supplier, CBC, "cbc:AdditionalAccountID", "TEST", seller).setAttribute("schemeID", "VRBL:HR:OperatorCODE");
        populateBuyer(buyer, "Synthetic Business Buyer", "HR", "Testna ulica 2", "Zagreb", "10000");
        set(buyer, "PartyTaxScheme/CompanyID", "HR" + buyerOib);

        var totalNet = lines.stream().map(CroatiaCheckoutInvoice.Line::net).reduce(BigDecimal.ZERO, BigDecimal::add);
        var totalVat = lines.stream().map(CroatiaCheckoutInvoice.Line::vat).reduce(BigDecimal.ZERO, BigDecimal::add);
        var taxTotal = at(invoice, "TaxTotal");
        set(taxTotal, "TaxAmount", totalVat.toPlainString());
        var taxTemplate = at(taxTotal, "TaxSubtotal");
        taxTotal.removeChild(taxTemplate);
        var rates = lines.stream().collect(Collectors.groupingBy(CroatiaCheckoutInvoice.Line::vatRate, LinkedHashMap::new,
                Collectors.toList()));
        for (var rate : rates.entrySet()) {
            var subtotal = (Element) taxTemplate.cloneNode(true);
            var net = rate.getValue().stream().map(CroatiaCheckoutInvoice.Line::net).reduce(BigDecimal.ZERO, BigDecimal::add);
            var vat = rate.getValue().stream().map(CroatiaCheckoutInvoice.Line::vat).reduce(BigDecimal.ZERO, BigDecimal::add);
            set(subtotal, "TaxableAmount", net.toPlainString());
            set(subtotal, "TaxAmount", vat.toPlainString());
            setCroatianVat(at(subtotal, "TaxCategory"), rate.getKey());
            taxTotal.appendChild(subtotal);
        }
        var total = at(invoice, "LegalMonetaryTotal");
        var extensions = insert(total, CEC, "cec:UBLExtensions", "", at(total, "LineExtensionAmount"));
        var entry = insert(extensions, CEC, "cec:UBLExtension", "", null);
        var content = insert(entry, CEC, "cec:ExtensionContent", "", null);
        var monetaryExtension = insert(content, VRBL, "vrbl:LegalMonetaryTotalExtension", "", null);
        insert(monetaryExtension, VRBL, "vrbl:TaxApplicableTaxExclusiveAmount", totalNet.toPlainString(), null).setAttribute("currencyID", "EUR");
        set(total, "LineExtensionAmount", totalNet.toPlainString());
        set(total, "TaxExclusiveAmount", totalNet.toPlainString());
        set(total, "TaxInclusiveAmount", totalNet.add(totalVat).toPlainString());
        set(total, "PayableAmount", totalNet.add(totalVat).toPlainString());

        var lineTemplate = at(invoice, "InvoiceLine");
        invoice.removeChild(lineTemplate);
        remove(lineTemplate, "TaxTotal");
        remove(lineTemplate, "ItemPriceExtension");
        remove(lineTemplate, "Price/UBLExtensions");
        int number = 0;
        for (var values : lines) {
            var line = (Element) lineTemplate.cloneNode(true);
            set(line, "ID", Integer.toString(++number));
            var quantity = at(line, "InvoicedQuantity");
            quantity.setAttribute("unitCode", values.unit());
            quantity.setTextContent(values.quantity().toPlainString());
            set(line, "LineExtensionAmount", values.net().toPlainString());
            set(line, "Price/PriceAmount", values.unitPrice().toPlainString());
            var item = at(line, "Item");
            if (StringUtils.isBlank(values.description())) remove(item, "Description");
            else set(item, "Description", values.description());
            set(item, "Name", values.name());
            var taxCategory = at(item, "ClassifiedTaxCategory");
            setCroatianVat(taxCategory, values.vatRate());
            if (values.sku() != null) {
                var identificationForItem = insert(item, CAC, "cac:SellersItemIdentification", "", taxCategory);
                add(identificationForItem, "ID", values.sku());
            }
            var classification = insert(item, CAC, "cac:CommodityClassification", "", taxCategory);
            add(classification, "ItemClassificationCode", values.classification()).setAttribute("listID", "VRBL:HR:KPD");
            invoice.appendChild(line);
        }
        return new Draft(serialize(invoice), invoiceId);
    }

    private static void setCroatianVat(Element category, int rate) throws IOException {
        set(category, "ID", "VRBL:HR:HR:PDV" + rate);
        set(category, "Percent", Integer.toString(rate));
    }

    static String croatianOib(String value, String party) {
        String oib = StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT).replaceFirst("^HR", "");
        if (oib.matches("[0-9]{11}")) {
            int check = 10;
            for (int i = 0; i < 10; i++) {
                check = (check + oib.charAt(i) - '0') % 10;
                check = (check == 0 ? 10 : check) * 2 % 11;
            }
            if ((11 - check) % 10 == oib.charAt(10) - '0') return oib;
        }
        throw new IllegalArgumentException("Enter a valid Croatian " + party + " OIB (11 digits).");
    }

    private static String polishNip(String value, String party) {
        String nip = StringUtils.defaultString(value).toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]", "").replaceFirst("^PL", "");
        if (nip.matches("[1-9](?:[0-9][1-9]|[1-9][0-9])[0-9]{7}")) {
            int[] weights = {6, 5, 7, 2, 3, 4, 5, 6, 7};
            int sum = 0;
            for (int i = 0; i < weights.length; i++) sum += (nip.charAt(i) - '0') * weights[i];
            if (sum % 11 == nip.charAt(9) - '0') return nip;
        }
        throw new IllegalArgumentException("Enter a valid Polish " + party + " NIP (10 digits).");
    }

    private static void requireSeller(Route route, MerchantStore store) {
        String country = route.country();
        if (store.getCountry() == null || !country.equalsIgnoreCase(store.getCountry().getIsoCode())) {
            throw new IllegalArgumentException("Choose a merchant store in the selected route's country.");
        }
        var missing = new ArrayList<String>();
        if (StringUtils.isBlank(store.getStorename())) missing.add("store name");
        if (StringUtils.isBlank(store.getStoreaddress())) missing.add("street address");
        if (StringUtils.isBlank(store.getStorecity())) missing.add("city");
        if (StringUtils.isBlank(store.getStorepostalcode())) missing.add("postal code");
        if (route != Route.FRANCE_PEPPOL) {
            if (StringUtils.isBlank(store.getStorephone())) missing.add("phone");
            if (StringUtils.isBlank(store.getStoreEmailAddress())) missing.add("email");
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Fill in the missing seller fields in Store Details ("
                    + String.join(", ", missing) + ").");
        }
    }

    private static Element routeInvoice(Element invoice, Route route, MerchantStore store, String sender) throws IOException {
        var extension = at(invoice, "UBLExtensions/UBLExtension/ExtensionContent/InvoiceExtension");
        set(extension, "ProcessDetails/CompanyCode", store.getStorename());
        set(extension, "RoutingDetails/Sender", sender);
        set(extension, "RoutingDetails/Receiver", route.receiver());
        return extension;
    }

    private static Element populateSeller(Element invoice, MerchantStore store, String country, String vat) throws IOException {
        var seller = at(invoice, "AccountingSupplierParty/Party");
        set(seller, "PartyName/Name", store.getStorename());
        set(seller, "PartyTaxScheme/RegistrationName", store.getStorename());
        set(seller, "PartyTaxScheme/CompanyID", vat);
        set(seller, "PartyLegalEntity/RegistrationName", store.getStorename());
        set(seller, "PostalAddress/StreetName", store.getStoreaddress());
        set(seller, "PostalAddress/CityName", store.getStorecity());
        set(seller, "PostalAddress/PostalZone", store.getStorepostalcode());
        set(seller, "PostalAddress/Country/IdentificationCode", country);
        set(seller, "Contact/ID", store.getCode());
        set(seller, "Contact/Name", store.getStorename());
        if (StringUtils.isNotBlank(store.getStorephone())) {
            add(at(seller, "Contact"), "Telephone", store.getStorephone());
        }
        if (StringUtils.isNotBlank(store.getStoreEmailAddress())) {
            add(at(seller, "Contact"), "ElectronicMail", store.getStoreEmailAddress());
        }

        return seller;
    }

    private static void populateBuyer(Element buyer, String name, String country, String street, String city, String postalCode)
            throws IOException {
        set(buyer, "PartyName/Name", name);
        set(buyer, "PartyLegalEntity/RegistrationName", name);
        set(buyer, "PostalAddress/StreetName", street);
        set(buyer, "PostalAddress/CityName", city);
        set(buyer, "PostalAddress/PostalZone", postalCode);
        set(buyer, "PostalAddress/Country/IdentificationCode", country);
    }

    private static void clearTemplateFields(Element invoice, Element extension, Element seller, Element buyer) throws IOException {
        remove(extension, "RoutingDetails/ReceiverDetails");
        remove(extension, "SdIReceiverCode");
        remove(extension, "TransmissionFormatCode");
        remove(invoice, "OrderReference");
        remove(invoice, "PaymentTerms");
        remove(seller, "PartyLegalEntity/CompanyID");
        remove(seller, "PartyTaxScheme/RegistrationName");
        remove(buyer, "PartyLegalEntity/CompanyID");
    }

    private static void updateTax(Element invoice, String rate) throws IOException {
        String tax = new BigDecimal("10.00").multiply(new BigDecimal(rate).movePointLeft(2)).setScale(2).toPlainString();
        String total = new BigDecimal("10.00").add(new BigDecimal(tax)).toPlainString();
        for (String name : new String[]{"Percent", "TaxAmount", "TaxInclusiveAmount", "PayableAmount"}) {
            var nodes = invoice.getElementsByTagNameNS(CBC, name);
            for (int i = 0; i < nodes.getLength(); i++) {
                nodes.item(i).setTextContent(switch (name) {
                    case "Percent" -> rate;
                    case "TaxAmount" -> tax;
                    default -> total;
                });
            }
        }
        at(invoice, "InvoiceLine/InvoicedQuantity").setAttribute("unitCode", "C62");
    }

    private static void endpoint(Element party, String scheme, String id) throws IOException {
        var endpoint = at(party, "EndpointID");
        endpoint.setAttribute("schemeID", scheme);
        endpoint.setTextContent(id);
    }

    private static Element add(Element parent, String name, String value) {
        return insert(parent, CBC, "cbc:" + name, value, null);
    }

    private static Element insert(Element parent, String namespace, String name, String value, Element before) {
        var element = parent.getOwnerDocument().createElementNS(namespace, name);
        element.setTextContent(value);
        parent.insertBefore(element, before);
        return element;
    }

    private static void set(Element root, String path, String value) throws IOException {
        at(root, path).setTextContent(value);
    }

    private static void remove(Element root, String path) throws IOException {
        var element = at(root, path);
        element.getParentNode().removeChild(element);
    }

    private static Element at(Element root, String path) throws IOException {
        Element current = root;
        for (String name : path.split("/")) {
            Element match = null;
            for (var child = current.getFirstChild(); child != null; child = child.getNextSibling()) {
                if (child instanceof Element element && name.equals(element.getLocalName())) {
                    match = element;
                    break;
                }
            }
            if (match == null) throw new IOException("The sandbox invoice template is incomplete.");
            current = match;
        }
        return current;
    }

    private static byte[] serialize(Element invoice) throws IOException {
        try {
            var factory = TransformerFactory.newDefaultInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var out = new ByteArrayOutputStream();
            factory.newTransformer().transform(new DOMSource(invoice), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException e) {
            throw new IOException("The sandbox invoice could not be generated.", e);
        }
    }
}
