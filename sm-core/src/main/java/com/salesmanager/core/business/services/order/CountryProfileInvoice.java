package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.reference.zone.MalaysiaState;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

/** Country-specific VRBL settings for the configured End2End profiles. */
public final class CountryProfileInvoice {
    private CountryProfileInvoice() {}

    // Vertex's VRBL input qualifies the two-digit MyInvois state codes.
    // https://developer.vertexinc.com/einvoicing/docs/malaysian-example-files
    static String malaysiaState(Zone zone, String state, String city) {
        var selected = MalaysiaState.resolve(zone, state, city);
        if (selected == null) throw new IllegalArgumentException("Set a Malaysian state or federal territory for MyInvois.");
        return selected.invoiceCode();
    }

    static String malaysiaDeliveryState(Delivery delivery) {
        String country = delivery.getCountry().getIsoCode();
        if (StringUtils.isBlank(country)) throw new IllegalArgumentException("Set the delivery country for MyInvois.");
        // Code 17 is only for addresses outside Malaysia, never a missing domestic state.
        if (!"MY".equalsIgnoreCase(country)) return "VRBL:MY:17";
        return malaysiaState(delivery.getZone(), delivery.getState(), delivery.getCity());
    }

    public static String malaysiaStateName(String code) {
        var state = MalaysiaState.find(code);
        return state == null ? "" : state.label();
    }

    public static Route route(String country, boolean authority) {
        for (Route route : Route.values()) {
            if (route.countryProfile() && route.country().equals(country) && route.authority() == authority) return route;
        }
        return null;
    }

    public static boolean supports(String country) {
        return route(country, true) != null || route(country, false) != null;
    }

    public static boolean enabled(String country, TaxConfiguration settings) {
        return supports(country) && settings != null
                && (settings.isPeppolCheckoutPreview() || settings.isPeppolCheckoutSandbox())
                && country.equals(settings.getEinvoicingSandboxInputs().get("country"));
    }

    public static boolean hasEndpoints(String country) {
        return StringUtils.isNotBlank(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointID"));
    }

    public static boolean validEndpoint(String country, String scheme, String endpoint) {
        return !hasEndpoints(country) || (StringUtils.isNotBlank(scheme) && scheme.matches("[0-9]{4}")
                && StringUtils.isNotBlank(endpoint) && endpoint.length() <= 100);
    }

    public static String sender(String country, TaxConfiguration settings) {
        return StringUtils.defaultIfBlank(settings.getPeppolCheckoutSender(),
                HardcodedValueFetcher.sandboxValue(country, "Sender")).trim();
    }

    public static void validateSeller(Route route, MerchantStore store, TaxConfiguration settings) {
        if (route == null || !route.countryProfile() || store.getCountry() == null
                || !route.country().equals(store.getCountry().getIsoCode())) {
            throw new IllegalArgumentException("Select a matching country invoice route.");
        }
        String country = route.country();
        if (!route.receiver().equals(HardcodedValueFetcher.sandboxValue(country, "Receiver"))
                || StringUtils.isBlank(sender(country, settings))) {
            throw new IllegalArgumentException("Check the Vertex TEST sender and receiver for " + country + ".");
        }
        if (store.getCurrency() == null || StringUtils.isAnyBlank(store.getStorename(), store.getStoreaddress(),
                store.getStorecity(), store.getVatNumber())) {
            throw new IllegalArgumentException("Complete the merchant name, address, city, tax ID and currency in Store Details.");
        }
        if (StringUtils.isNotBlank(settings.getPeppolCheckoutSellerScheme())
                || StringUtils.isNotBlank(settings.getPeppolCheckoutSellerEndpoint())) {
            if (!validEndpoint(country, settings.getPeppolCheckoutSellerScheme(), settings.getPeppolCheckoutSellerEndpoint())) {
                throw new IllegalArgumentException("Enter both the four-digit seller scheme and endpoint, or use the profile defaults.");
            }
        }
    }

    static void validateBuyer(Route route, Billing buyer) {
        boolean government = buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY;
        if (buyer.getBuyerType() == null || route.authority() != government || !EInvoiceRouting.businessNamed(buyer)
                || StringUtils.isBlank(buyer.getVatNumber()) || (government && StringUtils.isBlank(buyer.getBuyerReference()))
                || !validEndpoint(route.country(), buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) {
            throw new IllegalArgumentException("Complete the invoice buyer details for " + route.label() + ".");
        }
    }

    static String value(Route route, TaxConfiguration settings, Billing buyer, String field) {
        String country = route.country();
        String fallback = HardcodedValueFetcher.sandboxValue(country, field);
        return switch (field) {
            case "Sender" -> sender(country, settings);
            case "Receiver" -> route.receiver();
            case "SenderEndpointIDSchemeID" -> StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerScheme(), fallback);
            case "SenderEndpointID" -> StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerEndpoint(), fallback);
            case "ReceiverEndpointIDSchemeID" -> hasEndpoints(country) ? buyer.getPeppolScheme() : fallback;
            case "ReceiverEndpointID" -> hasEndpoints(country) ? buyer.getPeppolEndpoint() : fallback;
            case "BuyerReference" -> StringUtils.defaultIfBlank(buyer.getBuyerReference(), fallback);
            default -> fallback;
        };
    }
}
