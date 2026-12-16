package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.MessageStatus;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import org.springframework.ui.Model;

import java.util.Map;
import java.util.Objects;

public final class SandboxInvoiceView {
    private SandboxInvoiceView() {
    }

    public static void addHistory(Model model, OrderService orders, Long orderId, MerchantStore store,
                                  SandboxInvoiceReference reference) {
        model.addAttribute("sandboxInvoiceRoute", reference.route().label());
        model.addAttribute("sandboxInvoiceMessageId", reference.messageId().toString());
        model.addAttribute("savedInvoiceUpdates", orders.getSandboxStatusHistory(orderId, store).stream()
                .map(SandboxInvoiceView::invoiceUpdate).filter(Objects::nonNull).toList());
    }

    private static Map<String, String> invoiceUpdate(OrderStatusHistory history) {
        try {
            var status = MessageStatus.valueOf(history.getEinvoiceEvent());
            return Map.of("state", status.state(), "label", status.label(),
                    "time", history.getDateAdded().toInstant().toString());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
