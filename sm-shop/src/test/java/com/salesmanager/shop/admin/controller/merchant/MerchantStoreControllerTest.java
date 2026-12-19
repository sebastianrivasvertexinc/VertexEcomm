package com.salesmanager.shop.admin.controller.merchant;

import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.currency.CurrencyService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

class MerchantStoreControllerTest {

    private final MerchantStoreController controller = new MerchantStoreController();
    private final MerchantStoreService stores = mock(MerchantStoreService.class);
    private final CountryService countries = mock(CountryService.class);
    private final CurrencyService currencies = mock(CurrencyService.class);
    private final LanguageService languages = mock(LanguageService.class);
    private final ZoneService zones = mock(ZoneService.class);
    private final Country uae = country(2, "AE");
    private final Country us = country(1, "US");
    private final Currency dirham = new Currency();
    private final Zone maryland = new Zone();
    private final Language english = new Language();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(controller, "merchantStoreService", stores);
        ReflectionTestUtils.setField(controller, "countryService", countries);
        ReflectionTestUtils.setField(controller, "currencyService", currencies);
        ReflectionTestUtils.setField(controller, "languageService", languages);
        ReflectionTestUtils.setField(controller, "zoneService", zones);

        dirham.setId(2L);
        dirham.setCurrency(java.util.Currency.getInstance("AED"));
        maryland.setCode("MD");
        maryland.setCountry(us);
        english.setId(1);
        english.setCode("en");

        var active = new MerchantStore(1, "DEFAULT", "Default store");
        active.setCountry(us);
        active.setZone(maryland);
        active.setCurrency(new Currency());
        active.setDefaultLanguage(english);
        active.setLanguages(List.of(english));
        request.setAttribute(Constants.ADMIN_STORE, active);
        request.setAttribute(Constants.LANGUAGE, english);
        request.setAttribute("MENUMAP", Map.of());

        when(countries.getByCode("AE")).thenReturn(uae);
        when(countries.getCountries(english)).thenReturn(List.of(us, uae));
        when(currencies.getById(dirham.getId())).thenReturn(dirham);
        when(currencies.list()).thenReturn(List.of());
        when(languages.getLanguagesMap()).thenReturn(Map.of("en", english));
        when(languages.getById(english.getId())).thenReturn(english);
        when(zones.getByCode("MD")).thenReturn(maryland);
    }

    @Test
    void createPageRequiresItsOwnCountryRegionAndCurrency() throws Exception {
        var model = new ExtendedModelMap();

        controller.displayMerchantStoreCreate(model, request, response, Locale.ENGLISH);

        var store = (MerchantStore) model.getAttribute("store");
        assertNull(store.getCountry());
        assertNull(store.getZone());
        assertNull(store.getCurrency());
        assertSame(english, store.getDefaultLanguage());
    }

    @Test
    void savesTheSelectedCountryCurrencyAndManuallyEnteredEmirate() throws Exception {
        var submitted = uaeStore();
        var result = save(submitted);

        assertFalse(result.hasErrors());
        assertSame(uae, submitted.getCountry());
        assertSame(dirham, submitted.getCurrency());
        assertEquals("Abu Dhabi", submitted.getStorestateprovince());
        assertNull(submitted.getZone());
        verify(stores).saveOrUpdate(submitted);
    }

    @Test
    void rejectsARegionFromTheActiveStoresCountry() throws Exception {
        var submitted = uaeStore();
        submitted.setZone(maryland);

        var result = save(submitted);

        assertTrue(result.hasFieldErrors("zone.code"));
        verify(stores, never()).saveOrUpdate(submitted);
    }

    @Test
    void rejectsMissingCountryAndCurrencyWithoutUsingTheActiveStoresDefaults() throws Exception {
        var submitted = uaeStore();
        submitted.setCountry(null);
        submitted.setCurrency(null);

        var result = save(submitted);

        assertTrue(result.hasFieldErrors("country.isoCode"));
        assertTrue(result.hasFieldErrors("currency.id"));
        verify(stores, never()).saveOrUpdate(submitted);
    }

    private MerchantStore uaeStore() {
        var submitted = new MerchantStore(null, "UAE_TEST", "UAE test store");
        submitted.setCountry(country(null, "AE"));
        submitted.setCurrency(new Currency());
        submitted.getCurrency().setId(dirham.getId());
        submitted.setStorecity("Abu Dhabi");
        submitted.setStorestateprovince("Abu Dhabi");
        submitted.setLanguages(List.of(english));
        submitted.setDefaultLanguage(english);
        return submitted;
    }

    private BeanPropertyBindingResult save(MerchantStore store) throws Exception {
        var result = new BeanPropertyBindingResult(store, "store");
        controller.saveMerchantStore(store, result, new ExtendedModelMap(), request, response, Locale.ENGLISH);
        return result;
    }

    private static Country country(Integer id, String code) {
        var country = new Country();
        country.setId(id);
        country.setIsoCode(code);
        return country;
    }
}
