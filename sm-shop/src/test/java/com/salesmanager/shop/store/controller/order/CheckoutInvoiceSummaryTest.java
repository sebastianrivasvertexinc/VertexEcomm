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
    void checkoutExposesOnlyBuyerFieldsFromTheSelectedStoreAndRoute() throws Exception {
        var routes = new ObjectMapper().readTree("""
                {"MALAYSIA_B2B":{"BuyerTaxId":"business","BuyerState":"VRBL:MY:14","SellerTaxId":"private","PayeeIban":"private"},
                 "MALAYSIA_B2G":{"BuyerTaxId":"authority","BuyerReference":"reference"}}
                """);
        var config = new TaxConfiguration();
        var options = new CheckoutInvoiceOptions(true, true);
        try (var fields = mockStatic(SuccessfulSandboxFields.class)) {
            fields.when(() -> SuccessfulSandboxFields.read("MY", 505)).thenReturn(routes);
            assertEquals(Map.of(), CheckoutTestBuyerFields.forSeller("MY", 505, config, options));
            config.setPeppolCheckoutSandbox(true);
            var buyers = CheckoutTestBuyerFields.forSeller("MY", 505, config, options);
            assertEquals(Map.of("customerBillingVatNumber", "business", "billingStateList", "MY-14"), buyers.get("B2B"));
            assertEquals(Map.of("customerBillingVatNumber", "authority", "invoice-buyer-reference", "reference"), buyers.get("B2G"));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "DE,true,true", "BE,true,true", "AE,true,true",
        "GR,true,true", "IT,false,true", "JP,true,true", "MY,true,true", "NL,true,true",
        "PT,false,true", "RO,true,true", "SA,true,true", "RS,true,true", "SE,true,true",
        "HR,true,false", "MX,true,false", "SK,true,false", "ES,true,false", "FR,true,false",
        "AU,false,true", "DK,false,true", "EE,false,true", "FI,false,true", "GB,false,true",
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
        assertEquals(business, buyers.containsKey("B2B"), code);
        assertEquals(government, buyers.containsKey("B2G"), code);
    }
}
