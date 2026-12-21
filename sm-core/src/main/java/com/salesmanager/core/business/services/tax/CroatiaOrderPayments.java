package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.model.order.CroatiaPaymentReport;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

@Service
public class CroatiaOrderPayments {
    private static final Logger LOGGER = LoggerFactory.getLogger(CroatiaOrderPayments.class);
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
        // Use a locking query. Hibernate's identifier lock loader cannot build the delayed
        // joins for Order's embedded billing and delivery addresses with assertions enabled.
        Order order = em.createQuery("select o from Order o where o.id = :id", Order.class)
                .setParameter("id", orderId).setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResultOrNull();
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
        return canPay(order) && report != null && !report.isRetryLimitReached()
                && report.isTerminal() && report.getPaymentMessageId() != null
                && VertexFranceSandbox.MessageStatus.ERROR.label().equals(report.getTransportStatus())
                && VertexFranceSandbox.NO_PAYMENT_RECEIPT.equals(report.getAcknowledgement())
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
            return reserveRetry(order, report, invoice);
        });
        return sendReserved(orderId, storeId, invoiceId, statement);
    }

    private static byte[] reserveRetry(Order order, CroatiaPaymentReport report, CroatiaSandboxPayment invoice) {
        var now = ZonedDateTime.now(ZoneId.of("Europe/Zagreb"));
        if (invoice.amount().compareTo(report.getAmount()) != 0 || report.getPaidDate().isBefore(invoice.invoiceDate())
                || report.getPaidDate().isAfter(now.toLocalDate())) {
            throw new IllegalArgumentException("Original payment does not match the fiscalised invoice.");
        }
        report.reserveRetry();
        return invoice.statement(now, report.getInvoiceMessageId(), order.getPaymentType() == PaymentType.DIRECTBANK,
                report.getPaidDate());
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
        // Do the remote checks outside the lock. A timeout, missing receipt alone, or another 335
        // validation error never authorizes a second POST.
        boolean retry = status.terminal() && VertexFranceSandbox.MessageStatus.ERROR.label().equals(status.messageStatus())
                && VertexFranceSandbox.NO_PAYMENT_RECEIPT.equals(status.acknowledgement())
                && status.reportingId().isBlank() && status.requestId().isBlank()
                && saved.getReportingId() == null && saved.getRequestId() == null && !saved.isRetryLimitReached()
                && sandbox.canRetryCroatiaTimestamp(invoiceId, messageId);
        var invoice = retry ? sandbox.prepareCroatiaPayment(invoiceId) : null;
        byte[] statement = transaction.execute(tx -> {
            var order = locked(orderId, storeId, invoiceId);
            var report = find(order);
            if (!messageId.equals(report.getPaymentMessageId()) || complete(report)) return null;
            report.record(status.messageStatus(), status.acknowledgement(), status.reportingId(),
                    status.requestId(), status.terminal());
            if (invoice != null && failedWithoutReceipt(order, report)) {
                return reserveRetry(order, report, invoice);
            }
            return null;
        });
        if (statement != null) return sendReserved(orderId, storeId, invoiceId, statement);
        return transaction.execute(tx -> find(locked(orderId, storeId, invoiceId)));
    }

    // The admin tab may close before Vertex finishes processing. Only watch recently submitted
    // messages. Never sweep historical failures or unconfirmed POSTs.
    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    public void checkPendingPayments() {
        var pending = em.createQuery("""
                select p.orderId, o.merchant.id, p.invoiceMessageId
                from CroatiaPaymentReport p join Order o on o.id = p.orderId
                where p.monitorUntil > :now and p.terminal = false and p.paymentMessageId is not null
                order by p.monitorUntil
                """, Object[].class).setParameter("now", Instant.now()).getResultList();
        for (var row : pending) {
            try {
                refresh((Long) row[0], (Integer) row[1], (UUID) row[2]);
            } catch (IOException | RuntimeException error) {
                LOGGER.warn("Croatian sandbox payment status check failed for order {} ({})",
                        row[0], error.getClass().getSimpleName());
            }
        }
    }

    private static boolean complete(CroatiaPaymentReport report) {
        // Earlier receipts marked a payment terminal as soon as an acknowledgement arrived.
        return report.isTerminal() && !VertexFranceSandbox.MessageStatus.PROCESSING.label().equals(report.getTransportStatus());
    }
}
