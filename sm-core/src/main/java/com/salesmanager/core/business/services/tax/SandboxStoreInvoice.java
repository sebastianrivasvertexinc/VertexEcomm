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
import java.util.Locale;
import java.util.UUID;

final class SandboxStoreInvoice {
    private static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";

    record Draft(byte[] xml, String buyerReference) { }

    private SandboxStoreInvoice() {
    }

    static String sellerVat(Route route, MerchantStore store, String vatOverride) {
        boolean hasOverride = StringUtils.isNotBlank(vatOverride);
        String value = hasOverride ? vatOverride : store.getVatNumber();
        String vat = StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT);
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
        var extension = at(invoice, "UBLExtensions/UBLExtension/ExtensionContent/InvoiceExtension");
        set(extension, "ProcessDetails/CompanyCode", store.getStorename());
        set(extension, "RoutingDetails/Sender", sender);
        set(extension, "RoutingDetails/Receiver", route.receiver());
        set(invoice, "OrderReference/ID", sequence);
        var reference = invoice.getOwnerDocument().createElementNS(CBC, "cbc:BuyerReference");
        reference.setTextContent(buyerReference);
        invoice.insertBefore(reference, at(invoice, "OrderReference"));

        var seller = at(invoice, "AccountingSupplierParty/Party");
        endpoint(seller, sellerScheme, sellerEndpoint);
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

        var buyer = at(invoice, "AccountingCustomerParty/Party");
        endpoint(buyer, buyerScheme, buyerEndpoint);
        if (route == Route.FRANCE_PEPPOL) {
            set(extension, "RoutingDetails/ReceiverDetails", buyerScheme + ":" + buyerEndpoint);
            set(seller, "PartyLegalEntity/CompanyID", vat.substring(4));
        } else {
            remove(extension, "RoutingDetails/ReceiverDetails");
            remove(extension, "SdIReceiverCode");
            remove(extension, "TransmissionFormatCode");
            remove(invoice, "OrderReference");
            remove(invoice, "PaymentTerms");
            remove(seller, "PartyLegalEntity/CompanyID");
            remove(seller, "PartyTaxScheme/RegistrationName");
            remove(buyer, "PartyLegalEntity/CompanyID");
            boolean german = route.germany();
            String name = route.authority() ? "Synthetic Public Authority" : "Synthetic Business Buyer";
            set(buyer, "PartyName/Name", name);
            set(buyer, "PartyLegalEntity/RegistrationName", name);
            set(buyer, "PostalAddress/StreetName", slovak ? "2 Testovacia" : german ? "2 Musterweg" : "2 Teststraat");
            set(buyer, "PostalAddress/CityName", slovak ? "Bratislava" : german ? "Berlin" : "Brussels");
            set(buyer, "PostalAddress/PostalZone", slovak ? "811 02" : german ? "10115" : "1000");
            set(buyer, "PostalAddress/Country/IdentificationCode", country);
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

    private static void add(Element parent, String name, String value) {
        var element = parent.getOwnerDocument().createElementNS(CBC, "cbc:" + name);
        element.setTextContent(value);
        parent.appendChild(element);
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
