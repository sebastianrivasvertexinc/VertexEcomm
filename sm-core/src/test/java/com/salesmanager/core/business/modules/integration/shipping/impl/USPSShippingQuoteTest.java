package com.salesmanager.core.business.modules.integration.shipping.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class USPSShippingQuoteTest {

    @Test
    void domesticRateZipKeepsTheLeadingZeroAndOmitsTheExtension() {
        assertEquals("02108", USPSShippingQuote.rateZipCode("02108-1234"));
        assertEquals("02108", USPSShippingQuote.rateZipCode("02108 1234"));
        assertEquals("02108", USPSShippingQuote.rateZipCode("021081234"));
        assertEquals("02108", USPSShippingQuote.rateZipCode("02108"));
    }
}
