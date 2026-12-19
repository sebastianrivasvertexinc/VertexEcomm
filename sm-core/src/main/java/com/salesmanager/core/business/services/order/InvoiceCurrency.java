package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Convert invoice amounts without changing the storefront's payment or committed tax lines. */
record InvoiceCurrency(String code, BigDecimal rate) {
    static String code(Order order, MerchantStore seller) {
        if (seller.getCurrency() != null) return seller.getCurrency().getCode();
        return !routed(order, seller) && order.getCurrency() != null ? order.getCurrency().getCode() : null;
    }

    static boolean routed(Order order, MerchantStore seller) {
        MerchantStore storefront = order.getMerchant();
        return storefront != null && seller != storefront
                && (seller.getId() == null || !seller.getId().equals(storefront.getId()));
    }

    static InvoiceCurrency resolve(Order order, MerchantStore seller, TaxServiceVtx taxes) {
        String target = code(order, seller);
        if (target == null || order.getCurrency() == null) {
            throw new IllegalArgumentException("Missing checkout or seller currency.");
        }
        String source = order.getCurrency().getCode();
        if (target.equals(source)) return new InvoiceCurrency(target, BigDecimal.ONE);

        MerchantStore storefront = order.getMerchant();
        BigDecimal total = order.getTotal();
        if (storefront == null || storefront.getCurrency() == null || !storefront.getCurrency().getCode().equals(source)
                || total == null || total.signum() <= 0 || seller.getCountry() == null) {
            throw new IllegalArgumentException("Missing or inconsistent source data for invoice conversion.");
        }
        var billing = order.getBilling();
        String region = billing.getZone() == null ? billing.getState() : billing.getZone().getCode();
        try {
            var converted = taxes.currencyConversion(storefront, seller.getCountry().getIsoCode(), region, total);
            if (converted != null && target.equals(converted.currency_code)
                    && converted.amount != null && converted.amount.signum() > 0) {
                return new InvoiceCurrency(target, converted.amount.divide(total, 16, RoundingMode.HALF_UP));
            }
        } catch (ServiceException | RuntimeException e) {
            throw new IllegalArgumentException("Invoice conversion failed for " + source + " to " + target, e);
        }
        throw new IllegalArgumentException("No matching invoice conversion for " + source + " to " + target);
    }

    BigDecimal amount(BigDecimal value) {
        return value.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    BigDecimal vat(BigDecimal convertedNet, BigDecimal percent) {
        return convertedNet.multiply(percent).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
    }
}
