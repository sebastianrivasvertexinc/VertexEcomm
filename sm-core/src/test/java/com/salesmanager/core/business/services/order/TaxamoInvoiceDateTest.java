package com.salesmanager.core.business.services.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaxamoInvoiceDateTest {
    private static final String INVOICE_URL = "https://invoice.example.test/demo.pdf";

    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<JsonNode> request = new AtomicReference<>();
    private final OrderServiceImpl orders = new OrderServiceImpl(mock(OrderRepository.class),
            mock(OrderProductDownloadRepository.class));
    private final MerchantStore store = new MerchantStore();
    private final Order order = new Order();
    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/transactions", exchange -> {
            try {
                request.set(json.readTree(exchange.getRequestBody()));
                byte[] response = json.createObjectNode().set("transaction", json.createObjectNode()
                        .put("invoice_image_url", INVOICE_URL)).toString().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();

        TaxConfiguration configuration = new TaxConfiguration();
        configuration.setTaxamoValidationURL("http://127.0.0.1:" + server.getAddress().getPort());
        TaxServiceVtx taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
        ReflectionTestUtils.setField(orders, "taxService", taxService);

        Country country = new Country();
        country.setIsoCode("US");
        Billing billing = new Billing();
        billing.setCountry(country);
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
        assertFalse(transaction.has("order_date"));
    }

    @Test
    void preservesTheProviderDefaultWhenThereIsNoOverride() {
        assertEquals(INVOICE_URL, orders.createInvoice(order, new Customer(), new ArrayList<>(), store));
        assertFalse(request.get().path("transaction").has("invoice_date"));
    }
}
