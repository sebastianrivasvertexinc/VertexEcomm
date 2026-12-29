package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.model.tax.TaxConfiguration;
import java.util.Map;

/** The two TEST accounts are directional. Each country block describes its seller and the opposite buyer. */
public record SandboxProfiles(boolean salesSeller, boolean salesBuyer) {
    public static final String SELLER = "einvoicing-seller-profile";
    public static final String BUYER = "einvoicing-buyer-profile";

    public static SandboxProfiles forStore(String country, TaxConfiguration configuration) {
        return from(country, configuration == null ? Map.of() : configuration.getEinvoicingSandboxInputs());
    }

    public static SandboxProfiles from(String country, Map<String, String> inputs) {
        boolean france = "FR".equals(country);
        if (country == null || inputs == null || !country.equals(inputs.get("country"))) return new SandboxProfiles(france, !france);
        return new SandboxProfiles(selection(inputs.get(SELLER), france), selection(inputs.get(BUYER), !france));
    }

    private static boolean selection(String value, boolean fallback) {
        if (value == null) return fallback;
        return switch (value) {
            case "SALES" -> true;
            case "END2END" -> false;
            default -> throw new IllegalArgumentException("Choose End-2-End Prod or Prod_Sales for each TEST party.");
        };
    }

    public String account() {
        return salesSeller ? VertexFranceSandbox.SALES_PROFILE : VertexFranceSandbox.DEFAULT_PROFILE;
    }

    public String buyerSource() {
        return salesBuyer ? VertexFranceSandbox.DEFAULT_PROFILE : VertexFranceSandbox.SALES_PROFILE;
    }

    public static boolean buyerField(String field) {
        return field.startsWith("ReceiverEndpointID") || field.startsWith("Buyer")
                || field.equals("AccountingCustomerPartyVAT") || field.equals("LeitwegId") || field.equals("CfdiUse");
    }
}
