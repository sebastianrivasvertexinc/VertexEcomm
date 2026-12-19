package com.salesmanager.shop.admin.controller.tax;

import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.web.util.HtmlUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class EstoniaVrblDownload {
    private static final Map<String, String> NOTES = Map.ofEntries(
            Map.entry("Sender", "Vertex sender identifier for routing. Enter the ID assigned to the seller's Vertex profile."),
            Map.entry("Receiver", "Vertex route for converting this document to Estonia Peppol UBL."),
            Map.entry("CompanyCode", "Seller organisation label drawn from the merchant store."),
            Map.entry("CustomizationID", "URN identifying the VRBL document specification."),
            Map.entry("ProfileID", "URN identifying the document's business process profile."),
            Map.entry("UUID", "Universally unique invoice identifier in UUID format."),
            Map.entry("IssueDate", "Invoice issue date in YYYY-MM-DD format."),
            Map.entry("DueDate", "Payment due date in YYYY-MM-DD format. This checkout uses the order date."),
            Map.entry("InvoiceTypeCode", "Invoice type code. The checkout uses 380 for a commercial invoice."),
            Map.entry("DocumentCurrencyCode", "Three-letter ISO 4217 currency code. The Estonia workflow expects EUR."),
            Map.entry("BuyerReference", "Buyer-provided purchasing or routing reference. Required for this public-authority checkout."),
            Map.entry("EndpointID", "Electronic address of the seller or buyer. Enter the registered identifier separately from its four-digit Peppol scheme."),
            Map.entry("StreetName", "Street address including the building number, as text."),
            Map.entry("CityName", "Town or city name, as text."),
            Map.entry("PostalZone", "Postcode stored as text so any leading zeros are preserved."),
            Map.entry("IdentificationCode", "Two-letter ISO 3166-1 alpha-2 country code."),
            Map.entry("RegistrationName", "Registered name of the seller or buyer, as text."),
            Map.entry("CompanyID", "Tax registration identifier. Estonia seller VAT uses EE followed by nine digits."),
            Map.entry("Name", "Display name of the party, contact, payee account or item, as indicated by the XML path."),
            Map.entry("Telephone", "Contact telephone number as text, preferably including the country code."),
            Map.entry("ElectronicMail", "Contact email address in name@example.test format."),
            Map.entry("PaymentMeansCode", "Payment method code. 58 represents the SEPA credit transfer used here."),
            Map.entry("PaymentID", "Remittance reference. The checkout copies the invoice number."),
            Map.entry("InvoicedQuantity", "Decimal quantity. The unitCode attribute identifies the unit of measure."),
            Map.entry("Description", "Plain-text description of the ordered catalogue item."),
            Map.entry("Percent", "Percentage as a decimal number. The example rate is illustrative."),
            Map.entry("TaxableAmount", "Net amount subject to tax, as a decimal in the currencyID currency."),
            Map.entry("TaxAmount", "Tax charged for the enclosing line, category or invoice, as a decimal."),
            Map.entry("TaxExclusiveAmount", "Invoice total before tax, as a decimal."),
            Map.entry("TaxInclusiveAmount", "Amount including tax for the enclosing category or invoice, as a decimal."),
            Map.entry("PayableAmount", "Amount due after tax and any rounding, as a decimal."),
            Map.entry("PayableRoundingAmount", "Optional decimal adjustment that reconciles the total to checkout."),
            Map.entry("LineExtensionAmount", "Net value of the line or sum of the net lines, as a decimal."),
            Map.entry("PriceAmount", "Net price per invoiced unit, as a decimal."),
            Map.entry("PriceAmountBeforeAllowanceCharge", "VRBL unit price before allowance or charge, as a decimal."),
            Map.entry("Amount", "Decimal price extension for the invoice line."));

    private EstoniaVrblDownload() {
    }

    static byte[] create(MerchantStore store, TaxConfiguration settings, byte[] xml) throws IOException {
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            writeEntry(zip, "estonia-vrbl-field-guide.html", guide(store, settings, xml).getBytes(StandardCharsets.UTF_8));
            writeEntry(zip, "estonia-example.vrbl.xml", xml);
        }
        return output.toByteArray();
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static String guide(MerchantStore store, TaxConfiguration settings, byte[] xml) {
        var html = new StringBuilder("""
                <!doctype html><html lang="en"><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Estonia VRBL field guide</title>
                <style>
                body{margin:0;background:#f6f6fa;color:#202335;font:16px/1.5 system-ui,sans-serif}
                main{max-width:1150px;margin:auto;padding:clamp(16px,4vw,48px)}
                section,header{background:#fff;border:1px solid #dadce8;border-radius:12px;padding:24px;margin:16px 0}
                h1,h2{color:#251447;line-height:1.2;margin:0 0 12px}
                p{margin:0 0 12px} a{color:#472481}
                .scroll{overflow:auto} table{width:100%;border-collapse:collapse}
                th,td{text-align:left;vertical-align:top;padding:9px 12px;border-bottom:1px solid #e5e3ee;overflow-wrap:anywhere}
                th{background:#f0edf7} tr:nth-child(even) td{background:#faf9fc}
                code{font-size:.85em;overflow-wrap:anywhere}
                @media print{body{background:#fff} main,section,header{padding:0} section,header{border:0} tr{break-inside:avoid}}
                </style></head><body><main>
                <header><h1>Estonia B2G Peppol field guide</h1>
                """);
        html.append("<p><strong>").append(escape(store.getStorename())).append("</strong> (")
                .append(escape(store.getCode())).append(")</p>");
        html.append("""
                <p>The companion XML uses the Estonia checkout renderer with synthetic buyer, order, and tax data.
                Supplied seller settings are used where available. Blank seller values receive illustrative placeholders
                in the XML. Use this package as a reference only.</p></header>
                <section><h2>Settings on the e-invoicing page</h2>
                <div class="scroll"><table><thead><tr><th>Field</th><th>Current value</th><th>Meaning and expected format</th></tr></thead><tbody>
                """);
        row(html, "Generate local VRBL drafts", settings.isPeppolCheckoutPreview() ? "Selected" : "Cleared",
                "Boolean workflow setting. Saves a VRBL draft for eligible domestic checkout orders when TEST submission is disabled.");
        row(html, "Submit eligible checkout invoices to Vertex TEST", settings.isPeppolCheckoutSandbox() ? "Selected" : "Cleared",
                "Boolean workflow setting. Sends eligible orders using registered TEST identities and takes precedence over saving local drafts.");
        row(html, "Vertex sender ID", settings.getPeppolCheckoutSender(),
                "Assigned routing identifier as text. Maps to InvoiceExtension/RoutingDetails/Sender.");
        row(html, "Seller Peppol scheme", settings.getPeppolCheckoutSellerScheme(),
                "Four-digit electronic address scheme code. Maps to supplier EndpointID/@schemeID.");
        row(html, "Seller Peppol endpoint ID", settings.getPeppolCheckoutSellerEndpoint(),
                "Registered identifier in the format defined by its scheme. Enter the value without prepending its scheme.");
        row(html, "Payee IBAN", settings.getPeppolCheckoutPayeeIban(),
                "EE followed by 18 digits and a valid IBAN checksum. The renderer removes whitespace and writes the account ID under PaymentMeans.");
        row(html, "Store VAT number", store.getVatNumber(),
                "EE followed by nine digits. Managed in Store Details. The renderer compacts the value and writes it to the seller VAT registration.");
        row(html, "Seller name, address, postcode, city, country, phone and email",
                "See the supplier fields in the XML below", "Read from Store Details. The seller country must match the domestic checkout.");
        row(html, "Test invoice route", "Estonia B2G Peppol",
                "Selects the separate manual sandbox sample route. The checkout renderer uses the Estonia route from the store country.");
        row(html, "Vertex e-invoicing URL, client ID, and client secret", "Connection values excluded",
                "HTTPS endpoint and assigned client credentials. Used for authentication and transmission. These fields are outside the VRBL XML.");
        html.append("""
                </tbody></table></div></section>
                <section><h2>Checkout and calculated values</h2>
                <p>The buyer supplies their organisation name, address, Peppol scheme and endpoint, and purchasing reference.
                The order supplies the delivery address, contact details, invoice number, date, currency, line quantities,
                product descriptions and SKUs. The tax calculation supplies line tax bases and rates.
                The renderer reconciles the invoice total against checkout.</p></section>
                <section><h2>Fields in the example XML</h2>
                <div class="scroll"><table><thead><tr><th>XML path</th><th>Example value</th><th>Meaning and expected format</th></tr></thead><tbody>
                """);
        var document = Jsoup.parse(new String(xml, StandardCharsets.UTF_8), "", Parser.xmlParser());
        for (Element root : document.children()) {
            appendXmlFields(html, root, "");
        }
        return html.append("""
                </tbody></table></div></section>
                <section><h2>References</h2>
                <ul>
                  <li><a href="https://developer.vertexinc.com/einvoicing/docs/vrbl-overview">Vertex VRBL basic concepts</a></li>
                  <li><a href="https://developer.vertexinc.com/einvoicing/docs/elmnt-ovw">Vertex VRBL elements reference</a></li>
                  <li><a href="https://docs.peppol.eu/poacc/billing/3.0/syntax/ubl-invoice/">Peppol UBL invoice syntax</a></li>
                  <li><a href="https://docs.peppol.eu/poacc/billing/3.0/codelist/eas/">Peppol electronic address schemes</a></li>
                  <li><a href="https://connect.ecosio.com/docs/welcome-to-ecosio-connect">ecosio Connect documentation</a></li>
                </ul></section></main></body></html>
                """).toString();
    }

    private static void appendXmlFields(StringBuilder html, Element element, String parent) {
        String name = element.tagName();
        String path = parent + "/" + name;
        String localName = name.substring(name.indexOf(':') + 1);
        if (element.children().isEmpty()) {
            row(html, path, element.text(), description(localName, path));
        }
        element.attributes().forEach(attribute -> {
            String key = attribute.getKey();
            String description = switch (key) {
                case "schemeID" -> "Identifier scheme code. Endpoint addresses use a four-digit Peppol scheme.";
                case "currencyID" -> "Three-letter ISO 4217 currency code for this decimal amount.";
                case "unitCode" -> "UN/ECE unit code. C62 denotes a count of items.";
                default -> "";
            };
            if (!description.isEmpty()) {
                row(html, path + "/@" + key, attribute.getValue(), description);
            }
        });
        for (Element child : element.children()) {
            appendXmlFields(html, child, path);
        }
    }

    private static String description(String name, String path) {
        if ("ID".equals(name)) {
            if (path.contains("PayeeFinancialAccount")) return "Payee account identifier. Enter a domestic IBAN.";
            if (path.contains("SellersItemIdentification")) return "Seller SKU from the order line, as text.";
            if (path.contains("TaxCategory")) return "Tax category or tax scheme code for these amounts.";
            if (path.contains("TaxScheme")) return "Tax scheme code. This Estonia example uses VAT.";
            if (path.contains("Contact")) return "Merchant store code, used as the seller contact identifier.";
            if (path.contains("InvoiceLine")) return "Identifier for this invoice line within the document.";
            return "Unique invoice number generated from the country, store code and order ID.";
        }
        return NOTES.getOrDefault(name, name.toLowerCase(Locale.ROOT).endsWith("amount")
                ? "Decimal monetary value for the enclosing line or total."
                : "Text value for the enclosing VRBL or UBL element.");
    }

    private static void row(StringBuilder html, String name, String value, String description) {
        html.append("<tr><th scope=\"row\"><code>").append(escape(name)).append("</code></th><td>")
                .append(escape(value == null || value.isBlank() ? "Not set" : value)).append("</td><td>")
                .append(escape(description)).append("</td></tr>");
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
