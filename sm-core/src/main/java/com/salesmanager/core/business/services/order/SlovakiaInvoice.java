package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.nio.file.Path;

public final class SlovakiaInvoice {
    static final Path PREVIEW_DIRECTORY = Path.of("slovakia-invoice-preview");
    public static final String RECEIVER = "GENERIC_PEPPOL_UBL_SK_1p0";
    public static final String CUSTOMIZATION = "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0";
    public static final String PROFILE = "urn:vertexinc:vrbl:billing:1";
    public static final String DIC_SCHEME = "0245";

    private SlovakiaInvoice() {
    }

    static boolean handles(Order order, MerchantStore store, TaxConfiguration configuration) {
        var billing = order.getBilling();
        return configuration != null && (configuration.isSlovakiaInvoicePreview() || configuration.isPeppolCheckoutSandbox())
                && store.getCountry() != null && "SK".equalsIgnoreCase(store.getCountry().getIsoCode())
                && billing != null && billing.getCountry() != null && "SK".equalsIgnoreCase(billing.getCountry().getIsoCode());
    }

    static boolean eligible(Order order, MerchantStore store, VtxTaxCalc tax, TaxConfiguration configuration) {
        if (configuration == null || !(configuration.isSlovakiaInvoicePreview() || configuration.isPeppolCheckoutSandbox())
                || !"SK".equals(EInvoiceRouting.domesticCountry(order, store, tax))
                || order.getCurrency() == null || !"EUR".equals(InvoiceCurrency.code(order, store))
                || !validSeller(configuration, store) || !GermanyInvoice.supportsTax(tax)) {
            return false;
        }
        var buyer = order.getBilling();
        boolean authority = buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY;
        return (authority || buyer.getBuyerType() == InvoiceBuyerType.BUSINESS)
                && (!authority || StringUtils.isNotBlank(buyer.getBuyerReference()))
                && StringUtils.isNoneBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(), buyer.getPostalCode())
                && validDic(buyer.getPeppolEndpoint()) && DIC_SCHEME.equals(buyer.getPeppolScheme())
                && (StringUtils.isBlank(buyer.getVatNumber())
                        || (validVat(buyer.getVatNumber()) && (authority || EInvoiceRouting.verifiedBusiness(buyer))));
    }

    static Route route(Order order) {
        return order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY ? Route.SLOVAKIA_B2G : Route.SLOVAKIA_B2B;
    }

    public static boolean validSeller(TaxConfiguration configuration, MerchantStore store) {
        return validSeller(configuration, store, store.getVatNumber(), configuration.getSlovakiaSellerDic());
    }

    public static boolean validSeller(TaxConfiguration configuration, MerchantStore store, String vat, String dic) {
        String iban = PeppolOrderInvoice.compact(configuration.getSlovakiaPayeeIban());
        return StringUtils.isNoneBlank(configuration.getSlovakiaInvoiceSender(), store.getStorename(),
                store.getStoreaddress(), store.getStorecity(), store.getStorepostalcode(),
                store.getStorephone(), store.getStoreEmailAddress())
                && validVat(vat) && validDic(dic)
                && iban.matches("SK[0-9]{22}") && GermanyInvoice.validIbanChecksum(iban);
    }

    public static boolean validDic(String value) {
        String dic = PeppolOrderInvoice.compact(value);
        return dic.matches("[1-7][0-9]{9}") && Long.parseLong(dic) % 11 == 0;
    }

    public static boolean validVat(String value) {
        return PeppolOrderInvoice.compact(value).matches("SK[0-9]{10}");
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration configuration) {
        var seller = new PeppolOrderInvoice.Seller(configuration.getSlovakiaInvoiceSender(), DIC_SCHEME,
                PeppolOrderInvoice.compact(configuration.getSlovakiaSellerDic()), store.getVatNumber(),
                configuration.getSlovakiaPayeeIban());
        var buyer = order.getBilling();
        boolean authority = route(order).authority();
        String reference = authority ? buyer.getBuyerReference().strip() : order.getId().toString();
        PeppolOrderInvoice.apply(invoice, extension, order, store, RECEIVER, seller, reference);
        var buyerTaxSchemes = invoice.getAccountingCustomerParty().getParty().getPartyTaxScheme();
        if (authority && validVat(buyer.getVatNumber()) && buyerTaxSchemes.isEmpty()) {
            buyerTaxSchemes.add(PeppolOrderInvoice.vatScheme(buyer.getVatNumber()));
        }
        invoice.getCustomizationID().setValue(CUSTOMIZATION);
        invoice.getProfileID().setValue(PROFILE);
    }
}
