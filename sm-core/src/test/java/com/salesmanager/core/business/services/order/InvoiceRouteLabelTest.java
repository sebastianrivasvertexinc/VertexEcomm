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
    @Test
    void frenchPublicOrdersUseTheChorusProLabelAndKeepTheVertexB2gReceiver() {
        assertEquals("France B2B Flux 2", EInvoiceRouting.routeLabel(checkout("FR", false)));
        var order = checkout("FR", true);
        assertEquals("France B2G Chorus Pro", EInvoiceRouting.routeLabel(order));
        var receipt = new SandboxInvoiceReference(Route.FRANCE_B2G, UUID.randomUUID(), true);
        order.setEInvoiceId(receipt.storedValue());
        order.setBilling(null);
        assertEquals("France B2G Chorus Pro", EInvoiceRouting.routeLabel(order));
        assertEquals("GENERIC_PPF_B2G_COMPLIANCE_FR_1p0", Route.FRANCE_B2G.receiver());
    }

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
        assertEquals(route.historicalOnly() ? null : route.label(), EInvoiceRouting.routeLabel(order));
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
        assertEquals("Mexico B2G CFDI", EInvoiceRouting.routeLabel(checkout("MX", true)));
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
