package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.services.common.ExternalApiTrace;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class CheckoutApiTraceInterceptor implements HandlerInterceptor {
    private static final String CART = CheckoutApiTraceInterceptor.class.getName() + ".cart";
    private static final String ORDER = CheckoutApiTraceInterceptor.class.getName() + ".order";
    private static final String START = CheckoutApiTraceInterceptor.class.getName() + ".start";
    private static final String SAVED = CheckoutApiTraceInterceptor.class.getName() + ".saved";
    private static final int LIMIT = 100;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        ExternalApiTrace.begin();
        HttpSession session = request.getSession(false);
        if (session != null) {
            request.setAttribute(START, new Start((String) session.getAttribute(Constants.SHOPPING_CART),
                    (Long) session.getAttribute(Constants.ORDER_ID)));
        }
        return true;
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView view) {
        save(request, ExternalApiTrace.snapshot());
        request.setAttribute(SAVED, Boolean.TRUE);
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception exception) {
        try {
            if (request.getAttribute(SAVED) == null) save(request, ExternalApiTrace.snapshot());
        } finally {
            ExternalApiTrace.end();
        }
    }

    private void save(HttpServletRequest request, List<String> calls) {
        HttpSession session = request.getSession(false);
        MerchantStore store = (MerchantStore) request.getAttribute(Constants.MERCHANT_STORE);
        if (session == null || store == null || store.getId() == null) return;
        Start start = request.getAttribute(START) instanceof Start value ? value : new Start(null, null);
        synchronized (session) {
            Long order = (Long) session.getAttribute(Constants.ORDER_ID);
            String cart = (String) session.getAttribute(Constants.SHOPPING_CART);
            CartCalls saved = session.getAttribute(CART) instanceof CartCalls value ? value : null;
            String path = request.getRequestURI();
            boolean committing = path.endsWith("/commitOrder.html") || path.endsWith("/commitPreAuthorized.html");
            if (committing && order != null && !order.equals(start.order())) {
                List<String> previous = matching(saved, store.getId(), start.cart()) ? saved.calls() : List.of();
                session.setAttribute(ORDER, new OrderCalls(store.getId(), order, append(previous, calls)));
                if (matching(saved, store.getId(), start.cart())) session.removeAttribute(CART);
            } else if (!path.contains("/einvoice-") && cart != null
                    && Objects.equals(order, start.order()) && !calls.isEmpty()) {
                List<String> previous = matching(saved, store.getId(), cart) ? saved.calls() : List.of();
                session.setAttribute(CART, new CartCalls(store.getId(), cart, append(previous, calls)));
            }
        }
    }

    public static List<String> orderCalls(HttpServletRequest request, Integer storeId, Long orderId) {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(ORDER) instanceof OrderCalls trace
                && storeId.equals(trace.store()) && orderId.equals(trace.order())) {
            return trace.calls();
        }
        return List.of();
    }

    private static boolean matching(CartCalls saved, Integer store, String cart) {
        return saved != null && store.equals(saved.store()) && saved.cart().equals(cart);
    }

    private static List<String> append(List<String> previous, List<String> current) {
        var combined = new ArrayList<>(previous);
        combined.addAll(current);
        return List.copyOf(combined.subList(Math.max(0, combined.size() - LIMIT), combined.size()));
    }

    private record Start(String cart, Long order) { }
    private record CartCalls(Integer store, String cart, List<String> calls) implements Serializable { }
    private record OrderCalls(Integer store, Long order, List<String> calls) implements Serializable { }
}
