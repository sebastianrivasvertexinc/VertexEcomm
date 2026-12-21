package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.order.InvoiceClassificationRule.Value;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.json.JSONObject;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/** A fixed selection per SKU, including freight when billed as its own line. */
public record InvoiceLineCodes(InvoiceClassificationRule rule, Map<String, Value> values) {
    public InvoiceLineCodes {
        values = Map.copyOf(values);
    }

    static InvoiceLineCodes resolve(InvoiceClassificationRule rule, TaxConfiguration settings,
                                    Collection<String> keys, Map<String, Value> overrides, boolean hq) {
        var result = new LinkedHashMap<String, Value>();
        // A fully classified cart has no dependency on the seller's legacy SKU lists.
        boolean needsFallback = keys.stream().anyMatch(sku -> !overrides.containsKey(sku));
        Map<String, String> kpd = needsFallback && rule == InvoiceClassificationRule.HR
                ? CroatiaCheckoutInvoice.classifications(settings.getCroatiaCheckoutKpd()) : Map.of();
        var sat = needsFallback && rule == InvoiceClassificationRule.MX
                ? MexicoCheckoutInvoice.classifications(settings.getMexicoCheckoutSat()) : Map.<String, MexicoCheckoutInvoice.Classification>of();
        boolean examples = hq && switch (rule) {
            case HR -> settings.isCroatiaCheckoutSandbox() || settings.isCroatiaCheckoutPreview();
            case MX -> settings.isMexicoCheckoutSandbox() || settings.isMexicoCheckoutPreview();
            default -> settings.isPeppolCheckoutSandbox() || settings.isPeppolCheckoutPreview();
        };
        var missing = new TreeSet<String>();
        for (String sku : keys) {
            if (sku == null || sku.isBlank()) throw new IllegalArgumentException("An invoice product is missing its SKU.");
            var value = overrides.get(sku);
            if (value == null && kpd.containsKey(sku)) value = rule.validate(kpd.get(sku), "");
            if (value == null && sat.containsKey(sku)) value = rule.validate(sat.get(sku).productCode(), sat.get(sku).unit());
            if (value == null && examples) value = InvoiceProductExamples.value(sku, rule);
            if (value != null) result.put(sku, value);
            else if (rule.required) missing.add(sku);
        }
        if (!missing.isEmpty()) throw missing(rule, String.join(", ", missing));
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
            values.put(sku, expected.validate(row.getString("code"), row.getString("unit")));
        }
        return new InvoiceLineCodes(expected, values);
    }
}
