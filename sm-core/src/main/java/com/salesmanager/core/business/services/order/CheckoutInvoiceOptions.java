package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.tax.TaxConfiguration;

/** Buyer choices for a domestic checkout under the physical-origin seller's configuration. */
public record CheckoutInvoiceOptions(boolean business, boolean government) {
    private static final CheckoutInvoiceOptions NONE = new CheckoutInvoiceOptions(false, false);

    public static CheckoutInvoiceOptions forSeller(String country, TaxConfiguration config) {
        if (country == null || config == null) return NONE;
        boolean enabled = switch (country) {
            case "HR" -> config.isCroatiaCheckoutSandbox() || config.isCroatiaCheckoutPreview();
            case "MX" -> config.isMexicoCheckoutSandbox() || config.isMexicoCheckoutPreview();
            case "FR" -> config.isFranceB2bPreview() || config.isPeppolCheckoutSandbox();
            case "DE" -> config.isGermanyInvoicePreview() || config.isPeppolCheckoutSandbox();
            case "BE" -> config.isBelgiumInvoicePreview() || config.isPeppolCheckoutSandbox();
            case "SK" -> config.isSlovakiaInvoicePreview() || config.isPeppolCheckoutSandbox();
            default -> PeppolCheckoutInvoice.enabled(country, config) || CountryProfileInvoice.enabled(country, config);
        };
        if (PeppolCheckoutInvoice.hasSeparateBusinessRoute(country)) {
            return new CheckoutInvoiceOptions(enabled, PeppolCheckoutInvoice.enabled(country, config));
        }
        if (!enabled) return NONE;
        boolean business = false;
        boolean government = false;
        for (Route route : Route.values()) {
            if (!country.equals(route.country())) continue;
            if (!route.supportsPeppolCheckout() && !route.countryProfile()
                    && route != Route.CROATIA_B2B && route != Route.MEXICO_B2B) continue;
            if (route.authority()) government = true;
            else business = true;
        }
        return new CheckoutInvoiceOptions(business, government);
    }

    public boolean enabled() {
        return business || government;
    }
}
