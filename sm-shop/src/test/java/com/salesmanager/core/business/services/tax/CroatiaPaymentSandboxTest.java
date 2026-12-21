package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.modules.email.HtmlEmailSender;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.CroatiaPaymentReport;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.shop.application.ShopApplication;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionOperations;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

/** Opt in with -DcroatiaPaymentLiveTest=true. Sends one synthetic invoice and a simulated TEST payment. */
@EnabledIfSystemProperty(named = "croatiaPaymentLiveTest", matches = "true")
@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
class CroatiaPaymentSandboxTest {
    @Autowired private DataSource dataSource;
    @Autowired private EntityManager em;
    @Autowired private TransactionOperations transactions;
    @Autowired private CroatiaOrderPayments payments;
    @Autowired private VertexEInvoiceDocuments documents;
    @MockitoBean private HtmlEmailSender emailSender;

    @Test
    void monitorsPaymentWithoutBrowserPolling(@TempDir Path temp) throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"));
        }
        payments.checkPendingPayments();
        var route = SandboxInvoiceReference.Route.CROATIA_B2B;
        var fields = SuccessfulSandboxFields.read("HR", Integer.getInteger("croatiaSandboxStoreId")).path(route.name());
        var seller = new MerchantStore(1, "HR_SAMPLE", "Croatia E-invoicing Test Store");
        var country = new Country();
        country.setIsoCode("HR");
        seller.setCountry(country);
        seller.setStoreaddress("QA Seller Street 1");
        seller.setStorecity("Zagreb");
        seller.setStorepostalcode("10000");
        seller.setStorephone("555-0100");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber(fields.path("SellerTaxId").asText());
        assertTrue(CroatiaCheckoutInvoice.validOib(seller.getVatNumber()), "Select a verified Croatian TEST seller");

        // Staging successful sample fields must never overwrite the shop's registered defaults.
        var json = new ObjectMapper();
        var account = json.readTree(SuccessfulSandboxFields.profilePath().toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE);
        var profile = json.createObjectNode();
        var test = profile.putObject(VertexFranceSandbox.DEFAULT_PROFILE);
        test.set("HR", account.path("HR"));
        test.set("GENERIC", account.path("GENERIC"));
        var file = temp.resolve("profile.json");
        json.writeValue(file.toFile(), profile);
        var sandbox = new VertexFranceSandbox(documents, IntegrationHttpClient.CLIENT, file);
        var xml = sandbox.renderStoreSample(route, seller, null, null, null, null);
        var amount = CroatiaSandboxPayment.fromInvoice(xml).amount();
        var invoice = sandbox.submitCheckoutVrbl(route, xml).messageId();
        System.out.printf("CROATIA TEST invoice=%s EUR=%s%n", invoice, amount);
        for (int i = 0; i < 24; i++) {
            var status = sandbox.messageStatus(invoice);
            if (status.terminal()) {
                assertEquals(VertexFranceSandbox.MessageStatus.TRANSMITTED, status);
                break;
            }
            Thread.sleep(3000);
        }
        assertEquals(0, amount.compareTo(sandbox.prepareCroatiaPayment(invoice).amount()));
        var order = transactions.execute(tx -> {
            var store = em.createQuery("select s from MerchantStore s where s.code = :code", MerchantStore.class)
                    .setParameter("code", MerchantStore.DEFAULT_STORE).getSingleResult();
            var hr = em.createQuery("select c from Country c where c.isoCode = 'HR'", Country.class).getSingleResult();
            store.setCountry(hr);
            var buyer = new Billing();
            buyer.setFirstName("Synthetic");
            buyer.setLastName("Buyer");
            buyer.setCountry(hr);
            var fixture = new Order();
            fixture.setMerchant(store);
            fixture.setBilling(buyer);
            fixture.setCurrency(store.getCurrency());
            fixture.setTotal(amount);
            fixture.setStatus(OrderStatus.ORDERED);
            fixture.setPaymentType(PaymentType.COD);
            fixture.setDatePurchased(new Date());
            fixture.setCustomerEmailAddress("buyer@example.test");
            fixture.setEInvoiceId(new SandboxInvoiceReference(route, invoice).storedValue());
            em.persist(fixture);
            em.flush();
            return fixture;
        });
        int storeId = order.getMerchant().getId();
        var report = payments.markPaid(order.getId(), storeId, invoice);
        System.out.printf("CROATIA TEST first payment=%s%n", report.getPaymentMessageId());
        for (int i = 0; i < 60 && !report.isTerminal(); i++) {
            Thread.sleep(3000);
            report = transactions.execute(tx -> em.find(CroatiaPaymentReport.class, order.getId()));
        }
        System.out.printf("CROATIA TEST payment=%s attempts=%d previous=%s status=%s acknowledgement=%s reporting=%s request=%s%n",
                report.getPaymentMessageId(), report.getAttemptCount(), report.getTimestampFailures(), report.getTransportStatus(),
                report.getAcknowledgement(), report.getReportingId(), report.getRequestId());
        assertTrue(report.isTerminal());
        assertTrue(report.getAttemptCount() <= 3);
        assertEquals(0, amount.compareTo(report.getAmount()));
        assertEquals("Payment e-report accepted by Croatian Tax Administration", report.getAcknowledgement());
        assertNotNull(report.getReportingId());
        assertEquals(report.getReportingId(), report.getRequestId());
        assertEquals(report.getPaymentMessageId(), payments.markPaid(order.getId(), storeId, invoice).getPaymentMessageId());
    }
}
