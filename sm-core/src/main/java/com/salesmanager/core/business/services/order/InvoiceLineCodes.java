package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.order.InvoiceClassificationRule.Value;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.json.JSONObject;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** A fixed selection per SKU, including freight when billed as its own line. */
public record InvoiceLineCodes(InvoiceClassificationRule rule, Map<String, Value> values) {
    public InvoiceLineCodes {
        values = Map.copyOf(values);
    }

    static InvoiceLineCodes resolve(InvoiceClassificationRule rule, TaxConfiguration settings,
                                    Collection<String> keys, Map<String, Value> overrides, boolean hq) {
        var result = new LinkedHashMap<String, Value>();
        Map<String, String> kpd = rule == InvoiceClassificationRule.HR
                ? CroatiaCheckoutInvoice.classifications(settings.getCroatiaCheckoutKpd()) : Map.of();
        var sat = rule == InvoiceClassificationRule.MX
                ? MexicoCheckoutInvoice.classifications(settings.getMexicoCheckoutSat()) : Map.<String, MexicoCheckoutInvoice.Classification>of();
        for (String sku : keys) {
            if (sku == null || sku.isBlank()) throw new IllegalArgumentException("An invoice product is missing its SKU.");
            var value = overrides.get(sku);
            if (value == null && kpd.containsKey(sku)) value = rule.validate(kpd.get(sku), "");
            if (value == null && sat.containsKey(sku)) value = rule.validate(sat.get(sku).productCode(), sat.get(sku).unit());
            // Only checkout preview/TEST profiles may use the explicitly requested CB100 examples.
            if (value == null && hq && "CB100".equals(sku) && (settings.isPeppolCheckoutSandbox()
                    || settings.isPeppolCheckoutPreview() || settings.isMexicoCheckoutSandbox()
                    || settings.isMexicoCheckoutPreview() || settings.isCroatiaCheckoutSandbox()
                    || settings.isCroatiaCheckoutPreview())) value = rule.retailExample();
            if (value != null) result.put(sku, value);
            else if (rule.required) throw missing(rule, sku);
        }
        return new InvoiceLineCodes(rule, result);
    }

    private static IllegalArgumentException missing(InvoiceClassificationRule rule, String sku) {
        return new IllegalArgumentException("Missing " + rule.country + " " + rule.scheme
                + " classification for " + sku + ". Review Product Invoice Classifications.");
    }

    public Value line(String sku) {
        var value = sku == null ? null : values.get(sku);
        if (value == null && rule.required) throw missing(rule, sku);
        return value;
    }

    public String snapshot() {
        var rows = new JSONObject();
        values.forEach((sku, v) -> rows.put(sku, new JSONObject().put("code", v.code()).put("unit", v.unit())));
        return new JSONObject().put("profile", rule.name()).put("lines", rows).toString();
    }

    public static InvoiceLineCodes read(String snapshot, InvoiceClassificationRule expected) {
        var doc = new JSONObject(snapshot);
        if (expected == null || !expected.name().equals(doc.getString("profile")))
            throw new IllegalArgumentException("The saved product codes do not match the invoice route.");
        var rows = doc.getJSONObject("lines");
        var values = new LinkedHashMap<String, Value>();
        for (String sku : rows.keySet()) {
            var row = rows.getJSONObject(sku);
            values.put(sku, new Value(row.getString("code"), row.getString("unit")));
        }
        return new InvoiceLineCodes(expected, values);
    }
}
