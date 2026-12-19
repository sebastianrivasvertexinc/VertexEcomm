package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.model.order.CroatiaPaymentReport;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

@Service
public class CroatiaOrderPayments {
    private final VertexFranceSandbox sandbox;
    private final TransactionTemplate transaction;

    @PersistenceContext
    private EntityManager em;

    public CroatiaOrderPayments(VertexFranceSandbox sandbox, PlatformTransactionManager manager) {
        this.sandbox = sandbox;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public static UUID invoiceId(Order order) {
        var ref = SandboxInvoiceReference.parse(order.getEInvoiceId());
        return ref != null && ref.route() == SandboxInvoiceReference.Route.CROATIA_B2B
                ? ref.messageId() : null;
    }

    public static boolean canPay(Order order) {
        return invoiceId(order) != null && order.getStatus() != OrderStatus.CANCELED
                && order.getStatus() != OrderStatus.REFUNDED && order.getPaymentType() != null
                && order.getPaymentType() != PaymentType.FREE && order.invoiceSeller() != null
                && order.invoiceSeller().getCountry() != null
                && "HR".equals(order.invoiceSeller().getCountry().getIsoCode());
    }

    private Order locked(long orderId, int storeId, UUID invoiceId) {
        Order order = em.find(Order.class, orderId, LockModeType.PESSIMISTIC_WRITE);
        if (order == null || order.getMerchant().getId() != storeId || invoiceId == null
                || !invoiceId.equals(invoiceId(order))) {
            throw new IllegalArgumentException("Select a Croatian sandbox order belonging to this store.");
        }
        return order;
    }

    public CroatiaPaymentReport find(Order order) {
        var id = invoiceId(order);
        if (id == null) return null;
        var report = em.find(CroatiaPaymentReport.class, order.getId());
        if (report != null && !id.equals(report.getInvoiceMessageId())) {
            throw new IllegalStateException("The order already has a payment against another invoice.");
        }
        return report;
    }

    public CroatiaPaymentReport markPaid(long orderId, int storeId, UUID invoiceId) throws IOException {
        var existing = transaction.execute(tx -> {
            var order = locked(orderId, storeId, invoiceId);
            var saved = find(order);
            if (saved == null && !canPay(order)) throw new IllegalArgumentException("This order cannot be marked paid.");
            return saved;
        });
        if (existing != null) return existing;

        // Fetch the fiscalised parties and EUR amount before reserving the one outbound POST.
        var invoice = sandbox.prepareCroatiaPayment(invoiceId);
        var now = ZonedDateTime.now(ZoneId.of("Europe/Zagreb"));
        byte[] statement = transaction.execute(tx -> {
            var order = locked(orderId, storeId, invoiceId);
            if (find(order) != null) return null;
            if (!canPay(order) || invoice.invoiceDate().isAfter(now.toLocalDate())) {
                throw new IllegalArgumentException("This order cannot be marked paid.");
            }
            em.persist(new CroatiaPaymentReport(orderId, invoiceId, now.toLocalDate(), invoice.amount()));
            return invoice.statement(now, invoiceId, order.getPaymentType() == PaymentType.DIRECTBANK);
        });
        if (statement == null) return transaction.execute(tx -> find(locked(orderId, storeId, invoiceId)));
        return sendReserved(orderId, storeId, invoiceId, statement);
    }

    private static boolean failedWithoutReceipt(Order order, CroatiaPaymentReport report) {
        return canPay(order) && report != null && report.isTerminal() && report.getPaymentMessageId() != null
                && VertexFranceSandbox.MessageStatus.ERROR.label().equals(report.getTransportStatus())
                && report.getReportingId() == null && report.getRequestId() == null;
    }

    public boolean canRetry(Order order, CroatiaPaymentReport report) throws IOException {
        return failedWithoutReceipt(order, report)
                && sandbox.canRetryCroatiaTimestamp(report.getInvoiceMessageId(), report.getPaymentMessageId());
    }

    private CroatiaPaymentReport requireFailed(Order order, UUID failedId) {
        var report = find(order);
        if (!failedWithoutReceipt(order, report) || !report.getPaymentMessageId().equals(failedId)) {
            throw new IllegalArgumentException("This payment report is no longer eligible for retry.");
        }
        return report;
    }

    public CroatiaPaymentReport retry(long orderId, int storeId, UUID invoiceId, UUID failedId) throws IOException {
        transaction.executeWithoutResult(tx -> requireFailed(locked(orderId, storeId, invoiceId), failedId));
        var invoice = sandbox.prepareCroatiaPayment(invoiceId);
        if (!sandbox.canRetryCroatiaTimestamp(invoiceId, failedId)) {
            throw new IllegalArgumentException("Vertex did not confirm a failed Croatian submission timestamp.");
        }
        // Check again under lock after the remote reads. Only one request can reserve this failed ID.
        byte[] statement = transaction.execute(tx -> {
            var order = locked(orderId, storeId, invoiceId);
            var report = requireFailed(order, failedId);
            var now = ZonedDateTime.now(ZoneId.of("Europe/Zagreb"));
            if (invoice.amount().compareTo(report.getAmount()) != 0 || report.getPaidDate().isBefore(invoice.invoiceDate())
                    || report.getPaidDate().isAfter(now.toLocalDate())) {
                throw new IllegalArgumentException("Original payment does not match the fiscalised invoice.");
            }
            report.reserveRetry();
            return invoice.statement(now, invoiceId, order.getPaymentType() == PaymentType.DIRECTBANK, report.getPaidDate());
        });
        return sendReserved(orderId, storeId, invoiceId, statement);
    }

    private CroatiaPaymentReport sendReserved(long orderId, int storeId, UUID invoiceId, byte[] statement) throws IOException {
        // A lost POST response must not cause a retry to send a second full payment.
        var receipt = sandbox.sendCroatiaPayment(statement);
        return transaction.execute(tx -> {
            var report = find(locked(orderId, storeId, invoiceId));
            report.submitted(receipt.messageId());
            return report;
        });
    }

    public CroatiaPaymentReport refresh(long orderId, int storeId, UUID invoiceId) throws IOException {
        var saved = transaction.execute(tx -> find(locked(orderId, storeId, invoiceId)));
        if (saved == null || saved.getPaymentMessageId() == null || complete(saved)) return saved;
        var messageId = saved.getPaymentMessageId();
        var status = sandbox.croatiaPaymentStatus(invoiceId, messageId, true);
        return transaction.execute(tx -> {
            var report = find(locked(orderId, storeId, invoiceId));
            if (messageId.equals(report.getPaymentMessageId()) && !complete(report)) {
                report.record(status.messageStatus(), status.acknowledgement(), status.reportingId(),
                        status.requestId(), status.terminal());
            }
            return report;
        });
    }

    private static boolean complete(CroatiaPaymentReport report) {
        // Earlier receipts marked a payment terminal as soon as an acknowledgement arrived.
        return report.isTerminal() && !VertexFranceSandbox.MessageStatus.PROCESSING.label().equals(report.getTransportStatus());
    }
}
