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

    record Resolution(CheckoutTaxRouting routing, MerchantStore invoiceSeller, String physicalOriginCountry) {}

    // Before a shipping address is available only fixed store sources can be resolved.
    static MerchantStore checkoutSeller(TaxConfiguration config, MerchantStore storefront, MerchantStoreService stores)
            throws ServiceException {
        if (config == null) return storefront;
        String code = AddressSource.storeCode(config.getPhysicalOriginSource());
        if (code == null || code.equals(storefront.getCode())) return storefront;
        MerchantStore seller = stores.getByCode(code);
        if (seller == null) throw new ServiceException("Unavailable physical origin store: " + code);
        return seller;
    }

    static Resolution apply(TaxConfiguration config, MerchantStore store, MerchantStoreService stores, Billing billing,
                      Delivery delivery, boolean storePickup, Boolean businessChoice, Seller seller, Customer customer) throws ServiceException {
        Destination billTo = address(billing.getCountry(), billing.getZone(), billing.getState(), billing.getCity(),
                billing.getPostalCode(), billing.getAddress());
        Destination storefront = address(store);
        boolean hasShippingAddress = !storePickup && delivery != null && countryCode(delivery.getCountry()) != null;
        Destination shipTo = storePickup ? storefront : hasShippingAddress
                ? address(delivery.getCountry(), delivery.getZone(), delivery.getState(), delivery.getCity(),
                        delivery.getPostalCode(), delivery.getAddress()) : billTo;

        String administrativeOrigin = config.getAdministrativeOriginSource();
        String physicalOrigin = config.getPhysicalOriginSource();
        String administrativeDestination = config.getAdministrativeDestinationSource();
        String destination = storePickup ? PICKUP : config.getDestinationSource();
        var sources = new HashSet<>(List.of(administrativeOrigin, physicalOrigin, administrativeDestination, destination));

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
        if (sources.contains(AddressSource.LOCAL)) {
            MerchantStore local = localStore(stores, store, shipTo.country);
            if (local != null) {
                addresses.put(AddressSource.LOCAL, address(local));
                storeSources.put(AddressSource.LOCAL, local);
            }
        }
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

        // Until a taxpayer is configured, use the shared storefront's original company code.
        String company = config.getOseriesTaxpayerCode();
        if (StringUtils.isBlank(company)) {
            MerchantStore headquarters = MerchantStore.DEFAULT_STORE.equals(store.getCode())
                    ? store : stores.getByCode(MerchantStore.DEFAULT_STORE);
            company = headquarters == null ? store.getStorename() : headquarters.getStorename();
        }
        seller.company = company;
        MerchantStore invoiceSeller = storeSources.getOrDefault(physicalOrigin, store);
        Destination shipFrom = AddressSource.NONE.equals(physicalOrigin) ? null
                : requiredAddress(addresses, physicalOrigin, "physical origin", store, shipTo.country);
        if (storePickup) {
            Destination collection = shipFrom == null ? storefront : shipFrom;
            addresses.put(PICKUP, collection);
            addresses.put(AddressSource.SHIPPING, collection);
            storeSources.put(PICKUP, invoiceSeller);
            storeSources.put(AddressSource.SHIPPING, invoiceSeller);
        }
        seller.administrativeOrigin = AddressSource.NONE.equals(administrativeOrigin) ? null
                : requiredAddress(addresses, administrativeOrigin, "administrative origin", store, shipTo.country);
        seller.physicalOrigin = shipFrom == null ? null : new PhysicalOrigin(shipFrom);
        customer.destination = requiredAddress(addresses, destination, "destination", store, shipTo.country);
        customer.administrativeDestination = AddressSource.NONE.equals(administrativeDestination) ? null
                : requiredAddress(addresses, administrativeDestination, "administrative destination", store, shipTo.country);
        // The shopper can buy for personal use even at a business address.
        customer.customerCode.isBusinessIndicator = businessChoice != null ? businessChoice
                : customer.customerCode.isBusinessIndicator || businessDestination(destination, storeSources)
                        || businessDestination(administrativeDestination, storeSources);
        boolean alternative = customer.administrativeDestination != null
                || (shipFrom != null && !sameAddress(storefront, shipFrom))
                || (seller.administrativeOrigin != null && !sameAddress(storefront, seller.administrativeOrigin))
                || !sameAddress(shipTo, customer.destination);
        String shippingLabel = storePickup ? PICKUP : hasShippingAddress ? AddressSource.SHIPPING : AddressSource.BILLING;
        var routing = new CheckoutTaxRouting(seller.company, config.getOseriesTaxpayerName(),
                describe(seller.administrativeOrigin, administrativeOrigin, storeSources, shippingLabel),
                describe(shipFrom, physicalOrigin, storeSources, shippingLabel),
                describe(customer.administrativeDestination, administrativeDestination, storeSources, shippingLabel),
                describe(customer.destination, destination, storeSources, shippingLabel),
                alternative, List.of(), null);
        return new Resolution(routing, invoiceSeller,
                shipFrom == null ? countryCode(invoiceSeller.getCountry()) : shipFrom.country);
    }

    // The last server quote already resolved store, billing, delivery and pickup addresses.
    static Resolution fromQuote(CheckoutTaxRouting routing, MerchantStore storefront, MerchantStoreService stores,
                                Seller seller, Customer customer) throws ServiceException {
        Location origin = routing.physicalOrigin();
        String code = origin == null ? null : origin.storeCode();
        MerchantStore invoiceSeller = code == null || code.equals(storefront.getCode())
                ? storefront : stores.getByCode(code);
        if (invoiceSeller == null) throw new ServiceException("Unavailable physical origin store: " + code);

        seller.company = routing.taxpayerCode();
        seller.administrativeOrigin = address(routing.administrativeOrigin());
        seller.physicalOrigin = origin == null ? null : new PhysicalOrigin(address(origin));
        customer.administrativeDestination = address(routing.administrativeDestination());
        customer.destination = address(routing.destination());
        if (routing.businessIndicator() != null) {
            customer.customerCode.isBusinessIndicator = routing.businessIndicator();
        }
        return new Resolution(routing, invoiceSeller,
                origin == null ? countryCode(invoiceSeller.getCountry()) : origin.country());
    }

    private static boolean businessDestination(String source, Map<String, MerchantStore> stores) {
        if (PICKUP.equals(source) || AddressSource.SHIPPING.equals(source)) return false;
        MerchantStore store = stores.get(source);
        return store != null && store.isBusinessAddress();
    }

    private static Destination address(Location location) {
        if (location == null) return null;
        Destination address = new Destination();
        address.country = location.country();
        address.mainDivision = location.region();
        address.streetAddress1 = location.street();
        address.city = location.city();
        address.postalCode = location.postalCode();
        return address;
    }

    private static Location describe(Destination address, String source, Map<String, MerchantStore> stores,
                                     String shippingLabel) {
        if (address == null) return null;
        MerchantStore store = stores.get(source);
        String label = switch (AddressSource.SHIPPING.equals(source) ? shippingLabel : source) {
            case AddressSource.SELLER -> "Selling store";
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
