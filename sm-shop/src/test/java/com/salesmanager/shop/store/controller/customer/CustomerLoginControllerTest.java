package com.salesmanager.shop.store.controller.customer;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.salesmanager.core.business.services.shoppingcart.ShoppingCartService;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CustomerLoginControllerTest {
    private static final String EMAIL = "customer@example.test";
    private final MerchantStore store = new MerchantStore();
    private final Customer customer = new Customer();
    private final CustomerFacade customerFacade = mock(CustomerFacade.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        CustomerLoginController controller = new CustomerLoginController();
        ShoppingCartService cartService = mock(ShoppingCartService.class);
        ReflectionTestUtils.setField(controller, "customerFacade", customerFacade);
        ReflectionTestUtils.setField(controller, "shoppingCartService", cartService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();

        store.setCode("TEST");
        customer.setMerchantStore(store);
        customer.setNick(EMAIL);
        when(customerFacade.getCustomerByUserName(EMAIL, store)).thenReturn(customer);
        ShoppingCart cart = new ShoppingCart();
        cart.setShoppingCartCode("sample-cart");
        when(cartService.getShoppingCart(customer)).thenReturn(cart);
    }

    @Test
    void browserNavigationFromAnOlderFormRedirectsAndKeepsTheCart() throws Exception {
        mvc.perform(signIn(EMAIL).header("Sec-Fetch-Mode", "navigate"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/shop/customer/dashboard.html"))
                .andExpect(request().sessionAttribute(Constants.CUSTOMER, customer))
                .andExpect(cookie().value(Constants.COOKIE_NAME_CART, "TEST_sample-cart"));
    }

    @Test
    void nativeFormWithoutFetchMetadataRedirects() throws Exception {
        mvc.perform(signIn(EMAIL).param("accountForm", "true"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/shop/customer/dashboard.html"));
    }

    @Test
    void invalidNativeSignInReturnsToTheFormWithAnError() throws Exception {
        mvc.perform(signIn("missing@example.test").param("accountForm", "true"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl("/shop/customer/customLogon.html"))
                .andExpect(flash().attribute("signInFailed", true));
    }

    @Test
    void ajaxAccountFormStillReceivesTheLoginJson() throws Exception {
        mvc.perform(signIn(EMAIL).param("accountForm", "true")
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.response.status").value(0))
                .andExpect(jsonPath("$.response.SHOPPING_CART").value("sample-cart"));
    }

    private MockHttpServletRequestBuilder signIn(String userName) {
        return post("/shop/customer/logon.html")
                .requestAttr(Constants.MERCHANT_STORE, store)
                .param("userName", userName)
                .param("password", "sample&password+")
                .param("storeCode", "TEST");
    }
}
