package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyType;
import com.salesmanager.core.business.services.reference.zone.MalaysiaState;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

/** Country-specific VRBL settings for the configured End2End profiles. */
public final class CountryProfileInvoice {
    private CountryProfileInvoice() {}

    // Vertex's VRBL input qualifies the two-digit MyInvois state codes.
    // https://developer.vertexinc.com/einvoicing/docs/malaysian-example-files
    static String malaysiaState(Zone zone, String state, String city) {
        var selected = MalaysiaState.resolve(zone, state, city);
        if (selected == null) throw new IllegalArgumentException("Set a Malaysian state or federal territory for MyInvois.");
        return selected.invoiceCode();
    }

    static String malaysiaDeliveryState(Delivery delivery) {
        String country = delivery.getCountry().getIsoCode();
        if (StringUtils.isBlank(country)) throw new IllegalArgumentException("Set the delivery country for MyInvois.");
        // Code 17 is only for addresses outside Malaysia, never a missing domestic state.
        if (!"MY".equalsIgnoreCase(country)) return "VRBL:MY:17";
        return malaysiaState(delivery.getZone(), delivery.getState(), delivery.getCity());
    }

    public static String malaysiaStateName(String code) {
        var state = MalaysiaState.find(code);
        return state == null ? "" : state.label();
    }

    public static Route route(String country, boolean authority) {
        for (Route route : Route.values()) {
            if (route.countryProfile() && route.country().equals(country) && route.authority() == authority) return route;
        }
        return null;
    }

    public static boolean supports(String country) {
        return route(country, true) != null || route(country, false) != null;
    }

    public static boolean enabled(String country, TaxConfiguration settings) {
        return supports(country) && settings != null
                && (settings.isPeppolCheckoutPreview() || settings.isPeppolCheckoutSandbox())
                && country.equals(settings.getEinvoicingSandboxInputs().get("country"));
    }

    public static String italySampleSdi(Route route, TaxConfiguration settings) {
        return StringUtils.defaultIfBlank(HardcodedValueFetcher.sandboxValue("IT", italySdiField(route), settings),
                route.authority() ? "O92KTP" : "DGVTLYE");
    }

    public static String italySdiField(Route route) {
        return route.authority() ? "BuyerSdIReceiverCodeB2G" : "BuyerSdIReceiverCodeB2B";
    }

    public static String italyPaymentMeans(PaymentType payment) {
        return switch (payment) {
            case CREDITCARD -> "VRBL:IT:MP08";
            case DIRECTBANK -> "VRBL:IT:MP05";
            case MONEYORDER -> "VRBL:IT:MP06";
            case null, default -> throw new IllegalArgumentException(
                    "Select card, bank transfer or money order for the Italian invoice.");
        };
    }

    public static String italyFormat(Route route) {
        return route.authority() ? "VRBL:IT:FPA12" : "VRBL:IT:FPR12";
    }

    public static String italyIdentifier(String value) {
        return StringUtils.trimToEmpty(value).toUpperCase(java.util.Locale.ROOT);
    }

    public static boolean italyVat(String value) {
        return italyIdentifier(value).matches("IT[0-9]{11}");
    }

    public static boolean italyFiscalCode(String value) {
        return italyIdentifier(value).matches("[0-9]{11}|[A-Z0-9]{16}");
    }

    public static boolean italySdi(boolean authority, String value) {
        String code = italyIdentifier(value);
        return authority ? code.matches("[A-Z0-9]{6}") && !"000000".equals(code)
                : code.matches("[A-Z0-9]{7}") && !"XXXXXXX".equals(code);
    }

    public static boolean hasEndpoints(String country) {
        return !"PT".equals(country) && !"RO".equals(country) && ("RS".equals(country) || "GR".equals(country) || (!"IT".equals(country)
                && StringUtils.isNotBlank(HardcodedValueFetcher.sandboxValue(country, "ReceiverEndpointID"))));
    }

    public static boolean validEndpoint(String country, String scheme, String endpoint) {
        if ("GR".equals(country)) return GreeceInvoice.validEndpoint(scheme, endpoint);
        if ("RS".equals(country)) return SerbiaInvoice.ENDPOINT_SCHEME.equals(scheme)
                && SerbiaInvoice.validPib(endpoint);
        if ("SE".equals(country)) {
            if (endpoint == null) return false;
            if ("0007".equals(scheme)) return validSwedishOrganisationNumber(endpoint);
            if (!"0088".equals(scheme) || !endpoint.matches("[0-9]{13}")) return false;
            int sum = 0;
            for (int i = 0; i < endpoint.length(); i++) {
                sum += (endpoint.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
            }
            return sum % 10 == 0;
        }
        if ("NL".equals(country)) {
            return dutchRegistration(scheme, endpoint) || ("9944".equals(scheme) && dutchVat(endpoint))
                    || dutchTestEndpoint(true, scheme, endpoint) || dutchTestEndpoint(false, scheme, endpoint);
        }
        return !hasEndpoints(country) || (StringUtils.isNotBlank(scheme) && scheme.matches("[0-9]{4}")
                && StringUtils.isNotBlank(endpoint) && endpoint.length() <= 100);
    }

    // The End2End hub resolves registered routing aliases separately from Dutch VAT and KVK/OIN.
    private static boolean dutchTestEndpoint(boolean seller, String scheme, String endpoint) {
        String prefix = seller ? "Sender" : "Receiver";
        return "9930".equals(scheme) && StringUtils.isNotBlank(endpoint)
                && scheme.equals(HardcodedValueFetcher.sandboxValue("NL", prefix + "EndpointIDSchemeID"))
                && endpoint.equals(HardcodedValueFetcher.sandboxValue("NL", prefix + "EndpointID"));
    }

    private static boolean oldDutchDefault(boolean seller, String scheme, String endpoint) {
        String vatField = seller ? "AccountingSupplierPartyVAT" : "AccountingCustomerPartyVAT";
        return "9944".equals(scheme) && dutchVat(endpoint)
                && endpoint.equals(HardcodedValueFetcher.sandboxValue("NL", vatField));
    }

    public static boolean dutchRegistration(String scheme, String id) {
        return id != null && (("0106".equals(scheme) && id.matches("[0-9]{8}"))
                || ("0190".equals(scheme) && id.matches("[0-9]{20}")));
    }

    public static boolean dutchVat(String id) {
        return id != null && id.matches("NL[0-9]{9}B[0-9]{2}");
    }

    public static boolean swedishVat(String id) {
        return id != null && id.matches("SE[0-9]{12}");
    }

    private static boolean validSwedishOrganisationNumber(String id) {
        if (!id.matches("[0-9]{10}")) return false;
        int sum = 0;
        for (int i = 0; i < id.length(); i++) {
            int digit = (id.charAt(i) - '0') * (i % 2 == 0 ? 2 : 1);
            sum += digit / 10 + digit % 10;
        }
        return sum % 10 == 0;
    }

    static void applySwedishParty(PartyType party, String vat) {
        var endpoint = party.getEndpointID();
        var legal = party.getPartyLegalEntity().getFirst();
        String organisation = "0007".equals(endpoint.getSchemeID()) ? endpoint.getValue()
                : swedishVat(vat) ? vat.substring(2, 12) : "";
        if (validSwedishOrganisationNumber(organisation)) {
            legal.getCompanyID().setSchemeID("0007");
            legal.getCompanyID().setValue(organisation);
        } else {
            legal.setCompanyID(null);
        }
        if (!swedishVat(vat)) party.getPartyTaxScheme().clear();
        else party.getPartyTaxScheme().getFirst().setRegistrationName(null);
        party.getPostalAddress().setCountrySubentity(null);
        var contact = party.getContact();
        contact.setTelefax(null);
        if (StringUtils.isBlank(contact.getTelephone().getValue())) contact.setTelephone(null);
        if (StringUtils.isBlank(contact.getElectronicMail().getValue())) contact.setElectronicMail(null);
    }

    // VRBL-NL-1p0p0-2/4. A VAT endpoint cannot supply the legal registration.
    private record Registration(String scheme, String id) {}

    private static Registration registration(boolean seller, String scheme, String endpoint, String vat) {
        if (!dutchVat(vat)) throw new IllegalArgumentException("Enter a Dutch VAT ID such as NL123456789B01.");
        if (dutchRegistration(scheme, endpoint)) return new Registration(scheme, endpoint);
        String prefix = seller ? "Seller" : "Buyer";
        if ((dutchTestEndpoint(seller, scheme, endpoint) || ("9944".equals(scheme) && vat.equals(endpoint)))
                && vat.equals(HardcodedValueFetcher.sandboxValue("NL",
                seller ? "AccountingSupplierPartyVAT" : "AccountingCustomerPartyVAT"))) {
            String legalScheme = HardcodedValueFetcher.sandboxValue("NL", prefix + "LegalRegistrationScheme");
            String id = HardcodedValueFetcher.sandboxValue("NL", prefix + "LegalRegistrationID");
            if (dutchRegistration(legalScheme, id)) return new Registration(legalScheme, id);
        }
        throw new IllegalArgumentException(prefix + " needs a KVK (0106), OIN (0190) or the configured TEST endpoint.");
    }

    public static void validateDutchBuyer(String scheme, String endpoint, String vat) {
        registration(false, scheme, endpoint, vat);
    }

    static void applyDutchParty(PartyType party, boolean seller) {
        var endpoint = party.getEndpointID();
        var tax = party.getPartyTaxScheme().getFirst();
        var registered = registration(seller, endpoint.getSchemeID(), endpoint.getValue(), tax.getCompanyID().getValue());
        var company = party.getPartyLegalEntity().getFirst().getCompanyID();
        company.setSchemeID(registered.scheme());
        company.setValue(registered.id());
        party.getPostalAddress().setCountrySubentity(null);
        var contact = party.getContact();
        contact.setTelefax(null);
        if (StringUtils.isBlank(contact.getTelephone().getValue())) contact.setTelephone(null);
        if (StringUtils.isBlank(contact.getElectronicMail().getValue())) contact.setElectronicMail(null);
    }

    public static String sender(String country, TaxConfiguration settings) {
        return StringUtils.defaultIfBlank(settings.getPeppolCheckoutSender(),
                HardcodedValueFetcher.sandboxValue(country, "Sender", settings)).trim();
    }

    public static void validateSeller(Route route, MerchantStore store, TaxConfiguration settings) {
        if (route == null || !route.countryProfile() || store.getCountry() == null
                || !route.country().equals(store.getCountry().getIsoCode())) {
            throw new IllegalArgumentException("Select a matching country invoice route.");
        }
        String country = route.country();
        if (route == Route.PORTUGAL_B2G) {
            PortugalInvoice.validateSeller(store);
            return;
        }
        if (route == Route.GREECE_B2G) {
            GreeceInvoice.validateSeller(store);
            return;
        }
        if (route == Route.SERBIA_B2B) {
            SerbiaInvoice.validateSeller(store);
            return;
        }
        if ("RO".equals(country)) {
            RomaniaInvoice.validateSeller(store);
            return;
        }
        if (!route.receiver().equals(HardcodedValueFetcher.sandboxValue(country, "Receiver", settings))
                || (route != Route.SWEDEN_B2G && !"IT".equals(country) && StringUtils.isBlank(sender(country, settings)))) {
            throw new IllegalArgumentException("Check the Vertex TEST sender and receiver for " + country + ".");
        }
        if (store.getCurrency() == null || StringUtils.isAnyBlank(store.getStorename(), store.getStoreaddress(),
                store.getStorecity(), store.getVatNumber())) {
            throw new IllegalArgumentException("Complete the merchant name, address, city, tax ID and currency in Store Details.");
        }
        if ("IT".equals(country)) {
            if (!italyVat(store.getVatNumber()) || !"EUR".equals(store.getCurrency().getCode())
                    || !StringUtils.trimToEmpty(store.getStorepostalcode()).matches("[0-9]{5}")
                    || !HardcodedValueFetcher.sandboxValue(country, "TaxLevelCode", settings)
                    .matches("VRBL:IT:RF(0[1-9]|1[0-9]|20)")) {
                throw new IllegalArgumentException("Set the Italian seller VAT ID, five-digit postal code, EUR currency and fiscal regime.");
            }
            return;
        }
        if (route == Route.NETHERLANDS_B2G) {
            if (StringUtils.isBlank(store.getStorepostalcode())) throw new IllegalArgumentException("Enter the seller postal code.");
            registration(true, value(route, settings, null, "SenderEndpointIDSchemeID"),
                    value(route, settings, null, "SenderEndpointID"), store.getVatNumber().trim());
        }
        if (route == Route.SWEDEN_B2G) {
            String vat = store.getVatNumber().trim();
            if (StringUtils.isBlank(store.getStorepostalcode()) || !swedishVat(vat)) {
                throw new IllegalArgumentException("Enter the Swedish seller's postal code and VAT ID (SE followed by 12 digits).");
            }
            if (StringUtils.isAllBlank(settings.getPeppolCheckoutSellerScheme(), settings.getPeppolCheckoutSellerEndpoint())
                    && !validSwedishOrganisationNumber(vat.substring(2, 12))) {
                throw new IllegalArgumentException("Enter the Swedish seller's registered Peppol scheme and endpoint.");
            }
        }
        if (StringUtils.isNotBlank(settings.getPeppolCheckoutSellerScheme())
                || StringUtils.isNotBlank(settings.getPeppolCheckoutSellerEndpoint())) {
            if (!validEndpoint(country, settings.getPeppolCheckoutSellerScheme(), settings.getPeppolCheckoutSellerEndpoint())) {
                throw new IllegalArgumentException("Enter both the four-digit seller scheme and endpoint, or use the profile defaults.");
            }
        }
    }

    static void validateBuyer(Route route, Billing buyer) {
        if (route == Route.SERBIA_B2B) {
            SerbiaInvoice.validateBuyer(buyer);
            return;
        }
        if (route == Route.PORTUGAL_B2G) {
            PortugalInvoice.validateBuyer(buyer);
            return;
        }
        if (route == Route.GREECE_B2G) {
            GreeceInvoice.validateBuyer(buyer);
            return;
        }
        if ("IT".equals(route.country())) {
            if (buyer.getBuyerType() != (route.authority() ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS)
                    || buyer.getCountry() == null || !"IT".equals(buyer.getCountry().getIsoCode())
                    || StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity())
                    || !StringUtils.trimToEmpty(buyer.getPostalCode()).matches("[0-9]{5}")
                    || (!italyVat(buyer.getVatNumber()) && !italyFiscalCode(buyer.getVatNumber()))
                    || !italySdi(route.authority(), buyer.getPeppolEndpoint())) {
                throw new IllegalArgumentException("Complete the Italian buyer name, address, postal code, VAT ID or fiscal code, and SdI code.");
            }
            return;
        }
        if (route == Route.SWEDEN_B2G) {
            if (buyer.getBuyerType() != InvoiceBuyerType.PUBLIC_AUTHORITY
                    || StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(),
                    buyer.getPostalCode(), buyer.getBuyerReference())
                    || !validEndpoint("SE", buyer.getPeppolScheme(), buyer.getPeppolEndpoint())
                    || (StringUtils.isNotBlank(buyer.getVatNumber()) && !swedishVat(buyer.getVatNumber()))) {
                throw new IllegalArgumentException("Enter the Swedish authority name, address, buyer reference and Peppol endpoint.");
            }
            return;
        }
        if (route == Route.NETHERLANDS_B2G) {
            if (StringUtils.isAnyBlank(buyer.getAddress(), buyer.getCity(), buyer.getPostalCode())) {
                throw new IllegalArgumentException("Enter the authority street, city and postal code.");
            }
            validateDutchBuyer(buyer.getPeppolScheme(), buyer.getPeppolEndpoint(), buyer.getVatNumber());
        }
        if ("RO".equals(route.country())) RomaniaInvoice.validateBuyer(buyer);
        boolean government = buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY;
        if (buyer.getBuyerType() == null || route.authority() != government || !EInvoiceRouting.businessNamed(buyer)
                || StringUtils.isBlank(buyer.getVatNumber()) || (government && StringUtils.isBlank(buyer.getBuyerReference()))
                || !validEndpoint(route.country(), buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) {
            throw new IllegalArgumentException("Complete the invoice buyer details for " + route.label() + ".");
        }
    }

    static String value(Route route, TaxConfiguration settings, Billing buyer, String field) {
        String country = route.country();
        if (route == Route.PORTUGAL_B2G) {
            return switch (field) {
                case "Receiver" -> route.receiver();
                case "InvoiceTypeCode" -> "380";
                case "TaxSchemeID" -> "VAT";
                case "TaxCategoryId" -> "S";
                case "DecimalScale", "DecimalScalePercent" -> "2";
                case "BuyerReference" -> buyer.getBuyerReference().trim();
                default -> "";
            };
        }
        if (route == Route.GREECE_B2G) {
            return switch (field) {
                case "Receiver" -> route.receiver();
                case "InvoiceTypeCode" -> "380";
                case "TaxSchemeID" -> "VAT";
                case "TaxCategoryId" -> "S";
                case "DecimalScale", "DecimalScalePercent" -> "2";
                case "BuyerReference" -> buyer.getBuyerReference().trim();
                case "ReceiverEndpointIDSchemeID" -> "9933";
                case "ReceiverEndpointID" -> buyer.getPeppolEndpoint().trim();
                default -> "";
            };
        }
        if (route == Route.SERBIA_B2B) {
            return switch (field) {
                case "Receiver" -> route.receiver();
                case "InvoiceTypeCode" -> "380";
                case "TaxSchemeID" -> "VAT";
                case "TaxCategoryId" -> "S";
                case "DecimalScale", "DecimalScalePercent" -> "2";
                case "ReceiverEndpointIDSchemeID" -> SerbiaInvoice.ENDPOINT_SCHEME;
                case "ReceiverEndpointID" -> buyer.getPeppolEndpoint();
                default -> "";
            };
        }
        if ("RO".equals(country)) {
            return switch (field) {
                case "Receiver" -> route.receiver();
                case "InvoiceTypeCode" -> RomaniaInvoice.SALES_INVOICE;
                case "TaxSchemeID" -> "VAT";
                case "TaxCategoryId" -> "S";
                case "DecimalScale", "DecimalScalePercent" -> "2";
                case "BuyerReference" -> StringUtils.trimToEmpty(buyer.getBuyerReference());
                default -> "";
            };
        }
        String fallback = HardcodedValueFetcher.sandboxValue(country, field, settings);
        if ("IT".equals(country)) {
            return switch (field) {
                case "Receiver" -> route.receiver();
                case "InvoiceTypeCode" -> "VRBL:IT:TD01";
                case "PaymentTermsCode" -> "VRBL:IT:TP02";
                case "SdIReceiverCode" -> italyIdentifier(buyer.getPeppolEndpoint());
                case "TransmissionFormatCode" -> italyFormat(route);
                case "SenderEndpointID", "SenderEndpointIDSchemeID", "ReceiverEndpointID", "ReceiverEndpointIDSchemeID",
                        "CompanyIDSchemeID", "CountrySubentity" -> "";
                case "BuyerReference" -> StringUtils.trimToEmpty(buyer.getBuyerReference());
                default -> fallback;
            };
        }
        if (route == Route.SWEDEN_B2G) {
            switch (field) {
                case "SdIReceiverCode", "TransmissionFormatCode", "PaymentTermsCode", "TaxLevelCode",
                        "CompanyIDSchemeID", "CountrySubentity", "TaxExemptionReasonCode", "PaymentMeansValue" -> { return ""; }
                case "InvoiceTypeCode" -> { return "380"; }
                case "TaxSchemeID" -> { return "VAT"; }
            }
        }
        if (route == Route.NETHERLANDS_B2G) {
            // Old End2End VAT defaults caused hub error 260. Resolve only those exact pairs
            // to the registered aliases for both the sample and checkout renderers.
            if (field.startsWith("SenderEndpointID") && oldDutchDefault(true,
                    settings.getPeppolCheckoutSellerScheme(), settings.getPeppolCheckoutSellerEndpoint())) return fallback;
            if (field.startsWith("ReceiverEndpointID") && oldDutchDefault(false,
                    buyer.getPeppolScheme(), buyer.getPeppolEndpoint())) return fallback;

            // Ignore stale legacy settings in deployed account files.
            switch (field) {
                case "SdIReceiverCode", "TransmissionFormatCode", "PaymentTermsCode", "TaxLevelCode",
                        "CompanyIDSchemeID", "CountrySubentity", "PaymentMeansValue" -> { return ""; }
                case "InvoiceTypeCode" -> { return "380"; }
            }
        }
        return switch (field) {
            case "Sender" -> sender(country, settings);
            case "Receiver" -> route.receiver();
            case "SenderEndpointIDSchemeID" -> StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerScheme(), fallback);
            case "SenderEndpointID" -> StringUtils.defaultIfBlank(settings.getPeppolCheckoutSellerEndpoint(), fallback);
            case "ReceiverEndpointIDSchemeID" -> hasEndpoints(country) ? buyer.getPeppolScheme() : fallback;
            case "ReceiverEndpointID" -> hasEndpoints(country) ? buyer.getPeppolEndpoint() : fallback;
            case "BuyerReference" -> StringUtils.defaultIfBlank(buyer.getBuyerReference(), fallback);
            default -> fallback;
        };
    }
}
