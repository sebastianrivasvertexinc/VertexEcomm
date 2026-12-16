package com.salesmanager.core.business.services.common;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Request-scoped HTTP diagnostics. Only public endpoint components and outcomes are retained. */
public final class ExternalApiTrace {
    private static final int LIMIT = 60;
    private static final ThreadLocal<List<String>> CALLS = new ThreadLocal<>();
    private static final Set<String> PUBLIC_SEGMENTS = Set.of("api", "customers", "v1", "v2", "v3", "v4",
            "oauth", "oauth2", "token", "tax", "taxes", "calculate", "vat_numbers", "validate", "transactions",
            "full", "invoice", "documents", "messages", "rest", "rating", "rates", "shipping", "ship",
            "directions", "json", "distancematrix", "maps", "ws", "sapi", "ratesandservice", "charges",
            "capture", "payment_intents", "refunds", "nvp", "soap", "client_token", "settlement");

    private ExternalApiTrace() { }

    public static void begin() {
        CALLS.set(new ArrayList<>());
    }

    public static void end() {
        CALLS.remove();
    }

    public static List<String> snapshot() {
        var calls = CALLS.get();
        return calls == null ? List.of() : List.copyOf(calls);
    }

    public static void record(String method, String origin, String path, int status) {
        if (CALLS.get() == null) return;
        try {
            record(method, URI.create(origin).resolve(path), status);
        } catch (IllegalArgumentException ignored) {
            // Diagnostics must not affect the request.
        }
    }

    public static void record(String method, URI uri, int status) {
        var calls = CALLS.get();
        if (calls == null || uri.getHost() == null || !method.matches("[A-Z]+")) return;
        var endpoint = new StringBuilder(uri.getScheme()).append("://").append(uri.getHost());
        if (uri.getPort() != -1) endpoint.append(':').append(uri.getPort());
        for (String segment : uri.getRawPath().split("/")) {
            if (segment.isEmpty()) continue;
            endpoint.append('/').append(PUBLIC_SEGMENTS.contains(segment.toLowerCase(java.util.Locale.ROOT))
                    ? segment : "[REDACTED]");
            if (endpoint.length() > 300) break;
        }
        add(calls, uri.getHost(), method, endpoint.toString(), status > 0 ? "HTTP " + status : "NO RESPONSE");
    }

    public static <T, E extends Exception> T sdk(String provider, String operation, SdkCall<T, E> call) throws E {
        var calls = CALLS.get();
        if (calls == null) return call.execute();
        String result = "SDK ERROR";
        try {
            T value = call.execute();
            result = "SDK RESPONSE";
            return value;
        } finally {
            add(calls, provider, "SDK", operation, result);
        }
    }

    private static void add(List<String> calls, String service, String method, String endpoint, String outcome) {
        if (calls.size() == LIMIT) calls.removeFirst();
        calls.add(service + " - " + method + " " + endpoint + " - " + outcome
                + "\nRequest:\n\nResponse:\n");
    }

    @FunctionalInterface
    public interface SdkCall<T, E extends Exception> {
        T execute() throws E;
    }
}
