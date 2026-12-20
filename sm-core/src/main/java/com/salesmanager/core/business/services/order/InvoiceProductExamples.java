package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.order.InvoiceClassificationRule.Value;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Reviewed separately from approved database rows. The resource contains no credentials or live seller details. */
public final class InvoiceProductExamples {
    public record Example(String product, String gtin, String review, Map<String, Value> codes) {
        public Value value(InvoiceClassificationRule rule) {
            return codes.get(rule.name());
        }
    }

    private static final Map<String, Example> EXAMPLES = load();

    private InvoiceProductExamples() {}

    public static Map<String, Example> all() {
        return EXAMPLES;
    }

    public static Value value(String sku, InvoiceClassificationRule rule) {
        Example example = EXAMPLES.get(sku);
        return example == null ? null : example.value(rule);
    }

    // A valid exact GTIN may also suggest the same retail item under a different catalog SKU.
    public static Example byGtin(String gtin) {
        String key = gtinKey(gtin);
        if (key.isEmpty()) return null;
        for (var example : EXAMPLES.values()) {
            if (gtinKey(example.gtin()).equals(key)) return example;
        }
        return null;
    }

    private static String gtinKey(String input) {
        if (input == null || !input.matches("[0-9]{8}|[0-9]{11,14}")) return "";
        // Legacy GTIN input accepted a UPC-A with a stripped initial zero.
        String padded = "0".repeat(14 - input.length()) + input;
        int sum = 0;
        for (int i = 0; i < 14; i++) sum += (padded.charAt(i) - '0') * (i % 2 == 0 ? 3 : 1);
        return sum % 10 == 0 ? padded : "";
    }

    private static Map<String, Example> load() {
        var result = new LinkedHashMap<String, Example>();
        var stream = InvoiceProductExamples.class.getResourceAsStream("/invoicing/default-product-codes.tsv");
        try (var reader = new BufferedReader(new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8))) {
            if (!"sku\tgtin\tproduct\tHR\tMX\tMY\tAE\tCPV\tRO_CN\tDK\tmxUnit\tunit\treview".equals(reader.readLine()))
                throw new IllegalStateException("Unexpected product example columns");
            for (String row; (row = reader.readLine()) != null;) {
                if (row.isBlank()) continue;
                String[] cells = row.split("\t", -1);
                if (cells.length != 13 || cells[0].isBlank() || (!cells[1].isEmpty() && gtinKey(cells[1]).isEmpty()))
                    throw new IllegalStateException("Invalid product example for " + cells[0]);
                var codes = new LinkedHashMap<String, Value>();
                for (var rule : InvoiceClassificationRule.values()) {
                    int index = switch (rule) {
                        case HR -> 3;
                        case MX -> 4;
                        case MY -> 5;
                        case AE -> 6;
                        case PT, RO, GR -> 7;
                        case RO_CN -> 8;
                        case DK -> 9;
                    };
                    if (!cells[index].isBlank())
                        codes.put(rule.name(), rule.validate(cells[index], rule == InvoiceClassificationRule.MX ? cells[10] : cells[11]));
                }
                var example = new Example(cells[2], cells[1], cells[12], Map.copyOf(codes));
                if (result.putIfAbsent(cells[0], example) != null)
                    throw new IllegalStateException("Duplicate product example for " + cells[0]);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Unable to read SKU classifications", e);
        }
        return Map.copyOf(result);
    }
}
