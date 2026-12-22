package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceMessageReferenceTest {
    @Test
    void sampleLinkingAcceptsOldIdsAndChecksTheNewWorkflow() {
        String sample = InvoiceMessageReference.sample(Route.BELGIUM_B2G);
        assertTrue(InvoiceMessageReference.matchesSample(Route.BELGIUM_B2G, sample));
        assertFalse(InvoiceMessageReference.matchesSample(Route.BELGIUM_B2B, sample));
        assertFalse(InvoiceMessageReference.matchesSample(Route.GERMANY_B2G, sample));
        assertTrue(InvoiceMessageReference.matchesSample(Route.BELGIUM_B2G, "BE-BE_TEST-123"));
        String checkout = InvoiceMessageReference.checkout("BE", InvoiceBuyerType.PUBLIC_AUTHORITY, 123);
        assertFalse(InvoiceMessageReference.matchesSample(Route.BELGIUM_B2G, checkout));
    }

    @Test
    void checkoutUsesAllNineCharactersWithoutWrapping() {
        long max = Long.parseLong("zzzzzzzzz", 36);
        assertEquals("DE-B2B-zzzzzz-zzz", InvoiceMessageReference.checkout("de", InvoiceBuyerType.BUSINESS, max));
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceMessageReference.checkout("DE", InvoiceBuyerType.BUSINESS, max + 1));
    }
}
