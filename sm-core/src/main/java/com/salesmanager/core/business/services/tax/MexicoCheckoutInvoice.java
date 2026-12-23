package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class MexicoCheckoutInvoice {
    public static final String RECEIVER = "GENERIC_JSON_MX_1p0";
    private static final String INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    private static final String BASIC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String AGGREGATE = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String EXTENSION = "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2";
    private static final String VRBL = "urn:vertexinc:vrbl:ExtensionComponent:1";
    private static final String PROFILE = "urn:vertexinc:vrbl:billing:1";
    private static final String MX = "VRBL:MX:";
    private static final Set<String> REGIMES = Set.of("601", "603", "605", "606", "607", "608", "610", "611",
            "612", "614", "615", "616", "620", "621", "622", "623", "624", "625", "626");

    private MexicoCheckoutInvoice() { }

    public record Classification(String productCode, String unit) { }

    public record Line(String sku, String name, String description, Classification classification, BigDecimal quantity,
                       BigDecimal net, BigDecimal rate, BigDecimal vat) { }

    public static Map<String, Classification> classifications(String input) {
        Map<String, Classification> result = new LinkedHashMap<>();
        for (String row : (input == null ? "" : input).lines().filter(s -> !s.isBlank()).toList()) {
            var entry = row.split("=", -1);
            if (entry.length != 2 || entry[0].isBlank() || !entry[1].strip().matches("[0-9]{8},[A-Z0-9]{2,3}")) {
                throw new IllegalArgumentException("Enter one SKU=SAT product code,SAT unit code per line.");
            }
            var parts = entry[1].strip().split(",");
            if (result.putIfAbsent(entry[0].strip(), new Classification(parts[0], parts[1])) != null) {
                throw new IllegalArgumentException("Use each Mexico checkout SKU only once.");
            }
        }
        return result;
    }

    public static boolean validRfc(String value) {
        return normalize(value).matches("[A-Z\u00D1&]{3,4}[0-9]{6}[A-Z0-9]{3}")
                && !Set.of("XAXX010101000", "XEXX010101000").contains(normalize(value));
    }

    public static boolean matchesTestParties(MerchantStore store, String rfc, String name, String zip,
                                             java.util.function.Function<String, String> field) {
        String seller = normalize(field.apply("AccountingSupplierPartyVAT"));
        String buyer = normalize(field.apply("AccountingCustomerPartyVAT"));
        return validRfc(seller) && validRfc(buyer) && !seller.equals(buyer)
                && seller.equals(normalize(store.getVatNumber()))
                && field.apply("SellerFiscalPostalCode").equals(store.getStorepostalcode())
                && buyer.equals(normalize(rfc)) && field.apply("BuyerFiscalPostalCode").equals(zip)
                && normalize(field.apply("BuyerLegalName")).equals(normalize(name));
    }

    public static byte[] build(JsonNode profile, MerchantStore store, Billing buyer, long orderId,
                               Instant issued, List<Line> lines, BigDecimal orderTotal) throws IOException {
        String number = InvoiceMessageReference.checkout("MX", InvoiceBuyerType.BUSINESS, orderId);
        return build(profile, store, buyer, number, issued, lines, orderTotal);
    }

    static byte[] build(JsonNode profile, MerchantStore store, Billing buyer, String invoiceNumber,
                        Instant issued, List<Line> lines, BigDecimal orderTotal) throws IOException {
        String sender = profile.path("Sender").asText();
        String sellerRfc = normalize(profile.path("AccountingSupplierPartyVAT").asText());
        String buyerRfc = normalize(profile.path("AccountingCustomerPartyVAT").asText());
        String sellerName = profile.path("SellerLegalName").asText();
        String buyerName = profile.path("BuyerLegalName").asText();
        String sellerZip = profile.path("SellerFiscalPostalCode").asText();
        String buyerZip = profile.path("BuyerFiscalPostalCode").asText();
        String sellerRegime = profile.path("SellerTaxRegime").asText();
        String buyerRegime = profile.path("BuyerTaxRegime").asText();
        String cfdiUse = profile.path("CfdiUse").asText();
        String timeZone = profile.path("SellerTimeZone").asText();
        if (!RECEIVER.equals(profile.path("Receiver").asText()) || !sender.matches("[A-Za-z0-9_.&\\-]{1,100}")
                || !validRfc(sellerRfc) || !validRfc(buyerRfc) || sellerRfc.equals(buyerRfc)
                || sellerName.isBlank() || buyerName.isBlank() || !sellerZip.matches("[0-9]{5}")
                || !buyerZip.matches("[0-9]{5}") || !REGIMES.contains(sellerRegime) || !REGIMES.contains(buyerRegime)
                || !Set.of("G01", "G03").contains(cfdiUse) || !timeZone.startsWith("America/")) {
            throw new IllegalArgumentException("Provision the Mexico CFDI receiver and registered seller and buyer fiscal details in Vertex End2End TEST.");
        }
        if (!matchesTestParties(store, buyer.getVatNumber(), buyer.getCompany(), buyer.getPostalCode(),
                field -> profile.path(field).asText())) {
            throw new IllegalArgumentException("Use the registered Mexico TEST seller RFC and fiscal postal code, plus the buyer's registered name, RFC and fiscal postal code.");
        }
        if (lines.isEmpty() || orderTotal == null || orderTotal.signum() <= 0) {
            throw new IllegalArgumentException("Mexico CFDI checkout requires a positive invoice total and classified items.");
        }
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal vat = BigDecimal.ZERO;
        Map<BigDecimal, BigDecimal[]> totalsByRate = new LinkedHashMap<>();
        for (Line line : lines) {
            BigDecimal rate = line.rate().stripTrailingZeros();
            if (line.quantity().signum() <= 0 || line.net().signum() <= 0
                    || !Set.of(BigDecimal.valueOf(8), BigDecimal.valueOf(16)).contains(rate)
                    || line.net().multiply(rate).movePointLeft(2).setScale(2, RoundingMode.HALF_UP).compareTo(line.vat()) != 0) {
                throw new IllegalArgumentException("Mexico TEST checkout supports positive lines with reconciled 8% or 16% IVA.");
            }
            net = net.add(line.net());
            vat = vat.add(line.vat());
            BigDecimal[] totals = totalsByRate.computeIfAbsent(rate, ignored -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            totals[0] = totals[0].add(line.net());
            totals[1] = totals[1].add(line.vat());
        }
        if (net.add(vat).compareTo(orderTotal) != 0) {
            throw new IllegalArgumentException("The Mexico CFDI invoice does not reconcile to the checkout total.");
        }

        var issueTime = issued.atZone(ZoneId.of(timeZone));
        try {
            Document doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().newDocument();
            Element invoice = doc.createElementNS(INVOICE, "Invoice");
            doc.appendChild(invoice);
            Element extension = extension(invoice, "InvoiceExtension");
            add(extension, "vrbl:ExportTypeCode", MX + "01");
            add(extension, "vrbl:InvoiceSubtypeCode", MX + cfdiUse);
            Element route = add(extension, "vrbl:RoutingDetails", null);
            add(route, "vrbl:Sender", sender);
            add(route, "vrbl:Receiver", RECEIVER);
            add(invoice, "cbc:CustomizationID", PROFILE + "#Invoice#VRBL-Invoice-MX-1p0");
            add(invoice, "cbc:ProfileID", PROFILE);
            add(invoice, "cbc:ID", invoiceNumber);
            add(invoice, "cbc:IssueDate", issueTime.toLocalDate().toString());
            add(invoice, "cbc:IssueTime", issueTime.format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)));
            add(invoice, "cbc:InvoiceTypeCode", "380");
            add(invoice, "cbc:DocumentCurrencyCode", "MXN");

            party(invoice, "AccountingSupplierParty", sellerName, sellerZip, sellerRfc, sellerRegime);
            party(invoice, "AccountingCustomerParty", buyerName, buyerZip, buyerRfc, buyerRegime);
            add(add(invoice, "cac:PaymentMeans", null), "cbc:PaymentMeansCode", MX + "99");
            add(extension(add(invoice, "cac:PaymentTerms", null), "PaymentTermsExtension"),
                    "vrbl:SettlementMethod", MX + "PPD");

            Element invoiceTax = add(invoice, "cac:TaxTotal", null);
            amount(invoiceTax, "TaxAmount", vat);
            totalsByRate.forEach((rate, amounts) -> subtotal(invoiceTax, amounts[0], amounts[1], rate));
            Element monetary = add(invoice, "cac:LegalMonetaryTotal", null);
            amount(monetary, "LineExtensionAmount", net);
            amount(monetary, "TaxExclusiveAmount", net);
            amount(monetary, "TaxInclusiveAmount", orderTotal);
            amount(monetary, "PayableAmount", orderTotal);
            int number = 0;
            for (Line line : lines) {
                Element itemLine = add(invoice, "cac:InvoiceLine", null);
                add(itemLine, "cbc:ID", Integer.toString(++number));
                add(itemLine, "cbc:InvoicedQuantity", line.quantity().toPlainString())
                        .setAttribute("unitCode", line.classification().unit());
                amount(itemLine, "LineExtensionAmount", line.net());
                Element lineTax = add(itemLine, "cac:TaxTotal", null);
                amount(lineTax, "TaxAmount", line.vat());
                subtotal(lineTax, line.net(), line.vat(), line.rate());
                Element item = add(itemLine, "cac:Item", null);
                add(item, "cbc:Description", line.description());
                add(item, "cbc:Name", line.name());
                if (line.sku() != null) {
                    add(add(item, "cac:SellersItemIdentification", null), "cbc:ID", line.sku());
                }
                add(add(item, "cac:CommodityClassification", null), "cbc:ItemClassificationCode",
                        line.classification().productCode()).setAttribute("listID", MX + "ProductService");
                taxCategory(item, "ClassifiedTaxCategory", line.rate());
                amount(add(itemLine, "cac:Price", null), "PriceAmount",
                        line.net().divide(line.quantity(), 6, RoundingMode.HALF_UP).stripTrailingZeros());
            }
            var result = new ByteArrayOutputStream();
            TransformerFactory.newDefaultInstance().newTransformer().transform(new DOMSource(doc), new StreamResult(result));
            return result.toByteArray();
        } catch (javax.xml.parsers.ParserConfigurationException | javax.xml.transform.TransformerException e) {
            throw new IOException("Could not serialize the Mexico CFDI checkout invoice.", e);
        }
    }

    private static void party(Element invoice, String role, String name, String zip, String rfc, String regime) {
        Element party = add(add(invoice, "cac:" + role, null), "cac:Party", null);
        add(add(party, "cac:PartyName", null), "cbc:Name", name);
        Element address = add(party, "cac:PostalAddress", null);
        add(address, "cbc:PostalZone", zip);
        add(add(address, "cac:Country", null), "cbc:IdentificationCode", "MX");
        Element tax = add(party, "cac:PartyTaxScheme", null);
        add(tax, "cbc:CompanyID", rfc);
        add(add(tax, "cac:TaxScheme", null), "cbc:ID", MX + regime);
        add(add(party, "cac:PartyLegalEntity", null), "cbc:RegistrationName", name);
    }

    private static void subtotal(Element total, BigDecimal net, BigDecimal vat, BigDecimal rate) {
        Element subtotal = add(total, "cac:TaxSubtotal", null);
        amount(subtotal, "TaxableAmount", net);
        amount(subtotal, "TaxAmount", vat);
        taxCategory(subtotal, "TaxCategory", rate);
    }

    private static void taxCategory(Element parent, String name, BigDecimal rate) {
        Element category = add(parent, "cac:" + name, null);
        add(category, "cbc:ID", MX + "02");
        add(category, "cbc:Percent", rate.toPlainString());
        Element scheme = add(category, "cac:TaxScheme", null);
        add(scheme, "cbc:ID", MX + "002");
        add(scheme, "cbc:TaxTypeCode", MX + "Rate");
    }

    private static Element extension(Element parent, String name) {
        return add(add(add(add(parent, "cec:UBLExtensions", null), "cec:UBLExtension", null),
                "cec:ExtensionContent", null), "vrbl:" + name, null);
    }

    private static void amount(Element parent, String name, BigDecimal value) {
        add(parent, "cbc:" + name, value.toPlainString()).setAttribute("currencyID", "MXN");
    }

    private static Element add(Element parent, String name, String value) {
        String namespace = switch (name.substring(0, name.indexOf(':'))) {
            case "cbc" -> BASIC;
            case "cac" -> AGGREGATE;
            case "cec" -> EXTENSION;
            case "vrbl" -> VRBL;
            default -> throw new IllegalArgumentException("Unknown invoice namespace.");
        };
        Element child = parent.getOwnerDocument().createElementNS(namespace, name);
        if (value != null) child.setTextContent(value);
        parent.appendChild(child);
        return child;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
    }
}

