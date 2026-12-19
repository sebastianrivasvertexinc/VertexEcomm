package com.salesmanager.shop.filter;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import com.salesmanager.shop.utils.SanitizeUtils;

/** Filters HTML in request headers and parameters. */
public class XssHttpServletRequestWrapper extends HttpServletRequestWrapper {

    private static final Pattern CONTENT_DESCRIPTION = Pattern.compile("descriptions\\[\\d+\\]\\.description");

    private final boolean adminContentSave;
    private final boolean einvoicingSave;

    public XssHttpServletRequestWrapper(HttpServletRequest request) {
        super(request);
        String path = request.getServletPath();
        adminContentSave = "POST".equals(request.getMethod())
                && ("/admin/content/boxes/save.html".equals(path) || "/admin/content/pages/save.html".equals(path));
        einvoicingSave = "POST".equals(request.getMethod()) && "/admin/tax/e-invoicing/save.html".equals(path);
    }

    @Override
    public String getHeader(String name) {
        String value = super.getHeader(name);
        return value == null ? null : SanitizeUtils.getSafeString(value);
    }

    @Override
    public String[] getParameterValues(String parameter) {
        String[] values = super.getParameterValues(parameter);
        if (values == null) {
            return null;
        }

        String[] sanitized = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            sanitized[i] = sanitizeParameter(parameter, values[i]);
        }
        return sanitized;
    }

    @Override
    public String getParameter(String parameter) {
        String value = super.getParameter(parameter);
        return value == null ? null : sanitizeParameter(parameter, value);
    }

    private String sanitizeParameter(String parameter, String value) {
        if (adminContentSave && CONTENT_DESCRIPTION.matcher(parameter).matches()) {
            // The content form binder sanitizes rich text and can report errors on the form field.
            return value;
        }
        if (einvoicingSave && ("croatiaCheckoutKpd".equals(parameter) || "mexicoCheckoutSat".equals(parameter))) {
            // Each classification row is a separate mapping. Preserve the delimiters while sanitizing each row.
            return Arrays.stream(value.split("\\r\\n|\\n|\\r", -1))
                    .map(SanitizeUtils::getSafeString)
                    .collect(Collectors.joining("\n"));
        }
        return SanitizeUtils.getSafeString(value);
    }
}
