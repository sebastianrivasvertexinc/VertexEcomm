package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.w3c.dom.Element;

import java.io.IOException;

import static com.salesmanager.core.business.services.tax.SandboxStoreInvoice.*;

/** Shared Vertex UBL EXT-CTC-FR rules for French B2B and B2G goods invoices. */
public final class FranceFlux {
    static final String BUSINESS = "GENERIC_PPF_B2B_COMPLIANCE_FR_1p0";
    static final String GOVERNMENT = "GENERIC_PPF_B2G_COMPLIANCE_FR_1p0";
    static final String CUSTOMIZATION = "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-FR-CIUS-1p0";
    static final String PROFILE = "urn:vertexinc:vrbl:billing:1";

    private FranceFlux() {}

    public static String siren(String vat) {
        String number = StringUtils.deleteWhitespace(StringUtils.defaultString(vat)).toUpperCase(java.util.Locale.ROOT);
        require(number.matches("FR[A-Z0-9]{2}[0-9]{9}"), "Enter the French VAT ID including its nine-digit SIREN.");
        return number.substring(4);
    }

    // The Sales TEST registration has a SIREN-only seller address and a separate establishment.
    private static final String SALES_SIRET = "11111115500011";

    public static boolean sellerEndpoint(String scheme, String id) {
        return endpoint(scheme, id, true) || ("0225".equals(StringUtils.trimToEmpty(scheme))
                && SALES_SIRET.substring(0, 9).equals(StringUtils.trimToEmpty(id)));
    }

    private static String establishment(String id) {
        return id.length() == 9 ? SALES_SIRET : id.substring(10);
    }

    // Public buyers must provide the full establishment address.
    public static boolean endpoint(String scheme, String id, boolean government) {
        String value = StringUtils.trimToEmpty(id);
        if (!"0225".equals(StringUtils.trimToEmpty(scheme))) return false;
        if (government) return value.matches("[0-9]{9}_[0-9]{14}") && value.startsWith(value.substring(10, 19));
        if (value.matches("[0-9]{9}_[0-9]{14}")) return value.startsWith(value.substring(10, 19));
        return value.matches("[0-9]{9}(_[A-Za-z0-9_-]{1,90})?");
    }

    public static String bic(TaxConfiguration configuration) {
        String value = StringUtils.trimToEmpty(configuration.getFranceB2gPayeeBic()).toUpperCase(java.util.Locale.ROOT);
        return value.matches("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?") ? value : "";
    }

    public static byte[] xml(byte[] input, Route route, TaxConfiguration configuration) throws IOException {
        Element invoice = InvoiceRestCall.parse(input);
        apply(invoice, route, configuration);
        return serialize(invoice);
    }

    static void apply(Element invoice, Route route, TaxConfiguration configuration) throws IOException {
        require("FR".equals(route.country()), "Select a French invoice route.");
        boolean government = route == Route.FRANCE_B2G;
        var extension = at(invoice, "UBLExtensions/UBLExtension/ExtensionContent/InvoiceExtension");
        at(extension, "RoutingDetails/Receiver").setTextContent(route.receiver());
        at(invoice, "CustomizationID").setTextContent(CUSTOMIZATION);
        at(invoice, "ProfileID").setTextContent(PROFILE);
        at(invoice, "InvoiceTypeCode").setTextContent("380");
        var process = at(extension, "ProcessDetails");
        insert(extension, VRBL, "vrbl:InvoiceSubtypeCode", "VRBL:FR:B1", process);
        if (government) {
            String po = at(invoice, "BuyerReference").getTextContent().strip();
            require(!po.isBlank() && po.length() <= 50, "Enter the authority purchase order (1-50 characters).");
            var order = insert(invoice, CAC, "cac:OrderReference", null, at(invoice, "AccountingSupplierParty"));
            add(order, "ID", po);
            var accounts = invoice.getElementsByTagNameNS(CAC, "PayeeFinancialAccount");
            if (accounts.getLength() > 0) {
                require(configuration != null && !bic(configuration).isEmpty(), "Provide the BIC for the French payee IBAN.");
                var branch = insert((Element) accounts.item(0), CAC, "cac:FinancialInstitutionBranch", null, null);
                add(branch, "ID", bic(configuration));
            }
        } else {
            insert(extension, VRBL, "vrbl:Note", "B2B", process).setAttribute("code", "BAR");
        }
        // Illustrative TEST terms only. Store-specific wording takes precedence.
        var terms = configuration == null ? new TaxConfiguration() : configuration;
        note(extension, process, "PMD", terms.getFranceB2bLatePaymentNote(), "Late interest at three times the statutory rate.");
        note(extension, process, "PMT", terms.getFranceB2bRecoveryFeeNote(), "Late payment recovery fee of EUR 40.");
        note(extension, process, "AAB", terms.getFranceB2bDiscountNote(), "No early payment discount.");
        var lines = invoice.getElementsByTagNameNS(CAC, "InvoiceLine");
        for (int i = 0; i < lines.getLength(); i++) {
            at((Element) lines.item(i), "ID").setTextContent(Integer.toString(i + 1));
        }
        party(at(invoice, "AccountingSupplierParty/Party"), government, true);
        party(at(invoice, "AccountingCustomerParty/Party"), government, !government);
        validate(invoice, route);
    }

    private static void note(Element extension, Element process, String code, String value, String example) {
        insert(extension, VRBL, "vrbl:Note", StringUtils.defaultIfBlank(value, example), process).setAttribute("code", code);
    }

    private static void party(Element party, boolean government, boolean taxed) throws IOException {
        var address = at(party, "EndpointID");
        String id = address.getTextContent();
        require(government && taxed ? sellerEndpoint(address.getAttribute("schemeID"), id)
                : endpoint(address.getAttribute("schemeID"), id, government), "Use a French 0225 electronic address.");
        String registration = taxed ? siren(at(party, "PartyTaxScheme/CompanyID").getTextContent()) : id.substring(0, 9);
        require(id.startsWith(registration), "The French electronic address must start with the party SIREN.");
        var legal = at(party, "PartyLegalEntity");
        var company = (Element) legal.getElementsByTagNameNS(CBC, "CompanyID").item(0);
        if (company == null) company = add(legal, "CompanyID", registration);
        else company.setTextContent(registration);
        company.setAttribute("schemeID", "0002");
        if (government) {
            var identification = insert(party, CAC, "cac:PartyIdentification", null, at(party, "PartyName"));
            add(identification, "ID", establishment(id)).setAttribute("schemeID", "0009");
        }
    }

    static void validate(Element invoice, Route route) throws IOException {
        var extension = at(invoice, "UBLExtensions/UBLExtension/ExtensionContent/InvoiceExtension");
        require(invoice.getElementsByTagNameNS(VRBL, "SdIReceiverCode").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "TransmissionFormatCode").getLength() == 0
                && CUSTOMIZATION.equals(at(invoice, "CustomizationID").getTextContent())
                && PROFILE.equals(at(invoice, "ProfileID").getTextContent())
                && "380".equals(at(invoice, "InvoiceTypeCode").getTextContent())
                && "VRBL:FR:B1".equals(at(extension, "InvoiceSubtypeCode").getTextContent())
                && route.receiver().equals(at(extension, "RoutingDetails/Receiver").getTextContent())
                && !at(extension, "RoutingDetails/Sender").getTextContent().isBlank()
                && "EUR".equals(at(invoice, "DocumentCurrencyCode").getTextContent())
                && !at(invoice, "IssueDate").getTextContent().isBlank()
                && !at(invoice, "DueDate").getTextContent().isBlank()
                && !at(invoice, "TaxTotal/TaxAmount").getTextContent().isBlank()
                && !at(invoice, "LegalMonetaryTotal/PayableAmount").getTextContent().isBlank()
                && invoice.getElementsByTagNameNS(CAC, "InvoiceLine").getLength() > 0,
                "Use a standard French goods invoice.");
        var notes = extension.getElementsByTagNameNS(VRBL, "Note");
        for (String code : new String[]{"PMT", "PMD", "AAB"}) {
            int count = 0;
            for (int i = 0; i < notes.getLength(); i++) {
                var note = (Element) notes.item(i);
                if (code.equals(note.getAttribute("code"))) {
                    require(!note.getTextContent().isBlank(), "Empty French payment note " + code);
                    count++;
                }
            }
            require(count == 1, "Include exactly one " + code + " payment note.");
        }
        String number = at(invoice, "ID").getTextContent();
        require(number.matches("[A-Za-z0-9+_/-]+") && number.length() <= (route.authority() ? 20 : 35),
                "Invalid French invoice number.");
        for (String role : new String[]{"AccountingSupplierParty", "AccountingCustomerParty"}) {
            var party = at(invoice, role + "/Party");
            var company = at(party, "PartyLegalEntity/CompanyID");
            String siren = company.getTextContent();
            var address = at(party, "EndpointID");
            require("0002".equals(company.getAttribute("schemeID")) && siren.matches("[0-9]{9}")
                    && (route.authority() && role.equals("AccountingSupplierParty")
                        ? sellerEndpoint(address.getAttribute("schemeID"), address.getTextContent())
                        : endpoint(address.getAttribute("schemeID"), address.getTextContent(), route.authority()))
                    && address.getTextContent().startsWith(siren)
                    && !at(party, "PartyLegalEntity/RegistrationName").getTextContent().isBlank()
                    && !at(party, "PostalAddress/StreetName").getTextContent().isBlank()
                    && !at(party, "PostalAddress/CityName").getTextContent().isBlank()
                    && !at(party, "PostalAddress/PostalZone").getTextContent().isBlank()
                    && "FR".equals(at(party, "PostalAddress/Country/IdentificationCode").getTextContent()),
                    "Check French party registration, address and endpoint.");
            if (!route.authority() || role.equals("AccountingSupplierParty")) {
                require(siren.equals(siren(at(party, "PartyTaxScheme/CompanyID").getTextContent())), "VAT and SIREN must agree.");
            }
            if (route.authority()) {
                var siret = at(party, "PartyIdentification/ID");
                require("0009".equals(siret.getAttribute("schemeID")) && siret.getTextContent().equals(establishment(address.getTextContent())),
                        "Use the registered French SIRET.");
            }
        }
        if (route.authority()) {
            if (invoice.getElementsByTagNameNS(CAC, "PayeeFinancialAccount").getLength() > 0) {
                String bank = at(invoice, "PaymentMeans/PayeeFinancialAccount/FinancialInstitutionBranch/ID").getTextContent();
                require(bank.matches("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?"), "Invalid French payee BIC.");
            }
            String po = at(invoice, "OrderReference/ID").getTextContent();
            require(!po.isBlank() && po.length() <= 50, "Invalid French purchase order.");
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
}
