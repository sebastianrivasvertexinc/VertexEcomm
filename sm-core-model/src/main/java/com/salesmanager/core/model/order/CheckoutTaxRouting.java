package com.salesmanager.core.model.order;

import java.io.Serializable;
import java.util.List;

/** Resolved O Series request fields and sourcing locations returned for this transaction. */
public record CheckoutTaxRouting(String taxpayerCode, String taxpayerName,
        Location administrativeOrigin, Location physicalOrigin,
        Location administrativeDestination, Location destination, boolean alternativeAddresses,
        List<String> situs, Boolean businessIndicator) implements Serializable {
    public record Location(String source, String storeName, String storeCode, String region,
            String country, String street, String city, String postalCode) implements Serializable {
        public String display() {
            String label = storeName == null ? source : storeName + " (" + storeCode + ")";
            return java.util.stream.Stream.of(label, street, city, region, postalCode, country)
                    .filter(value -> value != null && !value.isBlank())
                    .collect(java.util.stream.Collectors.joining(", "));
        }
    }

    public CheckoutTaxRouting withTaxResult(boolean business, List<String> values) {
        return new CheckoutTaxRouting(taxpayerCode, taxpayerName, administrativeOrigin, physicalOrigin, administrativeDestination,
                destination, alternativeAddresses, List.copyOf(values), business);
    }
}
