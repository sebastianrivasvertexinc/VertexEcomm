package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.CardAccountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.FinancialAccountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyIdentificationType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PaymentMandateType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.NetworkIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.PrimaryAccountNumberIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;

import java.util.Map;
import java.util.Set;

/** Synthetic Dutch examples only. Never copy test bank or card details into a checkout order. */
public record DutchSandboxOptions(String version, String payment, String purchaseOrder) {
    public static final Map<String, Integer> FIELDS = Map.of("nlUblVersion", 3, "nlPaymentMeans", 2, "nlPurchaseOrder", 50);
    public static final Set<String> VERSIONS = Set.of("2.1", "2.4");
    // https://developer.vertexinc.com/einvoicing/docs/netherlands-payment-means
    public static final Set<String> PAYMENTS = Set.of("30", "48", "49", "57", "58", "59");

    public DutchSandboxOptions {
        if (!VERSIONS.contains(version)) throw new IllegalArgumentException("Select UBL 2.1 or 2.4.");
        if (!PAYMENTS.contains(payment)) throw new IllegalArgumentException("Select a supported Dutch payment method. Cash is unavailable.");
        if (purchaseOrder.length() > 50 || purchaseOrder.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Enter a purchase order number of up to 50 characters.");
        }
    }

    public static DutchSandboxOptions from(Map<String, String> inputs) {
        return new DutchSandboxOptions(inputs.getOrDefault("nlUblVersion", "2.1"),
                inputs.getOrDefault("nlPaymentMeans", "57"), inputs.getOrDefault("nlPurchaseOrder", "").strip());
    }

    void apply(InvoiceType invoice) {
        invoice.getUBLVersionID().setValue(version);
        if (purchaseOrder.isEmpty()) invoice.setOrderReference(null);
        else invoice.getOrderReference().getID().setValue(purchaseOrder);
        var means = invoice.getPaymentMeans().getFirst();
        means.getPaymentMeansCode().setValue(payment);
        switch (payment) {
            case "48" -> {
                var card = new CardAccountType();
                card.setPrimaryAccountNumberID(new PrimaryAccountNumberIDType());
                card.getPrimaryAccountNumberID().setValue("4242");
                card.setNetworkID(new NetworkIDType());
                card.getNetworkID().setValue("VISA");
                means.getCardAccount().add(card);
            }
            case "30", "58" -> means.setPayeeFinancialAccount(account("NL69TEST0000000001"));
            case "49", "59" -> {
                var mandate = new PaymentMandateType();
                mandate.setID(new IDType());
                mandate.getID().setValue("TEST-NL-MANDATE-001");
                mandate.setPayerFinancialAccount(account("NL42TEST0000000002"));
                means.setPaymentMandate(mandate);
                var creditor = new PartyIdentificationType();
                creditor.setID(new IDType());
                creditor.getID().setSchemeID("SEPA");
                creditor.getID().setValue("NL69ZZZ123456780000");
                invoice.getAccountingSupplierParty().getParty().getPartyIdentification().add(creditor);
            }
            case "57" -> { /* Payment arrangements were agreed separately. */ }
        }
    }

    private static FinancialAccountType account(String iban) {
        var account = new FinancialAccountType();
        account.setID(new IDType());
        account.getID().setValue(iban);
        return account;
    }
}
