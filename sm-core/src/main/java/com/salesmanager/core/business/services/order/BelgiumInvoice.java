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
    public static final String CUSTOMIZATION = "urn:vertexinc:vrbl:billing:1";
    public static final String PROFILE = "urn:vertexinc:vrbl:billing:1";
    public static final String SALES_INVOICE = "380";

    private BelgiumInvoice() {
    }

    static boolean handles(Order order) {
        var billing = order.getBilling();
        return billing != null && billing.getCountry() != null && "BE".equalsIgnoreCase(billing.getCountry().getIsoCode());
    }

    static boolean eligible(Order order, MerchantStore store, VtxTaxCalc tax, TaxConfiguration config) {
        if (config == null || !(config.isBelgiumInvoicePreview() || config.isPeppolCheckoutSandbox())
                || !"BE".equals(EInvoiceRouting.domesticCountry(order, store, tax))
                || !"EUR".equals(InvoiceCurrency.code(order, store))
                || !validSeller(config, store) || !GermanyInvoice.supportsTax(tax)) {
            return false;
        }
        var buyer = order.getBilling();
        if (StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(), buyer.getPostalCode())
                || !validEndpoint(buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) {
            return false;
        }
        return buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                ? StringUtils.isNotBlank(buyer.getBuyerReference()) && optionalVat(buyer.getVatNumber())
                : buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.verifiedBusiness(buyer)
                        && validVat(buyer.getVatNumber());
    }

    public static boolean validSeller(TaxConfiguration config, MerchantStore store) {
        return StringUtils.isNoneBlank(store.getStorename(), store.getStoreaddress(), store.getStorecity(),
                store.getStorepostalcode())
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
        if (!GermanyInvoice.validEndpoint(scheme, id)) return false;
        return switch (scheme.trim()) {
            case "0208" -> validEnterpriseNumber(id.trim());
            case "9925" -> validVat(id);
            case "0088" -> PeppolCheckoutInvoice.validGln(id.trim());
            default -> false;
        };
    }

    public static boolean optionalVat(String value) {
        return StringUtils.isBlank(value) || "N/A".equalsIgnoreCase(value.trim()) || validVat(value);
    }

    private static boolean validEnterpriseNumber(String id) {
        return id.matches("[01][0-9]{9}")
                && Integer.parseInt(id.substring(8)) == 97 - Integer.parseInt(id.substring(0, 8)) % 97;
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration config) {
        var seller = new PeppolOrderInvoice.Seller(PeppolOrderInvoice.compact(store.getVatNumber()), config.getBelgiumSellerPeppolScheme(),
                config.getBelgiumSellerPeppolEndpoint(), store.getVatNumber(), config.getBelgiumPayeeIban());
        String buyerReference = StringUtils.defaultIfBlank(StringUtils.trimToNull(order.getBilling().getBuyerReference()),
                order.getId().toString());
        PeppolOrderInvoice.apply(invoice, extension, order, store, RECEIVER, seller, buyerReference);
        invoice.getCustomizationID().setValue(CUSTOMIZATION);
        invoice.getProfileID().setValue(PROFILE);
        invoice.getInvoiceTypeCode().setValue(SALES_INVOICE);
        invoice.setUUID(null);
        var buyer = invoice.getAccountingCustomerParty().getParty();
        if (order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                && validVat(order.getBilling().getVatNumber()) && buyer.getPartyTaxScheme().isEmpty()) {
            buyer.getPartyTaxScheme().add(PeppolOrderInvoice.vatScheme(order.getBilling().getVatNumber()));
        }
        var supplier = invoice.getAccountingSupplierParty().getParty();
        if (StringUtils.isBlank(store.getStorephone())) supplier.getContact().setTelephone(null);
        if (StringUtils.isBlank(store.getStoreEmailAddress())) supplier.getContact().setElectronicMail(null);
        if (StringUtils.isAllBlank(store.getStorephone(), store.getStoreEmailAddress())) supplier.setContact(null);
    }
}
