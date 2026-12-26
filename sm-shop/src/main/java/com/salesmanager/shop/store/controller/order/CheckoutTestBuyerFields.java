package com.salesmanager.shop.store.controller.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.order.CheckoutInvoiceOptions;
import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.reference.zone.MalaysiaState;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.SuccessfulSandboxFields;
import com.salesmanager.core.business.services.tax.SandboxProfiles;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/** Only the test buyer fields belong in the public checkout page. */
final class CheckoutTestBuyerFields {
    private CheckoutTestBuyerFields() {}

    static Map<String, Map<String, String>> forSeller(String country, Integer storeId,
                                                     TaxConfiguration config, CheckoutInvoiceOptions options) {
        boolean enabled = switch (country) {
            case "HR" -> config.isCroatiaCheckoutSandbox() || config.isPeppolCheckoutSandbox();
            case "MX" -> config.isMexicoCheckoutSandbox();
            default -> config.isPeppolCheckoutSandbox();
        };
        if (!enabled) return Map.of();
        var profiles = SandboxProfiles.forStore(country, config);
        var saved = SuccessfulSandboxFields.read(country, storeId, profiles);
        var buyers = new LinkedHashMap<String, Map<String, String>>();
        for (var route : Route.values()) {
            if (!route.country().equals(country) || !route.customerRevisit()) continue;
            if ("HR".equals(country) && !(route.authority() ? config.isPeppolCheckoutSandbox() : config.isCroatiaCheckoutSandbox())) continue;
            if (route.authority() ? !options.government() : !options.business()) continue;
            var fields = fields(route, saved.path(route.name()), config);
            if (!fields.isEmpty()) buyers.put(route.authority() ? "B2G" : "B2B", fields);
        }
        return buyers;
    }

    static Map<String, String> fields(Route route, JsonNode saved) {
        return fields(route, saved, null);
    }

    private static Map<String, String> fields(Route route, JsonNode saved, TaxConfiguration config) {
        String country = route.country();
        var result = new LinkedHashMap<String, String>();
        if ("MY".equals(country)) {
            var state = MalaysiaState.find(saved.path("BuyerState").asText());
            if (state != null) result.put("billingStateList", state.zoneCode());
        }
        if ("IT".equals(country)) {
            String sdi = HardcodedValueFetcher.sandboxValue(country, CountryProfileInvoice.italySdiField(route), config);
            if (!CountryProfileInvoice.italySdi(route.authority(), sdi)) return Map.of();
            result.put("invoice-peppol-endpoint", sdi);
            result.put("customerBillingVatNumber", StringUtils.defaultIfBlank(
                    HardcodedValueFetcher.sandboxValue(country, "BuyerFiscalCode", config),
                    HardcodedValueFetcher.sandboxValue(country, "AccountingCustomerPartyVAT", config)));
            return result;
        }
        var profile = PeppolCheckoutInvoice.Country.forCode(country);
        // Older Swedish responses can contain routing data for the retired business route or the invalid TEST IDs.
        if (route == Route.SWEDEN_B2G && !CountryProfileInvoice.validEndpoint(country,
                saved.path("ReceiverEndpointIDSchemeID").asText(), saved.path("ReceiverEndpointID").asText())) {
            saved = com.fasterxml.jackson.databind.node.MissingNode.getInstance();
        }
        String vat = saved.path("BuyerTaxId").asText(HardcodedValueFetcher.sandboxValue(country, "AccountingCustomerPartyVAT", config));
        if (route == Route.MEXICO_B2B) {
            result.put("customer.billing.company", HardcodedValueFetcher.sandboxValue(country, "BuyerLegalName", config));
            result.put("billingPostalCode", HardcodedValueFetcher.sandboxValue(country, "BuyerFiscalPostalCode", config));
            result.put("mexico-cfdi-rfc", vat);
        } else if (profile == null || PeppolCheckoutInvoice.hasSeparateBusinessRoute(country) || PeppolCheckoutInvoice.validVat(country, vat)) {
            result.put("customerBillingVatNumber", vat);
        }
        if (route.authority()) {
            String reference = StringUtils.firstNonBlank(saved.path("BuyerReference").asText(""),
                    HardcodedValueFetcher.checkoutTestValue(country, "BuyerReference"),
                    HardcodedValueFetcher.sandboxValue(country, "BuyerReference", config));
            if (route != Route.GERMANY_B2G) result.put("invoice-buyer-reference", reference);
            else if (GermanyInvoice.validLeitwegId(reference)) result.put("invoice-leitweg-id", reference);
        }
        if (route != Route.SPAIN_B2G && (route.authority()
                || (!PeppolCheckoutInvoice.hasSeparateBusinessRoute(country) && !"MX".equals(country)))) {
            String scheme = saved.path("ReceiverEndpointIDSchemeID").asText(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointIDSchemeID", config));
            String endpoint = saved.path("ReceiverEndpointID").asText(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointID", config));
            if (route == Route.FRANCE_B2G) {
                endpoint = StringUtils.defaultIfBlank(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointIDB2G", config), endpoint);
                result.remove("customerBillingVatNumber");
            }
            if (route == Route.NETHERLANDS_B2G && !CountryProfileInvoice.dutchRegistration(scheme, endpoint)) {
                // Use the complete registered TEST party. Never reuse a customer's name or address.
                scheme = HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointIDSchemeID", config);
                endpoint = HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointID", config);
                result.put("customerBillingVatNumber", HardcodedValueFetcher.sandboxValue(country, "AccountingCustomerPartyVAT", config));
                result.put("customer.billing.company", HardcodedValueFetcher.checkoutTestValue(country, "BuyerLegalName"));
                result.put("customer.billing.address", HardcodedValueFetcher.checkoutTestValue(country, "BuyerStreet"));
                result.put("customer.billing.city", HardcodedValueFetcher.checkoutTestValue(country, "BuyerCity"));
                result.put("billingPostalCode", HardcodedValueFetcher.checkoutTestValue(country, "BuyerPostalCode"));
            }
            boolean valid = route == Route.SWEDEN_B2G ? CountryProfileInvoice.validEndpoint(country, scheme, endpoint)
                    : profile == null || PeppolCheckoutInvoice.validBuyerEndpoint(profile, scheme, endpoint);
            if (valid) {
                if (!"SK".equals(country)) result.put("invoice-peppol-scheme", scheme);
                result.put("invoice-peppol-endpoint", endpoint);
            }
        }
        result.values().removeIf(StringUtils::isBlank);
        return result;
    }
}
