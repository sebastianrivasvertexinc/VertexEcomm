package com.salesmanager.shop.admin.controller.orders;

import com.salesmanager.core.business.services.tax.CroatiaOrderPayments;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.CroatiaPaymentReport;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CroatiaOrderPaymentControllerTest {
    @Test
    void onlyTheExplicitSameOriginPaymentActionMarksAnOrderPaid() throws Exception {
        var controller = new OrderControler();
        var payments = mock(CroatiaOrderPayments.class);
        ReflectionTestUtils.setField(controller, "croatiaPayments", payments);
        var request = new MockHttpServletRequest("POST", "/admin/orders/croatia-payment.html");
        request.setAttribute(Constants.ADMIN_STORE, new MerchantStore(1, "DEFAULT", "Store"));
        request.getSession().setAttribute(OrderControler.class.getName() + ".croatiaPayment", "token");
        var invoice = UUID.randomUUID();
        var redirect = new RedirectAttributesModelMap();
        var denied = new MockHttpServletResponse();
        controller.croatiaPayment(7901, invoice, "token", "paid", request, denied, redirect);
        assertEquals(403, denied.getStatus());
        verifyNoInteractions(payments);
        request.addHeader("Origin", "http://localhost");
        assertEquals("redirect:/admin/orders/editOrder.html?id=7901", controller.croatiaPayment(
                7901, invoice, "token", "paid", request, new MockHttpServletResponse(), redirect));
        verify(payments, never()).refresh(7901, 1, invoice);
        assertTrue(redirect.getFlashAttributes().isEmpty());
        var report = mock(CroatiaPaymentReport.class);
        when(payments.refresh(7901, 1, invoice)).thenReturn(report);
        var pending = new MockHttpServletResponse();
        controller.croatiaPayment(7901, invoice, "token", "poll", request, pending, redirect);
        assertEquals(202, pending.getStatus());
        request.setParameter("displayedMessageId", UUID.randomUUID().toString());
        when(report.getPaymentMessageId()).thenReturn(UUID.randomUUID());
        var retry = new MockHttpServletResponse();
        controller.croatiaPayment(7901, invoice, "token", "poll", request, retry, redirect);
        assertEquals(204, retry.getStatus());
        request.removeParameter("displayedMessageId");
        when(report.isTerminal()).thenReturn(true);
        var done = new MockHttpServletResponse();
        controller.croatiaPayment(7901, invoice, "token", "poll", request, done, redirect);
        assertEquals(204, done.getStatus());
        verify(payments).markPaid(7901, 1, invoice);
        verify(payments, times(3)).refresh(7901, 1, invoice);
        var missingId = new MockHttpServletResponse();
        controller.croatiaPayment(7901, invoice, "token", "retry", request, missingId, redirect);
        assertEquals(400, missingId.getStatus());
        var failedId = UUID.randomUUID();
        request.setParameter("failedPaymentId", failedId.toString());
        assertEquals("redirect:/admin/orders/editOrder.html?id=7901", controller.croatiaPayment(
                7901, invoice, "token", "retry", request, new MockHttpServletResponse(), redirect));
        verify(payments).retry(7901, 1, invoice, failedId);
        verify(payments).markPaid(7901, 1, invoice);
    }

    @Test
    void pollingSeparatesUnavailableReceiptsFromMismatchesWithoutFlashingSubmissionWarnings() throws Exception {
        var controller = new OrderControler();
        var payments = mock(CroatiaOrderPayments.class);
        ReflectionTestUtils.setField(controller, "croatiaPayments", payments);
        var request = new MockHttpServletRequest("POST", "/admin/orders/croatia-payment.html");
        request.setAttribute(Constants.ADMIN_STORE, new MerchantStore(1, "DEFAULT", "Store"));
        request.getSession().setAttribute(OrderControler.class.getName() + ".croatiaPayment", "token");
        request.addHeader("Origin", "http://localhost");
        var invoice = UUID.randomUUID();
        var redirect = new RedirectAttributesModelMap();
        when(payments.refresh(7901, 1, invoice)).thenThrow(new java.io.IOException("Unavailable"))
                .thenThrow(new IllegalArgumentException("Wrong invoice"));
        for (int expected : new int[]{503, 409}) {
            var response = new MockHttpServletResponse();
            controller.croatiaPayment(7901, invoice, "token", "poll", request, response, redirect);
            assertEquals(expected, response.getStatus());
            assertTrue(redirect.getFlashAttributes().isEmpty());
        }
        verify(payments, never()).markPaid(7901, 1, invoice);
    }
}
