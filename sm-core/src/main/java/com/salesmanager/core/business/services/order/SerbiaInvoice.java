package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PeriodType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.DescriptionCodeType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.EndpointIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import org.apache.commons.lang3.StringUtils;

/** Vertex eFaktura commercial invoices for domestic Serbian companies. */
public final class SerbiaInvoice {
    public static final String ENDPOINT_SCHEME = "9948";
    public static final String SELLER_REGISTRATION = "rsSellerLegalRegistration";

    private SerbiaInvoice() {}

    public static boolean validVat(String value) {
        String vat = StringUtils.trimToEmpty(value);
        return vat.startsWith("RS") && validPib(vat.substring(2));
    }

    static boolean validPib(String value) {
        if (value == null || !value.matches("[0-9]{9}") || "000000000".equals(value)) return false;
        // ISO 7064 MOD 11,10, as specified for the Serbian PIB.
        int remainder = 10;
        for (int index = 0; index < 8; index++) {
            int digit = value.charAt(index) - '0';
            int sum = (remainder + digit) % 10;
            remainder = 2 * (sum == 0 ? 10 : sum) % 11;
        }
        return (11 - remainder) % 10 == value.charAt(8) - '0';
    }

    public static boolean validRegistration(String value) {
        return StringUtils.trimToEmpty(value).matches("[0-9]{8}");
    }

    public static boolean validBuyerEndpoint(String vat, String scheme, String endpoint) {
        return validVat(vat) && ENDPOINT_SCHEME.equals(scheme) && vat.trim().substring(2).equals(endpoint);
    }

    static void validateSeller(MerchantStore seller) {
        if (!validVat(seller.getVatNumber()) || seller.getCurrency() == null || !"RSD".equals(seller.getCurrency().getCode())
                || StringUtils.isAnyBlank(seller.getStorename(), seller.getStoreaddress(), seller.getStorecity(),
                        seller.getStorepostalcode())) {
            throw new IllegalArgumentException("Enter the Serbian seller's registered name, address, RS VAT ID and RSD currency.");
        }
    }

    static void validateBuyer(Billing buyer) {
        if (buyer.getBuyerType() != InvoiceBuyerType.BUSINESS
                || !"RS".equals(EInvoiceRouting.countryCode(buyer.getCountry()))
                || !validRegistration(buyer.getCompanyRegistrationNumber())
                || !validBuyerEndpoint(buyer.getVatNumber(), buyer.getPeppolScheme(), buyer.getPeppolEndpoint())
                || StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(), buyer.getPostalCode())) {
            throw new IllegalArgumentException("Enter the Serbian buyer's registered name, address, VAT ID, company registration and 9948 endpoint.");
        }
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Billing billing, String sellerRegistration) {
        if (!"RSD".equals(invoice.getDocumentCurrencyCode().getValue()) || !validRegistration(sellerRegistration)) {
            throw new IllegalArgumentException("Serbian checkout requires RSD and the seller's eight-digit company registration number.");
        }
        var seller = invoice.getAccountingSupplierParty().getParty();
        var buyer = invoice.getAccountingCustomerParty().getParty();
        String sellerVat = seller.getPartyTaxScheme().getFirst().getCompanyID().getValue();
        extension.getRoutingDetails().setSender(sellerVat);
        extension.getRoutingDetails().setReceiverDetails(null);
        extension.setProcessDetails(null);
        seller.setEndpointID(new EndpointIDType());
        seller.getEndpointID().setSchemeID(ENDPOINT_SCHEME);
        seller.getEndpointID().setValue(sellerVat.substring(2));
        seller.getPartyTaxScheme().getFirst().setRegistrationName(null);
        seller.getPartyLegalEntity().getFirst().getCompanyID().setValue(sellerRegistration.trim());
        buyer.getPartyTaxScheme().getFirst().getCompanyID().setValue(billing.getVatNumber().trim());
        buyer.getPartyLegalEntity().getFirst().getCompanyID().setValue(billing.getCompanyRegistrationNumber().trim());
        seller.getPostalAddress().setCountrySubentity(null);
        buyer.getPostalAddress().setCountrySubentity(null);
        invoice.getAccountingCustomerParty().setSupplierAssignedAccountID(null);

        var period = new PeriodType();
        var code = new DescriptionCodeType();
        code.setValue("3");
        period.getDescriptionCode().add(code);
        invoice.getInvoicePeriod().add(period);
        invoice.setBuyerReference(null);
        invoice.getDelivery().clear();
        invoice.getNote().clear();
        invoice.getPaymentMeans().clear();
        invoice.getPaymentTerms().clear();
        for (var line : invoice.getInvoiceLine()) {
            line.getTaxTotal().clear();
            line.getPrice().setUBLExtensions(null);
            line.setItemPriceExtension(null);
        }
    }
}
