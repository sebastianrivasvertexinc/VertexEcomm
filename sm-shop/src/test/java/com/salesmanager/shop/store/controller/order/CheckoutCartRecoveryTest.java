package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.modules.integration.shipping.impl.StorePickupShippingQuote;
import com.salesmanager.core.business.repositories.customer.CustomerRepository;
import com.salesmanager.core.business.services.catalog.product.PricingService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.ShippingOption;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.store.controller.order.facade.OrderFacade;
import com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacade;
import com.salesmanager.shop.utils.LabelUtils;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CheckoutCartRecoveryTest {
    private final MerchantStore store = new MerchantStore();
    private final Language language = new Language("en");
    private final ShoppingCartFacade carts = mock(ShoppingCartFacade.class);
    private final OrderFacade orders = mock(OrderFacade.class);
    private final ShoppingCart cart = new ShoppingCart();
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        store.setCode("DEFAULT");
        cart.setShoppingCartCode("saved-cart");
        cart.getLineItems().add(new ShoppingCartItem());
        when(carts.getShoppingCartModel("saved-cart", store)).thenReturn(cart);

        OrderTotalSummary total = new OrderTotalSummary();
        total.setTotals(List.of());
        total.setTotal(new BigDecimal("4.99"));
        when(orders.calculateOrderTotal(eq(store), any(), eq(language))).thenReturn(total);
        PricingService prices = mock(PricingService.class);
        when(prices.getDisplayAmount(total.getTotal(), store)).thenReturn("$4.99");
        LabelUtils messages = mock(LabelUtils.class);
        when(messages.getMessage(eq("message.checkout.cart.unavailable"), any(Locale.class), anyString()))
                .thenAnswer(call -> call.getArgument(2));

        ShoppingOrderController controller = new ShoppingOrderController(mock(CustomerRepository.class));
        ReflectionTestUtils.setField(controller, "shoppingCartFacade", carts);
        ReflectionTestUtils.setField(controller, "orderFacade", orders);
        ReflectionTestUtils.setField(controller, "pricingService", prices);
        ReflectionTestUtils.setField(controller, "messages", messages);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"shippingQuotes", "calculateOrderTotal"})
    void recoversTheSavedGuestCartFromTheCookie(String endpoint) throws Exception {
        mvc.perform(quote(endpoint).cookie(new Cookie("cart", "DEFAULT_saved-cart")))
                .andExpect(status().isOk())
                .andExpect(request().sessionAttribute(Constants.SHOPPING_CART, "saved-cart"))
                .andExpect(jsonPath("$.grandTotal").value("$4.99"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"shippingQuotes", "calculateOrderTotal"})
    void recoversTheGuestCartForStoreCodesContainingUnderscores(String endpoint) throws Exception {
        store.setCode("ES_EINV_TEST");
        mvc.perform(quote(endpoint).cookie(new Cookie("cart", "ES_EINV_TEST_saved-cart")))
                .andExpect(status().isOk())
                .andExpect(request().sessionAttribute(Constants.SHOPPING_CART, "saved-cart"));
        mvc.perform(quote(endpoint).cookie(new Cookie("cart", "SI_EINV_TEST_saved-cart")))
                .andExpect(status().isGone());
    }

    @Test
    void switchesTheSessionShippingModuleBetweenPickupAndDelivery() throws Exception {
        ShippingOption delivery = new ShippingOption();
        delivery.setOptionId("ground");
        delivery.setShippingModuleCode("carrier");
        delivery.setOptionPrice(new BigDecimal("12.00"));
        ShippingOption pickup = new ShippingOption();
        pickup.setOptionId("pickup");
        pickup.setOptionCode(StorePickupShippingQuote.MODULE_CODE);
        pickup.setShippingModuleCode(StorePickupShippingQuote.MODULE_CODE);
        pickup.setOptionPrice(BigDecimal.ZERO);
        ShippingSummary summary = new ShippingSummary();
        summary.setShippingModule(delivery.getShippingModuleCode());
        summary.setShipping(delivery.getOptionPrice());
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(Constants.SHOPPING_CART, "saved-cart");
        session.setAttribute(Constants.SHIPPING_SUMMARY, summary);
        session.setAttribute(Constants.SHIPPING_OPTIONS, List.of(delivery, pickup));

        for (ShippingOption option : List.of(pickup, delivery)) {
            mvc.perform(quote("calculateOrderTotal").session(session)
                            .param("selectedShippingOption.optionId", option.getOptionId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.shippingSummary.shippingModule").value(option.getShippingModuleCode()))
                    .andExpect(jsonPath("$.grandTotal").value("$4.99"));
            assertEquals(option.getShippingModuleCode(), summary.getShippingModule());
        }
    }

    @Test
    void requestsFreshShippingWhenTheSessionQuoteHasExpired() throws Exception {
        mvc.perform(quote("calculateOrderTotal").cookie(new Cookie("cart", "DEFAULT_saved-cart"))
                        .param("selectedShippingOption.optionId", "shipping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grandTotal").value("$4.99"));

        verify(orders).getShippingQuote(any(PersistableCustomer.class), eq(cart), any(), eq(store), eq(language));
    }

    @ParameterizedTest
    @ValueSource(strings = {"shippingQuotes", "calculateOrderTotal"})
    void returnsACartRecoveryResponseWhenTheCartIsGone(String endpoint) throws Exception {
        when(carts.getShoppingCartModel("saved-cart", store)).thenReturn(null);
        mvc.perform(quote(endpoint).cookie(new Cookie("cart", "DEFAULT_saved-cart")))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.errorMessage").value("This checkout is no longer active. Return to your cart to continue."));
        verifyNoInteractions(orders);
    }

    @Test
    void refusesACartThatHasBeenReplacedOrBelongsToASignedOutCustomer() throws Exception {
        mvc.perform(quote("shippingQuotes").sessionAttr(Constants.SHOPPING_CART, "replacement-cart"))
                .andExpect(status().isGone());
        cart.setCustomerId(12L);
        mvc.perform(quote("shippingQuotes").cookie(new Cookie("cart", "DEFAULT_saved-cart")))
                .andExpect(status().isGone());
        verifyNoInteractions(orders);
    }

    private MockHttpServletRequestBuilder quote(String endpoint) {
        return post("/shop/order/" + endpoint + ".json")
                .requestAttr(Constants.MERCHANT_STORE, store)
                .requestAttr("LANGUAGE", language)
                .param("cartCode", "saved-cart")
                .param("customer.billing.firstName", "Shopper");
    }
}
