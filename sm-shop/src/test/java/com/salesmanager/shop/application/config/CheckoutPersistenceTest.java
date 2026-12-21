package com.salesmanager.shop.application.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.modules.email.HtmlEmailSender;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.catalog.product.availability.ProductAvailabilityService;
import com.salesmanager.core.business.services.catalog.product.availability.ProductStockService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.services.system.EmailService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.repositories.catalog.product.ProductRepository;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.ProductCriteria;
import com.salesmanager.core.model.catalog.product.RentalStatus;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.image.ProductImage;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.price.ProductPriceDescription;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.CheckoutTaxRouting;
import com.salesmanager.core.model.order.OrderChannel;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration.AddressSource;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.admin.controller.merchant.MerchantStoreController;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.store.controller.order.ShoppingOrderConfirmationController;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureTestRestTemplate
@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
@Transactional
class CheckoutPersistenceTest {
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private WebApplicationContext web;
    @Autowired
    private ProductRepository products;
    @Autowired
    private OrderService orderService;
    @Autowired
    private MerchantStoreService merchantStores;
    @Autowired
    private ProductStockService productStock;
    @Autowired
    private ProductAvailabilityService inventory;
    @Autowired
    private TransactionOperations transactions;
    @Autowired
    private MerchantConfigurationService merchantConfiguration;
    @Autowired
    private TaxService taxService;
    @Autowired
    private TaxServiceVtx taxServiceVtx;
    @Autowired
    private VertexEInvoiceDocuments invoiceDocuments;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private VertexFranceSandbox franceSandbox;
    @Autowired
    private ShoppingOrderConfirmationController confirmationController;
    @Autowired
    private MerchantStoreController merchantStoreController;
    @Autowired
    private EmailService emailService;
    @MockitoBean
    private HtmlEmailSender htmlEmailSender;
    @Autowired
    @Qualifier("productSearchService")
    private SearchService productSearch;

    @Test
    @WithMockUser(roles = "STORE")
    void prefillsTheFrenchStoreVatAndPersistsAnEditedValue() throws Exception {
        MerchantStore activeStore = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore store = entityManager.find(MerchantStore.class, activeStore.getId());
        Country france = entityManager.createQuery("select c from Country c where c.isoCode = 'FR'", Country.class)
                .getSingleResult();
        store.setCountry(france);
        store.setZone(null);
        store.setStorestateprovince("Île-de-France");
        store.setVatNumber(null);
        var request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, store);
        request.setAttribute(Constants.LANGUAGE, store.getDefaultLanguage());
        request.setAttribute("MENUMAP", Map.of());
        var response = new MockHttpServletResponse();
        var model = new ExtendedModelMap();
        merchantStoreController.displayMerchantStore(model, request, response, Locale.ENGLISH);
        String configuredVat = HardcodedValueFetcher.configuredSellerVat("FR");
        assertTrue(configuredVat != null && configuredVat.startsWith("FR"));
        assertEquals(configuredVat, model.getAttribute("storeVatNumber"));
        assertEquals(null, store.getVatNumber());

        Integer storeId = store.getId();
        store.setVatNumber("FR88100000009");
        request.setParameter("vatNumber", store.getVatNumber());
        var binding = new BeanPropertyBindingResult(store, "store");
        merchantStoreController.saveMerchantStore(store, binding, new ExtendedModelMap(), request, response, Locale.ENGLISH);
        assertFalse(binding.hasErrors(), binding.toString());
        entityManager.flush();
        entityManager.clear();
        assertEquals("FR88100000009", entityManager.find(MerchantStore.class, storeId).getVatNumber());
    }

    @Test
    @WithMockUser(roles = "STORE")
    void aNewStoreStartsWithEmailOffEvenWhenTheActiveStoreHasItEnabled() throws Exception {
        MerchantStore activeStore = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        emailService.setEmailDeliveryEnabled(activeStore, true);
        MerchantStore store = new MerchantStore();
        store.setCode("SMTP_DISABLED_TEST");
        store.setStorename("SMTP disabled test store");
        store.setStoreEmailAddress("seller@example.test");
        store.setStorephone("5550100");
        store.setStorecity("Test city");
        store.setStorepostalcode("12345");
        store.setCountry(activeStore.getCountry());
        store.setStorestateprovince("Test province");
        store.setCurrency(activeStore.getCurrency());
        store.setDefaultLanguage(activeStore.getDefaultLanguage());
        store.setLanguages(List.of(activeStore.getDefaultLanguage()));
        var request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, activeStore);
        request.setAttribute(Constants.LANGUAGE, activeStore.getDefaultLanguage());
        request.setAttribute("MENUMAP", Map.of());
        var binding = new BeanPropertyBindingResult(store, "store");

        merchantStoreController.saveMerchantStore(store, binding, new ExtendedModelMap(), request,
                new MockHttpServletResponse(), Locale.ENGLISH);

        assertFalse(binding.hasErrors(), binding.toString());
        entityManager.flush();
        entityManager.clear();
        MerchantStore created = merchantStores.getByCode("SMTP_DISABLED_TEST");
        assertFalse(emailService.isEmailDeliveryEnabled(created));
        assertTrue(emailService.isEmailDeliveryEnabled(merchantStores.getByCode(MerchantStore.DEFAULT_STORE)));

        emailService.setEmailDeliveryEnabled(created, true);
        created.setStorename("Updated test store");
        merchantStores.saveOrUpdate(created);
        entityManager.clear();
        assertTrue(emailService.isEmailDeliveryEnabled(merchantStores.getByCode("SMTP_DISABLED_TEST")));
        verifyNoInteractions(htmlEmailSender);
    }

    @Test
    void persistsTheFranceSandboxLinkWithoutReplacingAnExistingInvoice() throws ServiceException {
        Order order = syntheticFranceOrder();
        MerchantStore store = order.getMerchant();
        UUID messageId = UUID.randomUUID();
        String restCall = "Recorded redacted VRBL submission";
        assertTrue(orderService.linkFranceSandboxInvoice(order.getId(), store, messageId, restCall));
        assertTrue(orderService.linkFranceSandboxInvoice(order.getId(), store, messageId));
        assertFalse(orderService.linkFranceSandboxInvoice(order.getId(), store, UUID.randomUUID()));
        orderService.recordFranceSandboxStatus(order.getId(), store, UUID.randomUUID(), VertexFranceSandbox.MessageStatus.ERROR);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.PROCESSING);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.PROCESSING);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.TRANSIENT_ERROR);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.PROCESSING);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        orderService.recordFranceSandboxStatus(order.getId(), store, messageId, VertexFranceSandbox.MessageStatus.PROCESSING);
        entityManager.flush();
        entityManager.clear();

        Order saved = entityManager.find(Order.class, order.getId());
        assertEquals(messageId, VertexFranceSandbox.orderMessageId(saved.getEInvoiceId()));
        assertEquals(restCall, saved.getEInvoiceRestCall());
        var history = List.copyOf(saved.getOrderHistory());
        assertEquals(List.of("LINKED", "PROCESSING", "TRANSIENT_ERROR", "PROCESSING", "TRANSMITTED"),
                history.stream().map(OrderStatusHistory::getEinvoiceEvent).toList());
        assertTrue(history.get(0).getComments().contains("Receiver GENERIC_PEPPOL_UBL_FR_1p0p0 (9957)"));
        assertTrue(history.get(0).getComments().contains("Order total 12"));
        assertTrue(history.get(0).getComments().contains(store.getCurrency().getCode()));
        assertTrue(history.stream().allMatch(event -> event.getComments().contains(messageId.toString())
                && event.getDateAdded() != null && event.getCustomerNotified() == 0));
        assertEquals(order.getStatus(), saved.getStatus());
    }

    @Test
    @EnabledIfSystemProperty(named = "francePeppolLiveTest", matches = "true")
    void pollsTheLiveEnd2EndSandboxFromOrderComplete() throws Exception {
        Order order = syntheticFranceOrder();
        UUID messageId = franceSandbox.submitSample(null);
        System.out.printf("France Peppol synthetic order %d, Vertex message %s%n", order.getId(), messageId);
        assertTrue(orderService.linkFranceSandboxInvoice(order.getId(), order.getMerchant(), messageId));
        var mvc = MockMvcBuilders.standaloneSetup(confirmationController).build();
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        String state = "";
        for (int attempt = 0; attempt < 24; attempt++) {
            var response = mvc.perform(get("/shop/order/{id}/einvoice-status.html", order.getId())
                            .requestAttr(Constants.MERCHANT_STORE, order.getMerchant())
                            .sessionAttr(Constants.ORDER_ID, order.getId()))
                    .andExpect(status().isOk()).andReturn().getResponse();
            var payload = json.readTree(response.getContentAsString());
            state = payload.path("state").asText();
            System.out.printf("Order Complete status for %s: %s%n", messageId, state);
            if (payload.path("terminal").asBoolean()) {
                assertEquals("Transmitted", payload.path("label").asText());
                break;
            }
            if (attempt < 23) Thread.sleep(5000);
        }
        assertEquals("transmitted", state);
    }

    private Order syntheticFranceOrder() throws ServiceException {
        MerchantStore defaultStore = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore store = entityManager.find(MerchantStore.class, defaultStore.getId());
        Country france = entityManager.createQuery("select c from Country c where c.isoCode = 'FR'", Country.class)
                .getSingleResult();
        store.setCountry(france);

        Billing billing = new Billing();
        billing.setFirstName("Synthetic");
        billing.setLastName("Buyer");
        billing.setCompany("Synthetic France B2B");
        billing.setCountry(france);
        billing.setVatNumber("FR37200000008");
        billing.setIsVatValid("true");
        Order order = new Order();
        order.setMerchant(store);
        order.setBilling(billing);
        order.setTotal(new BigDecimal("12.00"));
        order.setCurrency(store.getCurrency());
        order.setCustomerEmailAddress("france-buyer@example.test");
        entityManager.persist(order);
        entityManager.flush();
        return order;
    }

    @Test
    @WithMockUser(username = "admin@shopizer.com", roles = {"AUTH", "SUPERADMIN", "PRODUCTS"})
    void storefrontProductUsesHeadquartersStockAndKeepsItsOwnAvailabilitySettings() throws Exception {
        MerchantStore headquarters = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore local = new MerchantStore();
        local.setCode("AVAILABILITY_FIXTURE");
        local.setStorename("Availability fixture");
        local.setStorecity("Paris");
        local.setStorepostalcode("75001");
        local.setStorephone("555-0100");
        local.setStoreEmailAddress("availability@example.test");
        local.setCountry(entityManager.createQuery("select c from Country c where c.isoCode = 'FR'", Country.class)
                .getSingleResult());
        local.setCurrency(headquarters.getCurrency());
        local.setDefaultLanguage(headquarters.getDefaultLanguage());
        local.setLanguages(List.of(local.getDefaultLanguage()));
        local.setParent(headquarters);
        merchantStores.saveOrUpdate(local);

        Product headquartersProduct = unavailableProduct(headquarters);
        Product localProduct = unavailableProduct(local);
        entityManager.flush();
        entityManager.createNativeQuery("update SALESMANAGER.PRODUCT set PREORDER = null where PRODUCT_ID = :id")
                .setParameter("id", localProduct.getId()).executeUpdate();
        entityManager.clear();

        MockMvc mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        MockHttpSession admin = new MockHttpSession();
        mvc.perform(get("/admin/products/products.html").session(admin)).andExpect(status().isOk());
        assertOrderProductLink(mvc, admin, headquartersProduct);
        saveProductAvailability(mvc, admin, headquartersProduct, 17, false);
        entityManager.find(Product.class, headquartersProduct.getId())
                .setDateAvailable(Date.from(Instant.now().plus(2, ChronoUnit.DAYS)));
        mvc.perform(post("/admin/store/switch.html").session(admin)
                        .param("section", "catalogue")
                        .param("storeId", local.getId().toString())
                        .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString()))
                .andExpect(redirectedUrl("/admin/products/products.html"));
        mvc.perform(post("/admin/products/paging.html").session(admin)
                        .param("sku", localProduct.getSku())
                        .param("available", "false")
                        .param("_startRow", "0")
                        .param("_endRow", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response.status").value(0))
                .andExpect(jsonPath("$.response.endRow").value(1))
                .andExpect(jsonPath("$.response.data[0].productId").value(localProduct.getId().intValue()));
        assertFalse(entityManager.find(Product.class, localProduct.getId()).isPreOrder());
        assertOrderProductLink(mvc, admin, localProduct);
        mvc.perform(get("/admin/products/editProduct.html").session(admin).param("id", localProduct.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attribute("headquartersQuantity", 17));
        saveProductAvailability(mvc, admin, localProduct, 100000, true);

        entityManager.flush();
        entityManager.clear();

        Product savedHeadquartersProduct = entityManager.find(Product.class, headquartersProduct.getId());
        Product savedLocalProduct = entityManager.find(Product.class, localProduct.getId());
        assertTrue(savedHeadquartersProduct.isAvailable());
        assertTrue(savedLocalProduct.isAvailable());
        assertFalse(savedHeadquartersProduct.isPreOrder());
        assertTrue(savedLocalProduct.isPreOrder());
        assertEquals(17, savedHeadquartersProduct.getAvailabilities().iterator().next().getProductQuantity());
        assertEquals(0, savedLocalProduct.getAvailabilities().iterator().next().getProductQuantity());
        assertEquals(17, productStock.availableQuantity(savedLocalProduct));
        Long headquartersInventoryId = savedHeadquartersProduct.getAvailabilities().iterator().next().getId();
        assertTrue(inventory.getById(headquartersInventoryId, headquarters).isPresent());
        assertTrue(inventory.getById(headquartersInventoryId, local).isEmpty());

        Product unmatched = unavailableProduct(local, "STOCK_LOCAL_ONLY");
        unmatched.getAvailabilities().iterator().next().setProductQuantity(10);
        assertEquals(0, productStock.availableQuantity(unmatched));
    }

    private void assertOrderProductLink(MockMvc mvc, MockHttpSession admin, Product expected) throws Exception {
        var view = mvc.perform(get("/admin/products/viewEditProduct.html").session(admin).param("sku", expected.getSku()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("product")).andReturn().getModelAndView();
        var selected = (com.salesmanager.shop.admin.model.catalog.Product) view.getModel().get("product");
        assertEquals(expected.getId(), selected.getProduct().getId());
    }

    private Product unavailableProduct(MerchantStore store) {
        return unavailableProduct(store, "STOCK_SAVE_FIXTURE");
    }

    private Product unavailableProduct(MerchantStore store, String sku) {
        Product product = new Product();
        product.setSku(sku);
        product.setMerchantStore(store);
        product.setAvailable(false);
        ProductDescription description = new ProductDescription();
        description.setProduct(product);
        description.setLanguage(store.getDefaultLanguage());
        description.setName("Stock save fixture");
        product.getDescriptions().add(description);
        ProductAvailability inventory = new ProductAvailability(product, store);
        ProductPrice price = new ProductPrice();
        price.setProductAvailability(inventory);
        price.setProductPriceAmount(new BigDecimal("1.25"));
        price.setDefaultPrice(true);
        inventory.getPrices().add(price);
        product.getAvailabilities().add(inventory);
        entityManager.persist(product);
        return product;
    }

    private void saveProductAvailability(MockMvc mvc, MockHttpSession admin, Product product, int quantity,
            boolean preOrder) throws Exception {
        ProductDescription description = product.getDescriptions().iterator().next();
        mvc.perform(get("/admin/products/editProduct.html").session(admin).param("id", product.getId().toString()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("product"));
        mvc.perform(multipart("/admin/products/save.html").session(admin)
                        .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                        .param("product.id", product.getId().toString())
                        .param("product.sku", product.getSku())
                        .param("product.available", "true")
                        .param("product.preOrder", Boolean.toString(preOrder))
                        .param("product.productShipeable", "true")
                        .param("productPrice", "1.25")
                        .param("availability.productQuantity", Integer.toString(quantity))
                        .param("descriptions[0].id", description.getId().toString())
                        .param("descriptions[0].language.id", description.getLanguage().getId().toString())
                        .param("descriptions[0].language.code", description.getLanguage().getCode())
                        .param("descriptions[0].name", description.getName()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("success"));
    }

    @Test
    @WithMockUser(username = "admin@shopizer.com", roles = {"AUTH", "SUPERADMIN", "STORE", "TAX"})
    void savedAddressMapControlsTheActualCheckoutTaxRequest() throws Exception {
        MerchantStore headquarters = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore storefront = new MerchantStore();
        storefront.setCode("TAX_ROUTING_FIXTURE");
        storefront.setStorename("Tax routing fixture");
        storefront.setStorephone("555-0100");
        storefront.setStoreaddress("101 Fixture Warehouse Road");
        storefront.setStorecity("Pittsburgh");
        storefront.setStorestateprovince("PA");
        storefront.setStorepostalcode("15222");
        storefront.setStoreEmailAddress("routing@example.test");
        storefront.setParent(headquarters);
        storefront.setCountry(headquarters.getCountry());
        storefront.setCurrency(headquarters.getCurrency());
        storefront.setDefaultLanguage(headquarters.getDefaultLanguage());
        storefront.setLanguages(List.copyOf(headquarters.getLanguages()));
        merchantStores.saveOrUpdate(storefront);

        Product product = new Product();
        product.setSku("TAX_ROUTING_FIXTURE");
        product.setMerchantStore(storefront);
        product.setProductVirtual(true);
        product.setProductShipeable(false);
        var description = new ProductDescription();
        description.setName("Tax routing fixture product");
        description.setProduct(product);
        description.setLanguage(storefront.getDefaultLanguage());
        product.getDescriptions().add(description);
        ProductAvailability availability = new ProductAvailability(product, storefront);
        availability.setProductQuantity(5);
        ProductPrice price = new ProductPrice();
        price.setProductAvailability(availability);
        price.setProductPriceAmount(BigDecimal.TEN);
        price.setDefaultPrice(true);
        availability.getPrices().add(price);
        product.getAvailabilities().add(availability);
        entityManager.persist(product);
        entityManager.flush();

        MockMvc mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        MockHttpSession admin = new MockHttpSession();
        mvc.perform(get("/admin/tax/taxconfiguration/edit.html").session(admin)).andExpect(status().isOk());

        MockHttpSession shopper = new MockHttpSession();
        mvc.perform(post("/shop/cart/addShoppingCartItem").session(shopper)
                        .param("store", storefront.getCode()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + product.getId() + ",\"quantity\":1}"))
                .andExpect(status().isOk());
        String cartCode = (String) shopper.getAttribute(Constants.SHOPPING_CART);
        assertNotNull(cartCode);

        var mapper = new ObjectMapper();
        var request = new AtomicReference<JsonNode>();
        var authenticationRequest = new AtomicReference<String>();
        var invoiceAuthorization = new AtomicReference<String>();
        UUID documentId = UUID.randomUUID();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            try (exchange) {
                authenticationRequest.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                sendRoutingTestResponse(exchange, "{\"access_token\":\"routing-test-token\"}");
            }
        });
        server.createContext("/supplies", exchange -> {
            try (exchange) {
                request.set(mapper.readTree(exchange.getRequestBody()));
                sendRoutingTestResponse(exchange, """
                        {"data":{"lineItems":[{"product":{"value":"TAX_ROUTING_FIXTURE","productClass":"Fixture"},
                        "totalTax":0,"taxes":[{"situs":"DESTINATION","calculatedTax":0}]}]}}
                        """);
            }
        });
        server.createContext("/documents/" + documentId, exchange -> {
            try (exchange) {
                invoiceAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                sendRoutingTestResponse(exchange, "{\"documentId\":\"" + documentId + "\",\"status\":\"Completed\"}");
            }
        });
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
            String namedStore = AddressSource.forStore(storefront.getCode());
            String country = storefront.getCountry().getIsoCode();

            mvc.perform(post("/admin/tax/taxconfiguration/save.html").session(admin)
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                            .param("taxAuthURL", endpoint + "/token")
                            .param("taxCalcURL", endpoint + "/supplies")
                            .param("taxCalcClientId", "routing-test")
                            .param("taxCalcClientSecret", "routing-test-secret")
                            .param("taxamoValidationURL", endpoint + "/taxamo")
                            .param("taxamoAuthToken", "routing-test-taxamo"))
                    .andExpect(redirectedUrl("/admin/tax/taxconfiguration/edit.html"));
            mvc.perform(post("/admin/tax/e-invoicing/save.html").session(admin)
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                            .param("taxEinvURL", endpoint + "/documents")
                            .param("taxEinvClientId", "shared-invoice-client")
                            .param("taxEinvClientSecret", "shared-invoice-secret"))
                    .andExpect(redirectedUrl("/admin/tax/e-invoicing/edit.html"));
            saveAddressMap(mvc, admin, "NONE", "NONE", "NONE", "SHIPPING");
            mvc.perform(post("/admin/store/switch.html").session(admin)
                            .param("section", "tax")
                            .param("storeId", storefront.getId().toString())
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString()))
                    .andExpect(redirectedUrl("/admin/tax/taxconfiguration/edit.html"));
            mvc.perform(get("/admin/tax/taxconfiguration/edit.html").session(admin))
                    .andExpect(model().attribute("sharedTaxConnectionsEditable", false));
            mvc.perform(post("/admin/tax/taxconfiguration/save.html").session(admin)
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                            .param("taxAuthURL", endpoint + "/wrong-token")
                            .param("taxCalcURL", endpoint + "/wrong-supplies")
                            .param("taxCalcClientId", "store-override")
                            .param("taxCalcClientSecret", "store-override-secret")
                            .param("taxamoValidationURL", endpoint + "/wrong-taxamo")
                            .param("taxamoAuthToken", "store-override-taxamo"))
                    .andExpect(redirectedUrl("/admin/tax/taxconfiguration/edit.html"));

            JsonNode hqQuote = checkoutRoutingQuote(mvc, shopper, cartCode, country, request, mapper);
            JsonNode hqRequest = request.getAndSet(null);
            assertTrue(authenticationRequest.get().contains("client_id=routing-test"));
            assertTrue(authenticationRequest.get().contains("client_secret=routing-test-secret"));
            assertEquals(endpoint + "/taxamo", taxServiceVtx.getTaxConfiguration(storefront).getTaxamoValidationURL());
            assertEquals("routing-test-taxamo", taxServiceVtx.getTaxConfiguration(storefront).getTaxamoAuthToken());
            assertEquals(headquarters.getStorename(), hqRequest.at("/seller/company").asText());
            assertEquals(hqRequest.at("/seller/company"), hqQuote.at("/taxRouting/taxpayerCode"));
            assertEquals(1, hqRequest.path("seller").size());
            assertFalse(hqQuote.path("taxRouting").hasNonNull("administrativeOrigin"));
            assertFalse(hqQuote.path("taxRouting").hasNonNull("physicalOrigin"));
            assertEquals("18 Delivery Avenue", hqRequest.at("/customer/destination/streetAddress1").asText());
            assertFalse(hqRequest.path("customer").has("administrativeDestination"));

            mvc.perform(get("/admin/tax/e-invoicing/edit.html").session(admin))
                    .andExpect(model().attribute("sharedEinvoicingConnectionEditable", false));
            mvc.perform(post("/admin/tax/e-invoicing/save.html").session(admin)
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                            .param("taxEinvURL", endpoint + "/wrong-documents")
                            .param("taxEinvClientId", "store-invoice-override")
                            .param("taxEinvClientSecret", "store-invoice-override-secret"))
                    .andExpect(redirectedUrl("/admin/tax/e-invoicing/edit.html"));
            assertEquals(VertexEInvoiceDocuments.Status.COMPLETED,
                    invoiceDocuments.status(taxServiceVtx.getTaxConfiguration(storefront), documentId));
            assertTrue(authenticationRequest.get().contains("client_id=shared-invoice-client"));
            assertTrue(authenticationRequest.get().contains("client_secret=shared-invoice-secret"));
            assertEquals("Bearer routing-test-token", invoiceAuthorization.get());
            assertEquals("18 Delivery Avenue", hqQuote.at("/taxRouting/destination/street").asText());
            assertEquals("Harrisburg", hqQuote.at("/taxRouting/destination/city").asText());
            assertEquals("17101", hqQuote.at("/taxRouting/destination/postalCode").asText());
            assertEquals("false", hqQuote.at("/taxRouting/businessIndicator").asText());
            for (var buyerForm : List.of(
                    new BuyerForm("Billing retailer", "", null, true, true),
                    new BuyerForm("Billing retailer", "", false, true, false),
                    new BuyerForm("", "Shipping retailer", null, true, true),
                    new BuyerForm("", "Shipping retailer", false, true, false),
                    new BuyerForm("Billing retailer", "Shipping retailer", false, true, false),
                    new BuyerForm("Billing retailer", "Shipping retailer", true, true, true),
                    new BuyerForm("", "Inactive retailer", null, false, false),
                    new BuyerForm("", "", true, false, true),
                    new BuyerForm("", "", null, true, false))) {
                JsonNode refreshed = checkoutQuote(mvc, shopper, cartCode, "US", "US", "Philadelphia", "PA",
                        "19107", mapper, buyerForm);
                assertSuccessfulQuote(refreshed, request);
                JsonNode buyer = request.getAndSet(null).path("customer");
                assertEquals(Boolean.toString(buyerForm.expected()), buyer.at("/customerCode/isBusinessIndicator").asText(), buyerForm.toString());
                assertEquals(buyer.at("/customerCode/isBusinessIndicator"), refreshed.at("/taxRouting/businessIndicator"));
                assertFalse(buyer.path("isTaxExempt").asBoolean(true));
            }

            mvc.perform(post("/admin/store/switch.html").session(admin)
                            .param("section", "tax")
                            .param("storeId", headquarters.getId().toString())
                            .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString()))
                    .andExpect(redirectedUrl("/admin/tax/taxconfiguration/edit.html"));

            saveAddressMap(mvc, admin, "LOCAL", "LOCAL", "LOCAL", "SHIPPING");
            JsonNode localQuote = checkoutRoutingQuote(mvc, shopper, cartCode, country, request, mapper);
            JsonNode localRequest = request.getAndSet(null);
            JsonNode localAddress = localRequest.at("/seller/physicalOrigin");
            assertEquals(mapper.readTree("""
                    {"streetAddress1":"101 Fixture Warehouse Road","city":"Pittsburgh","mainDivision":"PA",
                     "postalCode":"15222","country":"%s"}
                    """.formatted(country)), localAddress);
            assertEquals(localAddress, localRequest.at("/seller/administrativeOrigin"));
            assertEquals("Local country store", localQuote.at("/taxRouting/administrativeOrigin/source").asText());

            saveAddressMap(mvc, admin, namedStore, namedStore, "BILLING", "SHIPPING");
            TaxConfiguration saved = taxServiceVtx.getTaxConfiguration(storefront);
            assertEquals(namedStore, saved.getAdministrativeOriginSource());
            assertEquals(namedStore, saved.getPhysicalOriginSource());
            assertEquals("BILLING", saved.getAdministrativeDestinationSource());
            assertEquals("SHIPPING", saved.getDestinationSource());
            JsonNode namedQuote = checkoutRoutingQuote(mvc, shopper, cartCode, country, request, mapper);
            JsonNode namedRequest = request.getAndSet(null);
            assertEquals(localAddress, namedRequest.at("/seller/administrativeOrigin"));
            assertEquals(localAddress, namedRequest.at("/seller/physicalOrigin"));
            assertEquals("42 Billing Street", namedRequest.at("/customer/administrativeDestination/streetAddress1").asText());
            assertEquals(storefront.getCode(), namedQuote.at("/taxRouting/administrativeOrigin/storeCode").asText());

            saveAddressMap(mvc, admin, "SHIPPING", "SHIPPING", "NONE", "SHIPPING");
            JsonNode shipToQuote = checkoutRoutingQuote(mvc, shopper, cartCode, country, request, mapper);
            JsonNode shipToRequest = request.getAndSet(null);
            assertEquals("18 Delivery Avenue", shipToRequest.at("/seller/administrativeOrigin/streetAddress1").asText());
            assertEquals(shipToRequest.at("/customer/destination"), shipToRequest.at("/seller/administrativeOrigin"));
            assertEquals(shipToRequest.at("/seller/physicalOrigin"), shipToRequest.at("/seller/administrativeOrigin"));
            assertEquals("Shipping address", shipToQuote.at("/taxRouting/administrativeOrigin/source").asText());

            saveAddressMap(mvc, admin, "BILLING", namedStore, "NONE", "BILLING");
            JsonNode splitQuote = checkoutRoutingQuote(mvc, shopper, cartCode, country, request, mapper);
            JsonNode splitRequest = request.getAndSet(null);
            assertEquals(localAddress, splitRequest.at("/seller/physicalOrigin"));
            assertNotEquals(localAddress, splitRequest.at("/seller/administrativeOrigin"));
            assertEquals(splitRequest.at("/customer/destination"), splitRequest.at("/seller/administrativeOrigin"));
            assertEquals("42 Billing Street", splitRequest.at("/seller/administrativeOrigin/streetAddress1").asText());
            assertTrue(splitRequest.at("/customer/administrativeDestination").isMissingNode());
            assertEquals("Billing address", splitQuote.at("/taxRouting/administrativeOrigin/source").asText());

            saveAddressMap(mvc, admin, "LOCAL", "LOCAL", "LOCAL", "SHIPPING");
            record CountryRouting(String country, String storeCity, String storePostalCode,
                    String deliveryCity, String deliveryRegion, String deliveryPostalCode) {}
            for (var routing : List.of(
                    new CountryRouting("FR", "Paris", "75001", "Lyon", "Auvergne-Rhone-Alpes", "69002"),
                    new CountryRouting("BE", "Brussels", "1000", "Ghent", "East Flanders", "9000"),
                    new CountryRouting("DE", "Berlin", "10115", "Hamburg", "Hamburg", "20095"),
                    new CountryRouting("SI", "Ljubljana", "1000", "Maribor", "Podravska", "2000"))) {
                MerchantStore local = new MerchantStore();
                local.setCode("TAX_ROUTING_" + routing.country());
                local.setStorename(routing.storeCity() + " routing fixture");
                local.setStorephone("555-0100");
                local.setStoreEmailAddress("routing@example.test");
                local.setStoreaddress("100 Fixture Warehouse Road");
                local.setStorecity(routing.storeCity());
                local.setStorepostalcode(routing.storePostalCode());
                local.setCountry(entityManager.createQuery("select c from Country c where c.isoCode = :country", Country.class)
                        .setParameter("country", routing.country()).getSingleResult());
                local.setCurrency(headquarters.getCurrency());
                local.setDefaultLanguage(headquarters.getDefaultLanguage());
                local.setLanguages(List.copyOf(headquarters.getLanguages()));
                merchantStores.saveOrUpdate(local);

                JsonNode unlinkedQuote = checkoutQuote(mvc, shopper, cartCode, country, routing.country(),
                        routing.deliveryCity(), routing.deliveryRegion(), routing.deliveryPostalCode(), mapper);
                assertFalse(unlinkedQuote.path("errorMessage").asText("").isBlank(), routing.country());
                assertNull(request.get(), "A standalone store should not qualify as local to HQ in " + routing.country());

                merchantStores.linkToHeadquarters(local.getId());
                JsonNode linkedQuote = checkoutQuote(mvc, shopper, cartCode, country, routing.country(),
                        routing.deliveryCity(), routing.deliveryRegion(), routing.deliveryPostalCode(), mapper);
                assertSuccessfulQuote(linkedQuote, request);
                JsonNode linkedRequest = request.getAndSet(null);
                JsonNode storeAddress = linkedRequest.at("/seller/physicalOrigin");
                assertEquals(routing.country(), storeAddress.path("country").asText());
                assertEquals(routing.storeCity(), storeAddress.path("city").asText());
                assertEquals(routing.storePostalCode(), storeAddress.path("postalCode").asText());
                assertEquals(local.getStoreaddress(), storeAddress.path("streetAddress1").asText());
                assertEquals(storeAddress, linkedRequest.at("/seller/administrativeOrigin"));
                assertEquals(storeAddress, linkedRequest.at("/customer/administrativeDestination"));
                assertEquals(routing.country(), linkedRequest.at("/customer/destination/country").asText());
                assertEquals(routing.deliveryCity(), linkedRequest.at("/customer/destination/city").asText());
                assertEquals(local.getCode(), linkedQuote.at("/taxRouting/administrativeOrigin/storeCode").asText());
                assertEquals(local.getCode(), linkedQuote.at("/taxRouting/physicalOrigin/storeCode").asText());
            }
        } finally {
            server.stop(0);
        }
    }

    private void saveAddressMap(MockMvc mvc, MockHttpSession admin,
            String administrativeOrigin, String physicalOrigin, String administrativeDestination, String destination)
            throws Exception {
        mvc.perform(post("/admin/tax/taxconfiguration/save.html").session(admin)
                        .param(Constants.ADMIN_STORE_CONTEXT, admin.getAttribute(Constants.ADMIN_STORE_CONTEXT).toString())
                        .param("saveAddressMap", "true")
                        .param("administrativeOriginSource", administrativeOrigin)
                        .param("physicalOriginSource", physicalOrigin)
                        .param("administrativeDestinationSource", administrativeDestination)
                        .param("destinationSource", destination))
                .andExpect(redirectedUrl("/admin/tax/taxconfiguration/edit.html#tax-address-routing"));
        entityManager.flush();
    }

    private JsonNode checkoutRoutingQuote(MockMvc mvc, MockHttpSession shopper, String cartCode, String country,
            AtomicReference<JsonNode> request, ObjectMapper mapper) throws Exception {
        JsonNode checkout = checkoutQuote(mvc, shopper, cartCode, country, country, "Harrisburg", "PA", "17101", mapper);
        assertSuccessfulQuote(checkout, request);
        return checkout;
    }

    private JsonNode checkoutQuote(MockMvc mvc, MockHttpSession shopper, String cartCode, String billingCountry,
            String deliveryCountry, String deliveryCity, String deliveryRegion, String deliveryPostalCode,
            ObjectMapper mapper) throws Exception {
        return checkoutQuote(mvc, shopper, cartCode, billingCountry, deliveryCountry, deliveryCity,
                deliveryRegion, deliveryPostalCode, mapper, new BuyerForm("", "", null, true, false));
    }

    private record BuyerForm(String billingCompany, String shippingCompany, Boolean choice, boolean separate, boolean expected) {}

    private JsonNode checkoutQuote(MockMvc mvc, MockHttpSession shopper, String cartCode, String billingCountry,
            String deliveryCountry, String deliveryCity, String deliveryRegion, String deliveryPostalCode,
            ObjectMapper mapper, BuyerForm buyer) throws Exception {
        var form = post("/shop/order/shippingQuotes.json").session(shopper)
                        .param("cartCode", cartCode)
                        .param("businessCustomer", buyer.choice() == null ? "" : buyer.choice().toString())
                        .param("_shipToDeliveryAddress", "on")
                        .param("customer.emailAddress", "routing@example.test")
                        .param("customer.billing.country", billingCountry)
                        .param("customer.billing.company", buyer.billingCompany())
                        .param("customer.delivery.company", buyer.shippingCompany())
                        .param("customer.billing.city", "Philadelphia")
                        .param("customer.billing.stateProvince", "PA")
                        .param("customer.billing.postalCode", "19103")
                        .param("customer.billing.address", "42 Billing Street")
                        .param("customer.delivery.country", deliveryCountry)
                        .param("customer.delivery.city", deliveryCity)
                        .param("customer.delivery.stateProvince", deliveryRegion)
                        .param("customer.delivery.postalCode", deliveryPostalCode)
                        .param("customer.delivery.address", "18 Delivery Avenue");
        if (buyer.separate()) form.param("shipToDeliveryAddress", "true");
        var result = mvc.perform(form).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }

    private void assertSuccessfulQuote(JsonNode checkout, AtomicReference<JsonNode> request) {
        assertTrue(checkout.path("errorMessage").asText("").isEmpty(), () -> checkout.path("errorMessage").asText());
        assertNotNull(request.get(), "Checkout did not reach the O Series test receiver");
        assertEquals("QUOTATION", request.get().path("saleMessageType").asText());
        assertEquals(1, request.get().at("/lineItems/0/lineItemNumber").asInt());
        assertEquals("SHIPPING", request.get().at("/lineItems/1/product/value").asText());
        assertEquals(2, request.get().at("/lineItems/1/lineItemNumber").asInt());
    }

    private void sendRoutingTestResponse(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    @Test
    void keepsAnExistingSingleHeadquartersAssignmentWhenSavingItAsRegional() throws ServiceException {
        MerchantStore headquarters = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        entityManager.createQuery("update MerchantStore m set m.legacyHeadquarters = true where m.id = :id")
                .setParameter("id", headquarters.getId()).executeUpdate();
        entityManager.clear();

        MerchantStore storefront = new MerchantStore();
        storefront.setCode("OTHER");
        MerchantStore resolved = merchantStores.getHeadquarters(storefront);
        assertEquals(headquarters.getId(), resolved.getId());
        assertTrue(resolved.isHeadquarters());
        assertEquals(headquarters.getStoreaddress(), resolved.getStoreaddress());

        merchantStores.saveOrUpdate(resolved);
        assertEquals(resolved.getCountry().getId(), entityManager.createQuery(
                        "select m.headquartersCountryId from MerchantStore m where m.id = :id", Integer.class)
                .setParameter("id", resolved.getId()).getSingleResult());

        resolved.setHeadquarters(false);
        merchantStores.saveOrUpdate(resolved);
        entityManager.clear();
        assertTrue(merchantStores.findHeadquarters().isEmpty());
        assertEquals(storefront, merchantStores.getHeadquarters(storefront));
    }

    @Test
    void resolvesOneHeadquartersPerCountryAndRejectsAmbiguousFallback() throws ServiceException {
        MerchantStore original = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        original.setHeadquarters(true);
        merchantStores.saveOrUpdate(original);

        Country france = entityManager.createQuery("select c from Country c where c.isoCode = 'FR'", Country.class)
                .getSingleResult();
        MerchantStore paris = new MerchantStore();
        paris.setCode("FR_HQ_TEST");
        paris.setStorename("France headquarters");
        paris.setStoreaddress("1 Rue de Rivoli");
        paris.setStorecity("Paris");
        paris.setStorepostalcode("75001");
        paris.setStorephone("+33123456789");
        paris.setStoreEmailAddress("fr-hq@example.test");
        paris.setCountry(france);
        paris.setCurrency(original.getCurrency());
        paris.setDefaultLanguage(original.getDefaultLanguage());
        paris.setLanguages(List.copyOf(original.getLanguages()));
        paris.setHeadquarters(true);
        merchantStores.saveOrUpdate(paris);
        entityManager.clear();

        MerchantStore frenchStorefront = new MerchantStore();
        frenchStorefront.setCountry(france);
        assertEquals(paris.getId(), merchantStores.getHeadquarters(frenchStorefront).getId());
        assertEquals(original.getId(), merchantStores.getHeadquarters(original).getId());
        assertThrows(ServiceException.class, () -> merchantStores.getHeadquarters(new MerchantStore()));

        frenchStorefront.setHeadquarters(true);
        assertThrows(ServiceException.class, () -> merchantStores.saveOrUpdate(frenchStorefront));
    }

    @Test
    void persistsTheGovernmentBuyersInvoiceRoutingOnTheOrder() throws ServiceException {
        MerchantStore store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        Country germany = entityManager.createQuery("select c from Country c where c.isoCode = 'DE'", Country.class)
                .getSingleResult();
        Billing billing = new Billing();
        billing.setCountry(germany);
        billing.setFirstName("Test");
        billing.setLastName("Buyer");
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setVatNumber("DE123456788");
        billing.setPeppolScheme("0204");
        billing.setPeppolEndpoint("99-112345-73");
        billing.setLeitwegId("99-112345-73");
        Order order = new Order();
        order.setMerchant(store);
        order.setBilling(billing);
        order.setCustomerEmailAddress("authority@example.test");
        var shipTo = new CheckoutTaxRouting.Location("Shipping address", null, null, "BE",
                "DE", "Example street", "Berlin", "10115");
        var routing = new CheckoutTaxRouting("Selected taxpayer", "Example company", null, null, null,
                shipTo, false, List.of("DESTINATION"), true);
        order.recordOseriesRouting(routing);
        entityManager.persist(order);
        entityManager.flush();
        entityManager.clear();

        Order storedOrder = entityManager.find(Order.class, order.getId());
        assertEquals("Selected taxpayer", storedOrder.getOseriesTaxpayerCode());
        assertEquals(routing, storedOrder.getOseriesRouting());
        Billing saved = storedOrder.getBilling();
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, saved.getBuyerType());
        assertEquals("0204", saved.getPeppolScheme());
        assertEquals("99-112345-73", saved.getPeppolEndpoint());
        assertEquals("99-112345-73", saved.getLeitwegId());
        assertEquals("DE123456788", saved.getVatNumber());
    }

    @Test
    void findsTheLatestStorefrontInvoiceAndSkipsLinkedSamplesAndApiOrders() throws ServiceException {
        Order submitted = syntheticFranceOrder();
        MerchantStore store = submitted.getMerchant();
        submitted.setEInvoiceId(new SandboxInvoiceReference(SandboxInvoiceReference.Route.FRANCE_CHECKOUT, UUID.randomUUID()).storedValue());

        syntheticFranceOrder(); // A newer checkout without an invoice.
        Order linked = syntheticFranceOrder();
        linked.setEInvoiceId(new SandboxInvoiceReference(SandboxInvoiceReference.Route.FRANCE_PEPPOL, UUID.randomUUID()).storedValue());
        persistInvoiceEvent(linked, "LINKED");
        Order api = syntheticFranceOrder();
        api.setChannel(OrderChannel.API);
        api.setEInvoiceId(UUID.randomUUID().toString());
        entityManager.flush();

        assertEquals(submitted.getId(), orderService.findLatestCheckoutInvoice(store).getId());
        assertEquals(null, orderService.findLatestCheckoutInvoice(new MerchantStore(-1, "OTHER", "Other store")));

        Order draft = syntheticFranceOrder();
        persistInvoiceEvent(draft, CheckoutInvoiceOutcome.DRAFT_SAVED.name());
        entityManager.flush();
        assertEquals(draft.getId(), orderService.findLatestCheckoutInvoice(store).getId());
    }

    private void persistInvoiceEvent(Order order, String event) {
        var history = new OrderStatusHistory();
        history.setOrder(order);
        history.setDateAdded(new java.util.Date());
        history.setEinvoiceEvent(event);
        entityManager.persist(history);
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "GERMANY_B2G"})
    void persistsGermanSandboxLinksAndStatusChanges(SandboxInvoiceReference.Route route) throws ServiceException {
        Order order = syntheticFranceOrder();
        MerchantStore store = order.getMerchant();
        Country germany = entityManager.createQuery("select c from Country c where c.isoCode = 'DE'", Country.class)
                .getSingleResult();
        store.setCountry(germany);
        Billing billing = order.getBilling();
        billing.setCountry(germany);
        billing.setVatNumber("DE123456788");
        boolean business = route == SandboxInvoiceReference.Route.GERMANY_B2B;
        billing.setBuyerType(business ? InvoiceBuyerType.BUSINESS : InvoiceBuyerType.PUBLIC_AUTHORITY);
        if (!business) billing.setLeitwegId("99-112345-73");
        UUID id = UUID.randomUUID();
        var reference = new SandboxInvoiceReference(route, id);
        var wrongRoute = new SandboxInvoiceReference(business ? SandboxInvoiceReference.Route.GERMANY_B2G
                : SandboxInvoiceReference.Route.GERMANY_B2B, id);
        var initial = VertexFranceSandbox.MessageStatus.PROCESSING;
        var sample = new VertexFranceSandbox.GermanSample(reference, "DE-DE_TEST-123", initial);

        assertFalse(orderService.linkGermanSandboxInvoice(order.getId(), store,
                new VertexFranceSandbox.GermanSample(wrongRoute, sample.invoiceId(), initial)));
        assertTrue(orderService.linkGermanSandboxInvoice(order.getId(), store, sample));
        assertTrue(orderService.linkGermanSandboxInvoice(order.getId(), store, sample));
        orderService.recordSandboxStatus(order.getId(), store, wrongRoute, VertexFranceSandbox.MessageStatus.ERROR);
        orderService.recordSandboxStatus(order.getId(), store, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        orderService.recordSandboxStatus(order.getId(), store, reference, initial);
        entityManager.flush();
        entityManager.clear();

        var saved = entityManager.find(Order.class, order.getId());
        assertEquals(reference, SandboxInvoiceReference.parse(saved.getEInvoiceId()));
        assertEquals(List.of("LINKED", "PROCESSING", "TRANSMITTED"),
                saved.getOrderHistory().stream().map(OrderStatusHistory::getEinvoiceEvent).toList());
        assertEquals(List.of("TRANSMITTED", "PROCESSING"), orderService.getSandboxStatusHistory(order.getId(), store)
                .stream().map(OrderStatusHistory::getEinvoiceEvent).toList());
        assertTrue(saved.getOrderHistory().stream().allMatch(event -> event.getComments().contains(route.label())
                && event.getComments().contains(id.toString())));
    }

    @Test
    void storesInvoiceUrlSeparatelyFromTheShippingMethod() throws ServiceException {
        MerchantStore store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        Billing billing = new Billing();
        billing.setFirstName("Test");
        billing.setLastName("Customer");
        billing.setCountry(store.getCountry());
        Order order = new Order();
        order.setMerchant(store);
        order.setBilling(billing);
        order.setCustomerEmailAddress("checkout@example.test");
        order.setShippingModuleCode("storePickUp");
        order.setInvoiceUrl("https://example.test/invoice/7002.pdf");
        entityManager.persist(order);
        entityManager.flush();
        entityManager.clear();

        Order saved = entityManager.find(Order.class, order.getId());
        assertEquals("storePickUp", saved.getShippingModuleCode());
        assertEquals("https://example.test/invoice/7002.pdf", saved.getInvoiceUrl());
    }

    @Test
    void guestConfirmationResolvesTheSellingStoresCopyOfASharedSku() throws Exception {
        MerchantStore hq = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore seller = new MerchantStore();
        seller.setCode("CONFIRMATION_FIXTURE");
        seller.setStorename("Confirmation fixture");
        seller.setStorecity("Philadelphia");
        seller.setStorepostalcode("19107");
        seller.setStorephone("555-0100");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setCountry(hq.getCountry());
        seller.setCurrency(hq.getCurrency());
        seller.setDefaultLanguage(hq.getDefaultLanguage());
        seller.setLanguages(List.of(seller.getDefaultLanguage()));
        merchantStores.saveOrUpdate(seller);
        String sku = "SHARED_CONFIRMATION_SKU";
        Product copy = unavailableProduct(seller, sku);
        for (Product product : List.of(unavailableProduct(hq, sku), copy)) {
            ProductPrice price = product.getAvailabilities().iterator().next().getPrices().iterator().next();
            var description = new ProductPriceDescription();
            description.setProductPrice(price);
            description.setName("Default");
            description.setLanguage(seller.getDefaultLanguage());
            entityManager.persist(description);
        }

        Order order = new Order();
        order.setMerchant(seller);
        order.setCurrency(seller.getCurrency());
        order.setTotal(BigDecimal.TEN);
        order.setCustomerEmailAddress("guest@example.test");
        order.setInvoiceMerchant(hq);
        order.setEInvoiceId(UUID.randomUUID().toString());
        Billing billing = new Billing();
        billing.setFirstName("Test");
        billing.setLastName("Buyer");
        billing.setCountry(seller.getCountry());
        billing.setCity("Philadelphia");
        order.setBilling(billing);
        var line = new OrderProduct();
        line.setOrder(order);
        line.setSku(sku);
        line.setProductName("Purchased product");
        line.setProductQuantity(1);
        line.setOneTimeCharge(BigDecimal.TEN);
        order.getOrderProducts().add(line);
        var total = new OrderTotal();
        total.setOrder(order);
        total.setOrderTotalCode("order.total.total");
        total.setTitle("Total");
        total.setValue(BigDecimal.TEN);
        order.getOrderTotal().add(total);
        entityManager.persist(order);
        entityManager.flush();
        entityManager.clear();

        var mvc = MockMvcBuilders.standaloneSetup(confirmationController).build();
        var result = mvc.perform(get("/shop/order/confirmation.html")
                        .requestAttr(Constants.MERCHANT_STORE, merchantStores.getByCode(seller.getCode()))
                        .requestAttr("LANGUAGE", seller.getDefaultLanguage())
                        .sessionAttr(Constants.ORDER_ID, order.getId()))
                .andExpect(status().isOk()).andExpect(model().attributeExists("order")).andReturn();
        var confirmed = (com.salesmanager.shop.model.order.v0.ReadableOrder) result.getModelAndView().getModel().get("order");
        assertEquals(copy.getId(), confirmed.getProducts().getFirst().getProduct().getId());
        var persisted = entityManager.find(Order.class, order.getId());
        assertEquals(seller.getId(), persisted.getMerchant().getId());
        assertEquals(hq.getId(), persisted.invoiceSeller().getId());
        assertEquals(order.getId(), orderService.findLatestCheckoutInvoice(hq).getId());
        assertNull(orderService.findLatestCheckoutInvoice(seller));
        assertEquals("Philadelphia", confirmed.getBilling().getCity());
    }

    @Test
    void storefrontCheckoutDeductsHeadquartersStockAndKeepsProductImages() throws Exception {
        MerchantStore fixtureStore = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        Product product = new Product();
        product.setSku("checkout_persistence");
        product.setMerchantStore(fixtureStore);
        product.setRentalStatus(RentalStatus.AVAILABLE);
        var description = new ProductDescription();
        description.setName("Checkout test product");
        description.setProduct(product);
        description.setLanguage(fixtureStore.getDefaultLanguage());
        product.getDescriptions().add(description);
        var inventory = new ProductAvailability();
        inventory.setProduct(product);
        inventory.setProductQuantity(5);
        product.getAvailabilities().add(inventory);
        entityManager.persist(product);
        var image = new ProductImage();
        image.setProduct(product);
        image.setProductImage("checkout.png");
        entityManager.persist(image);
        MerchantStore local = new MerchantStore();
        local.setCode("STOCK_CHECKOUT");
        local.setStorename("Stock checkout fixture");
        local.setStorecity("Philadelphia");
        local.setStorepostalcode("19107");
        local.setStorephone("555-0100");
        local.setStoreEmailAddress("stock@example.test");
        local.setCountry(fixtureStore.getCountry());
        local.setCurrency(fixtureStore.getCurrency());
        local.setDefaultLanguage(fixtureStore.getDefaultLanguage());
        local.setLanguages(List.of(local.getDefaultLanguage()));
        merchantStores.saveOrUpdate(local);
        Product storefrontProduct = unavailableProduct(local, product.getSku());
        storefrontProduct.setAvailable(true);
        entityManager.flush();
        entityManager.clear();

        MerchantStore store = entityManager.find(MerchantStore.class, fixtureStore.getId());
        var rentalFilter = new ProductCriteria();
        rentalFilter.setProductIds(List.of(product.getId()));
        rentalFilter.setStatus("available");
        assertEquals(List.of(product.getId()), products.listByStore(store, store.getDefaultLanguage(), rentalFilter)
                .getProducts().stream().map(Product::getId).toList());
        rentalFilter.setStatus("RENTED");
        assertTrue(products.listByStore(store, store.getDefaultLanguage(), rentalFilter).getProducts().isEmpty());

        MerchantStore storefront = entityManager.find(MerchantStore.class, local.getId());
        Product orderedProduct = entityManager.find(Product.class, storefrontProduct.getId());
        assertEquals(0, orderedProduct.getAvailabilities().iterator().next().getProductQuantity());
        assertEquals(5, productStock.availableQuantity(orderedProduct));
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        mvc.perform(post("/shop/cart/addShoppingCartItem").session(new MockHttpSession())
                        .param("store", storefront.getCode()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + orderedProduct.getId() + ",\"quantity\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").isNotEmpty());

        IntegrationConfiguration moneyOrder = new IntegrationConfiguration();
        moneyOrder.setModuleCode("moneyorder");
        moneyOrder.setActive(true);
        moneyOrder.setIntegrationKeys(Map.of("address", "Test store"));
        paymentService.savePaymentModuleConfiguration(moneyOrder, storefront);
        MerchantConfiguration taxConfiguration = merchantConfiguration.getMerchantConfiguration("TAX_CONFIG", store);
        if (taxConfiguration != null) {
            merchantConfiguration.delete(taxConfiguration);
        }

        Billing billing = new Billing();
        billing.setFirstName("Test");
        billing.setLastName("Customer");
        billing.setCountry(store.getCountry());
        Customer customer = new Customer();
        customer.setEmailAddress("checkout@example.test");
        customer.setDefaultLanguage(store.getDefaultLanguage());
        customer.setMerchantStore(storefront);
        customer.setBilling(billing);
        Order order = new Order();
        order.setCustomerEmailAddress(customer.getEmailAddress());
        order.setBilling(billing);
        order.setMerchant(storefront);
        order.setTotal(BigDecimal.TEN);
        OrderProduct line = new OrderProduct();
        line.setOrder(order);
        line.setProductName("Checkout test product");
        line.setProductQuantity(1);
        line.setOneTimeCharge(BigDecimal.TEN);
        order.getOrderProducts().add(line);
        ShoppingCartItem item = new ShoppingCartItem();
        item.setProductId(orderedProduct.getId());
        item.setProduct(orderedProduct);
        item.setQuantity(1);

        Payment payment = new Payment();
        payment.setModuleName("moneyorder");
        payment.setPaymentType(PaymentType.MONEYORDER);
        ServiceException missingTaxConfig = assertThrows(ServiceException.class,
                () -> orderService.processOrder(order, customer, List.of(item), new OrderTotalSummary(),
                        payment, null, storefront));
        assertEquals("error getting taxConfig in Vertex Tax Calculation", missingTaxConfig.getMessageCode());
        entityManager.flush();
        Long imageCount = entityManager.createQuery(
                "select count(i) from ProductImage i where i.id = :id", Long.class)
                .setParameter("id", image.getId()).getSingleResult();
        assertEquals(1L, imageCount);
        Integer quantity = entityManager.createQuery(
                "select a.productQuantity from ProductAvailability a where a.id = :id", Integer.class)
                .setParameter("id", inventory.getId()).getSingleResult();
        assertEquals(4, quantity);
        assertEquals(4, productStock.availableQuantity(orderedProduct));
        assertEquals(0, orderedProduct.getAvailabilities().iterator().next().getProductQuantity());
        var noStock = assertThrows(ServiceException.class, () -> productStock.requireQuantity(orderedProduct, 5));
        assertEquals(ServiceException.EXCEPTION_INVENTORY_MISMATCH, noStock.getExceptionType());
        verifyNoInteractions(productSearch);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void onlyOneStorefrontCanTakeTheLastHeadquartersUnit() throws Exception {
        MerchantStore headquarters = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        String sku = "STOCK_RACE_" + UUID.randomUUID().toString().replace("-", "");
        Long productId = transactions.execute(status -> {
            Product product = unavailableProduct(entityManager.find(MerchantStore.class, headquarters.getId()), sku);
            product.getAvailabilities().iterator().next().setProductQuantity(1);
            entityManager.flush();
            return product.getId();
        });
        Product first = storefrontStockRequest("STOCK_STORE_ONE", sku);
        Product second = storefrontStockRequest("STOCK_STORE_TWO", sku);
        try (var workers = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var firstResult = workers.submit(() -> takeLastUnit(first, start));
            var secondResult = workers.submit(() -> takeLastUnit(second, start));
            start.countDown();

            assertNotEquals(firstResult.get(15, TimeUnit.SECONDS), secondResult.get(15, TimeUnit.SECONDS));
            assertEquals(0, productStock.availableQuantity(first));
            assertEquals(0, productStock.availableQuantity(second));
        } finally {
            transactions.executeWithoutResult(status -> entityManager.remove(entityManager.find(Product.class, productId)));
        }
    }

    private Product storefrontStockRequest(String storeCode, String sku) {
        MerchantStore storefront = new MerchantStore();
        storefront.setCode(storeCode);
        Product product = new Product();
        product.setMerchantStore(storefront);
        product.setSku(sku);
        return product;
    }

    private boolean takeLastUnit(Product product, CountDownLatch start) throws InterruptedException {
        assertTrue(start.await(5, TimeUnit.SECONDS));
        try {
            productStock.deduct(Map.of(product, 1L));
            return true;
        } catch (ServiceException e) {
            assertEquals(ServiceException.EXCEPTION_INVENTORY_MISMATCH, e.getExceptionType());
            return false;
        }
    }
}
