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
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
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
        when(messages.getMessage(eq("label.checkout.eInvoiceId"), any(String[].class), any(Locale.class)))
                .thenAnswer(call -> "Document ID " + call.<String[]>getArgument(1)[0]);
        when(messages.getMessage(eq("label.checkout.einvoice.status.completed"), any(Locale.class)))
                .thenReturn("Completed");
        when(messages.getMessage(eq("label.checkout.einvoice.sandboxMessageId"), any(String[].class), any(Locale.class)))
                .thenAnswer(call -> "Vertex sandbox message ID " + call.<String[]>getArgument(1)[0]);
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
                .andExpect(model().attributeDoesNotExist("orderEInvoiceIdMessage"))
                .andExpect(model().attribute("orderInvoiceUrl", INVOICE_URL));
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
                .andExpect(model().attribute("orderEInvoiceIdMessage", "Document ID " + DOCUMENT_ID))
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
    void displaysAndPollsTheLinkedFrancePeppolSandboxMessage() throws Exception {
        order.setEInvoiceId(VertexFranceSandbox.orderReference(DOCUMENT_ID));
        when(franceSandbox.messageStatus(DOCUMENT_ID)).thenReturn(VertexFranceSandbox.MessageStatus.TRANSIENT_ERROR,
                VertexFranceSandbox.MessageStatus.TRANSMITTED);
        mvc.perform(confirmation()).andExpect(status().isOk())
                .andExpect(model().attribute("orderEInvoiceIdMessage", "Vertex sandbox message ID " + DOCUMENT_ID));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transient-error"))
                .andExpect(jsonPath("$.terminal").value(false));
        mvc.perform(eInvoiceStatus(ORDER_ID)).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("transmitted"))
                .andExpect(jsonPath("$.terminal").value(true));
        verify(orders).recordFranceSandboxStatus(ORDER_ID, store, DOCUMENT_ID, VertexFranceSandbox.MessageStatus.TRANSIENT_ERROR);
        verify(orders).recordFranceSandboxStatus(ORDER_ID, store, DOCUMENT_ID, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        verifyNoInteractions(electronicInvoices);
    }

    @Test
    void showsTheSavedSubmissionAndScopesDocumentRetrievalToTheCurrentOrderAndStore() throws Exception {
        order.setEInvoiceId(VertexFranceSandbox.orderReference(DOCUMENT_ID));
        order.setEInvoiceRestCall("Recorded VRBL POST");
        when(franceSandbox.documentExchange(DOCUMENT_ID)).thenReturn("Recorded UBL GET");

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
        verify(franceSandbox).documentExchange(DOCUMENT_ID);
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "GERMANY_B2G", "BELGIUM_B2B", "BELGIUM_B2G"})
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
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "BELGIUM_B2B", "BELGIUM_B2G"})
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
