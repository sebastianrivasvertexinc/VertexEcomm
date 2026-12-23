package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Readable VRBL invoice ID. Vertex assigns a separate UUID for message lookups. */
public final class InvoiceMessageReference {
    private static final long REFERENCE_SPACE = 101_559_956_668_416L; // 36^9

    private InvoiceMessageReference() {}

    public static long exampleOrderId() {
        return ThreadLocalRandom.current().nextLong(1, REFERENCE_SPACE);
    }

    public static String checkout(String country, InvoiceBuyerType buyer, long orderId) {
        String workflow = switch (buyer) {
            case PUBLIC_AUTHORITY -> "B2G";
            case BUSINESS -> "B2B";
            case null -> "B2C";
        };
        // Encode the order number without truncation so retries keep the same reference.
        String digits = Long.toString(orderId, 36);
        if (orderId < 0 || orderId >= REFERENCE_SPACE) throw new IllegalArgumentException("Order ID outside reference range");
        return format(country.toUpperCase(Locale.ROOT) + "-" + workflow, "0".repeat(9 - digits.length()) + digits);
    }

    static String sample(Route route) {
        // Reserve an uppercase initial for synthetic invoices eligible for sample linking.
        long firstLetter = 10 * (REFERENCE_SPACE / 36);
        long id = ThreadLocalRandom.current().nextLong(firstLetter, REFERENCE_SPACE);
        return format(prefix(route), Long.toString(id, 36).toUpperCase(Locale.ROOT));
    }

    static boolean matchesSample(Route route, String id) {
        return id.matches(prefix(route) + "-[A-Z][A-Z0-9]{5}-[A-Z0-9]{3}")
                || id.matches(route.country() + "-" + route.country() + "_TEST-[0-9]+");
    }

    private static String prefix(Route route) {
        return route.country() + (route.authority() ? "-B2G" : "-B2B");
    }

    private static String format(String prefix, String code) {
        return prefix + "-" + code.substring(0, 6) + "-" + code.substring(6);
    }
}
