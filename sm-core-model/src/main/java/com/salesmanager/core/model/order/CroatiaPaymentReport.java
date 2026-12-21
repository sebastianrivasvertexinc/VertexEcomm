package com.salesmanager.core.model.order;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One simulated full settlement per Croatian sandbox checkout invoice. */
@Entity
@Table(name = "HR_SANDBOX_PAYMENT")
public class CroatiaPaymentReport {
    public static final int MAX_ATTEMPTS = 3;
    @Id
    @Column(name = "ORDER_ID")
    private Long orderId;
    @Version
    private long revision;
    @Column(name = "INVOICE_MESSAGE_ID", nullable = false, unique = true)
    private UUID invoiceMessageId;
    @Column(name = "PAYMENT_MESSAGE_ID", unique = true)
    private UUID paymentMessageId;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "HR_PAYMENT_TIMESTAMP_FAILURE", joinColumns = @JoinColumn(name = "ORDER_ID"))
    @OrderColumn(name = "ATTEMPT")
    @Column(name = "FAILED_MESSAGE_ID", nullable = false)
    private List<UUID> timestampFailures = new ArrayList<>();
    @Column(name = "PAID_DATE", nullable = false)
    private LocalDate paidDate;
    @Column(name = "PAID_EUR", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    private String transportStatus;
    private String acknowledgement;
    private String reportingId;
    private String requestId;
    private boolean terminal;
    // Only newly confirmed POSTs are eligible for server-side monitoring.
    @Column(name = "MONITOR_UNTIL")
    private Instant monitorUntil;

    protected CroatiaPaymentReport() { }

    public CroatiaPaymentReport(Long orderId, UUID invoiceMessageId, LocalDate paidDate, BigDecimal amount) {
        this.orderId = orderId;
        this.invoiceMessageId = invoiceMessageId;
        this.paidDate = paidDate;
        this.amount = amount;
    }

    public void reserveRetry() {
        if (isRetryLimitReached() || paymentMessageId == null || !terminal
                || reportingId != null || requestId != null || timestampFailures.contains(paymentMessageId)) {
            throw new IllegalStateException("Payment report cannot be reserved again.");
        }
        timestampFailures.add(paymentMessageId);
        paymentMessageId = null;
        monitorUntil = null;
        transportStatus = null;
        acknowledgement = null;
        terminal = false;
    }

    public void submitted(UUID messageId) {
        if (paymentMessageId != null || messageId == null || timestampFailures.contains(messageId)) {
            throw new IllegalStateException("Expected a new payment message ID.");
        }
        paymentMessageId = messageId;
        monitorUntil = Instant.now().plusSeconds(300);
        transportStatus = "Submitted";
        acknowledgement = "Awaiting payment e-report acknowledgement";
    }

    public void record(String status, String acknowledgement, String reportingId, String requestId, boolean terminal) {
        this.transportStatus = status;
        this.acknowledgement = acknowledgement;
        if (!reportingId.isBlank()) this.reportingId = reportingId;
        if (!requestId.isBlank()) this.requestId = requestId;
        this.terminal = terminal;
        if (terminal) monitorUntil = null;
    }

    public Long getOrderId() { return orderId; }
    public UUID getInvoiceMessageId() { return invoiceMessageId; }
    public UUID getPaymentMessageId() { return paymentMessageId; }
    public List<UUID> getTimestampFailures() { return List.copyOf(timestampFailures); }
    public int getAttemptCount() { return timestampFailures.size() + 1; }
    public boolean isRetryLimitReached() { return getAttemptCount() >= MAX_ATTEMPTS; }
    public LocalDate getPaidDate() { return paidDate; }
    public BigDecimal getAmount() { return amount; }
    public String getTransportStatus() { return transportStatus; }
    public String getAcknowledgement() { return acknowledgement; }
    public String getReportingId() { return reportingId; }
    public String getRequestId() { return requestId; }
    public boolean isTerminal() { return terminal; }
}
