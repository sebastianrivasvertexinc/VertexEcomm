package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.Product.TaxMeasurementUnit;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaxServiceVtxVolumeTest {
    private final TaxConfiguration configuration = new TaxConfiguration();
    private final TaxServiceVtxImpl taxService = new TaxServiceVtxImpl() {
        @Override
        public TaxConfiguration getTaxConfiguration(MerchantStore store) {
            return configuration;
        }

        @Override
        public String getAuthentication(String clientId, String clientSecret, String authUrl) {
            return "test-token";
        }
    };
    private final MerchantStore store = new MerchantStore();
    private final Customer customer = new Customer();
    private final ProductService productService = mock(ProductService.class);
    private final AtomicReference<JsonNode> request = new AtomicReference<>();
    private HttpServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/vertex-ws/v2/supplies", exchange -> {
            try {
                request.set(new ObjectMapper().readTree(exchange.getRequestBody()));
                byte[] response = "{}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        configuration.setTaxCalcURL("http://127.0.0.1:" + server.getAddress().getPort() + "/vertex-ws/v2/supplies");
        Country country = new Country();
        country.setIsoCode("US");
        Billing billing = new Billing();
        billing.setCountry(country);
        billing.setState("PA");
        customer.setBilling(billing);

        ReflectionTestUtils.setField(taxService, "productService", productService);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void quotationSendsUnitVolumeAndOmitsItForUnmeasuredLinesAndShipping() throws Exception {
        OrderSummary summary = new OrderSummary();
        ShoppingCartItem weighedItem = cartItem(new BigDecimal("2"));
        weighedItem.getProduct().setTaxMeasurementUnit(TaxMeasurementUnit.POUNDS);
        summary.setProducts(List.of(cartItem(new BigDecimal("12.5")), weighedItem,
                cartItem(null), cartItem(BigDecimal.ZERO)));

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("QUOTATION", request.get().path("saleMessageType").asText());
        JsonNode lines = request.get().path("lineItems");
        assertUnitVolume(lines.get(0));
        assertPoundWeight(lines.get(1));
        assertFalse(lines.get(2).has("volume"));
        assertFalse(lines.get(3).has("volume"));
        assertEquals("SHIPPING", lines.get(4).path("product").path("value").asText());
        assertFalse(lines.get(4).has("volume"));
        assertFalse(lines.get(4).has("weight"));
    }

    @Test
    void invoiceResolvesUnitVolumeBySkuWithinTheStore() throws Exception {
        Product product = new Product();
        product.setProductWeight(new BigDecimal("12.5"));
        when(productService.getByCode("CB100", store)).thenReturn(product);
        Product weighedProduct = new Product();
        weighedProduct.setProductWeight(new BigDecimal("2"));
        weighedProduct.setTaxMeasurementUnit(TaxMeasurementUnit.POUNDS);
        when(productService.getByCode("WEIGHED", store)).thenReturn(weighedProduct);
        OrderProduct soldProduct = new OrderProduct();
        soldProduct.setSku("CB100");
        soldProduct.setProductQuantity(3);
        OrderProduct soldByWeight = new OrderProduct();
        soldByWeight.setSku("WEIGHED");
        soldByWeight.setProductQuantity(3);
        OrderProduct missingProduct = new OrderProduct();
        missingProduct.setSku("deleted-sku");
        Order order = new Order();
        order.setOrderProducts(new LinkedHashSet<>(List.of(soldProduct, soldByWeight, missingProduct)));
        OrderTotalSummary summary = new OrderTotalSummary();
        summary.setTotals(List.of());

        taxService.commitTax(order, customer, store, summary);

        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        JsonNode lines = request.get().path("lineItems");
        assertUnitVolume(lines.get(0));
        assertPoundWeight(lines.get(1));
        assertFalse(lines.get(2).has("volume"));
        assertFalse(lines.get(2).has("weight"));
    }

    @Test
    void quotationAndInvoiceLeaveLegacyJurisdictionSettingsToOSeries() throws Exception {
        ShoppingCartItem item = cartItem(null);
        Product product = item.getProduct();
        product.setSku("WINE");
        product.setSmartCategorizationConfirmation("""
                {"sku":"WINE","jurisdictionSettings":{"taxpayerId":"legacy","rules":[
                    {"country":"US","region":"PA","condition":{"code":"WINE-PA"},
                     "impositions":"Excise Tax","limitImpositions":true}
                ]}}
                """);
        configuration.setOseriesTaxpayerId("legacy");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(item));
        OrderProduct soldWine = new OrderProduct();
        soldWine.setSku("WINE");
        Order order = new Order();
        order.setOrderProducts(new LinkedHashSet<>(List.of(soldWine)));
        OrderTotalSummary totals = new OrderTotalSummary();
        totals.setTotals(List.of());
        when(productService.getByCode("WINE", store)).thenReturn(product);

        taxService.calculateTax(summary, customer, store, new Language());
        assertAutomaticTaxLine("QUOTATION");

        taxService.commitTax(order, customer, store, totals);
        assertAutomaticTaxLine("INVOICE");
    }

    private void assertAutomaticTaxLine(String messageType) {
        assertEquals(messageType, request.get().path("saleMessageType").asText());
        JsonNode line = request.get().at("/lineItems/0");
        assertEquals("WINE", line.at("/product/value").asText());
        assertFalse(line.has("impositionInclusions"));
        assertFalse(line.has("transactionCondition"));
    }

    private ShoppingCartItem cartItem(BigDecimal weight) {
        Product product = new Product();
        product.setProductWeight(weight);
        ShoppingCartItem item = new ShoppingCartItem();
        item.setProduct(product);
        item.setQuantity(3);
        return item;
    }

    private void assertUnitVolume(JsonNode line) {
        assertEquals(3, line.path("quantity").path("value").asInt());
        assertEquals("FO", line.path("volume").path("unitOfMeasure").asText());
        assertEquals(0, new BigDecimal("12.5").compareTo(line.path("volume").path("value").decimalValue()));
        assertFalse(line.has("weight"));
    }

    private void assertPoundWeight(JsonNode line) {
        assertEquals(3, line.path("quantity").path("value").asInt());
        assertEquals("KG", line.path("weight").path("unitOfMeasure").asText());
        assertEquals(0, new BigDecimal("0.90718474").compareTo(line.path("weight").path("value").decimalValue()));
        assertFalse(line.has("volume"));
    }
}
