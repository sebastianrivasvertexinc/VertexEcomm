package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.math.BigInteger;
import java.util.Locale;

public final class GermanyInvoice {
    public static final String B2B_RECEIVER = "GENERIC_PEPPOL_UBL_DE";
    public static final String B2G_RECEIVER = "GENERIC_PEPPOL_UBL_DE_XRECHNUNG_3p0p1";

    private GermanyInvoice() {
    }

    static boolean handles(Order order) {
        var billing = order.getBilling();
        return billing != null && billing.getCountry() != null && "DE".equalsIgnoreCase(billing.getCountry().getIsoCode());
    }

    static String receiver(Order order, MerchantStore store, VtxTaxCalc tax, TaxConfiguration config) {
        if (config == null || !(config.isGermanyInvoicePreview() || config.isPeppolCheckoutSandbox())
                || !"DE".equals(EInvoiceRouting.domesticCountry(order, store, tax))
                || !validSeller(config, store)) {
            return null;
        }
        var buyer = order.getBilling();
        if (!EInvoiceRouting.businessNamed(buyer)
                || !validEndpoint(buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) {
            return null;
        }
        if (buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY) {
            return validLeitwegId(buyer.getLeitwegId()) ? B2G_RECEIVER : null;
        }
        return buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && EInvoiceRouting.verifiedBusiness(buyer)
                ? B2B_RECEIVER : null;
    }

    static boolean supportsTax(VtxTaxCalc tax) {
        return tax != null && tax.data != null && !tax.data.getlineItems().isEmpty()
                && tax.data.getlineItems().stream().allMatch(line -> line.getTaxes() != null
                        && line.getTaxes().size() == 1 && line.getTaxes().getFirst().getNominalRate() > 0);
    }

    public static boolean validSeller(TaxConfiguration config, MerchantStore store) {
        return StringUtils.isNoneBlank(config.getGermanyInvoiceSender(), store.getStorename(), store.getStoreaddress(),
                store.getStorecity(), store.getStorepostalcode(), store.getStorephone(), store.getStoreEmailAddress())
                && germanVat(sellerVat(config, store))
                && validEndpoint(config.getGermanySellerPeppolScheme(), config.getGermanySellerPeppolEndpoint())
                && validIban(config.getGermanyPayeeIban());
    }

    public static boolean germanVat(String value) {
        return compact(value).matches("DE[0-9]{9}");
    }

    public static String sellerVat(TaxConfiguration configuration, MerchantStore store) {
        if (StringUtils.isBlank(store.getVatNumber()) && configuration != null
                && StringUtils.isNotBlank(configuration.getGermanySellerVat())) {
            return configuration.getGermanySellerVat().trim();
        }
        return HardcodedValueFetcher.sellerVat(store);
    }

    public static boolean validEndpoint(String scheme, String id) {
        String endpoint = StringUtils.trimToEmpty(id);
        return StringUtils.trimToEmpty(scheme).matches("[0-9]{4}")
                && endpoint.length() <= 100 && endpoint.matches("[^\\s:]+");
    }

    public static boolean validLeitwegId(String value) {
        String id = StringUtils.trimToEmpty(value).toUpperCase(Locale.ROOT);
        if (!id.matches("[0-9]{2,12}(?:-[A-Z0-9]{1,30})?-[0-9]{2}")) {
            return false;
        }
        String digits = id.replace("-", "");
        int checkIndex = digits.length() - 2;
        return Integer.parseInt(digits.substring(checkIndex))
                == 98 - modulo97(digits.substring(0, checkIndex) + "00");
    }

    public static boolean validIban(String value) {
        String iban = compact(value);
        return iban.matches("DE[0-9]{20}") && validIbanChecksum(iban);
    }

    static boolean validIbanChecksum(String value) {
        String iban = compact(value);
        return iban.length() >= 4 && modulo97(iban.substring(4) + iban.substring(0, 4)) == 1;
    }

    private static int modulo97(String value) {
        StringBuilder digits = new StringBuilder();
        for (char character : value.toCharArray()) {
            if (character >= 'A') {
                digits.append(character - 'A' + 10);
            } else {
                digits.append(character);
            }
        }
        return new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).intValue();
    }

    private static String compact(String value) {
        return StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT);
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration config, String receiver) {
        var seller = new PeppolOrderInvoice.Seller(config.getGermanyInvoiceSender(), config.getGermanySellerPeppolScheme(),
                config.getGermanySellerPeppolEndpoint(), sellerVat(config, store), config.getGermanyPayeeIban());
        String buyerReference = B2G_RECEIVER.equals(receiver)
                ? order.getBilling().getLeitwegId().trim().toUpperCase(Locale.ROOT) : order.getId().toString();
        PeppolOrderInvoice.apply(invoice, extension, order, store, receiver, seller, buyerReference);
    }
}
