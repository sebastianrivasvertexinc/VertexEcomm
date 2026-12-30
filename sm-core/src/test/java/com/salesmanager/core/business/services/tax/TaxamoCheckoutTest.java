package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.tax.taxamo.Invoice;
import com.salesmanager.core.business.services.tax.taxamo.TaxamoClient;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class TaxamoCheckoutTest {
    private final TaxConfiguration configuration = new TaxConfiguration();
    private final MerchantStore store = new MerchantStore();
    private final TaxServiceVtxImpl service = spy(new TaxServiceVtxImpl());
    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        configuration.setTaxamoValidationURL("http://127.0.0.1:" + server.getAddress().getPort() + "/api/v2/");
        configuration.setTaxamoAuthToken("test-token");
        Currency usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        store.setCurrency(usd);
        doReturn(configuration).when(service).getTaxConfiguration(store);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void calculatesIndicativeCurrencyUsingTheV2PreviewEndpoint() throws Exception {
        AtomicReference<JsonNode> request = new AtomicReference<>();
        server.createContext("/api/v2/tax/calculate", exchange -> {
            request.set(new ObjectMapper().readTree(exchange.getRequestBody()));
            respond(exchange, 200, """
                    {"transaction":{"additional_currencies":{"invoice":{"currency_code":"EUR","amount":4.54}}}}
                    """);
        });

        Invoice conversion = service.currencyConversion(store, "FR", null, new BigDecimal("4.99"));

        assertEquals("EUR", conversion.currency_code);
        assertEquals(new BigDecimal("4.54"), conversion.amount);
        assertEquals("test-token", request.get().path("private_token").asText());
        assertEquals("FR", request.get().path("transaction").path("billing_country_code").asText());
        assertTrue(service.getRestCalls().getFirst().contains("/api/v2/tax/calculate"));
    }

    @Test
    void leavesTheIndicativeTotalUnavailableWhenTaxamoRejectsThePreview() throws Exception {
        server.createContext("/api/v2/tax/calculate", exchange -> respond(exchange, 429, "private provider response"));

        assertNull(service.currencyConversion(store, "FR", null, BigDecimal.ONE));
        String diagnostic = service.getRestCalls().getFirst();
        assertTrue(diagnostic.contains("HTTP 429"));
        assertFalse(diagnostic.contains("private provider response"));
    }

    @Test
    void sendsTheBillingCountryAndKeepsVatDetailsOutOfDiagnostics() {
        AtomicReference<String> query = new AtomicReference<>();
        AtomicReference<String> token = new AtomicReference<>();
        server.createContext("/api/v2/tax/vat_numbers/IE1234567V/validate", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            token.set(exchange.getRequestHeaders().getFirst("Private-Token"));
            respond(exchange, 200, "{\"buyer_tax_number_valid\":true,\"billing_country_code\":\"IE\"}");
        });
        Billing billing = new Billing();
        Country country = new Country();
        country.setIsoCode("IE");
        billing.setCountry(country);
        billing.setCompany("Example Company");
        billing.setVatNumber("IE1234567V");

        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(service, "validateBillingVat", billing, configuration));
        assertEquals("country_code=IE", query.get());
        assertEquals("test-token", token.get());
        String diagnostic = service.getRestCalls().getFirst();
        assertFalse(diagnostic.contains("IE1234567V"));
        assertFalse(diagnostic.contains("test-token"));
    }

    @Test
    void reviewsVatUsingItsCountryPrefixAndRetainsNestedResponseDetails() throws Exception {
        AtomicReference<String> query = new AtomicReference<>();
        server.createContext("/api/v2/tax/vat_numbers/EL123456789/validate", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            respond(exchange, 200, """
                    {"buyer_tax_number_valid":true,"buyer_tax_number":"EL 123 456 789",
                     "registration":{"names":["Example Company"]},"echo":"test-token"}
                    """);
        });

        var review = new TaxamoClient(configuration).reviewVatNumber("EL123456789", "IE");

        assertEquals("country_code=GR", query.get());
        assertEquals(Boolean.TRUE, review.valid());
        assertEquals("EL123456789", review.number());
        assertEquals("Example Company", review.details().at("/registration/names/0").asText());
        assertFalse(review.details().toString().contains("test-token"));
    }

    @Test
    void retainsProviderErrorDetailsWithoutConfirmingTheNumber() throws Exception {
        server.createContext("/api/v2/tax/vat_numbers/IE1234567V/validate", exchange ->
                respond(exchange, 503, """
                        {"buyer_tax_number_valid":true,"error":{"message":"Registry unavailable"}}
                        """));

        var review = new TaxamoClient(configuration).reviewVatNumber("IE1234567V", "IE");

        assertEquals(503, review.status());
        assertNull(review.valid());
        assertNull(review.number());
        assertEquals("Registry unavailable", review.details().at("/error/message").asText());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void committedOrderRevalidatesItsOwnBillingVat(boolean valid) throws Exception {
        AtomicReference<JsonNode> sent = new AtomicReference<>();
        server.createContext("/api/v2/tax/vat_numbers/FR12200000008/validate", exchange ->
                respond(exchange, 200, "{\"buyer_tax_number_valid\":" + valid + "}"));
        server.createContext("/supplies", exchange -> {
            sent.set(new ObjectMapper().readTree(exchange.getRequestBody()));
            respond(exchange, 200, "{\"data\":{\"lineItems\":[{}]}}");
        });
        configuration.setTaxCalcURL("http://127.0.0.1:" + server.getAddress().getPort() + "/supplies");
        doReturn("test-vertex-token").when(service).getAuthentication(configuration.getTaxCalcClientId(),
                configuration.getTaxCalcClientSecret(), configuration.getTaxAuthURL());

        Country france = new Country();
        france.setIsoCode("FR");
        store.setCode(MerchantStore.DEFAULT_STORE);
        store.setCountry(france);
        MerchantStoreService stores = mock(MerchantStoreService.class);
        doReturn(store).when(stores).getByCode(MerchantStore.DEFAULT_STORE);
        ReflectionTestUtils.setField(service, "merchantStoreService", stores);
        Billing billing = new Billing();
        billing.setCountry(france);
        billing.setState("Paris");
        billing.setCompany("Example Order Company");
        billing.setVatNumber("FR12200000008");
        billing.setIsVatValid(Boolean.toString(!valid));
        Order order = new Order();
        order.setBilling(billing);
        Customer customer = new Customer();
        customer.setBilling(new Billing());
        OrderTotalSummary summary = new OrderTotalSummary();
        summary.setTotals(List.of());

        service.commitTax(order, customer, store, summary);

        assertEquals(Boolean.toString(valid), billing.getIsVatValid());
        JsonNode buyer = sent.get().path("customer");
        // A company name defaults to business even when VAT validation fails.
        // Only a verified VAT number may appear in the registration list.
        assertTrue(buyer.path("customerCode").path("isBusinessIndicator").asBoolean());
        assertEquals(valid ? 1 : 0, buyer.path("taxRegistrations").size());
        if (valid) assertEquals("FR12200000008", buyer.at("/taxRegistrations/0/taxRegistrationNumber").asText());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        try (exchange) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
