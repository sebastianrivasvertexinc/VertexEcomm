package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.modules.integration.shipping.impl.StorePickupShippingQuote;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.Product.TaxMeasurementUnit;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration.AddressSource;
import com.salesmanager.core.business.exception.ServiceException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    private final MerchantStoreService merchantStoreService = mock(MerchantStoreService.class);
    private final AtomicReference<JsonNode> request = new AtomicReference<>();
    private final AtomicReference<String> quoteResponse = new AtomicReference<>("{}");
    private HttpServer server;

    @Test
    void adminQuoteIsAnonymousAndUsesTheCheckoutMeasurement() throws Exception {
        var product = new com.salesmanager.core.model.catalog.product.Product();
        product.setSku("CB100");
        product.setProductWeight(new BigDecimal("16"));
        taxService.quotePhiladelphiaProduct(configuration, "Vertex HQ", product, "Cola", new BigDecimal("1.25"));
        var sent = request.get();
        assertEquals("QUOTATION", sent.path("saleMessageType").asText());
        assertEquals("SALE", sent.path("transactionType").asText());
        assertEquals(1, sent.path("seller").size());
        assertEquals("Vertex HQ", sent.at("/seller/company").asText());
        assertEquals("Philadelphia", sent.at("/customer/destination/city").asText());
        assertFalse(sent.path("customer").has("customerCode"));
        assertFalse(sent.has("documentNumber"));
        assertEquals(1, sent.path("lineItems").size());
        assertEquals(1, sent.at("/lineItems/0/lineItemNumber").asInt());
        assertEquals("CB100", sent.at("/lineItems/0/product/value").asText());
        assertEquals("Cola", sent.at("/lineItems/0/product/productClass").asText());
        assertEquals(16, sent.at("/lineItems/0/volume/value").asInt());
        assertEquals(1.25, sent.at("/lineItems/0/extendedPrice").asDouble());
    }

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/vertex-ws/v2/supplies", exchange -> {
            try {
                request.set(new ObjectMapper().readTree(exchange.getRequestBody()));
                byte[] response = quoteResponse.get().getBytes(StandardCharsets.UTF_8);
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
        store.setCountry(country);

        ReflectionTestUtils.setField(taxService, "productService", productService);
        ReflectionTestUtils.setField(taxService, "merchantStoreService", merchantStoreService);
        when(merchantStoreService.getByCode(MerchantStore.DEFAULT_STORE)).thenReturn(store);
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
        ShippingSummary shipping = new ShippingSummary();
        shipping.setShippingOption("ground");
        shipping.setShipping(new BigDecimal("7.50"));
        summary.setShippingSummary(shipping);

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("QUOTATION", request.get().path("saleMessageType").asText());
        assertEquals("US", request.get().at("/customer/destination/country").asText());
        assertFalse(request.get().path("seller").has("physicalOrigin"));
        JsonNode lines = request.get().path("lineItems");
        assertLineNumbers(lines, 5);
        assertUnitVolume(lines.get(0));
        assertPoundWeight(lines.get(1));
        assertFalse(lines.get(2).has("volume"));
        assertFalse(lines.get(3).has("volume"));
        assertEquals("SHIPPING", lines.get(4).path("product").path("value").asText());
        assertEquals("SHIPPING", lines.get(4).at("/product/productClass").asText());
        assertEquals(7.5, lines.get(4).path("extendedPrice").asDouble());
        assertFalse(lines.get(4).has("volume"));
        assertFalse(lines.get(4).has("weight"));
    }

    @Test
    void pickupQuotationUsesPhysicalOriginAndOmitsShippingEvenWithACarrierInTheSummary() throws Exception {
        setStoreAddress("STOREFRONT", "US", "King of Prussia");
        configurePickupOrigin();
        merchantStoreService.getByCode("1234").setBusinessAddress(true);
        configuration.setDestinationSource(AddressSource.SHIPPING);
        configuration.setAdministrativeDestinationSource(AddressSource.SHIPPING);
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        customer.setDelivery(delivery("US", "Lone Tree"));
        customer.getDelivery().setCompany("Unused shipping address");
        ShippingSummary shipping = new ShippingSummary();
        shipping.setShippingModule("customWeightBased");
        shipping.setShippingOptionCode(StorePickupShippingQuote.MODULE_CODE);
        shipping.setShipping(BigDecimal.ZERO);
        shipping.setDeliveryAddress(delivery("US", "Lone Tree"));
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        summary.setShippingSummary(shipping);

        var pickup = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;

        assertEquals("QUOTATION", request.get().path("saleMessageType").asText());
        assertLineNumbers(request.get().path("lineItems"), 1);
        JsonNode physicalOrigin = request.get().at("/seller/physicalOrigin");
        assertEquals("1201 Filbert Street", physicalOrigin.path("streetAddress1").asText());
        assertEquals(physicalOrigin, request.get().at("/customer/destination"));
        assertEquals(physicalOrigin, request.get().at("/customer/administrativeDestination"));
        assertEquals("Store pickup", pickup.destination().source());
        assertFalse(pickup.businessIndicator());
        assertEquals("1234", pickup.destination().storeCode());
        assertEquals("Daves Philly BU", pickup.destination().storeName());
        assertEquals(pickup.physicalOrigin().storeCode(), pickup.destination().storeCode());

        shipping.setShippingOptionCode("ground");
        var delivery = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;

        assertEquals(2, request.get().path("lineItems").size());
        assertEquals("SHIPPING", request.get().at("/lineItems/1/product/productClass").asText());
        assertEquals("Lone Tree", request.get().at("/customer/destination/city").asText());
        assertEquals("Lone Tree", request.get().at("/customer/administrativeDestination/city").asText());
        assertEquals("Shipping address", delivery.destination().source());
        assertNull(delivery.destination().storeCode());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void pickupInvoiceUsesPhysicalOriginWhenConfiguredAndOmitsPersistedShippingTotals(boolean hasRouting) throws Exception {
        setStoreAddress("STOREFRONT", "US", "King of Prussia");
        if (hasRouting) {
            configurePickupOrigin();
            configuration.setAdministrativeDestinationSource(AddressSource.HQ);
        }
        Order order = new Order();
        order.setShippingModuleCode(StorePickupShippingQuote.MODULE_CODE);
        order.setDelivery(delivery("US", "Lone Tree"));
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        OrderTotal shipping = new OrderTotal();
        shipping.setOrderTotalCode("order.total.shipping");
        shipping.setValue(BigDecimal.ZERO);
        OrderTotalSummary summary = new OrderTotalSummary();
        summary.setTotals(List.of(shipping));

        taxService.commitTax(order, customer, store, summary);

        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        assertLineNumbers(request.get().path("lineItems"), 1);
        assertEquals(hasRouting ? "Philadelphia" : "King of Prussia", request.get().at("/customer/destination/city").asText());
        if (hasRouting) {
            assertEquals("1234", order.invoiceSeller().getCode());
            assertEquals(request.get().at("/seller/physicalOrigin"), request.get().at("/customer/destination"));
            assertFalse(request.get().path("customer").has("administrativeDestination"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR12345678903", "HR12345678901", "12345678903", ""})
    void croatianPickupUsesTheSameSellerRegistrationForQuoteAndCommit(String vat) throws Exception {
        setStoreAddress("DEFAULT", "US", "King of Prussia");
        store.setStorename("HQ");
        configuration.setOseriesTaxpayerCode("Selected taxpayer");
        MerchantStore origin = new MerchantStore(503, "HR_TEST", "Zagreb seller");
        origin.setCountry(country("HR"));
        origin.setStorecity("Zagreb");
        origin.setVatNumber(vat);
        when(merchantStoreService.getByCode(origin.getCode())).thenReturn(origin);
        configuration.setPhysicalOriginSource(AddressSource.forStore(origin.getCode()));
        configuration.setDestinationSource(AddressSource.SHIPPING);
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        ShippingSummary shipping = new ShippingSummary();
        shipping.setShippingModule(StorePickupShippingQuote.MODULE_CODE);
        OrderSummary summary = new OrderSummary();
        summary.setShippingSummary(shipping);
        summary.setProducts(List.of(cartItem(null)));
        taxService.calculateTax(summary, customer, store, new Language());
        JsonNode quoted = request.get().path("seller");

        Order order = new Order();
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        order.setShippingModuleCode(StorePickupShippingQuote.MODULE_CODE);
        taxService.commitTax(order, customer, store, new OrderTotalSummary());
        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        assertEquals(quoted, request.get().path("seller"));
        if ("HR12345678903".equals(vat)) {
            assertEquals("Selected taxpayer", quoted.path("company").asText());
            assertEquals(vat, quoted.at("/taxRegistrations/0/taxRegistrationNumber").asText());
            assertEquals("HR", quoted.at("/taxRegistrations/0/isoCountryCode").asText());
            assertTrue(quoted.at("/taxRegistrations/0/hasPhysicalPresenceIndicator").asBoolean());
        } else {
            assertEquals("Selected taxpayer", quoted.path("company").asText());
            assertFalse(quoted.has("taxRegistrations"));
        }
    }

    private void configurePickupOrigin() throws ServiceException {
        MerchantStore pickupStore = new MerchantStore();
        pickupStore.setCode("1234");
        pickupStore.setStorename("Daves Philly BU");
        pickupStore.setCountry(country("US"));
        pickupStore.setStorestateprovince("PA");
        pickupStore.setStorecity("Philadelphia");
        pickupStore.setStorepostalcode("19107");
        pickupStore.setStoreaddress("1201 Filbert Street");
        when(merchantStoreService.getByCode(pickupStore.getCode())).thenReturn(pickupStore);
        configuration.setPhysicalOriginSource(AddressSource.forStore(pickupStore.getCode()));
        assertEquals(pickupStore, taxService.checkoutInvoiceSeller(store));
    }

    @Test
    void sellingStoreUsesMerchantOriginAndShippingWithoutAPreset() throws Exception {
        setStoreAddress("FR1", "FR", "Paris");
        configuration.setPhysicalOriginSource(AddressSource.SELLER);
        configuration.setAdministrativeOriginSource(AddressSource.SELLER);
        configuration.setAdministrativeDestinationSource(AddressSource.NONE);
        var delivery = delivery("FR", "Lyon");
        delivery.setAddress("18 Delivery Avenue");
        delivery.setPostalCode("69002");
        customer.setDelivery(delivery);
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");

        var routing = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;

        assertEquals("FR1", routing.physicalOrigin().storeCode());
        assertEquals("Selling store", routing.administrativeOrigin().source());
        assertEquals("Paris", request.get().at("/seller/physicalOrigin/city").asText());
        assertEquals("Lyon", routing.destination().city());
        assertEquals("18 Delivery Avenue", routing.destination().street());
        assertEquals("69002", routing.destination().postalCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"US", "FR"})
    void defaultSellerSendsOnlyTaxpayerOnBothMessages(String countryCode) throws Exception {
        setStoreAddress("DEFAULT", "US", "King of Prussia");
        store.setStorename("Vertex HQ");
        store.setStoreaddress("HQ address must not be sent");
        configuration.setOseriesTaxpayerCode("Independent company");
        var shipTo = delivery(countryCode, "US".equals(countryCode) ? "Philadelphia" : "Paris");
        if ("US".equals(countryCode)) shipTo.setState("PA");
        customer.setDelivery(shipTo);
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        var routing = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;
        JsonNode quote = request.get();
        assertNull(routing.administrativeOrigin());
        assertNull(routing.physicalOrigin());
        assertNull(routing.administrativeDestination());

        configuration.setPhysicalOriginSource(AddressSource.NONE);
        configuration.setAdministrativeOriginSource(AddressSource.NONE);
        Order order = new Order();
        order.setDelivery(shipTo);
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        OrderTotalSummary totals = new OrderTotalSummary();
        totals.setTotals(List.of());
        var invoice = taxService.commitTax(order, customer, store, totals);
        assertEquals("US", invoice.physicalOriginCountry);
        assertEquals("DEFAULT", order.invoiceSeller().getCode());
        assertEquals("Independent company", routing.taxpayerCode());
        assertEquals("Independent company", order.getOseriesTaxpayerCode());
        assertEquals(routing, order.getOseriesRouting());
        for (JsonNode message : List.of(quote, request.get())) {
            assertEquals(new ObjectMapper().readTree("{\"company\":\"Independent company\"}"), message.path("seller"));
            assertFalse(message.toString().contains("HQ address must not be sent"));
            assertFalse(message.path("customer").has("administrativeDestination"));
            assertEquals(shipTo.getCity(), message.at("/customer/destination/city").asText());
        }
    }

    @Test
    void headquartersQuoteKeepsExplicitLocalAdministrativeDestination() throws Exception {
        TaxConfiguration saved = new TaxConfiguration();
        saved.setOseriesTaxpayerCode("Vertex HQ");
        configuration.copyAddressRoutingFrom(new ObjectMapper().readValue(saved.toJSONString(), TaxConfiguration.class));
        setStoreAddress("STOREFRONT", "DE", "Berlin");
        MerchantStore headquarters = new MerchantStore();
        headquarters.setHeadquarters(true);
        headquarters.setStorename("Vertex HQ");
        configuration.setAdministrativeDestinationSource(AddressSource.LOCAL);
        headquarters.setCountry(country("US"));
        headquarters.setStorecity("Philadelphia");
        when(merchantStoreService.getByCode(MerchantStore.DEFAULT_STORE)).thenReturn(headquarters);
        when(merchantStoreService.findLocalStores("STOREFRONT", "FR")).thenReturn(List.of(localStore()));
        customer.setDelivery(delivery("DE", "Berlin"));
        ShippingSummary shipping = new ShippingSummary();
        shipping.setDeliveryAddress(delivery("FR", "Paris"));
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());
        summary.setShippingSummary(shipping);

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("Vertex HQ", request.get().at("/seller/company").asText());
        assertEquals(1, request.get().path("seller").size());
        assertEquals("Lyon", request.get().at("/customer/administrativeDestination/city").asText());
        assertEquals("Paris", request.get().at("/customer/destination/city").asText());
        assertFalse(request.get().at("/customer/destination").has("mainDivision"));
    }

    @Test
    void quoteKeepsEngineSitusSeparateFromResolvedStoreAddresses() throws Exception {
        configuration.setAdministrativeDestinationSource(AddressSource.NONE);
        configuration.setPhysicalOriginSource(AddressSource.forStore("WEST"));
        setStoreAddress("HQ", "US", "Philadelphia");
        MerchantStore warehouse = new MerchantStore();
        warehouse.setCode("WEST");
        warehouse.setStorename("West fulfillment store");
        warehouse.setCountry(country("US"));
        warehouse.setStorestateprovince("CA");
        when(merchantStoreService.getByCode("WEST")).thenReturn(warehouse);
        customer.setDelivery(delivery("US", "San Francisco"));
        quoteResponse.set("""
                {"data":{"lineItems":[
                  {"taxes":[{"situs":"DESTINATION"},{"situs":"ADMINISTRATIVE_ORIGIN"}]},
                  {"taxes":[{"situs":"DESTINATION"}]}
                ]}}
                """);
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());

        var routing = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;

        assertEquals(List.of("ADMINISTRATIVE_ORIGIN", "DESTINATION"), routing.situs());
        assertEquals("West fulfillment store", routing.physicalOrigin().storeName());
        assertEquals("WEST", routing.physicalOrigin().storeCode());
        assertEquals("CA", routing.physicalOrigin().region());
        assertEquals("US", routing.physicalOrigin().country());
        assertNull(routing.administrativeOrigin());
        assertEquals("Shipping address", routing.destination().source());
        assertEquals(true, routing.alternativeAddresses());
        assertNull(routing.administrativeDestination());
        assertEquals("CA", request.get().at("/seller/physicalOrigin/mainDivision").asText());
    }

    @Test
    void billingCompanySetsUsBusinessFlagWithoutVatOrExemptionAndClearsOnRemoval() throws Exception {
        setStoreAddress("DEFAULT", "US", "King of Prussia");
        configuration.setOseriesTaxpayerCode("DavesEcomm HQ");
        var shipTo = delivery("US", "Philadelphia");
        customer.setDelivery(shipTo);
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        for (String company : new String[]{null, "Example buyer", "   ", ""}) {
            boolean business = "Example buyer".equals(company);
            customer.getBilling().setCompany(company);
            var quote = taxService.calculateTax(summary, customer, store, new Language());
            assertEquals(business, quote.taxRouting.businessIndicator());
            JsonNode quoted = request.get().path("customer");
            assertEquals(Boolean.toString(business), quoted.at("/customerCode/isBusinessIndicator").asText());
            assertFalse(quoted.path("isTaxExempt").asBoolean(true));
            assertTrue(quoted.path("taxRegistrations").isEmpty());
            assertNull(customer.getBilling().getIsVatValid());

            Order order = new Order();
            order.setBilling(customer.getBilling());
            order.setDelivery(shipTo);
            order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
            OrderTotalSummary totals = new OrderTotalSummary();
            totals.setTotals(List.of());
            totals.recordTaxRouting(quote.taxRouting);
            taxService.commitTax(order, customer, store, totals);
            assertEquals(quoted, request.get().path("customer"));
            assertEquals(business, order.getOseriesRouting().businessIndicator());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "'', Philadelphia Retailer, , true, true",
            "'', Philadelphia Retailer, false, true, false",
            "Billing Retailer, '', false, false, false",
            "Billing Retailer, Philadelphia Retailer, false, true, false",
            "'', '  ', , true, false",
            "'', '', true, true, true",
            "'', '', true, false, true",
            "'', Philadelphia Retailer, true, true, true",
            "'', Hidden retailer, , false, false"
    })
    void businessSelectionAndActiveShippingCompanyReachBothMessages(
            String billingCompany, String shippingCompany, Boolean choice, boolean separate, boolean expected) throws Exception {
        setStoreAddress("DEFAULT", "US", "King of Prussia");
        customer.getBilling().setCompany(billingCompany);
        var shipTo = delivery("US", "Philadelphia");
        shipTo.setCompany(shippingCompany);
        customer.setDelivery(shipTo);
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        var summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        summary.setBusinessCustomer(choice);
        summary.setShipToBillingAddress(!separate);
        var quote = taxService.calculateTax(summary, customer, store, new Language());
        assertEquals("QUOTATION", request.get().path("saleMessageType").asText());
        var buyer = request.get().path("customer");
        assertEquals(Boolean.toString(expected), buyer.at("/customerCode/isBusinessIndicator").asText());
        assertEquals(expected, quote.taxRouting.businessIndicator());
        assertFalse(buyer.path("isTaxExempt").asBoolean(true));
        assertTrue(buyer.path("taxRegistrations").isEmpty());

        var order = new Order();
        order.setBilling(customer.getBilling());
        order.setDelivery(separate ? shipTo : delivery("US", "Billing city"));
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        var totals = new OrderTotalSummary();
        totals.setTotals(List.of());
        totals.setBusinessCustomer(choice);
        taxService.commitTax(order, customer, store, totals);
        assertEquals(Boolean.toString(expected), request.get().at("/customer/customerCode/isBusinessIndicator").asText());

        totals.recordTaxRouting(quote.taxRouting);
        // The final invoice must use the server quote even if the form choice is no longer available.
        totals.setBusinessCustomer(null);
        taxService.commitTax(order, customer, store, totals);
        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        assertEquals(buyer, request.get().path("customer"));
        assertEquals(expected, order.getOseriesRouting().businessIndicator());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void businessStoreOnlyFlagsCustomerDestinationsAndCarriesThroughToInvoice(boolean administrative) throws Exception {
        setStoreAddress("DEFAULT", "US", "King of Prussia");
        configurePickupOrigin();
        var philly = merchantStoreService.getByCode("1234");
        philly.setBusinessAddress(true);
        customer.setDelivery(delivery("US", "Philadelphia"));
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        assertFalse(taxService.calculateTax(summary, customer, store, new Language()).taxRouting.businessIndicator());

        String source = AddressSource.forStore(philly.getCode());
        if (administrative) configuration.setAdministrativeDestinationSource(source);
        else configuration.setDestinationSource(source);
        var routing = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;
        assertTrue(routing.businessIndicator());
        var buyer = request.get().path("customer");
        assertTrue(buyer.at("/customerCode/isBusinessIndicator").asBoolean());
        assertFalse(buyer.path("isTaxExempt").asBoolean(true));
        assertTrue(buyer.path("taxRegistrations").isEmpty());
        Order order = new Order();
        order.setBilling(customer.getBilling());
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        OrderTotalSummary totals = new OrderTotalSummary();
        totals.setTotals(List.of());
        taxService.commitTax(order, customer, store, totals);
        assertTrue(request.get().at("/customer/customerCode/isBusinessIndicator").asBoolean());

        summary.setBusinessCustomer(false);
        assertFalse(taxService.calculateTax(summary, customer, store, new Language()).taxRouting.businessIndicator());
        summary.setBusinessCustomer(null);
        philly.setBusinessAddress(false);
        philly.setHeadquarters(true);
        totals.recordTaxRouting(routing);
        taxService.commitTax(order, customer, store, totals);
        assertEquals(buyer, request.get().path("customer"));
        assertTrue(order.getOseriesRouting().businessIndicator());
        assertFalse(taxService.calculateTax(summary, customer, store, new Language()).taxRouting.businessIndicator());
    }

    @Test
    void finalSummaryKeepsTaxpayerAndFourAddressesTogetherOnCommit() throws Exception {
        setStoreAddress("DEFAULT", "US", "HQ");
        configurePickupOrigin();
        configuration.setOseriesTaxpayerCode("VTX");
        configuration.setOseriesTaxpayerName("Example company");
        configuration.setAdministrativeOriginSource(AddressSource.BILLING);
        configuration.setAdministrativeDestinationSource(AddressSource.SELLER);
        customer.getBilling().setCity("Harrisburg");
        customer.setDelivery(delivery("US", "Pittsburgh"));
        quoteResponse.set("{\"data\":{\"lineItems\":[{}]}}");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of(cartItem(null)));
        var routing = taxService.calculateTax(summary, customer, store, new Language()).taxRouting;
        var quote = request.get();
        assertEquals("VTX", routing.taxpayerCode());
        assertEquals("Example company", routing.taxpayerName());
        assertEquals("Harrisburg", routing.administrativeOrigin().city());
        assertEquals("Philadelphia", routing.physicalOrigin().city());
        assertEquals("HQ", routing.administrativeDestination().city());
        assertEquals("Pittsburgh", routing.destination().city());

        OrderTotalSummary totals = new OrderTotalSummary();
        totals.recordTaxRouting(routing);
        totals.setTotals(List.of());
        configuration.setOseriesTaxpayerCode("Changed after quote");
        configuration.setAdministrativeOriginSource(AddressSource.NONE);
        configuration.setPhysicalOriginSource(AddressSource.NONE);
        configuration.setDestinationSource(AddressSource.BILLING);
        configuration.setAdministrativeDestinationSource(AddressSource.NONE);
        Order order = new Order();
        order.setOrderProducts(new LinkedHashSet<>(List.of(new OrderProduct())));
        var transaction = taxService.commitTax(order, customer, store, totals);
        assertEquals(quote.path("seller"), request.get().path("seller"));
        assertEquals(quote.at("/customer/destination"), request.get().at("/customer/destination"));
        assertEquals(quote.at("/customer/administrativeDestination"), request.get().at("/customer/administrativeDestination"));
        assertEquals("1234", order.invoiceSeller().getCode());
        assertEquals("VTX", order.getOseriesTaxpayerCode());
        assertEquals(routing, transaction.taxRouting);
        assertEquals(routing, order.getOseriesRouting());
    }

    @Test
    void localInvoiceUsesOrderDeliveryAndSavedOverrides() throws Exception {
        TaxConfiguration saved = new TaxConfiguration();
        saved.setAdministrativeOriginSource(AddressSource.LOCAL);
        saved.setPhysicalOriginSource(AddressSource.LOCAL);
        saved.setAdministrativeDestinationSource(AddressSource.NONE);
        saved.setDestinationSource(AddressSource.BILLING);
        TaxConfiguration reloaded = new ObjectMapper().readValue(saved.toJSONString(), TaxConfiguration.class);
        configuration.copyAddressRoutingFrom(reloaded);
        setStoreAddress("HQ", "US", "Philadelphia");
        when(merchantStoreService.findLocalStores("HQ", "FR")).thenReturn(List.of(localStore()));
        customer.setDelivery(delivery("DE", "Berlin"));
        Order order = new Order();
        order.setDelivery(delivery("FR", "Paris"));
        order.setOrderProducts(new LinkedHashSet<>());
        OrderTotalSummary summary = new OrderTotalSummary();
        summary.setTotals(List.of());

        taxService.commitTax(order, customer, store, summary);

        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        assertEquals("FR", order.invoiceSeller().getCode());
        assertEquals("Lyon", request.get().at("/seller/administrativeOrigin/city").asText());
        assertEquals("Lyon", request.get().at("/seller/physicalOrigin/city").asText());
        assertEquals("US", request.get().at("/customer/destination/country").asText());
        assertFalse(request.get().path("customer").has("administrativeDestination"));
    }

    @Test
    void headquartersCanQuoteWithoutLocalStoreButLocalOriginNeedsAMatch() throws Exception {
        setStoreAddress("HQ", "US", "Philadelphia");
        customer.setDelivery(delivery("FR", "Paris"));
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("Paris", request.get().at("/customer/destination/city").asText());
        assertFalse(request.get().path("customer").has("administrativeDestination"));
        request.set(null);
        configuration.setAdministrativeOriginSource(AddressSource.LOCAL);
        configuration.setPhysicalOriginSource(AddressSource.LOCAL);
        var failure = assertThrows(ServiceException.class,
                () -> taxService.calculateTax(summary, customer, store, new Language()));
        assertEquals("message.checkout.tax.routing.unavailable", failure.getMessageCode());
        assertTrue(failure.getMessage().contains("physical origin"));
        assertTrue(failure.getMessage().contains("destination country FR"));
        assertNull(request.get());
    }

    @Test
    void explicitDefaultAddressDoesNotChangeTaxpayer() throws Exception {
        setStoreAddress("DEFAULT", "US", "Philadelphia");
        store.setStorename("Vertex HQ");
        configuration.setOseriesTaxpayerCode("Other taxpayer");
        configuration.setAdministrativeOriginSource(AddressSource.SELLER);
        configuration.setPhysicalOriginSource(AddressSource.forStore("DEFAULT"));
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("Other taxpayer", request.get().at("/seller/company").asText());
        assertEquals("Philadelphia", request.get().at("/seller/physicalOrigin/city").asText());
        assertEquals("Philadelphia", request.get().at("/seller/administrativeOrigin/city").asText());
        assertEquals("US", request.get().at("/customer/destination/country").asText());
    }

    @Test
    void domesticFranceQuoteUsesStandaloneStore3433ForBothOrigins() throws Exception {
        setStoreAddress("3433", "FR", "Paris");
        customer.getBilling().setCountry(country("FR"));
        customer.setDelivery(delivery("FR", "Lyon"));
        configuration.setAdministrativeOriginSource(AddressSource.LOCAL);
        configuration.setPhysicalOriginSource(AddressSource.LOCAL);
        when(merchantStoreService.findLocalStores("3433", "FR")).thenReturn(List.of());
        quoteResponse.set("{\"data\":{\"lineItems\":[{\"taxes\":[{\"situs\":\"DESTINATION\"}]}]}}");
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());

        var quote = taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("FR", request.get().at("/seller/administrativeOrigin/country").asText());
        assertEquals("Paris", request.get().at("/seller/physicalOrigin/city").asText());
        assertEquals("Lyon", request.get().at("/customer/destination/city").asText());
        assertEquals("3433", quote.taxRouting.physicalOrigin().storeCode());
    }

    private void setStoreAddress(String code, String country, String city) {
        store.setCode(code);
        store.setCountry(country(country));
        store.setStorecity(city);
    }

    @Test
    void explicitStoreUsesItsSavedAddressForBothSellerOrigins() throws Exception {
        TaxConfiguration saved = new TaxConfiguration();
        saved.setAdministrativeOriginSource(AddressSource.forStore("FR"));
        saved.setPhysicalOriginSource(AddressSource.forStore("FR"));
        saved.setAdministrativeDestinationSource(AddressSource.NONE);
        TaxConfiguration reloaded = new ObjectMapper().readValue(saved.toJSONString(), TaxConfiguration.class);
        configuration.copyAddressRoutingFrom(reloaded);
        when(merchantStoreService.getByCode("FR")).thenReturn(localStore());
        customer.setDelivery(delivery("DE", "Berlin"));
        OrderSummary summary = new OrderSummary();
        summary.setProducts(List.of());

        taxService.calculateTax(summary, customer, store, new Language());

        assertEquals("Lyon", request.get().at("/seller/administrativeOrigin/city").asText());
        assertEquals("Lyon", request.get().at("/seller/physicalOrigin/city").asText());
        assertEquals("Berlin", request.get().at("/customer/destination/city").asText());
    }

    private MerchantStore localStore() {
        MerchantStore local = new MerchantStore();
        local.setCode("FR");
        local.setParent(store);
        local.setCountry(country("FR"));
        local.setStorecity("Lyon");
        return local;
    }

    private static Delivery delivery(String country, String city) {
        Delivery delivery = new Delivery();
        delivery.setCountry(country(country));
        delivery.setCity(city);
        return delivery;
    }

    private static Country country(String code) {
        Country country = new Country();
        country.setIsoCode(code);
        return country;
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
        soldProduct.setOneTimeCharge(new BigDecimal("10.25"));
        OrderProduct soldByWeight = new OrderProduct();
        soldByWeight.setSku("WEIGHED");
        soldByWeight.setProductQuantity(3);
        OrderProduct missingProduct = new OrderProduct();
        missingProduct.setSku("deleted-sku");
        Order order = new Order();
        order.setOrderProducts(new LinkedHashSet<>(List.of(soldProduct, soldByWeight, missingProduct)));
        OrderTotalSummary summary = new OrderTotalSummary();
        OrderTotal shipping = new OrderTotal();
        shipping.setOrderTotalCode("order.total.shipping");
        shipping.setModule("shipping");
        shipping.setValue(new BigDecimal("7.50"));
        summary.setTotals(List.of(shipping));

        taxService.commitTax(order, customer, store, summary);

        assertEquals("INVOICE", request.get().path("saleMessageType").asText());
        JsonNode lines = request.get().path("lineItems");
        assertLineNumbers(lines, 4);
        assertUnitVolume(lines.get(0));
        assertEquals(10.25, lines.get(0).path("unitPrice").asDouble());
        assertEquals(30.75, lines.get(0).path("extendedPrice").asDouble());
        assertPoundWeight(lines.get(1));
        assertFalse(lines.get(2).has("volume"));
        assertFalse(lines.get(2).has("weight"));
        assertEquals("SHIPPING", lines.get(3).at("/product/productClass").asText());
        assertEquals("shipping", lines.get(3).at("/product/value").asText());
        assertEquals(7.5, lines.get(3).path("extendedPrice").asDouble());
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

    private static void assertLineNumbers(JsonNode lines, int count) {
        assertEquals(count, lines.size());
        for (int i = 0; i < count; i++) {
            assertEquals(i + 1, lines.get(i).path("lineItemNumber").asInt());
        }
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
