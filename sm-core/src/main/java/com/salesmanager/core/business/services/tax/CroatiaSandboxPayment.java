package com.salesmanager.core.business.services.tax;

import org.w3c.dom.Element;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

record CroatiaSandboxPayment(String invoiceNumber, LocalDate invoiceDate, String sellerOib, String buyerOib,
                             String sender, BigDecimal amount) {
    private static final DateTimeFormatter ISSUE_TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSSS", Locale.ROOT);
    private static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String CEC = "urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2";
    private static final String VRBL = "urn:vertexinc:vrbl:ExtensionComponent:1";
    private static final String STATEMENT = "urn:oasis:names:specification:ubl:schema:xsd:Statement-2";
    private static final String PAYMENT_FORMAT = "urn:vertexinc:vrbl:billing:1#Statement#VRBL-Payments-HR-1p0";
    private static final String FISCALISATION = "http://www.porezna-uprava.gov.hr/fin/2024/types/eFiskalizacija";

    static CroatiaSandboxPayment fromInvoice(byte[] xml) throws IOException {
        var root = InvoiceRestCall.parse(xml);
        var extension = routing(root, "InvoiceExtension");
        String number = text(root, CBC, "ID");
        String sender = text(extension, VRBL, "Sender");
        String seller = oib(root, "AccountingSupplierParty");
        String buyer = oib(root, "AccountingCustomerParty");
        var total = child(child(root, CAC, "LegalMonetaryTotal"), CBC, "PayableAmount");
        if (!"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2".equals(root.getNamespaceURI())
                || !"Invoice".equals(root.getLocalName()) || !number.matches("[0-9]+/TEST/1")
                || !SandboxInvoiceReference.Route.CROATIA_B2B.receiver().equals(text(extension, VRBL, "Receiver"))
                || !sender.matches("[A-Za-z0-9_.-]{1,100}") || !"EUR".equals(total.getAttribute("currencyID"))) {
            throw new IllegalArgumentException("Select an invoice created by the Croatia domestic B2B sandbox.");
        }
        var amount = new BigDecimal(total.getTextContent().strip());
        if (amount.signum() <= 0 || amount.scale() > 2) throw new IOException("The sandbox invoice has an invalid payable amount.");
        return new CroatiaSandboxPayment(number, LocalDate.parse(text(root, CBC, "IssueDate")), seller, buyer, sender, amount);
    }

    CroatiaSandboxPayment withFiscalisedParties(byte[] xml) throws IOException {
        var request = InvoiceRestCall.parse(xml);
        if (!FISCALISATION.equals(request.getNamespaceURI()) || !"EvidentirajERacunZahtjev".equals(request.getLocalName())) {
            throw new IOException("Vertex did not return a Croatia invoice fiscalisation request.");
        }
        var records = request.getElementsByTagNameNS(FISCALISATION, "ERacun");
        if (records.getLength() != 1) throw new IOException("The Croatia fiscalisation request must refer to one invoice.");
        var invoice = (Element) records.item(0);
        if (!invoiceNumber.equals(text(invoice, FISCALISATION, "brojDokumenta"))
                || !invoiceDate.toString().equals(text(invoice, FISCALISATION, "datumIzdavanja"))) {
            throw new IOException("The fiscalisation request does not match the original Croatia invoice.");
        }
        String issuer = fiscalisedOib(invoice, "Izdavatelj");
        String recipient = fiscalisedOib(invoice, "Primatelj");
        return new CroatiaSandboxPayment(invoiceNumber, invoiceDate, issuer, recipient, sender, amount);
    }

    private static String fiscalisedOib(Element invoice, String party) throws IOException {
        String oib = text(child(invoice, FISCALISATION, party), FISCALISATION, "oibPorezniBroj").replaceFirst("^HR", "");
        if (!oib.matches("[0-9]{11}")) throw new IOException("The Croatia fiscalisation request contains an invalid party OIB.");
        return oib;
    }

    byte[] statement(ZonedDateTime now, UUID reportId) {
        return statement(now, reportId, false);
    }

    byte[] statement(ZonedDateTime now, UUID reportId, boolean bankTransfer) {
        return statement(now, reportId, bankTransfer, now.toLocalDate());
    }

    byte[] statement(ZonedDateTime now, UUID reportId, boolean bankTransfer, LocalDate paidDate) {
        String amountText = amount.toPlainString();
        return """
                <Statement xmlns="%s" xmlns:cac="%s" xmlns:cbc="%s" xmlns:cec="%s" xmlns:vrbl="%s">
                  <cec:UBLExtensions><cec:UBLExtension><cec:ExtensionContent>
                    <vrbl:StatementExtension><vrbl:RoutingDetails>
                      <vrbl:Sender>%s</vrbl:Sender><vrbl:Receiver>GENERIC_AS4_HR</vrbl:Receiver>
                    </vrbl:RoutingDetails></vrbl:StatementExtension>
                  </cec:ExtensionContent></cec:UBLExtension></cec:UBLExtensions>
                  <cbc:CustomizationID>%s</cbc:CustomizationID>
                  <cbc:ProfileID>urn:vertexinc:vrbl:billing:1</cbc:ProfileID>
                  <cbc:ID>%s</cbc:ID><cbc:IssueDate>%s</cbc:IssueDate><cbc:IssueTime>%s</cbc:IssueTime>
                  <cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>
                  <cac:AccountingSupplierParty>%s</cac:AccountingSupplierParty>
                  <cac:AccountingCustomerParty/>
                  <cac:StatementLine>
                    <cec:UBLExtensions><cec:UBLExtension><cec:ExtensionContent>
                      <vrbl:StatementLineExtension><vrbl:Payment>
                        <vrbl:PaidAmount currencyID="EUR">%s</vrbl:PaidAmount><vrbl:PaidDate>%s</vrbl:PaidDate>
                      </vrbl:Payment></vrbl:StatementLineExtension>
                    </cec:ExtensionContent></cec:UBLExtension></cec:UBLExtensions>
                    <cbc:ID>1</cbc:ID>
                    <cac:PaymentMeans><cbc:PaymentMeansCode>VRBL:HR:%s</cbc:PaymentMeansCode></cac:PaymentMeans>
                    <cac:AccountingCustomerParty>%s</cac:AccountingCustomerParty>
                    <cac:AccountingSupplierParty>%s</cac:AccountingSupplierParty>
                    <cac:BillingReference><cac:InvoiceDocumentReference>
                      <cbc:ID>%s</cbc:ID><cbc:IssueDate>%s</cbc:IssueDate>
                    </cac:InvoiceDocumentReference></cac:BillingReference>
                  </cac:StatementLine>
                </Statement>
                """.formatted(STATEMENT, CAC, CBC, CEC, VRBL, sender, PAYMENT_FORMAT, reportId,
                now.toLocalDate(), now.format(ISSUE_TIME), party(sellerOib),
                amountText, paidDate, bankTransfer ? "T" : "Z", party(buyerOib), party(sellerOib), invoiceNumber, invoiceDate)
                .getBytes(StandardCharsets.UTF_8);
    }

    boolean matchesStatement(byte[] xml) throws IOException {
        var root = InvoiceRestCall.parse(xml);
        if (!STATEMENT.equals(root.getNamespaceURI()) || !"Statement".equals(root.getLocalName())
                || !PAYMENT_FORMAT.equals(text(root, CBC, "CustomizationID"))) return false;
        var lines = root.getElementsByTagNameNS(CAC, "StatementLine");
        if (lines.getLength() != 1) return false;
        var line = (Element) lines.item(0);
        var reference = child(child(line, CAC, "BillingReference"), CAC, "InvoiceDocumentReference");
        return sender.equals(text(routing(root, "StatementExtension"), VRBL, "Sender"))
                && sellerOib.equals(oib(line, "AccountingSupplierParty")) && buyerOib.equals(oib(line, "AccountingCustomerParty"))
                && invoiceNumber.equals(text(reference, CBC, "ID")) && invoiceDate.toString().equals(text(reference, CBC, "IssueDate"));
    }

    static Acknowledgement acknowledgement(byte[] xml) {
        try {
            var document = InvoiceRestCall.parse(xml);
            String namespace = CroatiaSandboxStatus.REPORTING;
            var elements = document.getElementsByTagNameNS(namespace, "EvidentirajNaplatuOdgovor");
            Element response = namespace.equals(document.getNamespaceURI()) && "EvidentirajNaplatuOdgovor".equals(document.getLocalName())
                    ? document : elements.getLength() == 1 ? (Element) elements.item(0) : null;
            if (response == null) return null;
            var outcome = child(response, namespace, "Odgovor");
            String id = text(outcome, namespace, "idZahtjeva");
            if (!id.matches("[A-Za-z0-9_/-]{1,100}")) id = "";
            return switch (text(outcome, namespace, "prihvacenZahtjev")) {
                case "true", "1" -> new Acknowledgement(true, id, "");
                case "false", "0" -> new Acknowledgement(false, id, errorCode(outcome));
                default -> null;
            };
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String errorCode(Element outcome) {
        var codes = outcome.getElementsByTagNameNS(CroatiaSandboxStatus.REPORTING, "sifra");
        String code = codes.getLength() == 0 ? "" : codes.item(0).getTextContent().strip();
        return code.matches("[A-Za-z0-9_-]{1,32}") ? code : "";
    }

    record Acknowledgement(boolean accepted, String requestId, String errorCode) { }

    private static String party(String oib) {
        return "<cac:Party><cac:PartyTaxScheme><cbc:CompanyID>" + oib + "</cbc:CompanyID>"
                + "<cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:PartyTaxScheme></cac:Party>";
    }

    private static String oib(Element parent, String name) throws IOException {
        var party = child(child(parent, CAC, name), CAC, "Party");
        String value = text(child(party, CAC, "PartyTaxScheme"), CBC, "CompanyID").replaceFirst("^HR", "");
        if (!value.matches("[0-9]{11}")) throw new IOException("The Croatia sandbox document has an invalid OIB.");
        return value;
    }

    private static Element routing(Element root, String extensionName) throws IOException {
        var extension = child(child(child(root, CEC, "UBLExtensions"), CEC, "UBLExtension"), CEC, "ExtensionContent");
        return child(child(extension, VRBL, extensionName), VRBL, "RoutingDetails");
    }

    private static String text(Element parent, String namespace, String name) throws IOException {
        return child(parent, namespace, name).getTextContent().strip();
    }

    private static Element child(Element parent, String namespace, String name) throws IOException {
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(element.getLocalName()) && namespace.equals(element.getNamespaceURI())) {
                return element;
            }
        }
        throw new IOException("The Croatia sandbox document is missing " + name + ".");
    }
}
