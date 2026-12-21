package com.salesmanager.core.business.services.tax;

import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

public final class CroatiaCheckoutInvoice {
    public static final String SHIPPING = "SHIPPING";

    private CroatiaCheckoutInvoice() { }

    public record Line(String sku, String name, String description, String classification, BigDecimal quantity,
                       String unit, BigDecimal unitPrice, BigDecimal net, int vatRate, BigDecimal vat) { }

    public static Map<String, String> classifications(String settings) {
        Map<String, String> mappings = new HashMap<>();
        for (String line : StringUtils.defaultString(settings).lines().filter(value -> !value.isBlank()).toList()) {
            var parts = line.split("=", -1);
            if (parts.length != 2 || parts[0].isBlank() || !parts[1].strip().matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}")
                    || mappings.putIfAbsent(parts[0].strip(), parts[1].strip()) != null) {
                throw new IllegalArgumentException("Enter one unique SKU=KPD code per line using the format 00.00.00.");
            }
        }
        return mappings;
    }

    public static boolean sameOib(String first, String second) {
        try {
            return SandboxStoreInvoice.croatianOib(first, "buyer").equals(SandboxStoreInvoice.croatianOib(second, "buyer"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean validOib(String value) {
        try {
            SandboxStoreInvoice.croatianOib(value, "seller");
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
