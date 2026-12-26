package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.order.orderproduct.OrderProductDownloadService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.admin.controller.tax.TaxConfigurationController;
import com.salesmanager.shop.model.customer.ReadableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.model.order.v0.ReadableOrder;
import com.salesmanager.shop.store.controller.order.facade.OrderFacade;
import com.salesmanager.shop.utils.LabelUtils;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderConfirmationTest {
    private static final long ORDER_ID = 7002L;
    private static final String INVOICE_URL = "https://example.test/invoice/7002.pdf";
    private static final UUID DOCUMENT_ID = UUID.fromString("e72fd21e-f6aa-11f1-aa1f-4da7d8a90bd4");

    private final Order order = new Order();
    private final MerchantStore store = new MerchantStore();
    private final Language language = new Language("en");
    private final VertexEInvoiceDocuments electronicInvoices = mock(VertexEInvoiceDocuments.class);
    private final VertexFranceSandbox franceSandbox = mock(VertexFranceSandbox.class);
    private final CustomerService customers = mock(CustomerService.class);
    private final TaxConfiguration taxConfiguration = new TaxConfiguration();
    private OrderService orders;
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        store.setId(1);
        store.setStoreTemplate("generic");
        order.setId(ORDER_ID);
        order.setMerchant(store);
        order.setCustomerId(42L);
        order.setShippingModuleCode(INVOICE_URL);
        orders = mock(OrderService.class);
        when(orders.getById(ORDER_ID)).thenReturn(order);

        ReadableOrder readable = new ReadableOrder();
        readable.setId(ORDER_ID);
        ReadableCustomer customer = new ReadableCustomer();
        Address billing = new Address();
        billing.setCountry("US");
        billing.setZone("NY");
        customer.setBilling(billing);
        readable.setCustomer(customer);
        OrderFacade orderFacade = mock(OrderFacade.class);
        when(orderFacade.getReadableOrder(ORDER_ID, store, language)).thenReturn(readable);
        LabelUtils messages = mock(LabelUtils.class);
        when(messages.getMessage(eq("label.checkout.einvoice.status.completed"), any(Locale.class)))
                .thenReturn("Completed");
        TaxServiceVtx taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(taxConfiguration);

        var controller = new ShoppingOrderConfirmationController();
        ReflectionTestUtils.setField(controller, "orderService", orders);
        ReflectionTestUtils.setField(controller, "customerService", customers);
        ReflectionTestUtils.setField(controller, "taxService", taxService);
        ReflectionTestUtils.setField(controller, "electronicInvoices", electronicInvoices);
        ReflectionTestUtils.setField(controller, "franceSandbox", franceSandbox);
        ReflectionTestUtils.setField(controller, "orderFacade", orderFacade);
        ReflectionTestUtils.setField(controller, "messages", messages);
        ReflectionTestUtils.setField(controller, "countryService", mock(CountryService.class));
        ReflectionTestUtils.setField(controller, "zoneService", mock(ZoneService.class));
        ReflectionTestUtils.setField(controller, "orderProdctDownloadService", mock(OrderProductDownloadService.class));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "null", " n/a ", "{\"status\":\"Error\",\"documentId\":null}"})
    void keepsTheInvoiceDownloadWhenThereIsNoElectronicDocumentId(String documentId) throws Exception {
        order.setEInvoiceId(documentId);
        mvc.perform(confirmation())
                .andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionState", "invoiceTransmissionId"))
                .andExpect(model().attribute("orderInvoiceUrl", INVOICE_URL));
    }

    @ParameterizedTest
    @EnumSource(SandboxInvoiceReference.Route.class)
    void showsANeutralTransmissionStateForOlderOrdersInEachSupportedCountry(SandboxInvoiceReference.Route route) throws Exception {
        var country = new Country();
        country.setIsoCode(route.country());
        var billing = new com.salesmanager.core.model.common.Billing();
        billing.setCountry(country);
        billing.setCompany("Test buyer");
        order.setBilling(billing);

        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionState", "not-recorded"))
                .andExpect(model().attribute("invoiceTransmissionBuyer", "Test buyer"))
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionId"));
        verifyNoInteractions(electronicInvoices, franceSandbox);
    }

    @Test
    void explainsCrossBorderBusinessOrdersWithoutOverridingSubmissionEvidence() throws Exception {
        var croatia = new Country();
        croatia.setIsoCode("HR");
        var seller = new MerchantStore();
        seller.setCountry(croatia);
        order.setInvoiceMerchant(seller);
        var billing = new com.salesmanager.core.model.common.Billing();
        var us = new Country();
        us.setIsoCode("US");
        billing.setCountry(us);
        billing.setCompany("Test buyer");
        order.setBilling(billing);

        mvc.perform(confirmation().locale(Locale.ENGLISH)).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceCountryMismatch", new String[]{"Croatia", "United States"}))
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionId"))
                .andExpect(model().attribute("orderInvoiceUrl", INVOICE_URL));

        order.setEInvoiceRestCall("Vertex VRBL submission - POST - HTTP 400");
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionState", "submission-error"))
                .andExpect(model().attributeDoesNotExist("invoiceCountryMismatch"));
        verifyNoInteractions(electronicInvoices, franceSandbox);
    }

    @Test
    void explainsMissingCroatianBusinessNameOnlyWhenBillingCountryIsKnown() throws Exception {
        var croatia = new Country();
        croatia.setIsoCode("HR");
        store.setCountry(croatia);
        var billing = new com.salesmanager.core.model.common.Billing();
        order.setBilling(billing);
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attributeDoesNotExist("invoiceCountryMismatch", "invoiceMissingBusiness"));

        billing.setCountry(croatia);
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceMissingBusiness", true));
    }

    @Test
    void showsRecordedDraftAndSubmissionFailureWithoutPollingVertex() throws Exception {
        var country = new Country();
        country.setIsoCode("FI");
        store.setCountry(country);
        var draft = new OrderStatusHistory();
        draft.setEinvoiceEvent(CheckoutInvoiceOutcome.DRAFT_SAVED.name());
        var failed = new OrderStatusHistory();
        failed.setEinvoiceEvent(CheckoutInvoiceOutcome.SUBMISSION_FAILED.name());
        when(orders.getSandboxStatusHistory(ORDER_ID, store)).thenReturn(java.util.List.of(draft), java.util.List.of(failed));

        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionState", "draft-saved"))
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionId"));
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionState", "submission-error"))
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionId"));
        verifyNoInteractions(electronicInvoices, franceSandbox);
    }

    @Test
    void showsSubmissionFailureFromAnOlderRecordedInvoiceCallWithoutAnId() throws Exception {
        order.setEInvoiceRestCall("Vertex VRBL submission - POST - HTTP 400");
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionState", "submission-error"))
                .andExpect(model().attributeDoesNotExist("invoiceTransmissionId"));
    }

    @Test
    void usesTheInvoiceUrlStoredSeparatelyFromTheShippingMethod() throws Exception {
        order.setShippingModuleCode("storePickUp");
        order.setInvoiceUrl(INVOICE_URL);
        order.setCustomerEmailAddress("checkout@example.test");
        mvc.perform(confirmation())
                .andExpect(status().isOk())
                .andExpect(model().attribute("orderemail", "checkout@example.test"))
                .andExpect(model().attribute("orderInvoiceUrl", INVOICE_URL));
    }

    @Test
    void displaysAnElectronicDocumentIdWithoutTreatingAShippingCodeAsAnInvoiceUrl() throws Exception {
        order.setEInvoiceId("  {\"documentId\":\"" + DOCUMENT_ID + "\"}  ");
        order.setShippingModuleCode("storePickUp");
        mvc.perform(confirmation())
                .andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionId", DOCUMENT_ID))
                .andExpect(model().attribute("invoiceTransmissionState", "checking"))
                .andExpect(model().attributeDoesNotExist("orderInvoiceUrl"));
    }

    @Test
    void proxiesOnlyTheCurrentSessionsInvoiceStatus() throws Exception {
        order.setEInvoiceId(DOCUMENT_ID.toString());
        when(electronicInvoices.status(taxConfiguration, DOCUMENT_ID)).thenReturn(VertexEInvoiceDocuments.Status.COMPLETED);

        mvc.perform(eInvoiceStatus(ORDER_ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.state").value("completed"))
                .andExpect(jsonPath("$.label").value("Completed"));
    }

    @Test
    void latestCheckoutAdminCardAndOrderCompleteShowTheSameOrderAndVertexStatus() throws Exception {
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.FINLAND_B2G, DOCUMENT_ID);
        order.setEInvoiceId(reference.storedValue());
        when(orders.findLatestCheckoutInvoice(store)).thenReturn(order);
        when(franceSandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);

        var adminController = new TaxConfigurationController();
        ReflectionTestUtils.setField(adminController, "orderService", orders);
        ReflectionTestUtils.setField(adminController, "franceSandbox", franceSandbox);
        var adminMvc = MockMvcBuilders.standaloneSetup(adminController).build();
        adminMvc.perform(get("/admin/tax/e-invoicing/checkout-transmission.html")
                        .param("storeId", store.getId().toString()).requestAttr(Constants.ADMIN_STORE, store))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(ORDER_ID))
                .andExpect(jsonPath("$.state").value("transmitted"));

        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("order", org.hamcrest.Matchers.hasProperty("id", org.hamcrest.Matchers.is(ORDER_ID))))
                .andExpect(model().attribute("invoiceTransmissionId", DOCUMENT_ID));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transmitted"));
    }

    @Test
    void letsOnlyTheAuthenticatedOwnerPollALegacyDocumentFromOrderDetails() throws Exception {
        order.setEInvoiceId(DOCUMENT_ID.toString());
        var owner = new Customer();
        owner.setId(order.getCustomerId());
        when(customers.getByNick("demo", store.getId())).thenReturn(owner);
        when(electronicInvoices.status(taxConfiguration, DOCUMENT_ID)).thenReturn(VertexEInvoiceDocuments.Status.COMPLETED);
        var request = get("/shop/order/{id}/einvoice-status.html", ORDER_ID).requestAttr(Constants.MERCHANT_STORE, store);

        mvc.perform(request.with(r -> authenticated(r, "someone-else"))).andExpect(status().isNotFound());
        mvc.perform(request.with(r -> authenticated(r, "demo"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("completed"));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void displaysAndPollsTheLinkedFrancePeppolSandboxMessage(boolean sales) throws Exception {
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.FRANCE_PEPPOL, DOCUMENT_ID, sales);
        order.setEInvoiceId(reference.storedValue());
        when(franceSandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSIENT_ERROR,
                VertexFranceSandbox.MessageStatus.TRANSMITTED);
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("invoiceTransmissionId", DOCUMENT_ID))
                .andExpect(model().attribute("sandboxInvoiceRoute", SandboxInvoiceReference.Route.FRANCE_PEPPOL.label()));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transient-error"))
                .andExpect(jsonPath("$.terminal").value(false));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transmitted"))
                .andExpect(jsonPath("$.terminal").value(true));
        verify(orders).recordSandboxStatus(ORDER_ID, store, reference, VertexFranceSandbox.MessageStatus.TRANSIENT_ERROR);
        verify(orders).recordSandboxStatus(ORDER_ID, store, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        verifyNoInteractions(electronicInvoices);
    }

    @Test
    void showsTheSavedSubmissionAndScopesDocumentRetrievalToTheCurrentOrderAndStore() throws Exception {
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.FRANCE_PEPPOL, DOCUMENT_ID, true);
        order.setEInvoiceId(reference.storedValue());
        order.setEInvoiceRestCall("Recorded VRBL POST");
        when(franceSandbox.documentExchange(reference)).thenReturn("Recorded UBL GET");

        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("orderCompleteRestCalls", java.util.List.of("Recorded VRBL POST")));
        mvc.perform(invoiceRestCalls(ORDER_ID + 1)).andExpect(status().isNotFound());
        var otherStore = new MerchantStore();
        otherStore.setId(2);
        order.setMerchant(otherStore);
        mvc.perform(invoiceRestCalls(ORDER_ID)).andExpect(status().isNotFound());
        order.setMerchant(store);
        mvc.perform(invoiceRestCalls(ORDER_ID)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$[0]").value("Recorded UBL GET"));
        verify(franceSandbox).documentExchange(reference);
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "GERMANY_B2G", "BELGIUM_B2B", "BELGIUM_B2G", "SPAIN_B2B", "SLOVENIA_B2G", "AUSTRALIA_B2G"})
    void showsPeppolLiveStatusAndTransformedXml(SandboxInvoiceReference.Route route) throws Exception {
        var reference = new SandboxInvoiceReference(route, DOCUMENT_ID);
        order.setEInvoiceId(reference.storedValue());
        var saved = new com.salesmanager.core.model.order.orderstatus.OrderStatusHistory();
        saved.setEinvoiceEvent("PROCESSING");
        saved.setDateAdded(java.util.Date.from(java.time.Instant.parse("2026-12-16T03:53:00Z")));
        when(orders.getSandboxStatusHistory(ORDER_ID, store)).thenReturn(java.util.List.of(saved));
        when(franceSandbox.messageStatus(reference)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSMITTED);
        when(franceSandbox.documentExchange(reference)).thenReturn(route.format() + " XML");

        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("sandboxInvoiceRoute", route.label()))
                .andExpect(model().attribute("sandboxInvoiceDocuments", true))
                .andExpect(model().attribute("savedInvoiceUpdates", java.util.List.of(java.util.Map.of(
                        "state", "processing", "label", "Processing", "time", "2026-12-16T03:53:00Z"))));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transmitted"));
        mvc.perform(invoiceRestCalls(ORDER_ID)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$[0]").value(route.format() + " XML"));
        mvc.perform(invoiceRestCalls(ORDER_ID + 1)).andExpect(status().isNotFound());
        verify(franceSandbox).documentExchange(reference);
        verify(orders).recordSandboxStatus(ORDER_ID, store, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        verifyNoInteractions(electronicInvoices);
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "BELGIUM_B2B", "BELGIUM_B2G", "SPAIN_B2B", "SLOVENIA_B2G", "AUSTRALIA_B2G"})
    void onlyTheAuthenticatedOwnerCanReopenLinkedPeppolOrderComplete(SandboxInvoiceReference.Route route) throws Exception {
        var reference = new SandboxInvoiceReference(route, DOCUMENT_ID);
        order.setEInvoiceId(reference.storedValue());
        var owner = new Customer();
        owner.setId(order.getCustomerId());
        when(customers.getByNick("demo", store.getId())).thenReturn(owner);
        when(franceSandbox.documentExchange(reference)).thenReturn("Peppol XML");

        var archived = get("/shop/order/confirmation.html").param("orderId", Long.toString(ORDER_ID))
                .requestAttr(Constants.MERCHANT_STORE, store).requestAttr("LANGUAGE", language);
        mvc.perform(archived).andExpect(status().is3xxRedirection());
        mvc.perform(archived.with(request -> authenticated(request, "demo")))
                .andExpect(status().isOk()).andExpect(model().attribute("orderConfirmationRevisit", true));
        mvc.perform(get("/shop/order/{id}/einvoice-rest-calls.html", ORDER_ID)
                .requestAttr(Constants.MERCHANT_STORE, store).with(request -> authenticated(request, "someone-else")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/shop/order/{id}/einvoice-rest-calls.html", ORDER_ID)
                .requestAttr(Constants.MERCHANT_STORE, store).with(request -> authenticated(request, "demo")))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").value("Peppol XML"));
    }

    private org.springframework.mock.web.MockHttpServletRequest authenticated(
            org.springframework.mock.web.MockHttpServletRequest request, String user) {
        request.setRemoteUser(user);
        request.addUserRole("AUTH_CUSTOMER");
        return request;
    }

    @Test
    void downloadsOriginalVrblOnlyForTheMatchingCheckout() throws Exception {
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.CROATIA_B2B, DOCUMENT_ID);
        order.setEInvoiceId(reference.storedValue());
        when(franceSandbox.originalVrbl(reference)).thenReturn("<Invoice/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mvc.perform(confirmation()).andExpect(model().attribute("invoiceVrblDownload", true));
        mvc.perform(get("/shop/order/{id}/vrbl.xml", ORDER_ID).requestAttr(Constants.MERCHANT_STORE, store))
                .andExpect(status().isNotFound());
        mvc.perform(get("/shop/order/{id}/vrbl.xml", ORDER_ID).requestAttr(Constants.MERCHANT_STORE, store)
                        .sessionAttr(Constants.ORDER_ID, ORDER_ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"order-7002-vrbl.xml\""))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("<Invoice/>"));
        verify(franceSandbox).originalVrbl(reference);
    }

    @Test
    void rejectsAStatusLookupForAnotherOrderOrStore() throws Exception {
        order.setEInvoiceId(DOCUMENT_ID.toString());
        mvc.perform(eInvoiceStatus(ORDER_ID + 1)).andExpect(status().isNotFound());

        var otherStore = new MerchantStore();
        otherStore.setId(2);
        order.setMerchant(otherStore);
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isNotFound());
        verifyNoInteractions(electronicInvoices);
    }

    @Test
    void handlesTemporaryStatusFailuresWithoutReturningProviderDetails() throws Exception {
        order.setEInvoiceId(DOCUMENT_ID.toString());
        when(electronicInvoices.status(taxConfiguration, DOCUMENT_ID)).thenThrow(new java.io.IOException("private error"));

        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isServiceUnavailable())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(""));
    }

    private MockHttpServletRequestBuilder eInvoiceStatus(long id) {
        return get("/shop/order/{id}/einvoice-status.html", id)
                .requestAttr(Constants.MERCHANT_STORE, store)
                .sessionAttr(Constants.ORDER_ID, ORDER_ID);
    }

    private MockHttpServletRequestBuilder invoiceRestCalls(long id) {
        return get("/shop/order/{id}/einvoice-rest-calls.html", id)
                .requestAttr(Constants.MERCHANT_STORE, store)
                .sessionAttr(Constants.ORDER_ID, ORDER_ID);
    }

    private MockHttpServletRequestBuilder confirmation() {
        return get("/shop/order/confirmation.html")
                .requestAttr(Constants.MERCHANT_STORE, store)
                .requestAttr("LANGUAGE", language)
                .sessionAttr(Constants.ORDER_ID, ORDER_ID);
    }
}
