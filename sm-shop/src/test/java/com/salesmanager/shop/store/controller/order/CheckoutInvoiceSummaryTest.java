package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.repositories.customer.CustomerRepository;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.Test;
import com.salesmanager.core.business.services.order.CheckoutInvoiceOptions;
import com.salesmanager.core.business.services.tax.SuccessfulSandboxFields;
import com.salesmanager.core.business.services.tax.SandboxProfiles;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import static org.mockito.Mockito.mockStatic;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CheckoutInvoiceSummaryTest {
    @Test
    void franceUsesTheRegisteredSalesPairForBothCheckoutRoutes() {
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSandbox(true);
        config.setPeppolCheckoutSender("VERTEX_PROD_SALES_COR_A_UNIT1");
        var options = CheckoutInvoiceOptions.forSeller("FR", config);
        var buyers = CheckoutTestBuyerFields.forSeller("FR", 505, config, options);
        assertEquals(Map.of("customerBillingVatNumber", "FR46111111151"), buyers.get("B2B"));
        assertEquals(Map.of("invoice-peppol-scheme", "0225", "invoice-peppol-endpoint", "111111151_11111115100010",
                "invoice-buyer-reference", "TEST-FR-PO-42"), buyers.get("B2G"));

        config.setEinvoicingSandboxInputs(Map.of("country", "FR", SandboxProfiles.BUYER, "SALES"));
        var changed = CheckoutTestBuyerFields.forSeller("FR", 505, config, options);
        assertEquals("FR37200000008", changed.get("B2B").get("customerBillingVatNumber"));
        assertEquals("200000008_20000000800017", changed.get("B2G").get("invoice-peppol-endpoint"));
    }

    @Test
    void dutchTestBuyerIsAvailableOnlyForGovernmentSandboxCheckout() {
        var config = new TaxConfiguration();
        var options = new CheckoutInvoiceOptions(false, true);
        assertEquals(Map.of(), CheckoutTestBuyerFields.forSeller("NL", 505, config, options));
        config.setPeppolCheckoutSandbox(true);
        assertEquals(Map.of(), CheckoutTestBuyerFields.forSeller("NL", 505, config, new CheckoutInvoiceOptions(true, false)));
        assertEquals(Map.of("B2G", Map.of(
                "customer.billing.company", "Example public authority",
                "customer.billing.address", "Teststraat 2",
                "customer.billing.city", "Amsterdam",
                "billingPostalCode", "1011 AB",
                "customerBillingVatNumber", "NL001474273B01",
                "invoice-peppol-scheme", "9930",
                "invoice-peppol-endpoint", "VERTEX_PROD_SALES_COR_A_UNIT1",
                "invoice-buyer-reference", "AUTH-DEPT-123")),
                CheckoutTestBuyerFields.forSeller("NL", 505, config, options));
    }

    @Test
    void dutchStoreRegistrationStaysTogetherWithItsOwnTaxIdAndReference() throws Exception {
        var saved = new ObjectMapper().readTree("""
                {"ReceiverEndpointIDSchemeID":"0190","ReceiverEndpointID":"00000001876543210000",
                 "BuyerTaxId":"NL123456789B01","BuyerReference":"STORE-42"}
                """);
        assertEquals(Map.of("invoice-peppol-scheme", "0190", "invoice-peppol-endpoint", "00000001876543210000",
                "customerBillingVatNumber", "NL123456789B01", "invoice-buyer-reference", "STORE-42"),
                CheckoutTestBuyerFields.fields(
                        com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route.NETHERLANDS_B2G, saved));
    }

    @Test
    void dutchBuyerFillUsesRegisteredAliasEvenWhenPreviousFieldsContainVatEndpoint() throws Exception {
        var stale = new ObjectMapper().readTree("""
                {"ReceiverEndpointIDSchemeID":"9944","ReceiverEndpointID":"NL001474273B01"}
                """);
        var fields = CheckoutTestBuyerFields.fields(
                com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route.NETHERLANDS_B2G, stale);
        assertEquals("9930", fields.get("invoice-peppol-scheme"));
        assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", fields.get("invoice-peppol-endpoint"));
        assertEquals("NL001474273B01", fields.get("customerBillingVatNumber"));
    }

    @Test
    void checkoutExposesOnlyBuyerFieldsFromTheSelectedStoreAndRoute() throws Exception {
        var routes = new ObjectMapper().readTree("""
                {"MALAYSIA_B2B":{"BuyerTaxId":"business","BuyerState":"VRBL:MY:14","SellerTaxId":"private","PayeeIban":"private"},
                 "MALAYSIA_B2G":{"BuyerTaxId":"authority","BuyerReference":"reference"}}
                """);
        var config = new TaxConfiguration();
        var options = new CheckoutInvoiceOptions(true, true);
        try (var fields = mockStatic(SuccessfulSandboxFields.class)) {
            fields.when(() -> SuccessfulSandboxFields.read("MY", 505, new SandboxProfiles(false, true))).thenReturn(routes);
            assertEquals(Map.of(), CheckoutTestBuyerFields.forSeller("MY", 505, config, options));
            config.setPeppolCheckoutSandbox(true);
            var buyers = CheckoutTestBuyerFields.forSeller("MY", 505, config, options);
            assertEquals(Map.of("customerBillingVatNumber", "business", "billingStateList", "MY-14"), buyers.get("B2B"));
            assertEquals(Map.of("customerBillingVatNumber", "authority", "invoice-buyer-reference", "reference"), buyers.get("B2G"));
        }
    }

    @Test
    void separateBusinessSettingsDoNotEnableGovernmentPurchases() {
        var config = new TaxConfiguration();
        config.setCroatiaCheckoutSandbox(true);
        config.setFranceB2bPreview(true);
        var business = new CheckoutInvoiceOptions(true, false);
        assertEquals(business, CheckoutInvoiceOptions.forSeller("HR", config));
        assertEquals(business, CheckoutInvoiceOptions.forSeller("FR", config));
        config.setPeppolCheckoutSandbox(true);
        assertEquals(business, CheckoutInvoiceOptions.forSeller("FR", config));
        config.setCroatiaCheckoutSandbox(false);
        assertEquals(new CheckoutInvoiceOptions(false, true), CheckoutInvoiceOptions.forSeller("HR", config));
    }

    @Test
    void spanishAuthorityUsesCheckoutReferenceUnlessTheStoreHasASuccessfulOne() {
        var route = com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route.SPAIN_B2G;
        var saved = new ObjectMapper().createObjectNode();
        assertEquals("TEST-ES-PO-42", CheckoutTestBuyerFields.fields(route, saved).get("invoice-buyer-reference"));
        org.junit.jupiter.api.Assertions.assertFalse(CheckoutTestBuyerFields.fields(route, saved).containsKey("invoice-peppol-endpoint"));
        saved.put("BuyerReference", "PO-STORE-21");
        assertEquals("PO-STORE-21", CheckoutTestBuyerFields.fields(route, saved).get("invoice-buyer-reference"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"LU", "LV"})
    void governmentPeppolProfilesUseRegisteredTestEndpoints(String code) {
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSandbox(true);
        var options = CheckoutInvoiceOptions.forSeller(code, config);
        assertEquals(new CheckoutInvoiceOptions(false, true), options);
        var fields = CheckoutTestBuyerFields.forSeller(code, null, config, options).get("B2G");
        assertEquals("TEST-" + code + "-PO-42", fields.get("invoice-buyer-reference"));
        assertEquals(4, fields.get("invoice-peppol-scheme").length());
        org.junit.jupiter.api.Assertions.assertFalse(fields.get("invoice-peppol-endpoint").isBlank());
    }

    @Test
    void icelandOffersBothBuyerTypesWithoutPrefillingExampleEndpoints() {
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSandbox(true);
        var options = CheckoutInvoiceOptions.forSeller("IS", config);
        assertEquals(new CheckoutInvoiceOptions(true, true), options);
        assertEquals(Map.of(), CheckoutTestBuyerFields.forSeller("IS", null, config, options));
    }

    @ParameterizedTest
    @CsvSource({
        "DE,true,true", "BE,true,true", "AE,true,true",
        "GR,false,true", "IT,true,true", "IS,true,true", "LU,false,true", "LV,false,true", "JP,true,true", "MY,true,true", "NL,false,true",
        "PT,false,true", "RO,true,true", "SA,true,true", "RS,true,false", "SE,false,true",
        "HR,true,true", "MX,true,true", "SK,true,true", "ES,true,true", "FR,true,true",
        "AU,false,true", "DK,true,true", "EE,false,true", "FI,false,true", "GB,false,true",
        "IE,false,true", "LT,false,true", "NO,false,true", "SI,false,true"
    })
    void defaultSummaryUsesOnlyThePhysicalOriginSellerRoutes(String code, boolean business, boolean government)
            throws Exception {
        var storefront = new MerchantStore();
        storefront.setCode("DEFAULT");
        var seller = new MerchantStore();
        seller.setCode(code + "_EINV_TEST");
        var country = new Country();
        country.setIsoCode(code);
        seller.setCountry(country);
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSandbox(true);
        config.setEinvoicingSandboxInputs(java.util.Map.of("country", code));
        config.setPeppolCheckoutSender("TEST_SENDER");
        config.setCroatiaCheckoutSandbox(true);
        config.setMexicoCheckoutSandbox(true);
        var taxes = mock(TaxServiceVtx.class);
        when(taxes.checkoutInvoiceSeller(storefront)).thenReturn(seller);
        when(taxes.getTaxConfiguration(seller)).thenReturn(config);
        var controller = new ShoppingOrderController(mock(CustomerRepository.class));
        ReflectionTestUtils.setField(controller, "taxService", taxes);
        var model = new ExtendedModelMap();
        ReflectionTestUtils.invokeMethod(controller, "addPeppolInvoiceSettings", model, storefront);
        assertSame(seller, model.get("checkoutInvoiceMerchant"));
        assertEquals(code, model.get("checkoutInvoiceCountry"));
        assertEquals(business, model.get("checkoutBusinessAllowed"));
        assertEquals(government, model.get("checkoutGovernmentAllowed"));
        var buyers = (Map<?, ?>) model.get("checkoutTestBuyers");
        boolean hasRegisteredDefaults = !java.util.Set.of("AE", "AU", "BE", "GR", "IS", "IT", "JP", "PT", "RO", "RS", "SK").contains(code);
        assertEquals(business && hasRegisteredDefaults && !"DK".equals(code), buyers.containsKey("B2B"), code);
        assertEquals(government && hasRegisteredDefaults && !"MX".equals(code), buyers.containsKey("B2G"), code);
    }
}
