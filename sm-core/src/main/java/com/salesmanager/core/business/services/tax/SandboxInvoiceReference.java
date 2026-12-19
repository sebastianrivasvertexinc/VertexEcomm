package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import java.util.UUID;

/** Stored with the order so a message ID cannot be mistaken for a legacy document ID. */
public record SandboxInvoiceReference(Route route, UUID messageId, boolean salesSlovakia) {
    private static final String SLOVAKIA_SALES_PREFIX = "SLOVAKIA_PEPPOL_SALES_SANDBOX:";

    public SandboxInvoiceReference(Route route, UUID messageId) {
        this(route, messageId, false);
    }

    public enum Route {
        FRANCE_PEPPOL("FR", false, "FRANCE_PEPPOL_SANDBOX:", VertexFranceSandbox.PEPPOL_RECEIVER, "France B2B Peppol", "Peppol UBL"),
        FRANCE_CHECKOUT("FR", false, "FRANCE_CHECKOUT_SANDBOX:", VertexFranceSandbox.PEPPOL_RECEIVER, "France B2B Peppol", "Peppol UBL"),
        GERMANY_B2B("DE", false, "GERMANY_PEPPOL_SANDBOX:", GermanyInvoice.B2B_RECEIVER, "Germany B2B Peppol", "Peppol UBL"),
        GERMANY_B2G("DE", true, "GERMANY_XRECHNUNG_SANDBOX:", GermanyInvoice.B2G_RECEIVER, "Germany B2G XRechnung", "XRechnung UBL"),
        BELGIUM_B2B("BE", false, "BELGIUM_PEPPOL_B2B_SANDBOX:", BelgiumInvoice.RECEIVER, "Belgium B2B Peppol", "Peppol UBL"),
        BELGIUM_B2G("BE", true, "BELGIUM_PEPPOL_B2G_SANDBOX:", BelgiumInvoice.RECEIVER, "Belgium B2G Peppol", "Peppol UBL"),
        SLOVAKIA_B2B("SK", false, "SLOVAKIA_PEPPOL_SANDBOX:", SlovakiaInvoice.RECEIVER, "Slovakia B2B Peppol", "Peppol UBL"),
        POLAND_B2B("PL", false, "POLAND_KSEF_SANDBOX:", "GENERIC_PL_KSeF-FA_3p0", "Poland B2B KSeF", "FA(3)"),
        CROATIA_B2B("HR", false, "CROATIA_CIUS_SANDBOX:", "GENERIC_HR_FISKAPLIKACIJA_1p0", "Croatia B2B Fiscalisation 2.0", "CIUS-HR UBL"),
        SPAIN_B2B("ES", false, "SPAIN_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_ES_1p0p0", "Spain B2B Peppol", "Peppol UBL"),
        SLOVENIA_B2G("SI", true, "SLOVENIA_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_SI_1p0p0", "Slovenia B2G Peppol", "Peppol UBL"),
        DENMARK_B2G("DK", true, "DENMARK_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_DK_1p0p0", "Denmark B2G Peppol", "Peppol UBL"),
        ESTONIA_B2G("EE", true, "ESTONIA_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_EE_1p0p0", "Estonia B2G Peppol", "Peppol UBL"),
        FINLAND_B2G("FI", true, "FINLAND_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_FI_1p0p0", "Finland B2G Peppol", "Peppol UBL"),
        LITHUANIA_B2G("LT", true, "LITHUANIA_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_LT_1p0p0", "Lithuania B2G Peppol", "Peppol UBL"),
        NORWAY_B2G("NO", true, "NORWAY_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_NO_1p0p0", "Norway B2G Peppol", "EHF Billing 3.0"),
        UK_B2G("GB", true, "UK_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_GB_1p0p0", "UK B2G Peppol", "Peppol UBL"),
        AUSTRALIA_B2G("AU", true, "AUSTRALIA_PEPPOL_SANDBOX:", "GENERIC_PEPPOL_UBL_AU_1p0p0", "Australia B2G Peppol", "Peppol UBL"),
        IRELAND_B2G("IE", true, "IRELAND_PEPPOL_SANDBOX:", "VRBL_PEPPOL", "Ireland B2G Peppol", "Peppol UBL"),
        UAE_B2B("AE", false, "UAE_PEPPOL_B2B_SANDBOX:", "GENERIC_PEPPOL_AE_1p0", "UAE B2B Peppol", "Peppol PINT AE"),
        UAE_B2G("AE", true, "UAE_PEPPOL_B2G_SANDBOX:", "GENERIC_PEPPOL_AE_1p0", "UAE B2G Peppol", "Peppol PINT AE"),
        GREECE_B2B("GR", false, "Greece", "GENERIC_PEPPOL_UBL_GR_1p0p0", "Peppol UBL"),
        GREECE_B2G("GR", true, "Greece", "GENERIC_PEPPOL_UBL_GR_1p0p0", "Peppol UBL"),
        ITALY_B2G("IT", true, "Italy", "GENERIC_IT_FatturaPA_1p2p2", "FatturaPA"),
        JAPAN_B2B("JP", false, "Japan", "GENERIC_PEPPOL_UBL_JP_1p0p0", "Peppol UBL"),
        JAPAN_B2G("JP", true, "Japan", "GENERIC_PEPPOL_UBL_JP_1p0p0", "Peppol UBL"),
        MALAYSIA_B2B("MY", false, "Malaysia", "GENERIC_MY_MYINVOIS_1p0p0", "MyInvois"),
        MALAYSIA_B2G("MY", true, "Malaysia", "GENERIC_MY_MYINVOIS_1p0p0", "MyInvois"),
        NETHERLANDS_B2B("NL", false, "Netherlands", "GENERIC_PEPPOL_UBL_NL_1p0p0", "Peppol UBL"),
        NETHERLANDS_B2G("NL", true, "Netherlands", "GENERIC_PEPPOL_UBL_NL_1p0p0", "Peppol UBL"),
        PORTUGAL_B2G("PT", true, "Portugal", "GENERIC_FE-AP_UBL_CIUS-PT_2p1p1", "FE-AP CIUS-PT"),
        ROMANIA_B2B("RO", false, "Romania", "GENERIC_RO_EFACTURA_1p0p9", "RO e-Factura"),
        ROMANIA_B2G("RO", true, "Romania", "GENERIC_RO_EFACTURA_1p0p9", "RO e-Factura"),
        SAUDI_ARABIA_B2B("SA", false, "Saudi Arabia", "GENERIC_SA_EINVOIC_1p2p0", "E-invoicing"),
        SAUDI_ARABIA_B2G("SA", true, "Saudi Arabia", "GENERIC_SA_EINVOIC_1p2p0", "E-invoicing"),
        SERBIA_B2B("RS", false, "Serbia", "GENERIC_RS_EINVOICE_1p0p0", "E-invoice"),
        SERBIA_B2G("RS", true, "Serbia", "GENERIC_RS_EINVOICE_1p0p0", "E-invoice"),
        SWEDEN_B2B("SE", false, "Sweden", "GENERIC_PEPPOL_UBL_SE_1p0p0", "Peppol UBL"),
        SWEDEN_B2G("SE", true, "Sweden", "GENERIC_PEPPOL_UBL_SE_1p0p0", "Peppol UBL"),
        MEXICO_B2B("MX", false, "MEXICO_CFDI_SANDBOX:", MexicoCheckoutInvoice.RECEIVER, "Mexico B2B CFDI", "CFDI 4.0");

        private final String prefix;
        private final String receiver;
        private final String label;
        private final String format;
        private final String country;
        private final boolean authority;

        Route(String country, boolean authority, String prefix, String receiver, String label, String format) {
            this.country = country;
            this.authority = authority;
            this.prefix = prefix;
            this.receiver = receiver;
            this.label = label;
            this.format = format;
        }

        Route(String country, boolean authority, String name, String receiver, String format) {
            this(country, authority, country + (authority ? "_B2G" : "_B2B") + "_PROFILE_SANDBOX:",
                    receiver, name + (authority ? " B2G " : " B2B ") + format, format);
        }

        public boolean countryProfile() { return prefix.endsWith("_PROFILE_SANDBOX:"); }

        public String receiver() { return receiver; }
        public String label() { return label; }
        public String format() { return format; }
        public String country() { return country; }
        public boolean authority() { return authority; }
        public boolean germany() { return "DE".equals(country); }
        public boolean belgium() { return "BE".equals(country); }
        public boolean peppolCheckout() {
            return switch (this) {
                case SPAIN_B2B, SLOVENIA_B2G, NORWAY_B2G, UK_B2G, AUSTRALIA_B2G,
                        DENMARK_B2G, ESTONIA_B2G, FINLAND_B2G, LITHUANIA_B2G -> true;
                default -> false;
            };
        }
        public boolean usesRegisteredSeller() { return countryProfile() || peppolCheckout() || profileReceiverRequired() || this == MEXICO_B2B; }
        public boolean profileReceiverRequired() { return this == IRELAND_B2G || this == UAE_B2B || this == UAE_B2G; }
        public boolean supportsPeppolCheckout() {
            return peppolCheckout() || profileReceiverRequired() || switch (this) {
                case FRANCE_CHECKOUT, GERMANY_B2B, GERMANY_B2G, BELGIUM_B2B, BELGIUM_B2G, SLOVAKIA_B2B -> true;
                default -> false;
            };
        }
        public boolean customerRevisit() { return this != FRANCE_PEPPOL && this != POLAND_B2B; }
    }

    public String profileName() {
        return salesSlovakia ? VertexFranceSandbox.SALES_PROFILE : VertexFranceSandbox.DEFAULT_PROFILE;
    }

    public String storedValue() {
        return (salesSlovakia ? SLOVAKIA_SALES_PREFIX : route.prefix) + messageId;
    }

    public static SandboxInvoiceReference parse(String value) {
        if (value == null) return null;
        if (value.startsWith(SLOVAKIA_SALES_PREFIX)) {
            UUID id = VertexEInvoiceDocuments.documentId(value.substring(SLOVAKIA_SALES_PREFIX.length()));
            return id == null ? null : new SandboxInvoiceReference(Route.SLOVAKIA_B2B, id, true);
        }
        for (Route route : Route.values()) {
            if (value.startsWith(route.prefix)) {
                UUID id = VertexEInvoiceDocuments.documentId(value.substring(route.prefix.length()));
                return id == null ? null : new SandboxInvoiceReference(route, id);
            }
        }
        return null;
    }
}
