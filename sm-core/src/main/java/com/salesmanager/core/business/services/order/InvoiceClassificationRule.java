package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.common.InvoiceBuyerType;
import org.apache.commons.lang3.StringUtils;

/** The scheme belongs to the invoice profile. Never take it from a submitted cart. */
public enum InvoiceClassificationRule {
    HR("Croatia", "KPD 2025", "VRBL:HR:KPD", "B2B", true, "[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}", "47.25.20"),
    MX("Mexico", "SAT", "VRBL:MX:ProductService", "B2B", true, "[0-9]{8}", "50202306"),
    MY("Malaysia", "MyInvois", "VRBL:MY:CLASS", "Both", true, "0(?:0[1-9]|[1-3][0-9]|4[0-5])", "022"),
    AE("United Arab Emirates", "HS", "HS", "Both", true, "[0-9]{6}(?:[0-9]{2}){0,3}", "220210"),
    PT("Portugal", "CPV", "STI", "B2G", true, "[0-9]{8}-[0-9]", "15982000-5"),
    RO("Romania", "CPV", "STI", "B2G", true, "[0-9]{8}-[0-9]", "15982000-5"),
    GR("Greece", "CPV", "STI", "B2G", true, "[0-9]{8}-[0-9]", "15982000-5"),
    RO_CN("Romania", "CN", "TSP", "B2B", false, "[0-9]{8}", ""),
    DK("Denmark", "UNSPSC", "TST", "B2G", false, "[0-9]{8}", "");

    public final String country;
    public final String scheme;
    public final String listId;
    public final String scope;
    public final boolean required;
    public final String pattern;
    public final String retailSoftDrink;

    InvoiceClassificationRule(String country, String scheme, String listId, String scope,
                              boolean required, String pattern, String retailSoftDrink) {
        this.country = country;
        this.scheme = scheme;
        this.listId = listId;
        this.scope = scope;
        this.required = required;
        this.pattern = pattern;
        this.retailSoftDrink = retailSoftDrink;
    }

    public static InvoiceClassificationRule forRoute(String country, InvoiceBuyerType buyer) {
        if (buyer == null || country == null) return null;
        String scope = buyer == InvoiceBuyerType.PUBLIC_AUTHORITY ? "B2G" : "B2B";
        for (var rule : values()) {
            if (country.equals(rule.name().substring(0, 2)) && ("Both".equals(rule.scope) || rule.scope.equals(scope))) return rule;
        }
        return null;
    }

    public record Value(String code, String unit) {}

    public Value validate(String code, String unit) {
        if (code == null || !code.matches(pattern))
            throw new IllegalArgumentException(country + " requires a valid " + scheme + " format.");
        String uom = StringUtils.trimToEmpty(unit);
        if ((!uom.isEmpty() || this == MX) && !uom.matches("[A-Z0-9]{2,3}"))
            throw new IllegalArgumentException(country + " requires a valid unit code.");
        return new Value(code, uom);
    }

    public Value retailExample() {
        return retailSoftDrink.isEmpty() ? null : validate(retailSoftDrink, this == MX ? "H87" : "C62");
    }
}
