package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.services.common.ExternalApiTrace;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckoutApiTraceInterceptorTest {
    @Test
    void movesOnlyTheMatchingCartCallsToTheCompletedOrderAndExcludesSubsequentLookups() throws Exception {
        var trace = new CheckoutApiTraceInterceptor();
        var session = new MockHttpSession();
        var response = new MockHttpServletResponse();
        session.setAttribute(Constants.SHOPPING_CART, "cart");
        var quote = request(session, "/shop/order/shippingQuotes.json");
        trace.preHandle(quote, response, this);
        ExternalApiTrace.sdk("Carrier", "Quote", () -> "quote");
        trace.postHandle(quote, response, this, null);
        trace.afterCompletion(quote, response, this, null);
        assertTrue(ExternalApiTrace.snapshot().isEmpty());

        var commit = request(session, "/shop/order/commitOrder.html");
        trace.preHandle(commit, response, this);
        ExternalApiTrace.sdk("Payment", "Authorize", () -> "payment");
        session.removeAttribute(Constants.SHOPPING_CART);
        session.setAttribute(Constants.ORDER_ID, 18L);
        trace.postHandle(commit, response, this, null);
        trace.afterCompletion(commit, response, this, null);

        var confirmation = request(session, "/shop/order/confirmation.html");
        var calls = CheckoutApiTraceInterceptor.orderCalls(confirmation, 1, 18L);
        assertEquals(2, calls.size());
        assertTrue(calls.getFirst().contains("Carrier - SDK Quote"));
        assertTrue(calls.getLast().contains("Payment - SDK Authorize"));
        assertTrue(CheckoutApiTraceInterceptor.orderCalls(confirmation, 1, 19L).isEmpty());
        assertTrue(CheckoutApiTraceInterceptor.orderCalls(confirmation, 2, 18L).isEmpty());
    }

    private MockHttpServletRequest request(MockHttpSession session, String path) {
        var request = new MockHttpServletRequest("POST", path);
        request.setSession(session);
        var store = new MerchantStore();
        store.setId(1);
        request.setAttribute(Constants.MERCHANT_STORE, store);
        return request;
    }
}
