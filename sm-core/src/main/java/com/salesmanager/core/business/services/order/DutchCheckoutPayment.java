package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.FinancialAccountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PaymentMeansType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.tax.TaxConfiguration;

/** Dutch TEST checkout maps agreed PO methods to code 57 without changing the payment on the order. */
public enum DutchCheckoutPayment {
    CARD("48"), TRANSFER("30"), PURCHASE_ORDER("57");

    private final String code;

    DutchCheckoutPayment(String code) {
        this.code = code;
    }

    public static DutchCheckoutPayment resolve(PaymentType type, TaxConfiguration settings) {
        return switch (type) {
            case CREDITCARD -> CARD;
            // The merchant handles these methods under the customer's PO arrangement.
            case INVOICE, MONEYORDER, COD, PAYPAL -> PURCHASE_ORDER;
            case DIRECTBANK -> {
                if (settings == null || !validAccount(PeppolOrderInvoice.compact(settings.getPeppolCheckoutPayeeIban()))) {
                    throw new IllegalArgumentException("A bank transfer requires the seller's IBAN. Choose card payment or contact the seller.");
                }
                yield TRANSFER;
            }
            case null, default -> throw new IllegalArgumentException(
                    "Select a supported payment method for the Dutch government invoice.");
        };
    }

    // The committed order ID is unique and stable if rendering is retried.
    String purchaseOrder(Long orderId) {
        if (this != PURCHASE_ORDER) return null;
        if (orderId == null || orderId <= 0) throw new IllegalArgumentException("A test PO needs a committed order ID.");
        return "TEST-NL-PO-" + orderId;
    }

    public static boolean validAccount(String iban) {
        return iban != null && iban.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}")
                && (!iban.startsWith("NL") || iban.matches("NL[0-9]{2}[A-Z]{4}[0-9]{10}"))
                && GermanyInvoice.validIbanChecksum(iban);
    }

    void apply(PaymentMeansType means, TaxConfiguration settings) {
        means.getPaymentMeansCode().setValue(code);
        // Only the method is required for card payments. Keep card data out of invoice archives.
        if (this == TRANSFER) {
            var account = new FinancialAccountType();
            account.setID(new IDType());
            account.getID().setValue(PeppolOrderInvoice.compact(settings.getPeppolCheckoutPayeeIban()));
            means.setPayeeFinancialAccount(account);
        }
    }
}
