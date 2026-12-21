package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.CroatiaPaymentReport;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.country.Country;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CroatiaOrderPaymentsTest {
    private final VertexFranceSandbox sandbox = mock(VertexFranceSandbox.class);
    private final EntityManager em = mock(EntityManager.class);
    private final CroatiaOrderPayments payments = new CroatiaOrderPayments(sandbox, mock(PlatformTransactionManager.class));
    private final UUID invoice = UUID.randomUUID();
    private final UUID message = UUID.randomUUID();
    private final Order order = new Order();
    private CroatiaPaymentReport record;

    @BeforeEach
    void setUp() throws IOException {
        ReflectionTestUtils.setField(payments, "em", em);
        order.setId(7901L);
        order.setMerchant(new MerchantStore(1, "DEFAULT", "Headquarters"));
        var seller = new MerchantStore(503, "HR_TEST", "Seller");
        Country country = new Country();
        country.setIsoCode("HR");
        seller.setCountry(country);
        order.setInvoiceMerchant(seller);
        order.setEInvoiceId(new SandboxInvoiceReference(SandboxInvoiceReference.Route.CROATIA_B2B, invoice).storedValue());
        order.setPaymentType(PaymentType.MONEYORDER);
        order.setStatus(OrderStatus.ORDERED);
        @SuppressWarnings("unchecked")
        jakarta.persistence.TypedQuery<Order> query = mock(jakarta.persistence.TypedQuery.class);
        when(em.createQuery(anyString(), eq(Order.class))).thenReturn(query);
        when(query.setParameter("id", 7901L)).thenReturn(query);
        when(query.setLockMode(LockModeType.PESSIMISTIC_WRITE)).thenReturn(query);
        when(query.getSingleResultOrNull()).thenReturn(order);
        when(em.find(CroatiaPaymentReport.class, 7901L)).thenAnswer(i -> record);
        doAnswer(i -> { record = i.getArgument(0); return null; }).when(em).persist(any(CroatiaPaymentReport.class));
        when(sandbox.prepareCroatiaPayment(invoice)).thenReturn(new CroatiaSandboxPayment("123/TEST/1",
                LocalDate.of(2025, 1, 1), "82101375789", "65782857021", "TEST_SENDER", new BigDecimal("13.14")));
        when(sandbox.sendCroatiaPayment(any())).thenReturn(new VertexFranceSandbox.Submission(message, ""));
    }

    @Test
    void storesOnePaymentAndChecksTheLinkedReportWithoutResubmitting() throws Exception {
        assertNull(payments.find(order));
        var report = payments.markPaid(7901, 1, invoice);
        assertEquals(message, report.getPaymentMessageId());
        assertEquals(new BigDecimal("13.14"), report.getAmount());
        assertEquals(message, payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        var xml = ArgumentCaptor.forClass(byte[].class);
        verify(sandbox).sendCroatiaPayment(xml.capture());
        assertTrue(new String(xml.getValue(), java.nio.charset.StandardCharsets.UTF_8).contains("VRBL:HR:Z"));
        when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(
                new VertexFranceSandbox.CroatiaPaymentStatus("Transmitted", "Accepted", "report", "request", "", true));
        payments.refresh(7901, 1, invoice);
        assertEquals("Accepted", record.getAcknowledgement());
        assertEquals("report", record.getReportingId());
        assertEquals("request", record.getRequestId());
        assertTrue(payments.refresh(7901, 1, invoice).isTerminal());
        verify(sandbox).croatiaPaymentStatus(invoice, message, true);
        assertEquals(OrderStatus.ORDERED, order.getStatus());
    }

    @Test
    void refreshesAnEarlyAcknowledgementUntilVertexSuppliesTheReportingId() throws Exception {
        payments.markPaid(7901, 1, invoice);
        record.record("Processing", "Accepted", "", "request", true);
        when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(
                new VertexFranceSandbox.CroatiaPaymentStatus("Transmitted", "Accepted", "report", "request", "", true));
        var completed = payments.refresh(7901, 1, invoice);
        assertEquals("Transmitted", completed.getTransportStatus());
        assertEquals("report", completed.getReportingId());
        verify(sandbox).sendCroatiaPayment(any());
    }

    @Test
    void requiresTheLinkedTimestampFailureWithNoAcknowledgement() throws Exception {
        var details = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
                {"messageInfo":{"status":"ERROR","documentTypeId":"XML_CROATIA_1p0_PAYMENTS","reference":"%s"},
                 "externalReferences":{},"acknowledgment":null,
                 "error":{"code":"335","message":"cvc-pattern-valid: Value '2026-12-19T07:42:10.389' is invalid for type 'datumVrijemeSlanja'."}}
                """.formatted(invoice));
        assertTrue(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, details));
        assertFalse(VertexFranceSandbox.isCroatiaTimestampFailure(UUID.randomUUID(), details));
        for (var change : java.util.List.of("ERROR:TRANSMITTED", "PAYMENTS:INVOICE", "335:999", "datumVrijemeSlanja:other")) {
            var parts = change.split(":");
            assertFalse(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(details.toString().replace(parts[0], parts[1]))));
        }
        var json = (com.fasterxml.jackson.databind.node.ObjectNode) details;
        assertTrue(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, json.putNull("externalReferences")));
        json.remove("externalReferences");
        assertFalse(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, json));
        json.putObject("externalReferences");
        assertFalse(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, json.put("acknowledgment", "receipt")));
        json.putNull("acknowledgment");
        json.putObject("externalReferences").put("EREPORTING_ID", "reported");
        assertFalse(VertexFranceSandbox.isCroatiaTimestampFailure(invoice, json));
    }

    @Test
    void keepsFourFractionalDigitsIncludingATrailingZero() throws Exception {
        var issue = java.time.ZonedDateTime.parse("2026-12-19T07:42:10.389+01:00");
        var xml = sandbox.prepareCroatiaPayment(invoice).statement(issue, invoice);
        assertTrue(new String(xml, java.nio.charset.StandardCharsets.UTF_8).contains("<cbc:IssueTime>07:42:10.3890</cbc:IssueTime>"));
    }

    private void failedReport() {
        record = new CroatiaPaymentReport(7901L, invoice, LocalDate.of(2025, 1, 2), new BigDecimal("13.14"));
        record.submitted(message);
        record.record("Processing failed", "No payment e-report acknowledgement returned", "", "", true);
    }

    private static VertexFranceSandbox.CroatiaPaymentStatus timestampError() {
        return new VertexFranceSandbox.CroatiaPaymentStatus("Processing failed", "No payment e-report acknowledgement returned",
                "", "", "Vertex reported error code 335.", true);
    }

    // Read-only replay: invoice UUID, failed message UUID, accepted message UUID.
    // The service under test only receives the mock, so an old invoice cannot be paid again.
    @Test
    @EnabledIfSystemProperty(named = "croatiaPaymentReplay", matches = ".+")
    void replaysArchivedTimestampRejectionAndAcceptanceWithoutPosting() throws Exception {
        var ids = System.getProperty("croatiaPaymentReplay").split(",");
        var original = UUID.fromString(ids[0]);
        var failed = UUID.fromString(ids[1]);
        var accepted = UUID.fromString(ids[2]);
        var reference = new SandboxInvoiceReference(SandboxInvoiceReference.Route.CROATIA_B2B, original);
        var reader = new VertexFranceSandbox(new VertexEInvoiceDocuments(),
                com.salesmanager.core.business.services.common.IntegrationHttpClient.CLIENT,
                java.nio.file.Path.of("../sm-shop/eInvoicing.cfg"));
        var payment = CroatiaSandboxPayment.fromInvoice(reader.originalVrbl(reference));
        var rejection = reader.croatiaPaymentStatus(original, failed, true);
        var receipt = reader.croatiaPaymentStatus(original, accepted, true);
        assertTrue(reader.canRetryCroatiaTimestamp(original, failed));
        assertFalse(reader.canRetryCroatiaTimestamp(original, accepted));
        assertEquals("Payment e-report accepted by Croatian Tax Administration", receipt.acknowledgement());
        order.setEInvoiceId(reference.storedValue());
        record = new CroatiaPaymentReport(order.getId(), original, payment.invoiceDate(), payment.amount());
        record.submitted(failed);
        when(sandbox.croatiaPaymentStatus(original, failed, true)).thenReturn(rejection);
        when(sandbox.canRetryCroatiaTimestamp(original, failed)).thenReturn(true);
        when(sandbox.prepareCroatiaPayment(original)).thenReturn(payment);
        when(sandbox.sendCroatiaPayment(any())).thenReturn(new VertexFranceSandbox.Submission(accepted, ""));
        when(sandbox.croatiaPaymentStatus(original, accepted, true)).thenReturn(receipt);
        assertEquals(accepted, payments.refresh(order.getId(), 1, original).getPaymentMessageId());
        assertEquals(receipt.requestId(), payments.refresh(order.getId(), 1, original).getRequestId());
        assertEquals(2, payments.markPaid(order.getId(), 1, original).getAttemptCount());
        verify(sandbox).sendCroatiaPayment(any());
        System.out.printf("CROATIA TEST replay %s -> %s, one simulated retry, receipt=%s%n",
                failed, accepted, receipt.requestId());
    }

    @Test
    void automaticallyRetriesTheSamePaymentAndStopsOnAcceptance() throws Exception {
        var next = UUID.randomUUID();
        when(sandbox.sendCroatiaPayment(any())).thenReturn(new VertexFranceSandbox.Submission(message, ""),
                new VertexFranceSandbox.Submission(next, ""));
        when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(timestampError());
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenReturn(true);
        when(sandbox.croatiaPaymentStatus(invoice, next, true)).thenReturn(
                new VertexFranceSandbox.CroatiaPaymentStatus("Transmitted", "Accepted", "report", "request", "", true));
        var date = payments.markPaid(7901, 1, invoice).getPaidDate();
        var retry = payments.refresh(7901, 1, invoice);
        assertEquals(next, retry.getPaymentMessageId());
        assertFalse(retry.isTerminal());
        assertEquals(2, retry.getAttemptCount());
        assertEquals(date, retry.getPaidDate());
        assertEquals(new BigDecimal("13.14"), retry.getAmount());
        assertEquals("request", payments.refresh(7901, 1, invoice).getRequestId());
        assertEquals(next, payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        assertTrue(payments.refresh(7901, 1, invoice).isTerminal());
        verify(sandbox, times(2)).sendCroatiaPayment(any());
        verify(em).persist(any(CroatiaPaymentReport.class));
    }

    @Test
    void threeAttemptsIncludesInitialSubmissionAndManualRetries() throws Exception {
        var second = UUID.randomUUID();
        var third = UUID.randomUUID();
        when(sandbox.sendCroatiaPayment(any())).thenReturn(new VertexFranceSandbox.Submission(message, ""),
                new VertexFranceSandbox.Submission(second, ""), new VertexFranceSandbox.Submission(third, ""));
        when(sandbox.croatiaPaymentStatus(eq(invoice), any(), eq(true))).thenReturn(timestampError());
        when(sandbox.canRetryCroatiaTimestamp(eq(invoice), any())).thenReturn(true);
        payments.markPaid(7901, 1, invoice);
        for (int i = 0; i < 6; i++) payments.refresh(7901, 1, invoice);
        assertEquals(java.util.List.of(message, second), record.getTimestampFailures());
        assertEquals(third, record.getPaymentMessageId());
        assertTrue(record.isTerminal());
        assertTrue(record.isRetryLimitReached());
        assertFalse(payments.canRetry(order, record));
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, third));
        assertEquals(third, payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        verify(sandbox, times(3)).sendCroatiaPayment(any());
    }

    @Test
    void neverRetriesAnUnverifiedFailureAnAcknowledgementOrAReportedPayment() throws Exception {
        for (var failure : java.util.List.of(timestampError(),
                new VertexFranceSandbox.CroatiaPaymentStatus("Processing failed", "Accepted", "", "", "", true),
                new VertexFranceSandbox.CroatiaPaymentStatus("Processing failed", "Rejected", "", "req", "", true),
                new VertexFranceSandbox.CroatiaPaymentStatus("Processing failed", "No payment e-report acknowledgement returned",
                        "reported", "", "", true))) {
            record = null;
            payments.markPaid(7901, 1, invoice);
            when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(failure);
            payments.refresh(7901, 1, invoice);
            assertEquals(1, record.getAttemptCount());
            assertTrue(record.isTerminal());
        }
        verify(sandbox).canRetryCroatiaTimestamp(invoice, message);
        verify(sandbox, times(4)).sendCroatiaPayment(any());
    }

    @Test
    void automaticRetryWithLostResponseStaysReserved() throws Exception {
        payments.markPaid(7901, 1, invoice);
        when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(timestampError());
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenReturn(true);
        when(sandbox.sendCroatiaPayment(any())).thenThrow(new IOException("response lost"));
        assertThrows(IOException.class, () -> payments.refresh(7901, 1, invoice));
        assertNull(payments.refresh(7901, 1, invoice).getPaymentMessageId());
        assertNull(payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        assertEquals(2, record.getAttemptCount());
        verify(sandbox, times(2)).sendCroatiaPayment(any());
    }

    @Test
    void staleStatusCannotReserveTheSameFailureTwice() throws Exception {
        var replacement = UUID.randomUUID();
        payments.markPaid(7901, 1, invoice);
        when(sandbox.croatiaPaymentStatus(invoice, message, true)).thenReturn(timestampError());
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenAnswer(call -> {
            // Another poll finished the retry while the first poll was checking Vertex.
            record.record("Processing failed", VertexFranceSandbox.NO_PAYMENT_RECEIPT, "", "", true);
            record.reserveRetry();
            record.submitted(replacement);
            return true;
        });
        assertEquals(replacement, payments.refresh(7901, 1, invoice).getPaymentMessageId());
        assertEquals(2, record.getAttemptCount());
        verify(sandbox).sendCroatiaPayment(any());
    }

    @Test
    void retriesOnlyTheFailedMessageAndKeepsOriginalPayment() throws Exception {
        failedReport();
        var replacement = UUID.randomUUID();
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenReturn(true);
        when(sandbox.sendCroatiaPayment(any())).thenReturn(new VertexFranceSandbox.Submission(replacement, ""));
        var result = payments.retry(7901, 1, invoice, message);
        assertSame(record, result);
        assertEquals(java.util.List.of(message), result.getTimestampFailures());
        assertEquals(replacement, result.getPaymentMessageId());
        assertFalse(result.isTerminal());
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, message));
        var xml = ArgumentCaptor.forClass(byte[].class);
        verify(sandbox).sendCroatiaPayment(xml.capture());
        var statement = new String(xml.getValue(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(statement.contains("<vrbl:PaidDate>2025-01-02</vrbl:PaidDate>"));
        assertTrue(statement.contains("currencyID=\"EUR\">13.14</vrbl:PaidAmount>"));
        assertTrue(statement.contains("<cbc:ID>" + invoice + "</cbc:ID>"));
        verify(em, never()).persist(any());
    }

    @Test
    void refusesStaleUnverifiedAndAcknowledgedReports() throws Exception {
        failedReport();
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 503, invoice, message));
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, message));
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenReturn(true);
        record.record("Processing failed", "Accepted", "", "request", true);
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, message));
        verify(sandbox, never()).sendCroatiaPayment(any());
    }

    @Test
    void aLostRetryResponseCannotSendAnotherReport() throws Exception {
        failedReport();
        when(sandbox.canRetryCroatiaTimestamp(invoice, message)).thenReturn(true);
        when(sandbox.sendCroatiaPayment(any())).thenThrow(new IOException("Timeout"));
        assertThrows(IOException.class, () -> payments.retry(7901, 1, invoice, message));
        assertThrows(IllegalArgumentException.class, () -> payments.retry(7901, 1, invoice, message));
        assertNull(payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        verify(sandbox).sendCroatiaPayment(any());
    }

    @Test
    void neverRepeatsAnUnconfirmedSubmission() throws Exception {
        when(sandbox.sendCroatiaPayment(any())).thenThrow(new IOException("Timeout"));
        assertThrows(IOException.class, () -> payments.markPaid(7901, 1, invoice));
        assertNull(payments.markPaid(7901, 1, invoice).getPaymentMessageId());
        verify(sandbox).sendCroatiaPayment(any());
    }

    @Test
    void rejectsWrongStoreWrongInvoiceAndCancelledOrders() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> payments.markPaid(7901, 503, invoice));
        assertThrows(IllegalArgumentException.class, () -> payments.markPaid(7901, 1, UUID.randomUUID()));
        order.setStatus(OrderStatus.CANCELED);
        assertThrows(IllegalArgumentException.class, () -> payments.markPaid(7901, 1, invoice));
        verify(sandbox, never()).sendCroatiaPayment(any());
        assertNull(record);
    }
}
