package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

public final class BelgiumInvoice {
    public static final String RECEIVER = "GENERIC_PEPPOL_UBL_BE_1p0p0";

    private BelgiumInvoice() {
    }

    static boolean handles(Order order) {
        var billing = order.getBilling();
        return billing != null && billing.getCountry() != null && "BE".equalsIgnoreCase(billing.getCountry().getIsoCode());
    }

    static boolean eligible(Order order, MerchantStore store, VtxTaxCalc tax, TaxConfiguration config) {
        if (config == null || !(config.isBelgiumInvoicePreview() || config.isPeppolCheckoutSandbox())
                || !"BE".equals(EInvoiceRouting.domesticCountry(order, store, tax))
                || !validSeller(config, store) || !GermanyInvoice.supportsTax(tax)) {
            return false;
        }
        var buyer = order.getBilling();
        if (!EInvoiceRouting.businessNamed(buyer) || !validEndpoint(buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) {
            return false;
        }
        return buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                ? StringUtils.isNotBlank(buyer.getBuyerReference())
                : buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.verifiedBusiness(buyer)
                        && validVat(buyer.getVatNumber());
    }

    public static boolean validSeller(TaxConfiguration config, MerchantStore store) {
        return StringUtils.isNoneBlank(config.getBelgiumInvoiceSender(), store.getStorename(), store.getStoreaddress(),
                store.getStorecity(), store.getStorepostalcode(), store.getStorephone(), store.getStoreEmailAddress())
                && validVat(store.getVatNumber())
                && validEndpoint(config.getBelgiumSellerPeppolScheme(), config.getBelgiumSellerPeppolEndpoint())
                && PeppolOrderInvoice.compact(config.getBelgiumPayeeIban()).matches("BE[0-9]{14}")
                && GermanyInvoice.validIbanChecksum(config.getBelgiumPayeeIban());
    }

    public static boolean validVat(String vatNumber) {
        String vat = PeppolOrderInvoice.compact(vatNumber);
        return vat.startsWith("BE") && validEnterpriseNumber(vat.substring(2));
    }

    public static boolean validEndpoint(String scheme, String id) {
        return GermanyInvoice.validEndpoint(scheme, id)
                && (!"0208".equals(scheme.trim()) || validEnterpriseNumber(id.trim()));
    }

    private static boolean validEnterpriseNumber(String id) {
        return id.matches("[01][0-9]{9}")
                && Integer.parseInt(id.substring(8)) == 97 - Integer.parseInt(id.substring(0, 8)) % 97;
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration config) {
        var seller = new PeppolOrderInvoice.Seller(config.getBelgiumInvoiceSender(), config.getBelgiumSellerPeppolScheme(),
                config.getBelgiumSellerPeppolEndpoint(), store.getVatNumber(), config.getBelgiumPayeeIban());
        String buyerReference = StringUtils.defaultIfBlank(StringUtils.trimToNull(order.getBilling().getBuyerReference()),
                order.getId().toString());
        PeppolOrderInvoice.apply(invoice, extension, order, store, RECEIVER, seller, buyerReference);
    }
}
