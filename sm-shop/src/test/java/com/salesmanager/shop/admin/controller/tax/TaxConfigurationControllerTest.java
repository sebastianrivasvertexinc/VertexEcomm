package com.salesmanager.shop.admin.controller.tax;

import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaxConfigurationControllerTest {
    private final MerchantStore store = new MerchantStore();
    private final TaxService taxService = mock(TaxService.class);
    private final TaxConfigurationController controller = new TaxConfigurationController();
    private final TaxConfiguration submitted = configuration();

    @BeforeEach
    void setUp() throws Exception {
        TaxConfiguration previous = configuration();
        previous.setTaxCalcClientSecret("fixture-calculation");
        previous.setTaxEinvClientSecret("fixture-invoicing");
        previous.setTaxamoAuthToken("fixture-taxamo");
        previous.setSmartCategorizationClientSecret("fixture-categorization");
        previous.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/tax-config-api/config/v2");
        previous.setOseriesClientId("configuration");
        previous.setOseriesClientSecret("fixture-configuration");
        when(taxService.getTaxConfiguration(store)).thenReturn(previous);
        ReflectionTestUtils.setField(controller, "taxService", taxService);
    }

    @Test
    void retainsSavedCredentialsForUnchangedConnections() throws Exception {
        save();
        assertEquals("fixture-calculation", submitted.getTaxCalcClientSecret());
        assertEquals("fixture-invoicing", submitted.getTaxEinvClientSecret());
        assertEquals("fixture-taxamo", submitted.getTaxamoAuthToken());
        assertEquals("fixture-categorization", submitted.getSmartCategorizationClientSecret());
    }

    @Test
    void savesReplacementsAndKeepsCredentialsScopedToTheirConnections() throws Exception {
        submitted.setTaxCalcClientId("calculation-new");
        submitted.setTaxEinvClientSecret("fixture-invoicing-new");
        submitted.setTaxamoValidationURL("https://new-taxamo.example.test");
        save();
        assertEquals("", submitted.getTaxCalcClientSecret());
        assertEquals("fixture-invoicing-new", submitted.getTaxEinvClientSecret());
        assertEquals("", submitted.getTaxamoAuthToken());
        assertEquals("fixture-categorization", submitted.getSmartCategorizationClientSecret());
    }

    @Test
    void retainsTheConfigurationSecretWhenTheSameSiteIsEnteredAsABareHost() throws Exception {
        submitted.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/");
        submitted.setOseriesClientId("configuration");
        save();
        assertEquals("fixture-configuration", submitted.getOseriesClientSecret());
    }

    private void save() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, store);
        request.setAttribute("MENUMAP", Map.of());
        controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                new ExtendedModelMap(), request, Locale.ENGLISH);
        verify(taxService).saveTaxConfiguration(submitted, store);
    }

    private static TaxConfiguration configuration() {
        TaxConfiguration configuration = new TaxConfiguration();
        configuration.setTaxAuthURL("https://oauth.example.test");
        configuration.setTaxCalcClientId("calculation");
        configuration.setTaxEinvClientId("invoicing");
        configuration.setTaxamoValidationURL("https://taxamo.example.test");
        configuration.setSmartCategorizationClientId("categorization");
        configuration.setTaxCalcClientSecret("");
        configuration.setTaxEinvClientSecret("");
        configuration.setTaxamoAuthToken("");
        return configuration;
    }
}
