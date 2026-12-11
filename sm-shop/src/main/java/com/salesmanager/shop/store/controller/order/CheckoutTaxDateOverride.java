package com.salesmanager.shop.store.controller.order;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice(assignableTypes = {ShoppingOrderController.class, ShoppingOrderPaymentController.class})
public class CheckoutTaxDateOverride {

    @Value("${checkout.tax-date-override.enabled:}")
    private String configuredAvailability;

    @ModelAttribute("taxDateOverrideEnabled")
    public boolean isAvailable(HttpServletRequest request) {
        if (StringUtils.hasText(configuredAvailability)) {
            return Boolean.parseBoolean(configuredAvailability.trim());
        }
        return isLoopback(request.getRemoteAddr()) && isLoopback(request.getLocalAddr())
                && ("localhost".equalsIgnoreCase(request.getServerName()) || isLoopback(request.getServerName()))
                && request.getHeader("Forwarded") == null
                && request.getHeader("X-Forwarded-For") == null
                && request.getHeader("X-Forwarded-Host") == null;
    }

    @InitBinder("order")
    public void restrictTaxDateOverride(WebDataBinder binder, HttpServletRequest request) {
        if (!isAvailable(request)) {
            binder.setDisallowedFields(StringUtils.addStringToArray(binder.getDisallowedFields(), "taxDateOverride"));
        }
    }

    private static boolean isLoopback(String address) {
        return "127.0.0.1".equals(address) || "::1".equals(address) || "[::1]".equals(address)
                || "0:0:0:0:0:0:0:1".equals(address);
    }
}
