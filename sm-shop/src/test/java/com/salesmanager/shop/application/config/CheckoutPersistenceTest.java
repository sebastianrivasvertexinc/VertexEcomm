package com.salesmanager.shop.application.config;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.image.ProductImage;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.shop.application.ShopApplication;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

@AutoConfigureTestRestTemplate
@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
@Transactional
class CheckoutPersistenceTest {
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private OrderService orderService;
    @Autowired
    private MerchantStoreService merchantStores;
    @Autowired
    private MerchantConfigurationService merchantConfiguration;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    @Qualifier("productSearchService")
    private SearchService productSearch;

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
