package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.services.order.EInvoiceRouting;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.order.CheckoutVrblDraft;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.MessageStatus;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.reference.country.Country;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.ui.Model;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

public final class OrderInvoiceView {
    private static final Pattern REJECTED_SUBMISSION = Pattern.compile("^Vertex [^\\r\\n]+ - HTTP [45]\\d{2}(?:\\r?\\n|$)");

    private OrderInvoiceView() {
    }

    public static void add(Model model, OrderService orders, Order order) {
        var reference = SandboxInvoiceReference.parse(order.getEInvoiceId());
        var documentId = VertexEInvoiceDocuments.documentId(order.getEInvoiceId());
        if (CheckoutVrblDraft.find(order) != null || reference != null && reference.route().customerRevisit()) {
            model.addAttribute("invoiceVrblDownload", true);
        }
        if (reference != null) {
            model.addAttribute("invoiceTransmissionId", reference.messageId());
            model.addAttribute("sandboxInvoiceRoute", reference.route().label());
            model.addAttribute("sandboxInvoiceDocuments", true);
            model.addAttribute("invoiceDocumentsRevisit", reference.route().customerRevisit());
            model.addAttribute("savedInvoiceUpdates", orders.getSandboxStatusHistory(order.getId(), order.getMerchant()).stream()
                    .map(OrderInvoiceView::invoiceUpdate).filter(Objects::nonNull).toList());
        } else if (documentId != null) {
            model.addAttribute("invoiceTransmissionId", documentId);
        }

        var billing = order.getBilling();
        String state = "checking";
        if (reference == null && documentId == null) {
            String trace = order.getEInvoiceRestCall();
            boolean hasSubmissionTrace = StringUtils.isNotBlank(trace);
            if (!hasSubmissionTrace && !supportsEInvoicing(order.invoiceSeller().getCountry())
                    && !supportsEInvoicing(billing == null ? null : billing.getCountry())) return;

            state = recordedSubmissionState(orders, order);
            if ("draft-saved".equals(state) || "submission-error".equals(state)) {
                model.addAttribute("sandboxInvoiceRoute", EInvoiceRouting.routeLabel(order));
            } else if (!hasSubmissionTrace && billing != null && supportsEInvoicing(order.invoiceSeller().getCountry())) {
                String seller = order.invoiceSeller().getCountry().getIsoCode().trim();
                String buyer = billing.getCountry() == null ? null : StringUtils.trimToNull(billing.getCountry().getIsoCode());
                if (buyer != null && !seller.equalsIgnoreCase(buyer) && StringUtils.isNotBlank(billing.getCompany())) {
                    Locale locale = LocaleContextHolder.getLocale();
                    model.addAttribute("invoiceCountryMismatch", new String[] {
                            Locale.of("", seller).getDisplayCountry(locale), Locale.of("", buyer).getDisplayCountry(locale)
                    });
                } else if ("HR".equalsIgnoreCase(seller) && seller.equalsIgnoreCase(buyer)
                        && StringUtils.isBlank(billing.getCompany())) {
                    model.addAttribute("invoiceMissingBusiness", true);
                }
            }
        }
        model.addAttribute("invoiceTransmissionState", state);
        model.addAttribute("invoiceTransmissionSeller", order.invoiceSeller().getStorename());
        if (billing != null) model.addAttribute("invoiceTransmissionBuyer", billing.getCompany());
    }

    public static String recordedSubmissionState(OrderService orders, Order order) {
        String trace = order.getEInvoiceRestCall();
        return orders.getSandboxStatusHistory(order.getId(), order.getMerchant()).stream()
                .map(OrderStatusHistory::getEinvoiceEvent)
                .filter(event -> CheckoutInvoiceOutcome.DRAFT_SAVED.name().equals(event)
                        || CheckoutInvoiceOutcome.SUBMISSION_FAILED.name().equals(event))
                .findFirst().map(event -> CheckoutInvoiceOutcome.DRAFT_SAVED.name().equals(event) ? "draft-saved" : "submission-error")
                .orElse(trace != null && REJECTED_SUBMISSION.matcher(trace).find() ? "submission-error" : "not-recorded");
    }

    public static MessageStatus lastSandboxStatus(OrderService orders, Order order) {
        return orders.getSandboxStatusHistory(order.getId(), order.getMerchant()).stream()
                .map(OrderInvoiceView::messageStatus).filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static boolean supportsEInvoicing(Country country) {
        String code = country == null ? "" : StringUtils.trimToEmpty(country.getIsoCode()).toUpperCase(Locale.ROOT);
        return !code.isEmpty() && (PeppolCheckoutInvoice.supports(code)
                || Arrays.stream(SandboxInvoiceReference.Route.values()).anyMatch(route -> route.country().equals(code))
                || StringUtils.isNotBlank(HardcodedValueFetcher.getHardcodedValue(code, "Sender")));
    }

    private static Map<String, String> invoiceUpdate(OrderStatusHistory history) {
        var status = messageStatus(history);
        return status == null || history.getDateAdded() == null ? null
                : Map.of("state", status.state(), "label", status.label(), "time", history.getDateAdded().toInstant().toString());
    }

    private static MessageStatus messageStatus(OrderStatusHistory history) {
        if (history.getEinvoiceEvent() == null) return null;
        try {
            return MessageStatus.valueOf(history.getEinvoiceEvent());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
