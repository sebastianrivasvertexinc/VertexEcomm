package com.salesmanager.shop.utils;

import java.net.URI;
import java.util.Locale;

public final class OseriesConfigurationUrl {
    public static final String PATH = "/tax-config-api/config/v2";

    private OseriesConfigurationUrl() {
    }

    public static URI base(String value) {
        URI uri = httpsUri(value);
        if (uri == null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return null;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (!(host.endsWith(".ondemand.vertexinc.com") || host.endsWith(".vertexsmb.com")
                || host.endsWith(".vertexcloud.com"))) {
            return null;
        }
        String path = uri.getRawPath().replaceFirst("/+$", "");
        if (!path.isEmpty() && !"/tax-config-api/config".equals(path) && !PATH.equals(path)) {
            return null;
        }
        return URI.create("https://" + host + PATH);
    }

    public static boolean matchesCalculationHost(URI configuration, String calculationUrl) {
        URI calculation = httpsUri(calculationUrl);
        return calculation != null && configuration.getHost().equalsIgnoreCase(calculation.getHost())
                && calculation.getRawPath().startsWith("/vertex-ws/");
    }

    private static URI httpsUri(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(value.strip());
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // Display a settings error without returning the entered address.
        }
        return null;
    }
}
