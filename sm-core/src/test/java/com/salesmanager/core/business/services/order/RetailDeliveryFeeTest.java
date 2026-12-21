package com.salesmanager.core.business.services.order;

import com.google.gson.Gson;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.order.ordertotal.OrderTotalService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.OrderTotalVariation;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.shipping.ShippingSummary;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RetailDeliveryFeeTest {
    @Test
    void showsPhiladelphiaBeverageFeePerSkuWithoutChangingTaxOrGrandTotal() throws Exception {
        var result = quote("1.25", null, """
                {"data":{"lineItems":[{"product":{"value":"CB100","productClass":"Coca-Cola 16oz"},
                  "totalTax":0.36,"taxes":[
                    {"calculatedTax":0.09,"nominalRate":0.06,"taxStructure":"SINGLE_RATE",
                     "imposition":{"value":"Sales and Use Tax"}},
                    {"calculatedTax":0.03,"nominalRate":0.02,"taxStructure":"SINGLE_RATE",
                     "imposition":{"value":"Local Sales and Use Tax"}},
                    {"calculatedTax":0.24,"nominalRate":0.192,"taxStructure":"QUANTITY",
                     "imposition":{"value":"Sugar-Sweetened Beverage Tax"},
                     "jurisdiction":{"jurisdictionType":"CITY","value":"PHILADELPHIA"}}
                  ]}]}}
                """);
        var rows = result.getTotals();
        assertEquals(List.of("Coca-Cola 16oz(CB100) - TOTAL ITEM TAX", "Sales and Use Tax (6.00%)",
                        "Local Sales and Use Tax (2.00%)", "Sugar-Sweetened Beverage Fee in the CITY of PHILADELPHIA",
                        "TAX", "order.total.total"),
                rows.stream().skip(1).map(OrderTotal::getOrderTotalCode).toList());
        assertMoney("0.24", rows.get(4).getValue());
        assertMoney("0.36", rows.get(1).getValue());
        assertMoney("0.36", result.getTaxTotal());
        assertMoney("1.61", result.getTotal());
    }

    @Test
    void handlesOlderBeverageLabelsAndPreservesGenuinePercentageTaxes() throws Exception {
        var result = quote("1.00", """
                {"calculatedTax":0.38,"nominalRate":0.006563,"imposition":{"value":"Sugar Tax"}},
                {"calculatedTax":0.12,"taxStructure":"QUANTITY","imposition":{"value":"Beverage Tax"}},
                {"calculatedTax":0.50,"taxStructure":"SINGLE_RATE","nominalRate":0.05,"imposition":{"value":"Beverage Tax"}}
                """);
        assertEquals(List.of("Sugar Fee", "Beverage Fee", "Beverage Tax (5.00%)"),
                result.getTotals().stream().skip(2).limit(3).map(OrderTotal::getOrderTotalCode).toList());
    }

    @Test
    void combinesColoradoComponentsAfterTaxWithoutChangingTheGrandTotal() throws Exception {
        OrderTotalSummary result = quote("8.31", """
                {"calculatedTax":8,"imposition":{"value":"Sales Tax on Retail Delivery Fee"}},
                {"calculatedTax":0.0792,"imposition":{"value":"Community Access Retail Delivery Fee"}},
                {"calculatedTax":0.2308,"imposition":{"value":"Colorado Retail Delivery Fee"}}
                """);

        assertOrderSummary(result, "8.00", "order.total.retailDeliveryFee", "0.31", "108.31");
    }

    @Test
    void usesMinnesotasFeeLabelFromTheReturnedImposition() throws Exception {
        OrderTotalSummary result = quote("8.50", """
                {"calculatedTax":8,"imposition":{"value":"Sales Tax"}},
                {"calculatedTax":0.50,"impositionType":{"value":"Retail Delivery Fee"},"jurisdiction":{"value":"Minnesota"}}
                """);

        assertOrderSummary(result, "8.00", "order.total.roadImprovementAndFoodDeliveryFee", "0.50", "108.50");
    }

    @Test
    void leavesInformationalAndZeroFeesOutOfTheCustomerSummary() throws Exception {
        OrderTotalSummary result = quote("8.00", """
                {"calculatedTax":8,"imposition":{"value":"Sales Tax"}},
                {"calculatedTax":0.50,"impositionType":{"value":"Road Improvement and Food Delivery Fee","informationOnly":true}},
                {"calculatedTax":0,"imposition":{"value":"Retail Delivery Fee"}}
                """);

        assertMoney("8.00", result.getTaxTotal());
        assertMoney("108.00", result.getTotal());
        assertEquals(List.of("TAX", "order.total.total"), result.getTotals().stream().skip(result.getTotals().size() - 2)
                .map(OrderTotal::getOrderTotalCode).toList());
    }

    private static void assertOrderSummary(OrderTotalSummary result, String tax, String feeCode, String fee, String total) {
        assertMoney(tax, result.getTaxTotal());
        assertMoney(total, result.getTotal());
        List<OrderTotal> rows = result.getTotals();
        List<OrderTotal> lastRows = rows.subList(rows.size() - 3, rows.size());
        assertEquals(List.of("TAX", feeCode, "order.total.total"), lastRows.stream().map(OrderTotal::getOrderTotalCode).toList());
        assertMoney(tax, lastRows.get(0).getValue());
        assertMoney(fee, lastRows.get(1).getValue());
        assertMoney(total, lastRows.get(2).getValue());
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "Expected " + expected + " but got " + actual);
    }

    private static OrderTotalSummary quote(String totalTax, String taxes) throws Exception {
        return quote("100.00", null, """
                {"data":{"lineItems":[{"product":{"value":"SHIPPING","productClass":"SHIPPING"},
                    "totalTax":%s,"taxes":[%s]}]}}
                """.formatted(totalTax, taxes));
    }

    @Test
    void malaysiaPriceAlreadyIncludesTax() throws Exception {
        var result = quote("1.25", null, """
                {"data":{"lineItems":[{"product":{"value":"CB100"},"unitPrice":1.25,
                    "taxIncludedIndicator":true,"extendedPrice":1.14,"totalTax":0.11}]}}
                """);
        assertMoney("1.14", result.getSubTotal());
        assertMoney("1.14", result.getTotals().getFirst().getValue());
        assertMoney("0.11", result.getTaxTotal());
        assertMoney("1.25", result.getTotal());
    }

    @Test
    void exclusiveProductAndInclusiveShippingKeepGrossShippingForCommit() throws Exception {
        var result = quote("10.00", "2.20", """
                {"data":{"lineItems":[{"product":{"value":"SKU"},"totalTax":1},
                    {"product":{"value":"SHIPPING","productClass":"SHIPPING"},"taxIncludedIndicator":true,
                     "extendedPrice":2.00,"totalTax":0.20}]}}
                """);
        assertMoney("10.00", result.getSubTotal());
        assertMoney("2.00", result.getTotals().get(1).getValue());
        assertMoney("2.20", result.getGrossShipping());
        assertMoney("1.20", result.getTaxTotal());
        assertMoney("13.20", result.getTotal());
    }

    private static OrderTotalSummary quote(String price, String shipping, String response) throws Exception {
        var taxResponse = new Gson().fromJson(response, VtxTaxCalc.class);
        var country = new Country();
        country.setIsoCode("US");
        var billing = new Billing();
        billing.setCountry(country);
        var customer = new Customer();
        customer.setBilling(billing);
        var store = new MerchantStore();
        var language = new Language();
        var item = new ShoppingCartItem();
        item.setQuantity(1);
        item.setItemPrice(new BigDecimal(price));
        var order = new OrderSummary();
        order.setProducts(List.of(item));
        if (shipping != null) {
            var delivery = new ShippingSummary();
            delivery.setShipping(new BigDecimal(shipping));
            order.setShippingSummary(delivery);
        }

        var taxService = mock(TaxServiceVtx.class);
        when(taxService.calculateTax(order, customer, store, language)).thenReturn(taxResponse);
        var variations = mock(OrderTotalService.class);
        when(variations.findOrderTotalVariation(order, customer, store, language)).thenReturn(mock(OrderTotalVariation.class));
        var service = new OrderServiceImpl(mock(OrderRepository.class), null);
        ReflectionTestUtils.setField(service, "taxService", taxService);
        ReflectionTestUtils.setField(service, "shippingService", mock(ShippingService.class));
        ReflectionTestUtils.setField(service, "orderTotalService", variations);
        return service.caculateOrderTotal(order, customer, store, language);
    }
}
