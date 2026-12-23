package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import org.w3c.dom.Element;

import java.io.IOException;

import static com.salesmanager.core.business.services.tax.SandboxStoreInvoice.at;

/** Vertex translates this Spanish VRBL profile into FacturaE for FACe. */
public final class SpainFacturaE {
    private static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String VAT = "VRBL:ES-B2G:01";

    private SpainFacturaE() { }

    public static byte[] checkoutXml(byte[] xml) throws IOException {
        var invoice = InvoiceRestCall.parseDocument(xml);
        apply(invoice);
        return SandboxStoreInvoice.serialize(invoice);
    }

    static void apply(Element invoice) throws IOException {
        var extension = at(invoice, "UBLExtensions/UBLExtension/ExtensionContent/InvoiceExtension");
        var language = invoice.getOwnerDocument().createElementNS(CBC, "cbc:LanguageID");
        language.setTextContent("es");
        extension.insertBefore(language, at(extension, "RoutingDetails"));
        var payment = at(invoice, "PaymentMeans");
        var method = at(payment, "PaymentMeansCode");
        method.setTextContent(switch (method.getTextContent()) {
            case "10" -> "VRBL:ES-B2G:01";
            case "30", "58" -> "VRBL:ES-B2G:04";
            default -> throw new IllegalArgumentException("Unsupported FacturaE payment method.");
        });
        var quantities = invoice.getElementsByTagNameNS(CBC, "InvoicedQuantity");
        for (int i = 0; i < quantities.getLength(); i++) {
            var quantity = (Element) quantities.item(i);
            if ("C62".equals(quantity.getAttribute("unitCode"))) {
                quantity.setAttribute("unitCode", "VRBL:ES-B2G:01");
            }
        }
        for (var category : new String[]{"TaxCategory", "ClassifiedTaxCategory"}) {
            var categories = invoice.getElementsByTagNameNS(CAC, category);
            for (int i = 0; i < categories.getLength(); i++) {
                at((Element) categories.item(i), "TaxScheme/ID").setTextContent(VAT);
            }
        }
    }

    static boolean matchesTestParties(Element invoice, String registeredBuyer) throws IOException {
        if (invoice.getElementsByTagNameNS(CBC, "EndpointID").getLength() != 0
                || invoice.getElementsByTagNameNS(CAC, "AccountingSupplierParty").getLength() != 1
                || invoice.getElementsByTagNameNS(CAC, "AccountingCustomerParty").getLength() != 1
                || invoice.getElementsByTagNameNS(CBC, "BuyerReference").getLength() != 1
                || at(invoice, "BuyerReference").getTextContent().isBlank()) return false;
        var seller = at(invoice, "AccountingSupplierParty/Party");
        var buyer = at(invoice, "AccountingCustomerParty/Party");
        return seller.getElementsByTagNameNS(CAC, "PartyTaxScheme").getLength() == 1
                && buyer.getElementsByTagNameNS(CAC, "PartyTaxScheme").getLength() == 1
                && PeppolCheckoutInvoice.validVat("ES", at(seller, "PartyTaxScheme/CompanyID").getTextContent())
                && registeredBuyer.equalsIgnoreCase(at(buyer, "PartyTaxScheme/CompanyID").getTextContent());
    }
}
