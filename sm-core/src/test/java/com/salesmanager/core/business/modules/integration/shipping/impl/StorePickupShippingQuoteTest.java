package com.salesmanager.core.business.modules.integration.shipping.impl;

import com.salesmanager.core.business.repositories.shipping.ShippingQuoteRepository;
import com.salesmanager.core.business.services.shipping.ShippingQuoteServiceImpl;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.shipping.ShippingServiceImpl;
import com.salesmanager.core.business.utils.ProductPriceUtils;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.Quote;
import com.salesmanager.core.model.shipping.ShippingOption;
import com.salesmanager.core.model.shipping.ShippingQuote;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StorePickupShippingQuoteTest {
    private final StorePickupShippingQuote module = new StorePickupShippingQuote();
    private final MerchantStore store = new MerchantStore();
    private final IntegrationConfiguration configuration = new IntegrationConfiguration();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(module, "productPriceUtils", new ProductPriceUtils());
        Currency currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("USD"));
        store.setCurrency(currency);
        store.setDefaultLanguage(new Language("en"));
        Country country = new Country();
        country.setIsoCode("US");
        store.setCountry(country);
        store.setCurrencyFormatNational(true);
        configuration.setActive(true);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "5.00")
    void pickupIsZeroInTheQuoteAndShippingSummary(String legacyFee) throws Exception {
        if (legacyFee != null) {
            configuration.getIntegrationKeys().put("price", legacyFee);
        }
        module.validateModuleConfiguration(configuration, store);
        ShippingQuote quote = new ShippingQuote();

        addPickupOption(quote);

        ShippingOption pickup = quote.getSelectedShippingOption();
        assertEquals(List.of(pickup), quote.getShippingOptions());
        assertEquals(StorePickupShippingQuote.MODULE_CODE, pickup.getShippingModuleCode());
        assertEquals(BigDecimal.ZERO, pickup.getOptionPrice());
        assertEquals("$0.00", pickup.getOptionPriceText());
        assertEquals(BigDecimal.ZERO, new ShippingServiceImpl().getShippingSummary(store, quote, pickup).getShipping());
    }

    @Test
    void addingPickupPreservesTheSelectedDeliveryQuote() throws Exception {
        ShippingOption delivery = new ShippingOption();
        delivery.setOptionPrice(new BigDecimal("8.00"));
        ShippingQuote quote = new ShippingQuote();
        quote.setShippingOptions(new ArrayList<>(List.of(delivery)));
        quote.setSelectedShippingOption(delivery);

        addPickupOption(quote);

        assertSame(delivery, quote.getSelectedShippingOption());
        assertEquals(new BigDecimal("8.00"), delivery.getOptionPrice());
        assertEquals(BigDecimal.ZERO, quote.getShippingOptions().get(1).getOptionPrice());
    }

    @Test
    void disabledPickupDoesNotAddAQuote() throws Exception {
        configuration.setActive(false);
        ShippingQuote quote = new ShippingQuote();

        addPickupOption(quote);

        assertNull(quote.getSelectedShippingOption());
    }

    @Test
    void savedPickupQuoteUsesZeroWhenReusedAtCheckout() throws Exception {
        ShippingQuoteRepository repository = mock(ShippingQuoteRepository.class);
        ShippingQuoteServiceImpl quotes = new ShippingQuoteServiceImpl(repository);
        ReflectionTestUtils.setField(quotes, "shippingService", mock(ShippingService.class));
        Quote pickup = new Quote();
        pickup.setModule(StorePickupShippingQuote.MODULE_CODE);
        pickup.setPrice(new BigDecimal("5.00"));
        when(repository.getOne(1L)).thenReturn(pickup);
        Quote delivery = new Quote();
        delivery.setModule("ups");
        delivery.setPrice(new BigDecimal("8.00"));
        when(repository.getOne(2L)).thenReturn(delivery);

        assertEquals(BigDecimal.ZERO, quotes.getShippingSummary(1L, store).getShipping());
        assertEquals(new BigDecimal("8.00"), quotes.getShippingSummary(2L, store).getShipping());
    }

    private void addPickupOption(ShippingQuote quote) throws Exception {
        Delivery delivery = new Delivery();
        delivery.setState("PA");
        module.prePostProcessShippingQuotes(quote, List.of(), BigDecimal.TEN, delivery, null,
                store, configuration, null, null, List.of(), Locale.US);
    }
}
