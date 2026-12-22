package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.country.Country;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceRouteLabelTest {
    @ParameterizedTest
    @EnumSource(Route.class)
    void labelsBothPreSubmissionAndRecordedRoutes(Route route) {
        String countryName = switch (route.country()) {
            case "GB" -> "UK";
            case "AE" -> "UAE";
            default -> new Locale.Builder().setRegion(route.country()).build().getDisplayCountry(Locale.ENGLISH);
        };
        assertTrue(route.label().startsWith(countryName + (route.authority() ? " B2G " : " B2B ")), route.label());
        var order = checkout(route.country(), route.authority());
        assertEquals(route == Route.NETHERLANDS_B2B ? null : route.label(), EInvoiceRouting.routeLabel(order));
        var reference = new SandboxInvoiceReference(route, UUID.randomUUID());
        order.setEInvoiceId(reference.storedValue());
        order.setBilling(null);
        assertEquals(reference, SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals(route.label(), EInvoiceRouting.routeLabel(order));
    }

    @Test
    void doesNotGuessForMismatchedCountriesOrUnsupportedBuyerTypes() {
        var order = checkout("MY", false);
        assertEquals("Malaysia B2B MyInvois", EInvoiceRouting.routeLabel(order));
        order.setInvoiceMerchant(null);
        assertNull(EInvoiceRouting.routeLabel(order));
        assertNull(EInvoiceRouting.routeLabel(checkout("NO", false)));
        assertNull(EInvoiceRouting.routeLabel(checkout("MX", true)));
    }

    private static Order checkout(String code, boolean government) {
        var order = new Order();
        var storefront = new MerchantStore();
        storefront.setCode("DEFAULT");
        order.setMerchant(storefront);
        var seller = new MerchantStore();
        var country = new Country();
        country.setIsoCode(code);
        seller.setCountry(country);
        order.setInvoiceMerchant(seller);
        var buyer = new Billing();
        buyer.setCompany("Test buyer");
        buyer.setCountry(country);
        buyer.setBuyerType(government ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS);
        order.setBilling(buyer);
        return order;
    }
}
