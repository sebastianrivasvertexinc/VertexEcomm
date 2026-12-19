package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.tax.vertex.Customer;
import com.salesmanager.core.business.services.tax.vertex.Destination;
import com.salesmanager.core.business.services.tax.vertex.PhysicalOrigin;
import com.salesmanager.core.business.services.tax.vertex.Seller;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.CheckoutTaxRouting;
import com.salesmanager.core.model.order.CheckoutTaxRouting.Location;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration.AddressSource;
import com.salesmanager.core.model.tax.TaxConfiguration.ShippingPreset;
import org.apache.commons.lang3.StringUtils;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class OseriesAddressRouting {
    private static final String PICKUP = "PICKUP";

    private OseriesAddressRouting() {
    }

    record Resolution(CheckoutTaxRouting routing, MerchantStore invoiceSeller) {}

    // Before a shipping address is available only fixed store sources can be resolved.
    static MerchantStore checkoutSeller(TaxConfiguration config, MerchantStore storefront, MerchantStoreService stores)
            throws ServiceException {
        if (config == null) return storefront;
        String origin = source(config.getPhysicalOriginSource(),
                config.getShippingPreset() == ShippingPreset.LOCAL ? AddressSource.LOCAL : AddressSource.HQ);
        String code = AddressSource.HQ.equals(origin) ? MerchantStore.DEFAULT_STORE : AddressSource.storeCode(origin);
        if (code == null || code.equals(storefront.getCode())) return storefront;
        MerchantStore seller = stores.getByCode(code);
        if (seller == null) throw new ServiceException("Unavailable physical origin store: " + code);
        return seller;
    }

    static Resolution apply(TaxConfiguration config, MerchantStore store, MerchantStoreService stores, Billing billing,
                      Delivery delivery, boolean storePickup, Seller seller, Customer customer) throws ServiceException {
        Destination billTo = address(billing.getCountry(), billing.getZone(), billing.getState(), billing.getCity(),
                billing.getPostalCode(), billing.getAddress());
        Destination storefront = address(store);
        boolean hasShippingAddress = !storePickup && delivery != null && countryCode(delivery.getCountry()) != null;
        Destination shipTo = storePickup ? storefront : hasShippingAddress
                ? address(delivery.getCountry(), delivery.getZone(), delivery.getState(), delivery.getCity(),
                        delivery.getPostalCode(), delivery.getAddress()) : billTo;

        boolean shipsLocally = config.getShippingPreset() == ShippingPreset.LOCAL;
        String presetOrigin = shipsLocally ? AddressSource.LOCAL : AddressSource.HQ;
        String administrativeOrigin = source(config.getAdministrativeOriginSource(), presetOrigin);
        String physicalOrigin = source(config.getPhysicalOriginSource(), presetOrigin);
        String administrativeDestination = source(config.getAdministrativeDestinationSource(), AddressSource.LOCAL);
        String destination = storePickup ? PICKUP : source(config.getDestinationSource(), AddressSource.SHIPPING);
        List<String> required = List.of(administrativeOrigin, physicalOrigin, destination);
        if (required.contains(AddressSource.NONE)) {
            throw new ServiceException("O Series requires an address source for both origins and the destination.");
        }

        Map<String, Destination> addresses = new HashMap<>();
        Map<String, MerchantStore> storeSources = new HashMap<>();
        addresses.put(AddressSource.SELLER, storefront);
        storeSources.put(AddressSource.SELLER, store);
        addresses.put(AddressSource.BILLING, billTo);
        addresses.put(AddressSource.SHIPPING, shipTo);
        if (storePickup) {
            // A physical origin sourced from Shipping uses the storefront for pickup.
            storeSources.put(AddressSource.SHIPPING, store);
        }
        if (required.contains(AddressSource.HQ) || AddressSource.HQ.equals(administrativeDestination)) {
            MerchantStore headquarters = stores.getByCode(MerchantStore.DEFAULT_STORE);
            if (headquarters == null) {
                throw new ServiceException("O Series requires the default headquarters store (DEFAULT).");
            }
            addresses.put(AddressSource.HQ, address(headquarters));
            storeSources.put(AddressSource.HQ, headquarters);
        }
        if (required.contains(AddressSource.LOCAL) || AddressSource.LOCAL.equals(administrativeDestination)) {
            MerchantStore local = localStore(stores, store, shipTo.country);
            if (local != null) {
                addresses.put(AddressSource.LOCAL, address(local));
                storeSources.put(AddressSource.LOCAL, local);
            }
        }
        var sources = new HashSet<>(required);
        sources.add(administrativeDestination);
        for (String source : sources) {
            String code = AddressSource.storeCode(source);
            if (code != null) {
                MerchantStore selectedStore = stores.getByCode(code);
                if (selectedStore == null) {
                    throw new ServiceException("The O Series address map refers to a store that no longer exists: " + code);
                }
                addresses.put(source, address(selectedStore));
                storeSources.put(source, selectedStore);
            }
        }

        seller.administrativeOrigin = requiredAddress(addresses, administrativeOrigin, "administrative origin", store, shipTo.country);
        Destination shipFrom = requiredAddress(addresses, physicalOrigin, "physical origin", store, shipTo.country);
        if (storePickup) {
            MerchantStore pickupStore = storeSources.get(physicalOrigin);
            addresses.put(PICKUP, shipFrom);
            addresses.put(AddressSource.SHIPPING, shipFrom);
            storeSources.put(PICKUP, pickupStore);
            storeSources.put(AddressSource.SHIPPING, pickupStore);
            if (AddressSource.SHIPPING.equals(administrativeOrigin)) {
                seller.administrativeOrigin = shipFrom;
            }
        }
        seller.physicalOrigin = new PhysicalOrigin(shipFrom);
        customer.destination = requiredAddress(addresses, destination, "destination", store, shipTo.country);
        customer.administrativeDestination = config.getAdministrativeDestinationSource() == null
                || AddressSource.NONE.equals(administrativeDestination)
                ? addresses.get(administrativeDestination)
                : requiredAddress(addresses, administrativeDestination, "administrative destination", store, shipTo.country);
        boolean alternative = customer.administrativeDestination != null || !sameAddress(storefront, shipFrom)
                || !sameAddress(storefront, seller.administrativeOrigin) || !sameAddress(shipTo, customer.destination);
        String shippingLabel = storePickup ? PICKUP : hasShippingAddress ? AddressSource.SHIPPING : AddressSource.BILLING;
        var routing = new CheckoutTaxRouting(
                describe(seller.administrativeOrigin, administrativeOrigin, storeSources, shippingLabel),
                describe(shipFrom, physicalOrigin, storeSources, shippingLabel),
                describe(customer.administrativeDestination, administrativeDestination, storeSources, shippingLabel),
                describe(customer.destination, destination, storeSources, shippingLabel),
                alternative, List.of());
        return new Resolution(routing, storeSources.getOrDefault(physicalOrigin, store));
    }

    private static Location describe(Destination address, String source, Map<String, MerchantStore> stores,
                                     String shippingLabel) {
        if (address == null) return null;
        MerchantStore store = stores.get(source);
        String label = switch (AddressSource.SHIPPING.equals(source) ? shippingLabel : source) {
            case AddressSource.SELLER -> "Selling store";
            case AddressSource.HQ -> "Headquarters";
            case AddressSource.LOCAL -> "Local country store";
            case AddressSource.BILLING -> "Billing address";
            case AddressSource.SHIPPING -> "Shipping address";
            case PICKUP -> "Store pickup";
            default -> "Merchant store";
        };
        return new Location(label, store == null ? null : store.getStorename(),
                store == null ? null : store.getCode(), address.mainDivision, address.country,
                address.streetAddress1, address.city, address.postalCode);
    }

    private static boolean sameAddress(Destination first, Destination second) {
        return Objects.equals(first.country, second.country) && Objects.equals(first.mainDivision, second.mainDivision)
                && Objects.equals(first.city, second.city) && Objects.equals(first.postalCode, second.postalCode)
                && Objects.equals(first.streetAddress1, second.streetAddress1);
    }

    private static MerchantStore localStore(MerchantStoreService stores, MerchantStore current, String shipToCountry)
            throws ServiceException {
        MerchantStore parent = current.getParent();
        String groupCode = parent == null ? current.getCode() : parent.getCode();
        if (shipToCountry == null || groupCode == null) {
            return null;
        }
        boolean storefrontMatches = shipToCountry.equalsIgnoreCase(countryCode(current.getCountry()));
        if (parent != null && storefrontMatches) {
            return current;
        }
        List<MerchantStore> matches = stores.findLocalStores(groupCode, shipToCountry);
        if (matches.size() > 1) {
            throw new ServiceException("Multiple local stores match " + shipToCountry
                    + ". Use the intended local storefront or choose a different O Series address source.");
        }
        if (!matches.isEmpty()) {
            return matches.getFirst();
        }
        return storefrontMatches ? current : null;
    }

    private static Destination requiredAddress(Map<String, Destination> addresses, String source,
                                               String role, MerchantStore store, String shipToCountry)
            throws ServiceException {
        Destination address = addresses.get(source);
        if (address == null || address.country == null) {
            throw new ServiceException(ServiceException.EXCEPTION_VALIDATION,
                    "O Series cannot resolve %s from source %s for storefront %s and destination country %s."
                            .formatted(role, source, store.getCode(), shipToCountry),
                    "message.checkout.tax.routing.unavailable");
        }
        return address;
    }

    private static String source(String selected, String preset) {
        return selected == null ? preset : selected;
    }

    private static Destination address(MerchantStore store) {
        return address(store.getCountry(), store.getZone(), store.getStorestateprovince(), store.getStorecity(),
                store.getStorepostalcode(), store.getStoreaddress());
    }

    private static Destination address(Country country, Zone zone, String state, String city, String postalCode,
                                       String street) {
        Destination address = new Destination();
        address.country = countryCode(country);
        address.mainDivision = StringUtils.trimToNull(zone == null ? state : zone.getCode());
        address.city = StringUtils.trimToNull(city);
        address.postalCode = StringUtils.trimToNull(postalCode);
        address.streetAddress1 = StringUtils.trimToNull(street);
        return address;
    }

    private static String countryCode(Country country) {
        return country == null ? null : StringUtils.trimToNull(country.getIsoCode());
    }
}
