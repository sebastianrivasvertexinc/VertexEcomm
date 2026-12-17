package com.salesmanager.core.business.services.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.business.services.tax.vertex.Product;
import com.salesmanager.core.business.services.tax.vertex.Quantity;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxItem;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaxamoInvoiceDateTest {
    private static final String INVOICE_URL = "https://invoice.example.test/demo.pdf";

    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<JsonNode> request = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    private final AtomicBoolean dropCreateResponse = new AtomicBoolean();
    private final AtomicInteger lookupCount = new AtomicInteger();
    private final AtomicReference<String> lookupQuery = new AtomicReference<>();
    private final AtomicReference<String> lookupToken = new AtomicReference<>();
    private final AtomicReference<String> lookupMatches = new AtomicReference<>("{\"transactions\":[]}");
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final AtomicReference<String> responseBody = new AtomicReference<>(
            "{\"transaction\":{\"invoice_image_url\":\"" + INVOICE_URL + "\"}}");
    private final OrderServiceImpl orders = new OrderServiceImpl(mock(OrderRepository.class),
            mock(OrderProductDownloadRepository.class));
    private final MerchantStore store = new MerchantStore();
    private final Order order = new Order();
    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v2/transactions", exchange -> {
            try {
                if ("GET".equals(exchange.getRequestMethod())) {
                    int attempt = lookupCount.incrementAndGet();
                    lookupQuery.set(exchange.getRequestURI().getQuery());
                    lookupToken.set(exchange.getRequestHeaders().getFirst("Private-Token"));
                    String matches = dropCreateResponse.get() && attempt == 1
                            ? "{\"transactions\":[]}" : lookupMatches.get();
                    respond(exchange, 200, matches);
                    return;
                }
                requestCount.incrementAndGet();
                request.set(json.readTree(exchange.getRequestBody()));
                if (!dropCreateResponse.get()) {
                    respond(exchange, responseStatus.get(), responseBody.get());
                }
            } finally {
                exchange.close();
            }
        });
        server.start();

        TaxConfiguration configuration = new TaxConfiguration();
        configuration.setTaxamoValidationURL("http://127.0.0.1:" + server.getAddress().getPort() + "/api/v2/");
        configuration.setTaxamoAuthToken("test-token");
        TaxServiceVtx taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
        ReflectionTestUtils.setField(orders, "taxService", taxService);

        Country country = new Country();
        country.setIsoCode("US");
        Billing billing = new Billing();
        billing.setCountry(country);
        billing.setState("PA");
        Currency currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("USD"));
        order.setId(6250L);
        order.setBilling(billing);
        order.setCurrency(currency);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsTheCheckoutOverrideAsTheInvoiceIssueDate() {
        LocalDate override = LocalDate.of(2026, 8, 7);
        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(), new ArrayList<>(), store, override));
        JsonNode transaction = request.get().path("transaction");
        assertEquals("2026-08-07", transaction.path("invoice_date").asText());
        assertEquals("6250", transaction.path("invoice_number").asText());
        assertEquals("6250", transaction.path("custom_id").asText());
        assertEquals("PA", transaction.path("invoice_address").path("region").asText());
        assertEquals("test-token", request.get().path("private_token").asText());
        assertFalse(transaction.has("order_date"));
    }

    @Test
    void preservesTheProviderDefaultWhenThereIsNoOverride() {
        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(), new ArrayList<>(), store));
        assertFalse(request.get().path("transaction").has("invoice_date"));
        assertEquals(0, lookupCount.get());
    }

    @Test
    void sendsTheCommittedExtendedAmountOnceForMultipleUnits() {
        var line = new LineItem();
        line.product = new Product();
        line.product.value = "HR-QA-SUPPORT";
        line.quantity = new Quantity();
        line.quantity.value = 3;
        line.extendedPrice = new BigDecimal("30.75");
        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(), new ArrayList<>(List.of(line)), store));
        var sent = request.get().path("transaction").path("transaction_lines").get(0);
        assertEquals(3, sent.path("quantity").asInt());
        assertEquals(0, new BigDecimal("30.75").compareTo(sent.path("amount").decimalValue()));
    }

    @Test
    void reportsAProviderFailureWithoutReplayingTheTransactionOrExposingTheResponse() {
        responseStatus.set(503);
        responseBody.set("{\"error\":\"private provider details\"}");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orders.createInvoice(order, new Customer(), new ArrayList<>(), store));

        assertTrue(error.getMessage().contains("HTTP 503"));
        assertFalse(error.getMessage().contains("private provider details"));
        assertEquals(1, requestCount.get());
        assertEquals(3, lookupCount.get());
    }

    @Test
    void recoversTheExistingInvoiceAfterTaxamoAcceptsThePostButDropsTheResponse() {
        dropCreateResponse.set(true);
        lookupMatches.set("""
                {"transactions":[{"custom_id":"6250","key":"taxamo-reference","status":"C"}]}
                """);
        AtomicInteger detailRequests = new AtomicInteger();
        server.createContext("/api/v2/transactions/taxamo-reference/full", exchange -> {
            try (exchange) {
                detailRequests.incrementAndGet();
                respond(exchange, 200, """
                        {"transaction":{"key":"taxamo-reference","status":"C","invoice_image_url":"%s"}}
                        """.formatted(INVOICE_URL));
            }
        });

        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(), new ArrayList<>(), store));
        assertEquals(1, requestCount.get());
        assertEquals(2, lookupCount.get());
        assertEquals("key_or_custom_id=6250&limit=2", lookupQuery.get());
        assertEquals("test-token", lookupToken.get());
        assertEquals(1, detailRequests.get());
    }

    @Test
    void refusesToPickAnInvoiceWhenTaxamoReturnsMultipleMatchesForTheSameOrder() {
        responseStatus.set(503);
        lookupMatches.set("""
                {"transactions":[{"custom_id":"6250","key":"first","status":"C"},
                                 {"custom_id":"6250","key":"second","status":"C"}]}
                """);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orders.createInvoice(order, new Customer(), new ArrayList<>(), store));

        assertTrue(error.getMessage().contains("unique order match"));
        assertEquals(1, lookupCount.get());
        assertEquals(1, requestCount.get());
    }

    @Test
    void skipsRecoveryWhenTaxamoExplicitlyRejectsTheRequest() {
        responseStatus.set(400);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orders.createInvoice(order, new Customer(), new ArrayList<>(), store));

        assertTrue(error.getMessage().contains("HTTP 400"));
        assertEquals(0, lookupCount.get());
        assertEquals(1, requestCount.get());
    }

    @Test
    void distinguishesAStoredTransactionWithoutAnInvoiceFromAMalformedResponse() {
        responseBody.set("{\"transaction\":{\"key\":\"taxamo-reference\"}}");
        assertNull(orders.createInvoice(order, new Customer(), new ArrayList<>(), store));

        responseBody.set("<html>Unexpected response</html>");
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orders.createInvoice(order, new Customer(), new ArrayList<>(), store));
        assertTrue(error.getMessage().contains("invalid response"));
    }

    @Test
    void invoicesFrenchOrdersWithFreePickup() {
        order.getBilling().getCountry().setIsoCode("FR");
        LineItem merchandise = invoiceLine("CB100", "4.99");
        VtxTaxItem vat = new VtxTaxItem();
        vat.calculatedTax = 1.00;
        merchandise.getTaxes().add(vat);
        LineItem pickup = invoiceLine("SHIPPING", "0.00");

        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(),
                new ArrayList<>(List.of(merchandise, pickup)), store));

        JsonNode transaction = request.get().path("transaction");
        assertEquals("FR", transaction.path("billing_country_code").asText());
        JsonNode lines = transaction.path("transaction_lines");
        assertEquals(100.0 / 4.99, lines.get(0).path("tax_rate").asDouble(), 0.000001);
        assertEquals(0, lines.get(1).path("amount").decimalValue().signum());
        assertEquals(0.0, lines.get(1).path("tax_rate").asDouble());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
    }

    private LineItem invoiceLine(String code, String amount) {
        LineItem line = new LineItem();
        line.product = new Product();
        line.product.value = code;
        line.product.productClass = code;
        line.extendedPrice = new BigDecimal(amount);
        line.quantity = new Quantity();
        line.quantity.value = 1;
        line.setTaxes(new ArrayList<>());
        return line;
    }
}
