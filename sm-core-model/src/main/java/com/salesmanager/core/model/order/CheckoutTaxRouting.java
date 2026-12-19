package com.salesmanager.core.model.order;

import java.io.Serializable;
import java.util.List;

/** Address metadata from the quote request and situs values from the O Series response. */
public record CheckoutTaxRouting(Location administrativeOrigin, Location physicalOrigin,
        Location administrativeDestination, Location destination, boolean alternativeAddresses,
        List<String> situs) implements Serializable {
    public record Location(String source, String storeName, String storeCode, String region,
            String country, String street, String city, String postalCode) implements Serializable {
    }

    public CheckoutTaxRouting withSitus(List<String> values) {
        return new CheckoutTaxRouting(administrativeOrigin, physicalOrigin, administrativeDestination,
                destination, alternativeAddresses, List.copyOf(values));
    }
}
