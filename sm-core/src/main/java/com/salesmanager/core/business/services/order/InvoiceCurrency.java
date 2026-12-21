package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/** Convert invoice amounts without changing the storefront's payment or committed tax lines. */
record InvoiceCurrency(String code, BigDecimal rate) {
    static InvoiceCurrency converted(String code, BigDecimal amount, BigDecimal total) {
        if (total.signum() <= 0 || amount.signum() <= 0) throw new IllegalArgumentException("Invalid invoice conversion.");
        return new InvoiceCurrency(code, amount.divide(total, 16, RoundingMode.HALF_UP));
    }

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
        if (order.getInvoiceExchangeRate() != null && "EUR".equals(target)
                && "HR".equals(seller.getCountry().getIsoCode())) {
            return new InvoiceCurrency(target, order.getInvoiceExchangeRate());
        }
        var billing = order.getBilling();
        String region = billing.getZone() == null ? billing.getState() : billing.getZone().getCode();
        try {
            var converted = taxes.currencyConversion(storefront, seller.getCountry().getIsoCode(), region, total);
            if (converted != null && target.equals(converted.currency_code)
                    && converted.amount != null && converted.amount.signum() > 0) {
                return converted(target, converted.amount, total);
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

    record CroatianLine(BigDecimal sourceGross, BigDecimal net, int percent, BigDecimal vat) {}

    // Both the checkout quote and the submitted invoice round each converted net before VAT.
    CroatianLine croatianLine(LineItem line) {
        if (line.extendedPrice == null || line.extendedPrice.signum() < 0
                || line.getTaxes() == null || line.getTaxes().size() != 1) {
            throw new IllegalArgumentException("A Croatia invoice line requires a net amount and a single VAT rate.");
        }
        var tax = line.getTaxes().getFirst();
        var percent = BigDecimal.valueOf(tax.getNominalRate()).movePointRight(2).stripTrailingZeros();
        if (percent.scale() > 0 || !Set.of(5, 13, 25).contains(percent.intValue())) {
            throw new IllegalArgumentException("The Croatia checkout sandbox supports 5%, 13% and 25% VAT.");
        }
        var sourceNet = line.extendedPrice.setScale(2, RoundingMode.HALF_UP);
        var sourceVat = BigDecimal.valueOf(tax.getTaxAmount()).setScale(2, RoundingMode.HALF_UP);
        if (vat(sourceNet, percent).compareTo(sourceVat) != 0) {
            throw new IllegalArgumentException("A Croatia checkout line does not reconcile to the committed VAT.");
        }
        var net = amount(sourceNet);
        return new CroatianLine(sourceNet.add(sourceVat), net, percent.intValue(), vat(net, percent));
    }
}
