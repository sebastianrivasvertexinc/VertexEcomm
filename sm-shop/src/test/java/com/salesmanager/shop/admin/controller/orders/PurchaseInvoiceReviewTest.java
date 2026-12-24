package com.salesmanager.shop.admin.controller.orders;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalType;
import com.salesmanager.core.model.order.PurchaseInvoiceReview;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PurchaseInvoiceReviewTest {
    private static final long ORDER_ID = 912237351L;
    private static final String XML = """
            <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
              xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2"
              xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2">
              <cbc:ID>FR-B2B-INVOICE</cbc:ID>
              <cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>
              <cac:OrderReference><cbc:ID>912237351</cbc:ID></cac:OrderReference>
              <cac:TaxTotal><cbc:TaxAmount currencyID="EUR">2.00</cbc:TaxAmount></cac:TaxTotal>
              <cac:LegalMonetaryTotal>
                <cbc:TaxExclusiveAmount currencyID="EUR">10.00</cbc:TaxExclusiveAmount>
                <cbc:PayableAmount currencyID="EUR">12.00</cbc:PayableAmount>
              </cac:LegalMonetaryTotal>
              <cac:InvoiceLine>
                <cbc:InvoicedQuantity unitCode="C62">1</cbc:InvoicedQuantity>
                <cbc:LineExtensionAmount currencyID="EUR">10.00</cbc:LineExtensionAmount>
                <cac:Item><cac:SellersItemIdentification><cbc:ID>TEST-BAG</cbc:ID></cac:SellersItemIdentification></cac:Item>
              </cac:InvoiceLine>
            </Invoice>
            """;

    @Test
    void approvalIsBoundToTheOrderAndCurrentInvoice() {
        var order = order();
        var orders = mock(OrderRepository.class);
        var db = mock(EntityManager.class);
        var controller = new PurchaseInvoiceReviewController(orders, db, mock(VertexFranceSandbox.class));
        var review = new PurchaseInvoiceReview(ORDER_ID, xml(XML), "Uploaded invoice");
        when(orders.lockByIdAndStore(ORDER_ID, 1)).thenReturn(order);
        when(db.find(Order.class, ORDER_ID)).thenReturn(order);
        when(db.find(PurchaseInvoiceReview.class, ORDER_ID)).thenReturn(review);
        var user = mock(Authentication.class);
        when(user.getName()).thenReturn("ap-reviewer");

        var matched = controller.review(ORDER_ID, order.getMerchant());
        assertTrue(matched.checks().stream().allMatch(PurchaseInvoiceMatch.Check::matched));
        assertNotNull(matched.approvalToken());
        var approved = controller.approve(ORDER_ID, order.getMerchant(), matched.approvalToken(), user);
        assertEquals("ap-reviewer", approved.approvedBy());
        assertNotNull(approved.approvedAt());
        assertEquals(approved.approvedAt(),
                controller.approve(ORDER_ID, order.getMerchant(), matched.approvalToken(), user).approvedAt());

        review.attach(xml(XML.replace(">2.00<", ">1.00<")), "Uploaded invoice");
        var mismatch = controller.review(ORDER_ID, order.getMerchant());
        assertNull(mismatch.approvedAt());
        assertNull(mismatch.approvalToken());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ResponseStatusException.class,
                () -> controller.approve(ORDER_ID, order.getMerchant(), matched.approvalToken(), user)).getStatusCode());

        var other = new MerchantStore();
        other.setId(2);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class,
                () -> controller.review(ORDER_ID, other)).getStatusCode());
    }

    @Test
    void wrongPurchaseReferenceAndLineQuantityRequireReview() throws Exception {
        var actual = XML.replace(">912237351<", ">912237350<").replace(">1</cbc:InvoicedQuantity>", ">2</cbc:InvoicedQuantity>");
        var match = PurchaseInvoiceMatch.compare(order(), xml(actual));
        assertEquals(2, match.checks().stream().filter(check -> !check.matched()).count());
    }

    private static byte[] xml(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    private static Order order() {
        var store = new MerchantStore();
        store.setId(1);
        store.setStorename("Vertex Sales");
        var order = new Order();
        order.setId(ORDER_ID);
        order.setMerchant(store);
        order.setDatePurchased(new Date());
        order.setStatus(OrderStatus.ORDERED);
        var currency = new com.salesmanager.core.model.reference.currency.Currency();
        currency.setCurrency(java.util.Currency.getInstance("EUR"));
        order.setCurrency(currency);
        order.setTotal(new BigDecimal("12.00"));
        var tax = new OrderTotal();
        tax.setOrderTotalType(OrderTotalType.TAX);
        tax.setValue(new BigDecimal("2.00"));
        order.getOrderTotal().add(tax);
        var product = new OrderProduct();
        product.setSku("TEST-BAG");
        product.setProductQuantity(1);
        product.setOneTimeCharge(new BigDecimal("10.00"));
        order.getOrderProducts().add(product);
        return order;
    }
}
