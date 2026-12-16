package com.salesmanager.shop.application.config;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.modules.email.HtmlEmailSender;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.services.system.EmailService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.repositories.catalog.product.ProductRepository;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.ProductCriteria;
import com.salesmanager.core.model.catalog.product.RentalStatus;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.image.ProductImage;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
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
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.admin.controller.merchant.MerchantStoreController;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.store.controller.order.ShoppingOrderConfirmationController;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureTestRestTemplate
@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
@Transactional
class CheckoutPersistenceTest {
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private ProductRepository products;
    @Autowired
    private OrderService orderService;
    @Autowired
    private MerchantStoreService merchantStores;
    @Autowired
    private MerchantConfigurationService merchantConfiguration;
    @Autowired
    private TaxService taxService;
    @Autowired
    private TaxServiceVtx taxServiceVtx;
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
    void oSeriesReadsEveryAddressRoleFromTheSavedAdminTaxConfiguration() throws ServiceException {
        MerchantStore store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        TaxConfiguration mapping = new TaxConfiguration();
        mapping.setShippingPreset(TaxConfiguration.ShippingPreset.HQ);
        String namedStore = TaxConfiguration.AddressSource.forStore(store.getCode());
        mapping.setAdministrativeOriginSource(namedStore);
        mapping.setPhysicalOriginSource(namedStore);
        mapping.setAdministrativeDestinationSource(TaxConfiguration.AddressSource.BILLING);
        mapping.setDestinationSource(TaxConfiguration.AddressSource.SHIPPING);
        taxService.saveTaxConfiguration(mapping, store);
        entityManager.flush();
        entityManager.clear();

        TaxConfiguration saved = taxServiceVtx.getTaxConfiguration(store);
        assertEquals(TaxConfiguration.ShippingPreset.HQ, saved.getShippingPreset());
        assertEquals(namedStore, saved.getAdministrativeOriginSource());
        assertEquals(namedStore, saved.getPhysicalOriginSource());
        assertEquals(TaxConfiguration.AddressSource.BILLING, saved.getAdministrativeDestinationSource());
        assertEquals(TaxConfiguration.AddressSource.SHIPPING, saved.getDestinationSource());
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
        entityManager.persist(order);
        entityManager.flush();
        entityManager.clear();

        Billing saved = entityManager.find(Order.class, order.getId()).getBilling();
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, saved.getBuyerType());
        assertEquals("0204", saved.getPeppolScheme());
        assertEquals("99-112345-73", saved.getPeppolEndpoint());
        assertEquals("99-112345-73", saved.getLeitwegId());
        assertEquals("DE123456788", saved.getVatNumber());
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
    void checkoutUpdatesInventoryAndKeepsProductImagesThroughTaxConfigurationLookup() throws Exception {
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

        IntegrationConfiguration moneyOrder = new IntegrationConfiguration();
        moneyOrder.setModuleCode("moneyorder");
        moneyOrder.setActive(true);
        moneyOrder.setIntegrationKeys(Map.of("address", "Test store"));
        paymentService.savePaymentModuleConfiguration(moneyOrder, store);
        MerchantConfiguration taxConfiguration = merchantConfiguration.getMerchantConfiguration("TAX_CONFIG", store);
        if (taxConfiguration != null) {
            merchantConfiguration.delete(taxConfiguration);
        }

        Product orderedProduct = entityManager.find(Product.class, product.getId());
        Billing billing = new Billing();
        billing.setFirstName("Test");
        billing.setLastName("Customer");
        billing.setCountry(store.getCountry());
        Customer customer = new Customer();
        customer.setEmailAddress("checkout@example.test");
        customer.setDefaultLanguage(store.getDefaultLanguage());
        customer.setMerchantStore(store);
        customer.setBilling(billing);
        Order order = new Order();
        order.setCustomerEmailAddress(customer.getEmailAddress());
        order.setBilling(billing);
        order.setMerchant(store);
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
                        payment, null, store));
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
        verifyNoInteractions(productSearch);
    }
}
