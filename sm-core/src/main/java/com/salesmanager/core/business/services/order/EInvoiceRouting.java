package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

final class EInvoiceRouting {
    private EInvoiceRouting() {
    }

    static boolean businessNamed(Billing billing) {
        return billing != null && StringUtils.isNotBlank(billing.getCompany());
    }

    static boolean verifiedBusiness(Billing billing) {
        return businessNamed(billing) && StringUtils.isNotBlank(billing.getVatNumber())
                && "true".equals(billing.getIsVatValid());
    }

    static boolean domesticFranceBusiness(Order order, String invoiceCountry) {
        return "FR".equals(invoiceCountry) && verifiedBusiness(order.getBilling());
    }

    static boolean franceB2bPreview(Order order, String invoiceCountry, TaxConfiguration configuration) {
        return domesticFranceBusiness(order, invoiceCountry)
                && configuration != null && configuration.isFranceB2bPreview();
    }

    static String configuredCountry(Order order, MerchantStore store, VtxTaxCalc calculation) {
        Billing billing = order.getBilling();
        String billTo = countryCode(billing == null ? null : billing.getCountry());
        if (!businessNamed(billing)) {
            return billTo;
        }
        return verifiedBusiness(billing) ? domesticCountry(order, store, calculation) : null;
    }

    static String domesticCountry(Order order, MerchantStore store, VtxTaxCalc calculation) {
        Billing billing = order.getBilling();
        String billTo = countryCode(billing == null ? null : billing.getCountry());
        if (billTo == null || !billTo.equals(countryCode(store.getCountry()))) {
            return null;
        }
        var delivery = order.getDelivery();
        String shipTo = countryCode(delivery == null ? null : delivery.getCountry());
        if (differentCountry(billTo, shipTo) || (calculation != null
                && (differentCountry(billTo, calculation.destinationCountry)
                        || differentCountry(billTo, calculation.physicalOriginCountry)))) {
            return null;
        }
        return billTo;
    }

    private static boolean differentCountry(String expected, String actual) {
        return StringUtils.isNotBlank(actual) && !expected.equalsIgnoreCase(actual);
    }

    private static String countryCode(Country country) {
        String code = country == null ? null : StringUtils.trimToNull(country.getIsoCode());
        return code == null ? null : code.toUpperCase(Locale.ROOT);
    }
}
