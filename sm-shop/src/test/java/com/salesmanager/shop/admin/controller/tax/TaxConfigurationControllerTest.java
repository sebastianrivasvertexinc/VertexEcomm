package com.salesmanager.shop.admin.controller.tax;

import com.salesmanager.core.business.services.tax.CroatiaSandboxStatus;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TaxConfigurationControllerTest {
    private final MerchantStore store = new MerchantStore();
    private final TaxService taxService = mock(TaxService.class);
    private final MerchantStoreService merchantStores = mock(MerchantStoreService.class);
    private final VertexFranceSandbox sandbox = mock(VertexFranceSandbox.class);
    private final OrderService orders = mock(OrderService.class);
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
        ReflectionTestUtils.setField(controller, "merchantStoreService", merchantStores);
        ReflectionTestUtils.setField(controller, "franceSandbox", sandbox);
        ReflectionTestUtils.setField(controller, "orderService", orders);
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
    void linksAnExistingGermanSampleFromTheSameOrigin() throws Exception {
        store.setId(1);
        Country germany = new Country();
        germany.setIsoCode("DE");
        store.setCountry(germany);
        var request = new MockHttpServletRequest("POST", "/admin/tax/taxconfiguration/germany-sandbox/link-order.html");
        request.setAttribute(Constants.ADMIN_STORE, store);
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.GERMANY_B2G, UUID.randomUUID());
        var link = new TaxConfigurationController.GermanSandboxLink(12L, reference.messageId(), reference.route());

        request.addHeader("Origin", "https://other.example.test");
        assertEquals(403, controller.linkGermanSandboxOrder(link, request).getStatusCode().value());
        verifyNoInteractions(sandbox, orders);

        request.removeHeader("Origin");
        request.addHeader("Origin", "http://localhost");
        var sample = new VertexFranceSandbox.GermanSample(reference, "DE-DE_TEST-123",
                VertexFranceSandbox.MessageStatus.TRANSMITTED);
        when(sandbox.verifyGermanSample(reference)).thenReturn(sample);
        when(orders.linkGermanSandboxInvoice(12L, store, sample)).thenReturn(true);
        assertEquals(200, controller.linkGermanSandboxOrder(link, request).getStatusCode().value());
        verify(orders).linkGermanSandboxInvoice(12L, store, sample);
    }

    @Test
    void linksTheBelgianSampleOnlyUnderTheSelectedBelgianStore() throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode("BE");
        store.setCountry(country);
        var request = new MockHttpServletRequest("POST", "/admin/tax/taxconfiguration/belgium-sandbox/link-order.html");
        request.setAttribute(Constants.ADMIN_STORE, store);
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.BELGIUM_B2G, UUID.randomUUID());
        var link = new TaxConfigurationController.BelgianSandboxLink(12L, reference.messageId(), reference.route());
        request.addHeader("Origin", "https://other.example.test");
        assertEquals(403, controller.linkBelgianSandboxOrder(link, request).getStatusCode().value());
        verifyNoInteractions(sandbox, orders);

        request.removeHeader("Origin");
        request.addHeader("Origin", "http://localhost");
        var sample = new VertexFranceSandbox.BelgianSample(reference, "BE-BE_TEST-123", "BE-SYNTHETIC-PUBLIC-PO-123",
                "", "9925", "test-recipient", VertexFranceSandbox.MessageStatus.TRANSMITTED);
        when(sandbox.verifyBelgianSample(reference)).thenReturn(sample);
        when(orders.linkBelgianSandboxInvoice(12L, store, sample)).thenReturn(true);
        assertEquals(200, controller.linkBelgianSandboxOrder(link, request).getStatusCode().value());
        verify(orders).linkBelgianSandboxInvoice(12L, store, sample);
    }

    @Test
    void linksTheSlovakSampleSentFromTheSelectedStoreAndRecordsLaterStatus() throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode("SK");
        store.setCountry(country);
        var request = saveRequest();
        request.addHeader("Origin", "http://localhost");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        assertEquals("SK", model.get("activeEinvoicingCountry"));
        assertEquals(VertexFranceSandbox.DEFAULT_PROFILE, model.get("storeSandboxProfile"));
        String token = (String) model.get("storeSandboxToken");
        var route = SandboxInvoiceReference.Route.SLOVAKIA_B2B;
        var reference = new SandboxInvoiceReference(route, UUID.randomUUID());
        var link = new TaxConfigurationController.SlovakSandboxLink(12L, reference.messageId(), route);
        assertEquals(400, controller.linkSlovakSandboxOrder(link, token, request).getStatusCode().value());
        verifyNoInteractions(sandbox, orders);

        var configuration = taxService.getTaxConfiguration(store);
        var endpoints = new VertexFranceSandbox.SlovakEndpoints("0245:2022749619", "0245:2020001005");
        when(sandbox.submitStoreSample(route, store, configuration, null, "SK2022749619")).thenReturn(new VertexFranceSandbox.StoreSubmission(
                new VertexFranceSandbox.Submission(reference.messageId(), "fixture"), "123", "sender", endpoints));
        var sent = controller.submitStoreSandbox(route, null, "SK2022749619", null, null, token, request);
        assertEquals(200, sent.getStatusCode().value());
        assertEquals(endpoints.seller(), sent.getBody().get("sellerPeppolEndpoint"));
        assertEquals(endpoints.buyer(), sent.getBody().get("buyerPeppolEndpoint"));
        var sample = new VertexFranceSandbox.SlovakSample(reference, "SK-SK_TEST-123", "2020001005",
                VertexFranceSandbox.MessageStatus.PROCESSING);
        when(sandbox.verifySlovakSample(reference, configuration)).thenReturn(sample);
        when(orders.linkSlovakSandboxInvoice(12L, store, sample)).thenReturn(true);
        assertEquals(200, controller.linkSlovakSandboxOrder(link, token, request).getStatusCode().value());

        var reopened = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(reopened, request);
        assertEquals(endpoints, reopened.get("storeSandboxSlovakEndpoints"));

        when(sandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);
        assertEquals(200, controller.storeSandboxStatus(route, reference.messageId(), token, request).getStatusCode().value());
        verify(orders).recordSandboxStatus(12L, store, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
    }

    @Test
    void savesReplacementsAndKeepsCredentialsScopedToTheirConnections() throws Exception {
        submitted.setTaxCalcClientId("calculation-new");
        submitted.setTaxamoValidationURL("https://new-taxamo.example.test");
        save();
        assertEquals("", submitted.getTaxCalcClientSecret());
        assertEquals("fixture-invoicing", submitted.getTaxEinvClientSecret());
        assertEquals("", submitted.getTaxamoAuthToken());
        assertEquals("fixture-categorization", submitted.getSmartCategorizationClientSecret());
    }

    @Test
    void savingTaxConfigurationPreservesCountryInvoicingSettings() throws Exception {
        TaxConfiguration previous = taxService.getTaxConfiguration(store);
        previous.setFranceB2bPreview(true);
        previous.setGermanyInvoiceSender("GERMANY");
        previous.getGermanySandboxB2g().setPeppolEndpoint("test-endpoint");
        previous.setSlovakiaSandboxBuyerDic("2020001005");

        save();

        assertTrue(submitted.isFranceB2bPreview());
        assertEquals("GERMANY", submitted.getGermanyInvoiceSender());
        assertEquals("test-endpoint", submitted.getGermanySandboxB2g().getPeppolEndpoint());
        assertEquals("2020001005", submitted.getSlovakiaSandboxBuyerDic());
    }

    @Test
    void changingSharedAuthenticationUrlClearsTheOldEinvoicingSecret() throws Exception {
        submitted.setTaxAuthURL("https://another-oauth.example.test");
        save();
        assertEquals("", submitted.getTaxEinvClientSecret());
    }

    @Test
    void retainsTheConfigurationSecretWhenTheSameSiteIsEnteredAsABareHost() throws Exception {
        submitted.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/");
        submitted.setOseriesClientId("configuration");
        save();
        assertEquals("fixture-configuration", submitted.getOseriesClientSecret());
    }

    private void save() throws Exception {
        save(new BeanPropertyBindingResult(submitted, "taxConfiguration"));
        verify(taxService).saveTaxConfiguration(submitted, store);
    }

    @Test
    void savesAnExistingStoreAsAnAddressSource() throws Exception {
        when(merchantStores.findAllStoreNames()).thenReturn(List.of(new MerchantStore(1, "FR", "France Store")));
        submitted.setShippingPreset(TaxConfiguration.ShippingPreset.HQ);
        submitted.setAdministrativeOriginSource(TaxConfiguration.AddressSource.forStore("FR"));
        var redirect = new RedirectAttributesModelMap();
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        String view = controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                new ExtendedModelMap(), request, Locale.ENGLISH, redirect);
        verify(taxService).saveTaxConfiguration(submitted, store);
        assertEquals("redirect:/admin/tax/taxconfiguration/edit.html#tax-address-routing", view);
        assertEquals(true, redirect.getFlashAttributes().get("addressMapSaved"));
    }

    @Test
    void rejectsAnUnavailableStoreAddressSource() throws Exception {
        submitted.setShippingPreset(TaxConfiguration.ShippingPreset.HQ);
        submitted.setAdministrativeOriginSource(TaxConfiguration.AddressSource.forStore("UNAVAILABLE"));
        var errors = new BeanPropertyBindingResult(submitted, "taxConfiguration");
        var model = new ExtendedModelMap();
        controller.saveTaxConfiguration(submitted, errors, model, saveRequest(), Locale.ENGLISH, new RedirectAttributesModelMap());
        assertTrue(errors.hasFieldErrors("administrativeOriginSource"));
        assertEquals(taxService.getTaxConfiguration(store), model.getAttribute("savedAddressRouting"));
        verify(taxService, never()).saveTaxConfiguration(submitted, store);
    }

    @Test
    void savesGermanSandboxSettingsForBothRoutesWithTheStoreCredentials() throws Exception {
        submitted.getGermanySandboxB2b().setSenderId("test-business-sender");
        submitted.getGermanySandboxB2b().setPeppolScheme("9930");
        submitted.getGermanySandboxB2b().setPeppolEndpoint("DE123456789");
        submitted.getGermanySandboxB2g().setSenderId("test-government-sender");
        submitted.getGermanySandboxB2g().setPeppolScheme("0204");
        submitted.getGermanySandboxB2g().setPeppolEndpoint("99-112345-73");
        submitted.setGermanySandboxLeitwegId("99-112345-73");

        TaxConfiguration previous = taxService.getTaxConfiguration(store);
        previous.setGermanyInvoiceSender("saved-domestic-sender");
        previous.setShippingPreset(TaxConfiguration.ShippingPreset.HQ);
        submitted.setTaxCalcClientId("outside-the-invoicing-form");
        TaxConfiguration saved = saveEinvoicing();

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        TaxConfiguration restored = mapper.readValue(saved.toJSONString(), TaxConfiguration.class);
        assertEquals("test-business-sender", restored.getGermanySandboxB2b().getSenderId());
        assertEquals("9930", restored.getGermanySandboxB2b().getPeppolScheme());
        assertEquals("DE123456789", restored.getGermanySandboxB2b().getPeppolEndpoint());
        assertEquals("test-government-sender", restored.getGermanySandboxB2g().getSenderId());
        assertEquals("0204", restored.getGermanySandboxB2g().getPeppolScheme());
        assertEquals("99-112345-73", restored.getGermanySandboxB2g().getPeppolEndpoint());
        assertEquals("99-112345-73", restored.getGermanySandboxLeitwegId());
        assertEquals("fixture-invoicing", restored.getTaxEinvClientSecret());
        assertEquals("saved-domestic-sender", restored.getGermanyInvoiceSender());
        assertEquals("calculation", restored.getTaxCalcClientId());
        assertEquals("fixture-calculation", restored.getTaxCalcClientSecret());
        assertEquals(TaxConfiguration.ShippingPreset.HQ, restored.getShippingPreset());
        verifyNoInteractions(sandbox);
    }

    @Test
    void savesFranceB2bPreviewFromEinvoicingConfiguration() throws Exception {
        Country france = new Country();
        france.setIsoCode("FR");
        store.setCountry(france);
        submitted.setFranceB2bPreview(true);

        submitted.setTaxEinvClientSecret("replacement");
        TaxConfiguration saved = saveEinvoicing();
        assertTrue(saved.isFranceB2bPreview());
        assertEquals("replacement", saved.getTaxEinvClientSecret());
    }

    @Test
    void savesTheCroatiaCheckoutSandboxAndItsProductClassificationsForTheSelectedStore() throws Exception {
        var country = new Country();
        country.setIsoCode("HR");
        store.setCountry(country);
        store.setVatNumber("HR82101375789");
        submitted.setCroatiaCheckoutSandbox(true);
        submitted.setCroatiaCheckoutKpd("SUPPORT=62.90.90\nSHIPPING=53.20.19");

        var configuration = saveEinvoicing();
        assertTrue(configuration.isCroatiaCheckoutSandbox());
        assertEquals(submitted.getCroatiaCheckoutKpd(), configuration.getCroatiaCheckoutKpd());
    }

    @Test
    void listsTheUnitedStatesFirstAndSortsTheRemainingCountryTabsByName() throws Exception {
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, saveRequest());

        var tabs = (List<?>) model.getAttribute("einvoicingCountryTabs");
        assertEquals(List.of("United States", "Belgium", "Croatia", "France", "Germany", "Poland", "Slovakia"),
                tabs.stream().map(TaxConfigurationController.EinvoicingCountryTab.class::cast)
                        .map(TaxConfigurationController.EinvoicingCountryTab::label).toList());
    }

    @ParameterizedTest
    @CsvSource({"DE, DE", "FR, FR", "BE, BE", "HR, HR", "PL, PL", "SK, SK", "US, US", "IE, DE"})
    void defaultsToTheStoreCountryWhenSupported(String countryCode, String activeTab) throws Exception {
        Country country = new Country();
        country.setIsoCode(countryCode);
        store.setCountry(country);
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, saveRequest());

        assertEquals(activeTab, model.getAttribute("activeEinvoicingCountry"));
    }

    @ParameterizedTest
    @CsvSource({"FR", "HR", "US"})
    void keepsTheSelectedTabAfterSaving(String country) throws Exception {
        var request = saveRequest();
        request.setParameter("countryTab", country);
        var redirect = new RedirectAttributesModelMap();

        controller.saveEinvoicingConfiguration(submitted, new BeanPropertyBindingResult(submitted, "einvoicingConfiguration"),
                new ExtendedModelMap(), request, redirect);

        assertEquals(country, redirect.getFlashAttributes().get("activeEinvoicingCountry"));
    }

    @Test
    void exposesTheSavedUsEINSeparatelyFromEuropeanVat() throws Exception {
        Country us = new Country();
        us.setIsoCode("US");
        store.setCountry(us);
        store.setVatNumber("12-3456789");
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, saveRequest());

        assertEquals(store, model.getAttribute("einvoicingStore"));
        assertEquals(List.of(), model.getAttribute("germanVatStores"));
        assertEquals(List.of(), model.getAttribute("frenchVatStores"));
    }

    @Test
    void showsSavedVatFromMatchingStoresOnTheirCountryTabsForSuperadmins() throws Exception {
        Country us = new Country();
        us.setIsoCode("US");
        store.setCountry(us);
        Country germany = new Country();
        germany.setIsoCode("DE");
        Country france = new Country();
        france.setIsoCode("FR");
        MerchantStore germanStore = new MerchantStore(2, "DE", "Germany Store");
        germanStore.setCountry(germany);
        germanStore.setVatNumber("DE123456789");
        MerchantStore frenchStore = new MerchantStore(3, "FR", "France Store");
        frenchStore.setCountry(france);
        frenchStore.setVatNumber("FR37200000008");
        store.setStorename("Vertex HQ");
        when(merchantStores.list()).thenReturn(List.of(store, germanStore, frenchStore));
        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, request);

        assertEquals(List.of(germanStore), model.getAttribute("germanVatStores"));
        assertEquals(List.of(frenchStore), model.getAttribute("frenchVatStores"));
    }

    @Test
    void countrySelectorOpensTheBelgianStoreAndKeepsOtherBelgianStoresAvailable() throws Exception {
        store.setId(1);
        store.setStorename("Vertex HQ");
        var us = new Country();
        us.setIsoCode("US");
        store.setCountry(us);
        var belgium = new Country();
        belgium.setIsoCode("BE");
        var brussels = new MerchantStore(2, "BE_TEST", "Brussels Store");
        brussels.setCountry(belgium);
        var ghent = new MerchantStore(3, "BE_GHENT", "Ghent Store");
        ghent.setCountry(belgium);
        when(merchantStores.list()).thenReturn(List.of(store, ghent, brussels));
        when(merchantStores.getById(2)).thenReturn(brussels);

        var request = saveRequest();
        request.setParameter("countryTab", "BE");
        var restricted = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(restricted, request);
        assertEquals("BE", restricted.getAttribute("activeEinvoicingCountry"));
        assertEquals(List.of(), ((Map<?, ?>) restricted.getAttribute("einvoicingCountryStores")).get("BE"));

        request.addUserRole("SUPERADMIN");
        request.setParameter("storeId", "2");
        var selected = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(selected, request);
        assertEquals("BE", selected.getAttribute("activeEinvoicingCountry"));
        assertEquals(brussels, selected.getAttribute("einvoicingStore"));
        assertEquals(List.of(brussels, ghent), ((Map<?, ?>) selected.getAttribute("einvoicingCountryStores")).get("BE"));
        assertEquals(List.of(brussels), selected.getAttribute("belgianVatStores"));
    }

    @Test
    void slovakiaSandboxUsesAnOpenedSlovakStore() throws Exception {
        store.setId(1);
        store.setStorename("Vertex HQ");
        var slovakia = new Country();
        slovakia.setIsoCode("SK");
        var bratislava = new MerchantStore(2, "SK_TEST", "Bratislava Store");
        bratislava.setCountry(slovakia);

        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        request.setParameter("countryTab", "SK");
        when(merchantStores.list()).thenReturn(List.of(store), List.of(store, bratislava));
        when(merchantStores.getById(2)).thenReturn(bratislava);

        var withoutSlovakStore = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(withoutSlovakStore, request);
        assertEquals(List.of(), ((Map<?, ?>) withoutSlovakStore.getAttribute("einvoicingCountryStores")).get("SK"));

        request.setParameter("storeId", "2");
        var selected = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(selected, request);
        assertEquals("SK", selected.getAttribute("activeEinvoicingCountry"));
        assertEquals(bratislava, selected.getAttribute("einvoicingStore"));
        assertEquals(List.of(bratislava), ((Map<?, ?>) selected.getAttribute("einvoicingCountryStores")).get("SK"));
        assertEquals(List.of(SandboxInvoiceReference.Route.SLOVAKIA_B2B), selected.getAttribute("storeSandboxRoutes"));
    }

    @Test
    void opensTheTabContainingAValidationError() throws Exception {
        Country germany = new Country();
        germany.setIsoCode("DE");
        store.setCountry(germany);
        submitted.setGermanyInvoicePreview(true);
        var request = saveRequest();
        request.setParameter("countryTab", "FR");
        var model = new ExtendedModelMap();

        String view = controller.saveEinvoicingConfiguration(submitted,
                new BeanPropertyBindingResult(submitted, "einvoicingConfiguration"), model, request, new RedirectAttributesModelMap());

        assertEquals("admin-e-invoicing", view);
        assertEquals("DE", model.getAttribute("activeEinvoicingCountry"));
    }

    @Test
    void savesHeadquartersSettingsWithoutEnablingFrenchPreviewsForHeadquarters() throws Exception {
        Country us = new Country();
        us.setIsoCode("US");
        store.setCountry(us);
        submitted.setFranceB2bPreview(true);

        assertFalse(saveEinvoicing().isFranceB2bPreview());
    }

    @Test
    void superadminCanEnablePreviewsForFranceWithoutSwitchingTheActiveStore() throws Exception {
        store.setId(1);
        Country france = new Country();
        france.setIsoCode("FR");
        MerchantStore frenchStore = new MerchantStore(2, "FR", "France Store");
        frenchStore.setCountry(france);
        frenchStore.setVatNumber("FR37200000008");
        TaxConfiguration frenchConfiguration = configuration();
        when(merchantStores.getById(2)).thenReturn(frenchStore);
        when(merchantStores.list()).thenReturn(List.of(store, frenchStore));
        store.setStorename("Vertex HQ");
        when(taxService.getTaxConfiguration(frenchStore)).thenReturn(frenchConfiguration);

        var request = saveRequest();
        request.setParameter("storeId", "2");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.displayEinvoicingConfiguration(new ExtendedModelMap(), request));
        request.addUserRole("SUPERADMIN");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        assertEquals(frenchStore, model.getAttribute("einvoicingStore"));
        assertEquals("FR", model.getAttribute("activeEinvoicingCountry"));
        assertEquals(List.of(frenchStore), model.getAttribute("frenchVatStores"));
        submitted.setFranceB2bPreview(true);
        var redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/admin/tax/e-invoicing/edit.html",
                controller.saveEinvoicingConfiguration(submitted, new BeanPropertyBindingResult(submitted, "einvoicingConfiguration"),
                        new ExtendedModelMap(), request, redirect));
        verify(taxService).saveTaxConfiguration(frenchConfiguration, frenchStore);
        verify(taxService, never()).saveTaxConfiguration(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(store));
        assertTrue(frenchConfiguration.isFranceB2bPreview());
        assertEquals("2", redirect.getAttribute("storeId"));
    }

    @Test
    void onlyChecksSandboxMessagesSentFromTheCurrentStoreAndSession() throws Exception {
        store.setId(1);
        var request = saveRequest();
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        assertEquals("Vertex Inc - End2End", model.getAttribute("storeSandboxProfile"));
        UUID messageId = UUID.randomUUID();
        when(sandbox.submitSampleWithReceipt(null))
                .thenReturn(new VertexFranceSandbox.Submission(messageId, "Redacted VRBL submission"));
        when(sandbox.messageStatus(messageId)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);

        assertEquals(403, controller.submitFranceSandbox("TEST-SENDER", "forged", request).getStatusCode().value());
        assertEquals(404, controller.franceSandboxStatus(token, request).getStatusCode().value());
        verifyNoInteractions(sandbox);
        assertEquals(messageId.toString(), controller.submitFranceSandbox(null, token, request).getBody().get("messageId"));
        assertEquals("Transmitted", controller.franceSandboxStatus(token, request).getBody().get("message"));
        assertEquals(404, controller.linkFranceSandboxOrder(10L, UUID.randomUUID(), token, request).getStatusCode().value());
        verifyNoInteractions(orders);
        when(orders.linkFranceSandboxInvoice(10L, store, messageId, "Redacted VRBL submission")).thenReturn(true);
        assertEquals(200, controller.linkFranceSandboxOrder(10L, messageId, token, request).getStatusCode().value());
        assertEquals("Transmitted", controller.franceSandboxStatus(token, request).getBody().get("message"));
        verify(orders).recordFranceSandboxStatus(10L, store, messageId, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        assertEquals(409, controller.linkFranceSandboxOrder(11L, messageId, token, request).getStatusCode().value());
        verify(orders, never()).linkFranceSandboxInvoice(11L, store, messageId, "Redacted VRBL submission");

        var differentStore = new MerchantStore(2, "FR2", "Test store 2");
        request.setAttribute(Constants.ADMIN_STORE, differentStore);
        assertEquals(404, controller.franceSandboxStatus(token, request).getStatusCode().value());
    }

    @Test
    void sharedSandboxUsesTheSelectedStoreAndChecksOnlyItsSubmittedRoute() throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode("BE");
        store.setCountry(country);
        var request = saveRequest();
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        var route = SandboxInvoiceReference.Route.BELGIUM_B2G;
        var messageId = UUID.randomUUID();
        var reference = new SandboxInvoiceReference(route, messageId);
        var receipt = new VertexFranceSandbox.Submission(messageId, "Redacted VRBL");
        when(sandbox.submitStoreSample(route, store, taxService.getTaxConfiguration(store), null, "BE0999000327"))
                .thenReturn(new VertexFranceSandbox.StoreSubmission(receipt, "BE-SYNTHETIC-PUBLIC-PO-1", "test-sender"));
        when(sandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);

        request.addHeader("Origin", "https://other.example.test");
        assertEquals(403, controller.submitStoreSandbox(route, null, null, null, null, token, request).getStatusCode().value());
        request.removeHeader("Origin");
        request.addHeader("Origin", "http://localhost");
        assertEquals(403, controller.submitStoreSandbox(SandboxInvoiceReference.Route.GERMANY_B2G, null, null, null, null, token, request)
                .getStatusCode().value());
        verifyNoInteractions(sandbox);

        var submission = controller.submitStoreSandbox(route, "ignored-for-belgium", "BE0999000327", null, null, token, request);
        assertEquals(messageId.toString(), submission.getBody().get("messageId"));
        assertEquals("BE-SYNTHETIC-PUBLIC-PO-1", submission.getBody().get("buyerReference"));
        assertEquals(404, controller.storeSandboxStatus(SandboxInvoiceReference.Route.BELGIUM_B2B, messageId, token, request)
                .getStatusCode().value());
        assertEquals("transmitted", controller.storeSandboxStatus(route, messageId, token, request).getBody().get("state"));
    }

    @Test
    void sendsOnlyOnePaymentInTheCurrentCroatiaSessionAndChecksItSeparately() throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode("HR");
        store.setCountry(country);
        var request = saveRequest();
        request.addHeader("Origin", "http://localhost");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        var invoiceId = UUID.randomUUID();
        var paymentId = UUID.randomUUID();
        var invoice = new VertexFranceSandbox.Submission(invoiceId, "Redacted invoice");
        when(sandbox.submitStoreSample(SandboxInvoiceReference.Route.CROATIA_B2B, store, taxService.getTaxConfiguration(store),
                null, null, "65782857021")).thenReturn(new VertexFranceSandbox.StoreSubmission(invoice, "1/TEST/1", "test-sender"));
        when(sandbox.submitCroatiaPayment(invoiceId)).thenReturn(new VertexFranceSandbox.Submission(paymentId, "Redacted report"));
        when(sandbox.croatiaPaymentStatus(invoiceId, paymentId, false)).thenReturn(new VertexFranceSandbox.CroatiaPaymentStatus(
                "Temporary processing error", "No payment e-report acknowledgement returned", "test-reference", "",
                "Vertex has not released the report documents (HTTP 409).", false));

        assertEquals(403, controller.submitCroatiaSandboxPayment(invoiceId, token, request).getStatusCode().value());
        controller.submitStoreSandbox(SandboxInvoiceReference.Route.CROATIA_B2B, null, null, null, "65782857021", token, request);
        assertEquals(paymentId.toString(), controller.submitCroatiaSandboxPayment(invoiceId, token, request).getBody().get("paymentMessageId"));
        assertEquals(paymentId.toString(), controller.submitCroatiaSandboxPayment(invoiceId, token, request).getBody().get("paymentMessageId"));
        verify(sandbox).submitCroatiaPayment(invoiceId);
        assertEquals(403, controller.croatiaSandboxPaymentStatus(invoiceId, UUID.randomUUID(), token, request).getStatusCode().value());
        var status = controller.croatiaSandboxPaymentStatus(invoiceId, paymentId, token, request).getBody();
        assertEquals("test-reference", status.get("reportingId"));
        assertEquals("No payment e-report acknowledgement returned", status.get("acknowledgement"));
        assertEquals("Vertex has not released the report documents (HTTP 409).", status.get("diagnostic"));
        assertEquals("false", status.get("terminal"));
    }

    @Test
    void historicalCroatiaPaymentLookupRequiresSuperadminAndVerifiesTheInvoiceLink() throws Exception {
        store.setId(1);
        var request = saveRequest();
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        var invoiceId = UUID.randomUUID();
        var paymentId = UUID.randomUUID();
        assertEquals(403, controller.croatiaSandboxPaymentStatus(invoiceId, paymentId, token, request).getStatusCode().value());
        request.addUserRole("SUPERADMIN");
        when(sandbox.croatiaPaymentStatus(invoiceId, paymentId, true)).thenReturn(new VertexFranceSandbox.CroatiaPaymentStatus(
                "Transmitted", "Payment e-report accepted by Croatian Tax Administration", "test-reference", "test-request", "", true));
        assertEquals("test-request", controller.croatiaSandboxPaymentStatus(invoiceId, paymentId, token, request).getBody().get("requestId"));
        verify(sandbox).croatiaPaymentStatus(invoiceId, paymentId, true);
    }

    @Test
    void croatianSandboxSubmitsBuyerOibAndReturnsIndependentStatuses() throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode("HR");
        store.setCountry(country);
        var request = saveRequest();
        request.addHeader("Origin", "http://localhost");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        var route = SandboxInvoiceReference.Route.CROATIA_B2B;
        var messageId = UUID.randomUUID();
        var receipt = new VertexFranceSandbox.Submission(messageId, "Redacted VRBL");
        when(sandbox.submitStoreSample(route, store, taxService.getTaxConfiguration(store), null, null, "65782857021"))
                .thenReturn(new VertexFranceSandbox.StoreSubmission(receipt, "1/TEST/1", "test-sender"));
        when(sandbox.croatiaStatus(messageId)).thenReturn(new CroatiaSandboxStatus(
                VertexFranceSandbox.MessageStatus.TRANSMITTED, "Buyer access point acknowledged receipt (AS4)",
                "Accepted by Croatian Tax Administration", "No e-reporting acknowledgement returned", "", true));

        assertEquals(List.of(route), model.getAttribute("storeSandboxRoutes"));
        assertEquals(messageId.toString(), controller.submitStoreSandbox(route, null, null, null, "65782857021", token, request)
                .getBody().get("messageId"));
        var statuses = controller.storeSandboxStatus(route, messageId, token, request).getBody();
        assertEquals("Buyer access point acknowledged receipt (AS4)", statuses.get("buyerDelivery"));
        assertEquals("Accepted by Croatian Tax Administration", statuses.get("fiscalisation"));
        assertEquals("No e-reporting acknowledgement returned", statuses.get("eReporting"));
    }

    private void save(BeanPropertyBindingResult errors) throws Exception {
        controller.saveTaxConfiguration(submitted, errors, new ExtendedModelMap(), saveRequest(), Locale.ENGLISH,
                new RedirectAttributesModelMap());
    }

    private TaxConfiguration saveEinvoicing() throws Exception {
        TaxConfiguration configuration = taxService.getTaxConfiguration(store);
        var redirect = new RedirectAttributesModelMap();
        String view = controller.saveEinvoicingConfiguration(submitted,
                new BeanPropertyBindingResult(submitted, "einvoicingConfiguration"),
                new ExtendedModelMap(), saveRequest(), redirect);
        assertEquals("redirect:/admin/tax/e-invoicing/edit.html", view);
        verify(taxService).saveTaxConfiguration(configuration, store);
        return configuration;
    }

    private MockHttpServletRequest saveRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, store);
        request.setAttribute("MENUMAP", Map.of());
        return request;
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
