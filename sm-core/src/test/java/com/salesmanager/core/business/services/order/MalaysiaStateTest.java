package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.business.services.reference.zone.MalaysiaState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MalaysiaStateTest {
    @Test
    void foreignDeliveryDoesNotSupplyAFallbackForMissingDomesticStates() {
        var delivery = new Delivery();
        var country = new Country();
        delivery.setCountry(country);
        country.setIsoCode("SG");
        assertEquals("VRBL:MY:17", CountryProfileInvoice.malaysiaDeliveryState(delivery));
        country.setIsoCode("MY");
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.malaysiaDeliveryState(delivery));
    }

    @ParameterizedTest
    @CsvSource({"01,Johor", "02,Kedah", "03,Kelantan", "04,Melaka", "05,Negeri Sembilan", "06,Pahang",
            "07,Pulau Pinang", "08,Perak", "09,Perlis", "10,Selangor", "11,Terengganu", "12,Sabah",
            "13,Sarawak", "14,Kuala Lumpur", "15,Labuan", "16,Putrajaya"})
    void selectedZoneWinsOverOldTextAndRoundTripsThroughVrbl(String code, String name) {
        var zone = new Zone();
        zone.setCode("MY-" + code);
        assertEquals(zone.getCode(), MalaysiaState.find(name).zoneCode());
        var vrbl = CountryProfileInvoice.malaysiaState(zone, "Kuala Lumpur", "Kuala Lumpur");
        assertEquals("VRBL:MY:" + code, vrbl);
        assertEquals(name, CountryProfileInvoice.malaysiaStateName(vrbl));
    }

    @Test
    void resolvesSavedZoneOrTypedStateBeforeCity() {
        var zone = new Zone();
        zone.setCode("MY-01");
        assertEquals("VRBL:MY:01", CountryProfileInvoice.malaysiaState(zone, null, "Kuala Lumpur"));
        assertEquals("VRBL:MY:14", CountryProfileInvoice.malaysiaState(null, "Wilayah Persekutuan Kuala Lumpur", null));
        assertEquals("VRBL:MY:14", CountryProfileInvoice.malaysiaState(null, "Kuala Lumpur", null));
        assertEquals("VRBL:MY:14", CountryProfileInvoice.malaysiaState(null, null, "Kuala Lumpur"));
        assertEquals("VRBL:MY:10", CountryProfileInvoice.malaysiaState(null, "Selangor", "Shah Alam"));
    }

    @Test
    void qualifiesNumericStateExactlyOnce() {
        for (String value : new String[]{"14", "MY-14", "VRBL:MY:14"}) {
            assertEquals("VRBL:MY:14", CountryProfileInvoice.malaysiaState(null, value, null));
        }
    }

    @Test
    void doesNotInventAStateWhenUnknown() {
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.malaysiaState(null, null, "Example City"));
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.malaysiaState(null, "invalid", "Kuala Lumpur"));
    }
}
