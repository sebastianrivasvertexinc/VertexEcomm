package com.salesmanager.core.model.order;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "AP_PURCHASE_INVOICE_REVIEW")
public class PurchaseInvoiceReview {
    @Id
    @Column(name = "ORDER_ID")
    private Long orderId;

    @JdbcTypeCode(SqlTypes.LONG32VARBINARY)
    @Column(name = "INVOICE_XML", nullable = false)
    private byte[] invoiceXml;

    @Column(name = "INVOICE_SOURCE", nullable = false, length = 32)
    private String source;

    @Column(name = "APPROVED_MATCH", length = 64)
    private String approvedMatch;

    @Column(name = "APPROVED_AT")
    private Instant approvedAt;

    @Column(name = "APPROVED_BY")
    private String approvedBy;

    protected PurchaseInvoiceReview() {}

    public PurchaseInvoiceReview(Long orderId, byte[] invoiceXml, String source) {
        this.orderId = orderId;
        attach(invoiceXml, source);
    }

    public void attach(byte[] xml, String source) {
        invoiceXml = xml;
        this.source = source;
        approvedMatch = null;
        approvedAt = null;
        approvedBy = null;
    }

    public void approve(String match, String user, Instant at) {
        approvedMatch = match;
        approvedBy = user;
        approvedAt = at;
    }

    public byte[] getInvoiceXml() { return invoiceXml; }
    public String getSource() { return source; }
    public String getApprovedMatch() { return approvedMatch; }
    public Instant getApprovedAt() { return approvedAt; }
    public String getApprovedBy() { return approvedBy; }
}
