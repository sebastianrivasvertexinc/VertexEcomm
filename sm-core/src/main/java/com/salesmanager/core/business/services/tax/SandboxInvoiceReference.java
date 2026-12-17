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
        GERMANY_B2B("DE", false, "GERMANY_PEPPOL_SANDBOX:", GermanyInvoice.B2B_RECEIVER, "Germany B2B Peppol", "Peppol UBL"),
        GERMANY_B2G("DE", true, "GERMANY_XRECHNUNG_SANDBOX:", GermanyInvoice.B2G_RECEIVER, "Germany B2G XRechnung", "XRechnung UBL"),
        BELGIUM_B2B("BE", false, "BELGIUM_PEPPOL_B2B_SANDBOX:", BelgiumInvoice.RECEIVER, "Belgium B2B Peppol", "Peppol UBL"),
        BELGIUM_B2G("BE", true, "BELGIUM_PEPPOL_B2G_SANDBOX:", BelgiumInvoice.RECEIVER, "Belgium B2G Peppol", "Peppol UBL"),
        SLOVAKIA_B2B("SK", false, "SLOVAKIA_PEPPOL_SANDBOX:", SlovakiaInvoice.RECEIVER, "Slovakia B2B Peppol", "Peppol UBL"),
        POLAND_B2B("PL", false, "POLAND_KSEF_SANDBOX:", "GENERIC_PL_KSeF-FA_3p0", "Poland B2B KSeF", "FA(3)"),
        CROATIA_B2B("HR", false, "CROATIA_CIUS_SANDBOX:", "GENERIC_HR_FISKAPLIKACIJA_1p0", "Croatia B2B Fiscalisation 2.0", "CIUS-HR UBL");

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

        public String receiver() { return receiver; }
        public String label() { return label; }
        public String format() { return format; }
        public String country() { return country; }
        public boolean authority() { return authority; }
        public boolean germany() { return "DE".equals(country); }
        public boolean belgium() { return "BE".equals(country); }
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
