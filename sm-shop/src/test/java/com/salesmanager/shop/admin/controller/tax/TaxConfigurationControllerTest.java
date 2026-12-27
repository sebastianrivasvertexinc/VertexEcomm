package com.salesmanager.shop.admin.controller.tax;

import com.fasterxml.jackson.databind.node.MissingNode;
import com.salesmanager.core.business.services.tax.CroatiaSandboxStatus;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SuccessfulSandboxFields;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.admin.controller.products.VertexProductCategorization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class TaxConfigurationControllerTest {
    private final MerchantStore store = new MerchantStore();
    private final TaxService taxService = mock(TaxService.class);
    private final MerchantStoreService merchantStores = mock(MerchantStoreService.class);
    private final VertexFranceSandbox sandbox = mock(VertexFranceSandbox.class);
    private final OrderService orders = mock(OrderService.class);
    private final TaxConfigurationController controller = new TaxConfigurationController();
    private final TaxConfiguration submitted = configuration();

    @Test
    void dutchFillUsesTransmittedSellerWithoutCopyingBuyerOrSampleOptions() throws Exception {
        store.setId(505);
        var country = new Country();
        country.setIsoCode("NL");
        store.setCountry(country);
        var saved = taxService.getTaxConfiguration(store);
        saved.setPeppolCheckoutSellerScheme("9944");
        saved.setPeppolCheckoutSellerEndpoint("NL856611190B01");
        var request = saveRequest();
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        var defaults = (Map<?, ?>) model.getAttribute("einvoicingTestFields");
        assertEquals("9930", defaults.get("peppolCheckoutSellerScheme"));
        assertEquals("VERTEX_PROD_END2END_COR_A_UNIT1", defaults.get("peppolCheckoutSellerEndpoint"));
        assertEquals("9944", saved.getPeppolCheckoutSellerScheme());
        assertEquals(Map.of("peppolCheckoutSender", "VERTEX_PROD_END2END_COR_A_UNIT1",
                "peppolCheckoutSellerScheme", "9930",
                "peppolCheckoutSellerEndpoint", "VERTEX_PROD_END2END_COR_A_UNIT1",
                "einvoicing-sandbox-route", "NETHERLANDS_B2G"),
                controller.confirmedTestFields(SandboxInvoiceReference.Route.NETHERLANDS_B2G, request).getBody());
    }

    @Test
    void fillButtonHasSeparateConfirmedValuesForEachMerchantRoute() throws Exception {
        store.setId(505);
        var country = new Country();
        country.setIsoCode("MY");
        store.setCountry(country);
        var saved = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
                {"MALAYSIA_B2B":{"Sender":"business-sender","BuyerTaxId":"buyer"},
                 "MALAYSIA_B2G":{"Sender":"government-sender"}}
                """);
        try (var successful = mockStatic(SuccessfulSandboxFields.class, CALLS_REAL_METHODS)) {
            successful.when(() -> SuccessfulSandboxFields.read("MY", 505)).thenReturn(saved);
            var request = saveRequest();
            var business = controller.confirmedTestFields(SandboxInvoiceReference.Route.MALAYSIA_B2B, request).getBody();
            assertEquals("business-sender", business.get("peppolCheckoutSender"));
            assertFalse(business.containsKey("BuyerTaxId"));
            var government = controller.confirmedTestFields(SandboxInvoiceReference.Route.MALAYSIA_B2G, request).getBody();
            assertEquals("government-sender", government.get("peppolCheckoutSender"));
            assertEquals(400, controller.confirmedTestFields(SandboxInvoiceReference.Route.CROATIA_B2B, request).getStatusCode().value());
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        store.setCode(MerchantStore.DEFAULT_STORE);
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
    void showsTheSelectedStoresCheckoutInvoiceUsingTheSavedMessageReference() throws Exception {
        var ireland = new MerchantStore(72, "IE_TEST", "Ireland test shop");
        var order = new Order();
        order.setId(801L);
        order.setMerchant(ireland);
        var billing = new Billing();
        billing.setCompany("Public authority from checkout");
        order.setBilling(billing);
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.IRELAND_B2G, UUID.randomUUID());
        order.setEInvoiceId(reference.storedValue());
        var request = saveRequest();
        request.setParameter("storeId", "72");
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> controller.checkoutTransmission(request));
        verifyNoInteractions(orders, sandbox);

        request.addUserRole("SUPERADMIN");
        when(merchantStores.getById(72)).thenReturn(ireland);
        when(orders.findLatestCheckoutInvoice(ireland)).thenReturn(order);
        when(sandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);

        var response = controller.checkoutTransmission(request);
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertEquals(801L, response.getBody().orderId());
        assertEquals("Public authority from checkout", response.getBody().recipient());
        assertEquals("Ireland B2G Peppol", response.getBody().route());
        assertEquals("transmitted", response.getBody().state());
        assertTrue(response.getBody().terminal());
        verify(sandbox).messageStatus(reference);
    }

    @Test
    void showsStoredCheckoutStatusWhenVertexIsUnavailable() throws Exception {
        store.setId(1);
        var order = new Order();
        order.setId(802L);
        order.setMerchant(store);
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.AUSTRALIA_B2G, UUID.randomUUID());
        order.setEInvoiceId(reference.storedValue());
        var event = new OrderStatusHistory();
        event.setEinvoiceEvent(VertexFranceSandbox.MessageStatus.PROCESSING.name());
        when(orders.findLatestCheckoutInvoice(store)).thenReturn(order);
        when(orders.getSandboxStatusHistory(order.getId(), store)).thenReturn(List.of(event));
        when(sandbox.messageStatus(reference)).thenThrow(new java.io.IOException("private provider error"));

        var status = controller.checkoutTransmission(saveRequest()).getBody();
        assertEquals("processing", status.state());
        assertEquals("Processing", status.label());
        assertTrue(status.statusUnavailable());
    }

    @Test
    void showsDraftsAndEmptyStoresWithoutPollingVertex() {
        store.setId(1);
        var request = saveRequest();
        assertEquals("No checkout invoice recorded", controller.checkoutTransmission(request).getBody().label());

        var order = new Order();
        order.setId(803L);
        order.setMerchant(store);
        var event = new OrderStatusHistory();
        event.setEinvoiceEvent(CheckoutInvoiceOutcome.DRAFT_SAVED.name());
        when(orders.findLatestCheckoutInvoice(store)).thenReturn(order);
        when(orders.getSandboxStatusHistory(order.getId(), store)).thenReturn(List.of(event));
        var status = controller.checkoutTransmission(request).getBody();
        assertEquals("draft-saved", status.state());
        assertEquals("Local draft saved", status.label());
        verifyNoInteractions(sandbox);
    }

    @Test
    void usesTheSelectedStoresCredentialsForALegacyCheckoutDocument() throws Exception {
        store.setId(1);
        var documents = mock(VertexEInvoiceDocuments.class);
        ReflectionTestUtils.setField(controller, "electronicInvoices", documents);
        var config = taxService.getTaxConfiguration(store);
        UUID documentId = UUID.randomUUID();
        var order = new Order();
        order.setId(804L);
        order.setMerchant(store);
        order.setEInvoiceId(documentId.toString());
        when(orders.findLatestCheckoutInvoice(store)).thenReturn(order);
        when(documents.status(config, documentId)).thenReturn(VertexEInvoiceDocuments.Status.COMPLETED);

        var status = controller.checkoutTransmission(saveRequest()).getBody();
        assertEquals("completed", status.state());
        assertFalse(status.sandbox());
        assertTrue(status.terminal());
        verify(documents).status(config, documentId);
        verifyNoInteractions(sandbox);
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
        configuration.setSlovakiaSandboxBuyerDic("2020001005");
        request.addParameter("slovakiaInvoiceSender", "sender");
        request.addParameter("slovakiaSellerDic", "2022749619");
        request.addParameter("slovakiaSandboxBuyerDic", "2020213393");
        request.addParameter("slovakiaPayeeIban", " SK31 1200 0000 1987 4263 7541 ");
        var endpoints = new VertexFranceSandbox.SlovakEndpoints("0245:2022749619", "0245:2020213393");
        when(sandbox.submitStoreSample(eq(route), eq(store), argThat(inputs ->
                "sender".equals(inputs.getSlovakiaInvoiceSender()) && "2022749619".equals(inputs.getSlovakiaSellerDic())
                        && "2020213393".equals(inputs.getSlovakiaSandboxBuyerDic())
                        && "SK31 1200 0000 1987 4263 7541".equals(inputs.getSlovakiaPayeeIban())), isNull(), eq("SK2022749619")))
                .thenReturn(new VertexFranceSandbox.StoreSubmission(
                new VertexFranceSandbox.Submission(reference.messageId(), "fixture"), "123", "sender", endpoints));
        var sent = controller.submitStoreSandbox(route, null, "SK2022749619", null, null, token, request);
        assertEquals(200, sent.getStatusCode().value());
        assertEquals(endpoints.seller(), sent.getBody().get("sellerPeppolEndpoint"));
        assertEquals(endpoints.buyer(), sent.getBody().get("buyerPeppolEndpoint"));
        assertEquals("2020001005", configuration.getSlovakiaSandboxBuyerDic());
        var sample = new VertexFranceSandbox.SlovakSample(reference, "SK-SK_TEST-123", "2020213393",
                VertexFranceSandbox.MessageStatus.PROCESSING);
        when(sandbox.verifySlovakSample(reference, "sender", "2020213393")).thenReturn(sample);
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
    void superadminSavesOnlyTheDefaultMapFromAnotherMerchant() throws Exception {
        var headquarters = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "HQ");
        store.setCode("FR");
        var shared = configuration();
        shared.setPeppolCheckoutSender("hq-sender");
        when(merchantStores.getByCode(MerchantStore.DEFAULT_STORE)).thenReturn(headquarters);
        when(taxService.getTaxConfiguration(headquarters)).thenReturn(shared);
        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        request.setParameter("saveAddressMap", "true");
        submitted.setPhysicalOriginSource(TaxConfiguration.AddressSource.SELLER);
        controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                new ExtendedModelMap(), request, Locale.ENGLISH, new RedirectAttributesModelMap());

        verify(taxService).saveTaxConfiguration(shared, headquarters);
        assertEquals("hq-sender", shared.getPeppolCheckoutSender());
        assertEquals(TaxConfiguration.AddressSource.SELLER, shared.getPhysicalOriginSource());
    }

    @Test
    void merchantAdminCannotSaveSharedRouting() throws Exception {
        store.setCode("FR");
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        var denied = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                        new ExtendedModelMap(), request, Locale.ENGLISH, new RedirectAttributesModelMap()));
        assertEquals(403, denied.getStatusCode().value());
        var saved = taxService.getTaxConfiguration(store);
        verify(taxService, never()).saveTaxConfiguration(saved, store);
    }

    @Test
    void routingUsesVerifiedTaxpayerEvenWhenBothOriginsAreEmpty() throws Exception {
        var vertex = mock(VertexProductCategorization.class);
        ReflectionTestUtils.setField(controller, "vertex", vertex);
        var saved = taxService.getTaxConfiguration(store);
        String id = UUID.randomUUID().toString();
        submitted.setOseriesTaxpayerId(id);
        submitted.setOseriesTaxpayerCode("untrusted");
        when(vertex.resolveTaxpayer(store.getCode(), saved, id))
                .thenReturn(new VertexProductCategorization.Taxpayer(id, "VTX", "Selected company"));
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                new ExtendedModelMap(), request, Locale.ENGLISH, new RedirectAttributesModelMap());

        verify(taxService).saveTaxConfiguration(saved, store);
        assertEquals(id, saved.getOseriesTaxpayerId());
        assertEquals("VTX", saved.getOseriesTaxpayerCode());
        assertEquals("Selected company", saved.getOseriesTaxpayerName());
        assertEquals("NONE", saved.getAdministrativeOriginSource());
        assertEquals("NONE", saved.getPhysicalOriginSource());
    }

    @Test
    void failedTaxpayerLookupLeavesSavedRoutingUntouched() throws Exception {
        var vertex = mock(VertexProductCategorization.class);
        ReflectionTestUtils.setField(controller, "vertex", vertex);
        var saved = taxService.getTaxConfiguration(store);
        saved.setOseriesTaxpayerCode("Original");
        submitted.setOseriesTaxpayerId("unknown");
        submitted.setPhysicalOriginSource("BILLING");
        when(vertex.resolveTaxpayer(store.getCode(), saved, "unknown"))
                .thenThrow(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT, "Inactive taxpayer"));
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        var errors = new BeanPropertyBindingResult(submitted, "taxConfiguration");
        controller.saveTaxConfiguration(submitted, errors, new ExtendedModelMap(), request, Locale.ENGLISH,
                new RedirectAttributesModelMap());

        assertTrue(errors.hasFieldErrors("oseriesTaxpayerId"));
        verify(taxService, never()).saveTaxConfiguration(saved, store);
        assertEquals("Original", saved.getOseriesTaxpayerCode());
        assertEquals("NONE", saved.getPhysicalOriginSource());
    }

    @Test
    void savesAnExistingStoreAsAnAddressSource() throws Exception {
        when(merchantStores.findAllStoreNames()).thenReturn(List.of(new MerchantStore(1, "FR", "France Store")));
        submitted.setAdministrativeOriginSource(TaxConfiguration.AddressSource.forStore("FR"));
        submitted.setTaxAuthURL("https://unused.example.test");
        submitted.setOseriesTaxpayerCode("unverified");
        TaxConfiguration saved = taxService.getTaxConfiguration(store);
        saved.setOseriesTaxpayerCode("Original");
        var redirect = new RedirectAttributesModelMap();
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        String view = controller.saveTaxConfiguration(submitted, new BeanPropertyBindingResult(submitted, "taxConfiguration"),
                new ExtendedModelMap(), request, Locale.ENGLISH, redirect);
        verify(taxService).saveTaxConfiguration(saved, store);
        assertEquals(TaxConfiguration.AddressSource.forStore("FR"), saved.getAdministrativeOriginSource());
        assertEquals("Original", saved.getOseriesTaxpayerCode());
        assertEquals("https://oauth.example.test", saved.getTaxAuthURL());
        assertEquals("fixture-invoicing", saved.getTaxEinvClientSecret());
        assertEquals("redirect:/admin/tax/taxconfiguration/edit.html#tax-address-routing", view);
        assertEquals(true, redirect.getFlashAttributes().get("addressMapSaved"));
    }

    @Test
    void rejectsAnUnavailableStoreAddressSource() throws Exception {
        submitted.setAdministrativeOriginSource(TaxConfiguration.AddressSource.forStore("UNAVAILABLE"));
        var errors = new BeanPropertyBindingResult(submitted, "taxConfiguration");
        var model = new ExtendedModelMap();
        var request = saveRequest();
        request.setParameter("saveAddressMap", "true");
        controller.saveTaxConfiguration(submitted, errors, model, request, Locale.ENGLISH, new RedirectAttributesModelMap());
        assertTrue(errors.hasFieldErrors("administrativeOriginSource"));
        assertEquals(taxService.getTaxConfiguration(store), model.getAttribute("savedAddressRouting"));
        verify(taxService, never()).saveTaxConfiguration(submitted, store);
    }

    @Test
    void savesGermanSandboxSettingsForBothRoutesWithTheSharedCredentials() throws Exception {
        submitted.getGermanySandboxB2b().setSenderId("test-business-sender");
        submitted.getGermanySandboxB2b().setPeppolScheme("9930");
        submitted.getGermanySandboxB2b().setPeppolEndpoint("DE123456789");
        submitted.getGermanySandboxB2g().setSenderId("test-government-sender");
        submitted.getGermanySandboxB2g().setPeppolScheme("0204");
        submitted.getGermanySandboxB2g().setPeppolEndpoint("99-112345-73");
        submitted.setGermanySandboxLeitwegId("99-112345-73");

        TaxConfiguration previous = taxService.getTaxConfiguration(store);
        previous.setGermanyInvoiceSender("saved-domestic-sender");
        previous.setOseriesTaxpayerCode("Shared company");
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
        assertEquals("Shared company", restored.getOseriesTaxpayerCode());
        verifyNoInteractions(sandbox);
    }

    @Test
    void storefrontInvoiceSettingsDoNotAcceptConnectionOverrides() throws Exception {
        store.setCode("LOCAL_FR");
        Country france = new Country();
        france.setIsoCode("FR");
        store.setCountry(france);
        submitted.setFranceB2bPreview(true);
        submitted.setTaxEinvURL("https://other-store.example.test/documents");
        submitted.setTaxEinvClientId("other-store-client");
        submitted.setTaxEinvClientSecret("other-store-secret");

        TaxConfiguration saved = saveEinvoicing();

        assertTrue(saved.isFranceB2bPreview());
        assertEquals("https://invoice.example.test/documents", saved.getTaxEinvURL());
        assertEquals("invoicing", saved.getTaxEinvClientId());
        assertEquals("fixture-invoicing", saved.getTaxEinvClientSecret());
    }

    @Test
    void changingTheSharedInvoiceEndpointRequiresAReplacementSecret() throws Exception {
        submitted.setTaxEinvURL("https://new-invoice.example.test/documents");

        TaxConfiguration saved = saveEinvoicing();

        assertEquals("https://new-invoice.example.test/documents", saved.getTaxEinvURL());
        assertEquals("", saved.getTaxEinvClientSecret());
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
        submitted.setCroatiaCheckoutPreview(true);
        submitted.setCroatiaCheckoutKpd("SUPPORT=62.90.90\nSHIPPING=53.20.19");

        var configuration = saveEinvoicing();
        assertTrue(configuration.isCroatiaCheckoutSandbox());
        assertTrue(configuration.isCroatiaCheckoutPreview());
        assertEquals(submitted.getCroatiaCheckoutKpd(), configuration.getCroatiaCheckoutKpd());
    }

    @Test
    void restoresSavedCroatiaInputsForFillInBlanks() throws Exception {
        var country = new Country();
        country.setIsoCode("HR");
        store.setCountry(country);
        store.setId(31);
        submitted.setCroatiaCheckoutKpd("SUPPORT=62.90.90\nSHIPPING=53.20.19");
        var stored = taxService.getTaxConfiguration(store);
        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        var inputs = Map.of("einvoicing-sandbox-route", "CROATIA_B2B", "einvoicing-sandbox-sender", "Saved Croatia sender",
                "einvoicing-sandbox-seller-vat", "HR82101375789", "einvoicing-sandbox-buyer-oib", "65782857021",
                "croatia-payment-invoice-id", "918fb2b8-6651-4375-a0d4-69046dce4a54",
                "croatia-payment-report-id", "fc8bb1b1-5614-443f-a6c4-a73d6f9429e8");
        inputs.forEach(request::setParameter);
        request.setParameter("einvoicing-sandbox-buyer-nip", "1234567890");
        var errors = new BeanPropertyBindingResult(submitted, "einvoicingConfiguration");
        assertEquals("redirect:/admin/tax/e-invoicing/edit.html", controller.saveEinvoicingConfiguration(submitted,
                errors, new ExtendedModelMap(), request, new RedirectAttributesModelMap()));
        verify(taxService).saveTaxConfiguration(stored, store);
        assertFalse(stored.getEinvoicingSandboxInputs().containsKey("einvoicing-sandbox-buyer-nip"));

        var reloaded = new com.fasterxml.jackson.databind.ObjectMapper().readValue(stored.toJSONString(), TaxConfiguration.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(reloaded);
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        assertEquals(inputs, model.getAttribute("sandboxFormInputs"));
        var fill = (Map<?, ?>) model.getAttribute("einvoicingTestFields");
        inputs.forEach((field, value) -> assertEquals(value, fill.get(field)));
        assertEquals(submitted.getCroatiaCheckoutKpd(), fill.get("croatia-checkout-kpd"));
        assertFalse(fill.containsKey("taxEinvClientSecret"));

        var ordinaryAdmin = saveRequest();
        ordinaryAdmin.setParameter("croatia-payment-report-id", UUID.randomUUID().toString());
        controller.saveEinvoicingConfiguration(submitted, errors, new ExtendedModelMap(), ordinaryAdmin,
                new RedirectAttributesModelMap());
        assertEquals(inputs.get("croatia-payment-report-id"), reloaded.getEinvoicingSandboxInputs().get("croatia-payment-report-id"));
        var restrictedModel = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(restrictedModel, ordinaryAdmin);
        assertFalse(((Map<?, ?>) restrictedModel.getAttribute("einvoicingTestFields")).containsKey("croatia-payment-report-id"));
    }

    @ParameterizedTest
    @CsvSource({"ES, ESX1234567T, ES9121000418450200051332", "SI, SI40014312, SI73263000012039086",
            "FR, FR88100000009, FR1420041010050500013M02606",
            "HR, HR32586971314, HR1210010051863000160",
            "IS, IS123456, IS140159260076545510730339",
            "LV, LV00000000000, LV80BANK0000435195001",
            "LU, LU87654321, LU280019400644750000"})
    void savesPeppolSandboxOptInIndependentlyOfDrafts(String code, String vat, String iban) throws Exception {
        var country = new Country();
        country.setIsoCode(code);
        store.setCountry(country);
        store.setStorename("TEST seller");
        store.setStoreaddress("Test street 1");
        store.setStorecity("Test city");
        store.setStorepostalcode("1000");
        store.setStorephone("+123456789");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber(vat);
        submitted.setPeppolCheckoutSandbox(true);
        submitted.setPeppolCheckoutSender("TEST_SENDER");
        submitted.setPeppolCheckoutSellerScheme("FR".equals(code) ? "0225" : "IS".equals(code) ? "0196" : "0088");
        if ("FR".equals(code)) submitted.setFranceB2gPayeeBic("PSSTFRPP");
        submitted.setPeppolCheckoutSellerEndpoint(switch (code) {
            case "FR" -> "100000009_10000000900017";
            case "IS" -> "4501692349";
            default -> "TEST_SELLER";
        });
        if ("IS".equals(code)) submitted.setPeppolCheckoutSender(null);
        submitted.setPeppolCheckoutPayeeIban(iban);

        var saved = saveEinvoicing();
        assertTrue(saved.isPeppolCheckoutSandbox());
        assertFalse(saved.isPeppolCheckoutPreview());
        assertEquals(iban, saved.getPeppolCheckoutPayeeIban());
    }

    @Test
    void selectedProfilesAreCountryScopedAndNeverAcceptArbitraryAccounts() throws Exception {
        store.setId(501);
        var country = new Country();
        country.setIsoCode("FR");
        store.setCountry(country);
        var request = saveRequest();
        request.setParameter("einvoicing-seller-profile", "SALES");
        request.setParameter("einvoicing-buyer-profile", "END2END");
        var route = SandboxInvoiceReference.Route.FRANCE_B2G;
        var fields = controller.confirmedTestFields(route, request).getBody();
        assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", fields.get("peppolCheckoutSender"));
        assertEquals("111111155", fields.get("peppolCheckoutSellerEndpoint"));
        assertEquals("0225", fields.get("peppolCheckoutSellerScheme"));
        assertEquals("PSSTFRPP", fields.get("franceB2gPayeeBic"));
        assertFalse(fields.containsKey("taxEinvClientSecret"));
        var errors = new BeanPropertyBindingResult(submitted, "einvoicingConfiguration");
        controller.saveEinvoicingConfiguration(submitted, errors, new ExtendedModelMap(), request, new RedirectAttributesModelMap());
        assertFalse(errors.hasErrors());
        var saved = taxService.getTaxConfiguration(store);
        assertEquals("SALES", saved.getEinvoicingSandboxInputs().get("einvoicing-seller-profile"));
        assertEquals("END2END", saved.getEinvoicingSandboxInputs().get("einvoicing-buyer-profile"));
        assertEquals("VERTEX_PROD_END2END_COR_A_UNIT1", HardcodedValueFetcher.sandboxValue("DE", "Sender", saved));
        request.setParameter("einvoicing-seller-profile", "OTHER");
        assertEquals(400, controller.confirmedTestFields(route, request).getStatusCode().value());
        controller.saveEinvoicingConfiguration(submitted, errors, new ExtendedModelMap(), request, new RedirectAttributesModelMap());
        assertTrue(errors.hasErrors());
        assertEquals("SALES", saved.getEinvoicingSandboxInputs().get("einvoicing-seller-profile"));
    }

    @Test
    void everyEinvoicingCountryTabHasAFlag() throws Exception {
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, saveRequest());

        var css = Files.readString(Path.of("src/main/webapp/resources/css/e-invoicing.css"));
        var tabs = (List<?>) model.getAttribute("einvoicingCountryTabs");
        for (var item : tabs) {
            var tab = (TaxConfigurationController.EinvoicingCountryTab) item;
            assertTrue(css.contains(".einvoicing-flag-" + tab.flagCode() + " {"),
                    () -> "Missing e-invoicing flag for " + tab.label());
        }
    }

    @Test
    void listsTheUnitedStatesFirstAndSortsTheRemainingCountryTabsByName() throws Exception {
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, saveRequest());

        var tabs = (List<?>) model.getAttribute("einvoicingCountryTabs");
        assertEquals(List.of("United States", "Australia", "Belgium", "Croatia", "Denmark", "Estonia", "Finland", "France", "Germany",
                        "Greece", "Iceland", "Ireland", "Italy", "Japan", "Latvia", "Lithuania", "Luxembourg", "Malaysia", "Mexico", "Netherlands", "Norway",
                        "Poland", "Portugal", "Romania", "Saudi Arabia", "Serbia", "Slovakia", "Slovenia", "Spain", "Sweden",
                        "United Arab Emirates", "United Kingdom"),
                tabs.stream().map(TaxConfigurationController.EinvoicingCountryTab.class::cast)
                        .map(TaxConfigurationController.EinvoicingCountryTab::label).toList());
    }

    @ParameterizedTest
    @CsvSource({"DE, DE", "FR, FR", "BE, BE", "HR, HR", "PL, PL", "SK, SK", "SI, SI", "ES, ES",
            "US, US", "AE, AE", "NO, NO", "GB, GB", "IE, IE", "CA, DE"})
    void defaultsToTheStoreCountryWhenSupported(String countryCode, String activeTab) throws Exception {
        Country country = new Country();
        country.setIsoCode(countryCode);
        store.setCountry(country);
        var model = new ExtendedModelMap();

        controller.displayEinvoicingConfiguration(model, saveRequest());

        assertEquals(activeTab, model.getAttribute("activeEinvoicingCountry"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"FR", "HR", "US", "GR", "IS", "IT", "JP", "LV", "LU", "MY", "NL", "PT", "RO", "SA", "RS", "SE"})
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
    void onlySuperadminsCanRefreshTheStoreListAndSeeNewUaeStores() {
        var request = saveRequest();
        var denied = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> controller.listEinvoicingStores(request));
        assertEquals(403, denied.getStatusCode().value());
        verifyNoInteractions(merchantStores);

        var country = new Country();
        country.setIsoCode("AE");
        var dubai = new MerchantStore(2, "DUBAI", "Dubai Store");
        dubai.setCountry(country);
        when(merchantStores.list()).thenReturn(List.of(), List.of(dubai));
        request.addUserRole("SUPERADMIN");

        assertEquals(List.of(), controller.listEinvoicingStores(request).getBody());
        var refreshed = controller.listEinvoicingStores(request);
        assertEquals("no-store", refreshed.getHeaders().getCacheControl());
        assertEquals(List.of(new TaxConfigurationController.EinvoicingStoreChoice(2, "Dubai Store", "DUBAI", "AE")),
                refreshed.getBody());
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
        assertEquals(List.of(SandboxInvoiceReference.Route.SLOVAKIA_B2B, SandboxInvoiceReference.Route.SLOVAKIA_B2G),
                selected.getAttribute("storeSandboxRoutes"));
    }

    @Test
    void fillsSlovakBuyerDicOnlyFromAnExplicitDicEndpoint() throws Exception {
        store.setId(401);
        var country = new Country();
        country.setIsoCode("SK");
        store.setCountry(country);

        try (var profile = mockStatic(HardcodedValueFetcher.class, invocation -> invocation.getMethod().getReturnType() == boolean.class ? false : "");
             var successful = mockStatic(SuccessfulSandboxFields.class, CALLS_REAL_METHODS)) {
            successful.when(() -> SuccessfulSandboxFields.read("SK", 401)).thenReturn(MissingNode.getInstance());
            profile.when(() -> HardcodedValueFetcher.sandboxValue("SK", "AccountingCustomerPartyVAT"))
                    .thenReturn("SK2020213393");
            profile.when(() -> HardcodedValueFetcher.sandboxValue("SK", "ReceiverEndpointIDSchemeID"))
                    .thenReturn("9950", "0245");
            profile.when(() -> HardcodedValueFetcher.sandboxValue("SK", "ReceiverEndpointID"))
                    .thenReturn("2020001005");

            var legacy = new ExtendedModelMap();
            controller.displayEinvoicingConfiguration(legacy, saveRequest());
            assertFalse(((Map<?, ?>) legacy.getAttribute("einvoicingTestFields")).containsKey("slovakia-sandbox-buyer-dic"));

            var peppol = new ExtendedModelMap();
            controller.displayEinvoicingConfiguration(peppol, saveRequest());
            assertEquals("2020001005", ((Map<?, ?>) peppol.getAttribute("einvoicingTestFields")).get("slovakia-sandbox-buyer-dic"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"AU", "DE", "FR", "BE", "HR", "SK", "PL", "SI", "ES", "IE",
            "DK", "EE", "FI", "LT", "MX", "NO", "AE", "GB", "US",
            "GR", "IS", "IT", "JP", "LV", "LU", "MY", "NL", "PT", "RO", "SA", "RS", "SE"})
    void opensTheMatchingStoreAndItsSandboxRoutesFromEachCountryTab(String code) throws Exception {
        store.setId(1);
        store.setStorename("Default Store");
        var country = new Country();
        country.setIsoCode(code);
        var selectedStore = new MerchantStore(2, code + "_TEST", "Country Test Store");
        selectedStore.setCountry(country);
        when(merchantStores.list()).thenReturn(List.of(store, selectedStore));
        when(merchantStores.getById(2)).thenReturn(selectedStore);
        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        request.setParameter("countryTab", code);
        request.setParameter("storeId", "2");
        request.addHeader("Origin", "http://localhost");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);

        assertEquals(code, model.getAttribute("activeEinvoicingCountry"));
        assertEquals(selectedStore, model.getAttribute("einvoicingStore"));
        assertEquals(List.of(selectedStore), ((Map<?, ?>) model.getAttribute("einvoicingCountryStores")).get(code));
        var routes = Arrays.stream(SandboxInvoiceReference.Route.values())
                .filter(route -> !route.historicalOnly() && route != SandboxInvoiceReference.Route.FRANCE_CHECKOUT && route.country().equals(code)).toList();
        assertEquals(routes, model.getAttribute("storeSandboxRoutes"));
        String token = (String) model.getAttribute("storeSandboxToken");
        for (var route : routes) {
            if (!route.usesRegisteredSeller()) continue;
            var reference = new SandboxInvoiceReference(route, UUID.randomUUID());
            var receipt = new VertexFranceSandbox.Submission(reference.messageId(), "fixture");
            var sample = new VertexFranceSandbox.StoreSubmission(receipt, "TEST-1", "test-sender");
            if (route == SandboxInvoiceReference.Route.NETHERLANDS_B2G) {
                request.setParameter("nlUblVersion", "2.4");
                request.setParameter("nlPaymentMeans", "10");
                assertEquals(400, controller.submitStoreSandbox(route, null, null, null, null, token, request).getStatusCode().value());
                request.setParameter("nlPaymentMeans", "48");
                request.setParameter("nlUblVersion", "3.0");
                assertEquals(400, controller.downloadSandboxVrbl(route, null, null, null, null, token, request).getStatusCode().value());
                request.setParameter("nlUblVersion", "2.4");
                request.setParameter("nlPurchaseOrder", "PO-42");
                byte[] xml = new byte[]{4, 8};
                when(orders.renderCountryProfileExample(org.mockito.ArgumentMatchers.eq(selectedStore),
                        org.mockito.ArgumentMatchers.any(TaxConfiguration.class), org.mockito.ArgumentMatchers.eq(route)))
                        .thenAnswer(call -> {
                            var options = call.getArgument(1, TaxConfiguration.class).getEinvoicingSandboxInputs();
                            assertEquals("2.4", options.get("nlUblVersion"));
                            assertEquals("48", options.get("nlPaymentMeans"));
                            assertEquals("PO-42", options.get("nlPurchaseOrder"));
                            return xml;
                        });
                when(sandbox.submitProfileExample(org.mockito.ArgumentMatchers.eq(route), org.mockito.ArgumentMatchers.eq(xml),
                        org.mockito.ArgumentMatchers.eq(selectedStore.getId()), org.mockito.ArgumentMatchers.any(TaxConfiguration.class))).thenReturn(sample);
                assertEquals(xml, controller.downloadSandboxVrbl(route, null, null, null, null, token, request).getBody());
            } else if (route == SandboxInvoiceReference.Route.SERBIA_B2B
                    || route == SandboxInvoiceReference.Route.PORTUGAL_B2G) {
                byte[] xml = new byte[]{1, 2, 3};
                when(orders.renderCountryProfileExample(selectedStore, null, route)).thenReturn(xml);
                assertEquals(xml, controller.downloadSandboxVrbl(route, null, null, null, null, token, request).getBody());
                assertEquals(400, controller.submitStoreSandbox(route, null, null, null, null, token, request).getStatusCode().value());
                continue;
            } else if (route.countryProfile()) {
                byte[] xml = new byte[]{1, 2, 3};
                when(orders.renderCountryProfileExample(selectedStore, null, route)).thenReturn(xml);
                when(sandbox.submitProfileExample(route, xml, selectedStore.getId(), null)).thenReturn(sample);
                assertEquals(xml, controller.downloadSandboxVrbl(route, null, null, null, null, token, request).getBody());
            } else {
                when(sandbox.submitStoreSample(route, selectedStore, null, null, null)).thenReturn(sample);
            }
            when(sandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);
            assertEquals(reference.messageId().toString(),
                    controller.submitStoreSandbox(route, null, null, null, null, token, request).getBody().get("messageId"));
            assertEquals("transmitted",
                    controller.storeSandboxStatus(route, reference.messageId(), token, request).getBody().get("state"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"GR", "IT", "MY", "NL", "PT", "RO", "SA", "RS", "SE"})
    void merchantDropdownOpensItsOwnCountryProfileWithoutAnExplicitTab(String code) throws Exception {
        var country = new Country();
        country.setIsoCode(code);
        var selected = new MerchantStore(2, code + "_EINV_TEST", "Country test merchant");
        selected.setCountry(country);
        store.setId(1);
        store.setStorename("Headquarters");
        when(merchantStores.list()).thenReturn(List.of(store, selected));
        when(merchantStores.getById(2)).thenReturn(selected);
        var request = saveRequest();
        request.addUserRole("SUPERADMIN");
        request.setParameter("storeId", "2");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);

        assertEquals(code, model.getAttribute("activeEinvoicingCountry"));
        assertEquals(selected, model.getAttribute("einvoicingStore"));
        assertEquals(true, model.getAttribute("einvoicingProfileStore"));
        assertEquals(List.of(selected), ((Map<?, ?>) model.getAttribute("einvoicingCountryStores")).get(code));
        var routes = (List<?>) model.getAttribute("storeSandboxRoutes");
        assertEquals(List.of("GR", "NL", "PT", "RS", "SE").contains(code) ? 1 : 2, routes.size());
        assertTrue(routes.stream().map(SandboxInvoiceReference.Route.class::cast)
                .allMatch(route -> route.countryProfile() && code.equals(route.country())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GR", "IT", "MY", "NL", "PT", "RO", "SA", "RS", "SE"})
    void savesDraftAndSandboxSettingsForTheSelectedProfile(String code) throws Exception {
        var country = new Country();
        country.setIsoCode(code);
        store.setCountry(country);
        store.setCode(code + "_TEST");
        store.setStorename("Local merchant");
        store.setStoreaddress("Test street");
        store.setStorecity("Test city");
        store.setStorepostalcode("IT".equals(code) ? "00100" : "1234 AB");
        if ("RO".equals(code)) {
            store.setStorecity("Constanta");
            store.setStorestateprovince("RO-CT");
            store.setStorepostalcode("900001");
        }
        if ("PT".equals(code)) {
            store.setStorepostalcode("2610-074");
            store.setStoreEmailAddress("seller@example.test");
        }
        store.setVatNumber(switch (code) {
            case "GR" -> "EL123456783";
            case "PT" -> "PT501570691";
            case "RS" -> "RS123456788";
            case "RO" -> "RO13783400";
            case "IT" -> "IT02188520544";
            case "NL" -> "NL856611190B01";
            case "SE" -> "SE111111133000";
            default -> "TEST-42";
        });
        var currency = new com.salesmanager.core.model.reference.currency.Currency();
        currency.setCurrency(java.util.Currency.getInstance(switch (code) {
            case "RS" -> "RSD";
            case "RO" -> "RON";
            default -> "EUR";
        }));
        store.setCurrency(currency);
        submitted.setPeppolCheckoutSender("LOCAL-SENDER");
        submitted.setPeppolCheckoutPreview(true);
        submitted.setPeppolCheckoutSandbox(true);
        var request = saveRequest();
        if ("RS".equals(code)) request.setParameter("rsSellerLegalRegistration", "01234567");
        var saved = saveEinvoicing(request);
        assertEquals(code, saved.getEinvoicingSandboxInputs().get("country"));
        if ("RS".equals(code)) assertEquals("01234567", saved.getEinvoicingSandboxInputs().get("rsSellerLegalRegistration"));
        assertEquals("LOCAL-SENDER", saved.getPeppolCheckoutSender());
        assertTrue(saved.isPeppolCheckoutPreview());
        assertTrue(saved.isPeppolCheckoutSandbox());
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

    @ParameterizedTest
    @ValueSource(strings = {"AU", "DE", "FR", "BE", "HR", "SK", "SI", "ES", "IE", "DK", "EE", "FI", "IS", "LT", "LV", "LU", "MX", "NO", "AE", "GB"})
    void switchesBetweenStoresWithIndependentCheckoutTestSettings(String code) throws Exception {
        var country = new Country();
        country.setIsoCode(code);
        var first = new MerchantStore(1, code + "_FIRST", "First Store");
        var second = new MerchantStore(2, code + "_SECOND", "Second Store");
        first.setCountry(country);
        second.setCountry(country);
        var firstConfiguration = new TaxConfiguration();
        var secondConfiguration = new TaxConfiguration();
        switch (code) {
            case "HR" -> secondConfiguration.setCroatiaCheckoutSandbox(true);
            case "MX" -> secondConfiguration.setMexicoCheckoutSandbox(true);
            default -> secondConfiguration.setPeppolCheckoutSandbox(true);
        }
        when(merchantStores.list()).thenReturn(List.of(first, second));
        when(merchantStores.getById(2)).thenReturn(second);
        when(taxService.getTaxConfiguration(first)).thenReturn(firstConfiguration);
        when(taxService.getTaxConfiguration(second)).thenReturn(secondConfiguration);

        var request = saveRequest();
        request.setAttribute(Constants.ADMIN_STORE, first);
        request.addUserRole("SUPERADMIN");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        assertEquals(first, model.getAttribute("einvoicingStore"));
        assertEquals(firstConfiguration, model.getAttribute("einvoicingConfiguration"));
        assertEquals(List.of(first, second), ((Map<?, ?>) model.getAttribute("einvoicingCountryStores")).get(code));

        request.setParameter("storeId", "2");
        var selected = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(selected, request);
        assertEquals(second, selected.getAttribute("einvoicingStore"));
        assertEquals(secondConfiguration, selected.getAttribute("einvoicingConfiguration"));
        assertEquals(code, selected.getAttribute("activeEinvoicingCountry"));

        var unchecked = new TaxConfiguration();
        assertEquals("redirect:/admin/tax/e-invoicing/edit.html", controller.saveEinvoicingConfiguration(unchecked,
                new BeanPropertyBindingResult(unchecked, "einvoicingConfiguration"), new ExtendedModelMap(), request,
                new RedirectAttributesModelMap()));
        assertFalse(secondConfiguration.isPeppolCheckoutSandbox());
        assertFalse(secondConfiguration.isCroatiaCheckoutSandbox());
        assertFalse(secondConfiguration.isMexicoCheckoutSandbox());
        verify(taxService).saveTaxConfiguration(secondConfiguration, second);
        verify(taxService, never()).saveTaxConfiguration(firstConfiguration, first);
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
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.FRANCE_PEPPOL, messageId, true);
        when(sandbox.submitSampleWithReceipt(null))
                .thenReturn(new VertexFranceSandbox.Submission(messageId, "Redacted VRBL submission", true));
        when(sandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);

        assertEquals(403, controller.submitFranceSandbox("TEST-SENDER", "forged", request).getStatusCode().value());
        assertEquals(404, controller.franceSandboxStatus(token, request).getStatusCode().value());
        verifyNoInteractions(sandbox);
        assertEquals(messageId.toString(), controller.submitFranceSandbox(null, token, request).getBody().get("messageId"));
        assertEquals("Transmitted", controller.franceSandboxStatus(token, request).getBody().get("message"));
        assertEquals(404, controller.linkFranceSandboxOrder(10L, UUID.randomUUID(), token, request).getStatusCode().value());
        verifyNoInteractions(orders);
        when(orders.linkFranceSandboxInvoice(10L, store, reference, "Redacted VRBL submission")).thenReturn(true);
        assertEquals(200, controller.linkFranceSandboxOrder(10L, messageId, token, request).getStatusCode().value());
        assertEquals("Transmitted", controller.franceSandboxStatus(token, request).getBody().get("message"));
        verify(orders).recordSandboxStatus(10L, store, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        assertEquals(409, controller.linkFranceSandboxOrder(11L, messageId, token, request).getStatusCode().value());
        verify(orders, never()).linkFranceSandboxInvoice(11L, store, reference, "Redacted VRBL submission");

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
        assertEquals(404, controller.storeSandboxDocuments(route, UUID.randomUUID(), true, token, request).getStatusCode().value());
        assertEquals(202, controller.storeSandboxDocuments(route, messageId, false, token, request).getStatusCode().value());
        byte[] zip = {1, 2, 3};
        when(sandbox.sandboxDocuments(reference)).thenReturn(new VertexFranceSandbox.SandboxDocuments(zip, null));
        var archive = controller.storeSandboxDocuments(route, messageId, true, token, request);
        assertEquals(200, archive.getStatusCode().value());
        assertEquals("attachment", archive.getHeaders().getContentDisposition().getType());
        assertEquals(zip, archive.getBody());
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
                "Accepted by Croatian Tax Administration", "Awaiting payment", "", true));

        assertEquals(List.of(route, SandboxInvoiceReference.Route.CROATIA_B2G), model.getAttribute("storeSandboxRoutes"));
        assertEquals(messageId.toString(), controller.submitStoreSandbox(route, null, null, null, "65782857021", token, request)
                .getBody().get("messageId"));
        var statuses = controller.storeSandboxStatus(route, messageId, token, request).getBody();
        assertEquals("Buyer access point acknowledged receipt (AS4)", statuses.get("buyerDelivery"));
        assertEquals("Accepted by Croatian Tax Administration", statuses.get("fiscalisation"));
        assertEquals("Awaiting payment", statuses.get("eReporting"));
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"CROATIA_B2B", "POLAND_B2B", "POLAND_B2G", "MEXICO_B2B"})
    void downloadsTheCountryVrblExampleWithoutSubmittingATestInvoice(SandboxInvoiceReference.Route route) throws Exception {
        store.setId(1);
        var country = new Country();
        country.setIsoCode(route.country());
        store.setCountry(country);
        var request = saveRequest();
        request.addHeader("Origin", "http://localhost");
        var model = new ExtendedModelMap();
        controller.displayEinvoicingConfiguration(model, request);
        String token = (String) model.getAttribute("storeSandboxToken");
        byte[] xml = "<Invoice/>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(sandbox.renderStoreSample(route, store, taxService.getTaxConfiguration(store), null, null, null)).thenReturn(xml);

        assertEquals(403, controller.downloadSandboxVrbl(route, null, null, null, null, "stale", request).getStatusCode().value());
        var result = controller.downloadSandboxVrbl(route, null, null, null, null, token, request);
        assertEquals(200, result.getStatusCode().value());
        assertEquals("attachment", result.getHeaders().getContentDisposition().getType());
        assertEquals(xml, result.getBody());
        verify(sandbox).renderStoreSample(route, store, taxService.getTaxConfiguration(store), null, null, null);
        verifyNoMoreInteractions(sandbox);
    }

    private void save(BeanPropertyBindingResult errors) throws Exception {
        controller.saveTaxConfiguration(submitted, errors, new ExtendedModelMap(), saveRequest(), Locale.ENGLISH,
                new RedirectAttributesModelMap());
    }

    private TaxConfiguration saveEinvoicing() throws Exception {
        return saveEinvoicing(saveRequest());
    }

    private TaxConfiguration saveEinvoicing(MockHttpServletRequest request) throws Exception {
        TaxConfiguration configuration = taxService.getTaxConfiguration(store);
        var redirect = new RedirectAttributesModelMap();
        request.setParameter("taxEinvURL", submitted.getTaxEinvURL());
        request.setParameter("taxEinvClientId", submitted.getTaxEinvClientId());
        request.setParameter("taxEinvClientSecret", submitted.getTaxEinvClientSecret());
        String view = controller.saveEinvoicingConfiguration(submitted,
                new BeanPropertyBindingResult(submitted, "einvoicingConfiguration"),
                new ExtendedModelMap(), request, redirect);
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
        configuration.setTaxEinvURL("https://invoice.example.test/documents");
        configuration.setTaxEinvClientId("invoicing");
        configuration.setTaxamoValidationURL("https://taxamo.example.test");
        configuration.setSmartCategorizationClientId("categorization");
        configuration.setTaxCalcClientSecret("");
        configuration.setTaxEinvClientSecret("");
        configuration.setTaxamoAuthToken("");
        return configuration;
    }
}
