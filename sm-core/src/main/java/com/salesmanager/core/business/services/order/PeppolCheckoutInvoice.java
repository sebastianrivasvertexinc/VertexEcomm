package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.FranceFlux;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AddressType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AllowanceChargeType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.BranchType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.AmountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.BaseAmountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.BaseQuantityType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.ChargeIndicatorType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CompanyIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CountrySubentityType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Locale;

public final class PeppolCheckoutInvoice {
    private PeppolCheckoutInvoice() { }

    public enum Country {
        AU("AUD", "australia", Route.AUSTRALIA_B2G, Route.AUSTRALIA_B2G.receiver()),
        ES("EUR", "spain", Route.SPAIN_B2B, Route.SPAIN_B2B.receiver()),
        SI("EUR", "slovenia", Route.SLOVENIA_B2G, Route.SLOVENIA_B2G.receiver()),
        DK("DKK", "denmark", Route.DENMARK_B2G, Route.DENMARK_B2G.receiver()),
        EE("EUR", "estonia", Route.ESTONIA_B2G, Route.ESTONIA_B2G.receiver()),
        FR("EUR", "france", Route.FRANCE_B2G, Route.FRANCE_B2G.receiver()),
        HR("EUR", "croatia", Route.CROATIA_B2G, Route.CROATIA_B2G.receiver()),
        FI("EUR", "finland", Route.FINLAND_B2G, Route.FINLAND_B2G.receiver()),
        IS("ISK", "iceland", Route.ICELAND_B2G, Route.ICELAND_B2G.receiver()),
        LV("EUR", "latvia", Route.LATVIA_B2G, Route.LATVIA_B2G.receiver()),
        LU("EUR", "luxembourg", Route.LUXEMBOURG_B2G, Route.LUXEMBOURG_B2G.receiver()),
        LT("EUR", "lithuania", Route.LITHUANIA_B2G, Route.LITHUANIA_B2G.receiver()),
        NO("NOK", "norway", Route.NORWAY_B2G, Route.NORWAY_B2G.receiver()),
        GB("GBP", "united-kingdom", Route.UK_B2G, Route.UK_B2G.receiver()),
        IE("EUR", "ireland", Route.IRELAND_B2G, Route.IRELAND_B2G.receiver()),
        AE("AED", "uae", Route.UAE_B2B, Route.UAE_B2B.receiver());

        final String currency;
        final String directory;
        final Route sandboxRoute;
        final String receiver;

        Country(String currency, String directory, Route sandboxRoute, String receiver) {
            this.currency = currency;
            this.directory = directory;
            this.sandboxRoute = sandboxRoute;
            this.receiver = receiver;
        }

        public static Country forCode(String code) {
            for (Country country : values()) {
                if (country.name().equals(code)) return country;
            }
            return null;
        }

        public boolean canSubmit() {
            return sandboxRoute != null;
        }

        public boolean authorityOnly() {
            return this != ES && this != AE;
        }
    }

    public static boolean supports(String country) {
        return Country.forCode(country) != null;
    }

    static boolean handles(Order order, MerchantStore store, TaxConfiguration configuration) {
        String country = EInvoiceRouting.countryCode(store.getCountry());
        var billing = order.getBilling();
        return enabled(country, configuration)
                && billing != null && country.equals(EInvoiceRouting.countryCode(billing.getCountry()))
                && (!hasSeparateBusinessRoute(country) || billing.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY);
    }

    public static boolean hasSeparateBusinessRoute(String code) {
        return "FR".equals(code) || "HR".equals(code);
    }

    public static boolean enabled(String code, TaxConfiguration configuration) {
        Country country = Country.forCode(code);
        return country != null && configuration != null
                && (configuration.isPeppolCheckoutPreview()
                        || (country.canSubmit() && configuration.isPeppolCheckoutSandbox()
                            // France shares the TEST switch with its existing business workflow.
                            && (country != Country.FR || StringUtils.isNotBlank(configuration.getPeppolCheckoutSender()))));
    }

    public static boolean validPayeeIban(String value) {
        String iban = PeppolOrderInvoice.compact(value);
        return iban.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}") && GermanyInvoice.validIbanChecksum(iban);
    }

    public static boolean validVat(String country, String vat) {
        String value = PeppolOrderInvoice.compact(vat);
        Country profile = Country.forCode(country);
        if (profile == null) return false;
        return switch (profile) {
            case AU -> value.matches("[0-9]{11}");
            case ES -> value.matches("ES[A-Z0-9][0-9]{7}[A-Z0-9]");
            case SI -> value.matches("SI[0-9]{8}");
            case DK -> value.matches("DK[0-9]{8}");
            case EE -> value.matches("EE[0-9]{9}");
            case FR -> value.matches("FR[A-Z0-9]{2}[0-9]{9}");
            case HR -> value.matches("HR[0-9]{11}");
            case FI -> value.matches("FI[0-9]{8}");
            case IS -> value.matches("IS[0-9]{5,6}");
            case LV -> value.matches("LV[0-9]{11}");
            case LU -> value.matches("LU[0-9]{8}");
            case LT -> value.matches("LT([0-9]{9}|[0-9]{12})");
            case NO -> value.matches("NO[0-9]{9}MVA");
            case GB -> value.matches("GB([0-9]{9}([0-9]{3})?|(GD|HA)[0-9]{3})");
            case IE -> value.matches("IE([0-9]{7}[A-Z]{1,2}|[0-9][A-Z][0-9]{5}[A-Z])");
            case AE -> value.matches("[0-9]{15}");
        };
    }

    public static boolean validSeller(TaxConfiguration configuration, MerchantStore store) {
        Country country = Country.forCode(EInvoiceRouting.countryCode(store.getCountry()));
        if (country == null) return false;
        String iban = PeppolOrderInvoice.compact(configuration.getPeppolCheckoutPayeeIban());
        return StringUtils.isNoneBlank(configuration.getPeppolCheckoutSender(), store.getStorename(),
                store.getStoreaddress(), store.getStorecity(),
                store.getStorephone(), store.getStoreEmailAddress())
                && (country == Country.AE ? emirate(store.getZone(), store.getStorestateprovince()) != null
                        : StringUtils.isNotBlank(store.getStorepostalcode()))
                && validVat(country.name(), store.getVatNumber())
                && validSellerEndpoint(country, configuration.getPeppolCheckoutSellerScheme(), configuration.getPeppolCheckoutSellerEndpoint())
                && (country != Country.FR || (!FranceFlux.bic(configuration).isEmpty()
                        && configuration.getPeppolCheckoutSellerEndpoint().trim().startsWith(FranceFlux.siren(store.getVatNumber()))))
                && (country != Country.IS || !icelandRegistrationId(true, configuration.getPeppolCheckoutSellerScheme(),
                        configuration.getPeppolCheckoutSellerEndpoint()).isBlank())
                && (country == Country.AU || (iban.matches(switch (country) {
                    case AU -> "";
                    case ES -> "ES[0-9]{22}";
                    case SI -> "SI[0-9]{17}";
                    case DK -> "DK[0-9]{16}";
                    case EE -> "EE[0-9]{18}";
                    case FR -> "FR[0-9]{12}[A-Z0-9]{11}[0-9]{2}";
                    case HR -> "HR[0-9]{19}";
                    case FI -> "FI[0-9]{16}";
                    case IS -> "IS[0-9]{24}";
                    case LV -> "LV[0-9]{2}[A-Z]{4}[A-Z0-9]{13}";
                    case LU -> "LU[0-9]{5}[A-Z0-9]{13}";
                    case LT -> "LT[0-9]{18}";
                    case NO -> "NO[0-9]{13}";
                    case GB -> "GB[0-9]{2}[A-Z]{4}[0-9]{14}";
                    case IE -> "IE[0-9]{2}[A-Z]{4}[0-9]{14}";
                    case AE -> "AE[0-9]{21}";
                })
                && GermanyInvoice.validIbanChecksum(iban)));
    }

    public static boolean validSellerEndpoint(Country country, String scheme, String id) {
        return country == Country.FR ? FranceFlux.sellerEndpoint(scheme, id) : validEndpoint(country, scheme, id);
    }

    public static boolean validEndpoint(Country country, String scheme, String endpoint) {
        if (!GermanyInvoice.validEndpoint(scheme, endpoint)) return false;
        return switch (country) {
            case FR -> FranceFlux.endpoint(scheme, endpoint, true);
            case AU -> "0151".equals(scheme.trim()) && validVat("AU", endpoint);
            case AE -> "0235".equals(scheme.trim()) && endpoint.trim().matches("[0-9]{10}");
            case DK -> switch (scheme.trim()) {
                case "0184" -> endpoint.trim().matches("(?:DK)?[0-9]{8}");
                case "0198" -> endpoint.trim().matches("DK[0-9]{8}");
                default -> true;
            };
            case NO -> "0192".equals(scheme.trim()) && endpoint.trim().matches("[0-9]{9}");
            case IE -> switch (scheme.trim()) {
                case "9935" -> endpoint.trim().equals(PeppolOrderInvoice.compact(endpoint)) && validVat("IE", endpoint);
                case "0088" -> validGln(endpoint.trim());
                default -> false;
            };
            default -> true;
        };
    }

    private static boolean validGln(String value) {
        if (!value.matches("[0-9]{13}")) return false;
        int sum = 0;
        for (int index = 0; index < value.length(); index++) {
            sum += (value.charAt(index) - '0') * (index % 2 == 0 ? 1 : 3);
        }
        return sum % 10 == 0;
    }

    public static boolean validIrelandReceiver(String receiver) {
        return receiver.matches("[A-Za-z0-9_.-]{1,100}")
                && !receiver.matches("(?i)VRBL_(CORE|PEPPOL|EN16931)");
    }

    static Country eligibleCountry(Order order, MerchantStore store, VtxTaxCalc tax, TaxConfiguration configuration) {
        Country country = Country.forCode(EInvoiceRouting.domesticCountry(order, store, tax));
        var buyer = order.getBilling();
        if (country == null || order.getCurrency() == null || !country.currency.equals(InvoiceCurrency.code(order, store))
                || !validSeller(configuration, store) || !GermanyInvoice.supportsTax(tax)
                || !StringUtils.isNoneBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity())
                || (country != Country.AE && StringUtils.isBlank(buyer.getPostalCode()))
                || (country == Country.ES && buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? !validVat("ES", buyer.getVatNumber())
                    : !validBuyerEndpoint(country, buyer.getPeppolScheme(), buyer.getPeppolEndpoint()))) {
            return null;
        }
        var delivery = order.getDelivery();
        if (country == Country.AE && (emirate(buyer.getZone(), buyer.getState()) == null
                || (delivery != null && delivery.getCountry() != null
                        && emirate(delivery.getZone(), delivery.getState()) == null))) {
            return null;
        }
        if (buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && !country.authorityOnly()
                && validVat(country.name(), buyer.getVatNumber())
                && (country == Country.AE || EInvoiceRouting.verifiedBusiness(buyer))) {
            return country;
        }
        if (buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                && StringUtils.isNotBlank(buyer.getBuyerReference())
                && (country != Country.FR || buyer.getBuyerReference().trim().length() <= 50)) {
            return country;
        }
        return null;
    }

    static boolean supportsReceiver(String receiver) {
        if (Route.SPAIN_B2G.receiver().equals(receiver)) return true;
        for (Country country : Country.values()) {
            if (country.receiver.equals(receiver)) return true;
        }
        return false;
    }

    // The Iceland TEST receiver's Peppol scheme differs from its legal registration scheme.
    // Only reuse registered identities for the exact party configured in the profile.
    private static String icelandRegistrationId(boolean seller, String scheme, String endpoint) {
        String prefix = seller ? "Sender" : "Receiver";
        String id = "0196".equals(scheme.trim()) ? endpoint.trim() : "";
        if (scheme.trim().equals(HardcodedValueFetcher.sandboxValue("IS", prefix + "EndpointIDSchemeID"))
                && endpoint.trim().equals(HardcodedValueFetcher.sandboxValue("IS", prefix + "EndpointID"))) {
            id = HardcodedValueFetcher.sandboxValue("IS", seller ? "SellerLegalRegistrationID" : "BuyerLegalRegistrationID");
        }
        return id;
    }

    public static boolean validBuyerEndpoint(Country country, String scheme, String endpoint) {
        return validEndpoint(country, scheme, endpoint)
                && (country != Country.IS || !icelandRegistrationId(false, scheme, endpoint).isBlank());
    }

    private static CompanyIDType icelandRegistration(boolean seller, String scheme, String endpoint) {
        String id = icelandRegistrationId(seller, scheme, endpoint);
        if (id.isBlank()) throw new IllegalArgumentException("Use the Iceland TEST party or its 0196 legal registration endpoint.");
        var registration = new CompanyIDType();
        registration.setSchemeID("0196");
        registration.setValue(id);
        return registration;
    }

    private static CompanyIDType australianRegistration(String abn) {
        var registration = new CompanyIDType();
        registration.setSchemeID("0151");
        registration.setValue(PeppolOrderInvoice.compact(abn));
        return registration;
    }

    public static String peppolBisCustomization(String country) {
        return "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-" + country + "-PeppolBIS-3p0";
    }

    static Path previewDirectory(Country country) {
        return Path.of(country.directory + "-invoice-preview");
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration configuration, Country country, String receiver) {
        var seller = new PeppolOrderInvoice.Seller(configuration.getPeppolCheckoutSender(),
                configuration.getPeppolCheckoutSellerScheme(), configuration.getPeppolCheckoutSellerEndpoint(),
                store.getVatNumber(), configuration.getPeppolCheckoutPayeeIban());
        String buyerReference = order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                ? order.getBilling().getBuyerReference().trim() : order.getId().toString();
        PeppolOrderInvoice.apply(invoice, extension, order, store, receiver, seller, buyerReference);
        if (country == Country.IE) {
            var routing = extension.getRoutingDetails();
            String configuredReceiver = HardcodedValueFetcher.sandboxValue("IE", "Receiver", configuration);
            if (validIrelandReceiver(configuredReceiver)) routing.setReceiver(configuredReceiver);
            routing.setReceiverDetails(null);
            var buyerVat = order.getBilling().getVatNumber();
            var taxSchemes = invoice.getAccountingCustomerParty().getParty().getPartyTaxScheme();
            taxSchemes.clear();
            if (validVat("IE", buyerVat)) taxSchemes.add(PeppolOrderInvoice.vatScheme(buyerVat));
        }
        if (country == Country.IS || country == Country.LU) {
            invoice.getCustomizationID().setValue(peppolBisCustomization(country.name()));
        }
        if (country == Country.IS) {
            var buyer = order.getBilling();
            invoice.getAccountingSupplierParty().getParty().getPartyLegalEntity().getFirst()
                    .setCompanyID(icelandRegistration(true, seller.scheme(), seller.endpoint()));
            invoice.getAccountingCustomerParty().getParty().getPartyLegalEntity().getFirst()
                    .setCompanyID(icelandRegistration(false, buyer.getPeppolScheme(), buyer.getPeppolEndpoint()));
            invoice.getPaymentMeans().getFirst().getPaymentMeansCode().setValue("31");
        }
        if (country == Country.NO || country == Country.GB || country == Country.AE) {
            invoice.getPaymentMeans().getFirst().getPaymentMeansCode().setValue("30");
        }
        if (country == Country.AU) {
            invoice.getPaymentMeans().clear();
            var supplier = invoice.getAccountingSupplierParty().getParty();
            var buyer = invoice.getAccountingCustomerParty().getParty();
            supplier.getPartyLegalEntity().getFirst().setCompanyID(australianRegistration(seller.vat()));
            var billing = order.getBilling();
            String buyerAbn = validVat("AU", billing.getVatNumber()) ? billing.getVatNumber() : billing.getPeppolEndpoint();
            buyer.getPartyLegalEntity().getFirst().setCompanyID(australianRegistration(buyerAbn));
            supplier.getPartyTaxScheme().getFirst().getTaxScheme().getID().setValue("GST");
            buyer.getPartyTaxScheme().forEach(scheme -> scheme.getTaxScheme().getID().setValue("GST"));
        }
        if (country == Country.DK || country == Country.NO) {
            var supplier = invoice.getAccountingSupplierParty().getParty();
            var registration = new CompanyIDType();
            String sellerVat = PeppolOrderInvoice.compact(seller.vat());
            registration.setSchemeID(country == Country.DK ? "0184" : "0192");
            registration.setValue(country == Country.DK ? sellerVat : sellerVat.substring(2, 11));
            supplier.getPartyLegalEntity().getFirst().setCompanyID(registration);
        }
        if (country == Country.DK) {
            var payment = invoice.getPaymentMeans().getFirst();
            payment.getPaymentMeansCode().setValue("42");
            String iban = PeppolOrderInvoice.compact(seller.iban());
            var account = payment.getPayeeFinancialAccount();
            account.getID().setValue(iban.substring(8));
            var branch = new BranchType();
            branch.setID(new IDType());
            branch.getID().setValue(iban.substring(4, 8));
            account.setFinancialInstitutionBranch(branch);
        }
        if (country == Country.AE) {
            var buyer = order.getBilling();
            var supplierParty = invoice.getAccountingSupplierParty().getParty();
            var buyerParty = invoice.getAccountingCustomerParty().getParty();
            invoice.getCustomizationID().setValue("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-AE-1p0");
            addUaePriceDetails(invoice);
            extension.getRoutingDetails().setReceiverDetails(buyer.getPeppolScheme().trim() + ":" + buyer.getPeppolEndpoint().trim());
            setEmirate(supplierParty.getPostalAddress(), emirate(store.getZone(), store.getStorestateprovince()));
            setEmirate(buyerParty.getPostalAddress(), emirate(buyer.getZone(), buyer.getState()));
            var delivery = order.getDelivery();
            if (delivery != null && delivery.getCountry() != null) {
                setEmirate(invoice.getDelivery().getFirst().getDeliveryLocation().getAddress(),
                        emirate(delivery.getZone(), delivery.getState()));
            }
            if (validVat(country.name(), buyer.getVatNumber()) && buyerParty.getPartyTaxScheme().isEmpty()) {
                buyerParty.getPartyTaxScheme().add(PeppolOrderInvoice.vatScheme(buyer.getVatNumber()));
            }
        }
    }

    private static void addUaePriceDetails(InvoiceType invoice) {
        for (var line : invoice.getInvoiceLine()) {
            var price = line.getPrice();
            var baseQuantity = new BaseQuantityType();
            baseQuantity.setValue(BigDecimal.ONE);
            baseQuantity.setUnitCode(line.getInvoicedQuantity().getUnitCode());
            price.setBaseQuantity(baseQuantity);

            var netPrice = price.getPriceAmount();
            var grossPrice = new BaseAmountType();
            grossPrice.setValue(netPrice.getValue());
            grossPrice.setCurrencyID(netPrice.getCurrencyID());
            var discount = new AmountType();
            discount.setValue(BigDecimal.ZERO);
            discount.setCurrencyID(netPrice.getCurrencyID());
            var priceDetails = new AllowanceChargeType();
            priceDetails.setChargeIndicator(new ChargeIndicatorType());
            priceDetails.getChargeIndicator().setValue(false);
            priceDetails.setAmount(discount);
            priceDetails.setBaseAmount(grossPrice);
            price.getAllowanceCharge().add(priceDetails);
        }
    }

    private static void setEmirate(AddressType address, String code) {
        var subdivision = new CountrySubentityType();
        subdivision.setValue(code);
        address.setCountrySubentity(subdivision);
    }

    public static String emirate(Zone zone, String state) {
        String value = zone == null ? state : zone.getCode();
        return switch (StringUtils.trimToEmpty(value).toUpperCase(Locale.ROOT)) {
            case "AZ", "AE-AZ", "AUH", "ABU DHABI" -> "AUH";
            case "DU", "AE-DU", "DXB", "DUBAI" -> "DXB";
            case "SH", "AE-SH", "SHJ", "SHARJAH" -> "SHJ";
            case "UQ", "AE-UQ", "UAQ", "UMM AL QUWAIN" -> "UAQ";
            case "FU", "AE-FU", "FUJ", "FUJAIRAH" -> "FUJ";
            case "AJ", "AE-AJ", "AJM", "AJMAN" -> "AJM";
            case "RK", "AE-RK", "RAK", "RAS AL KHAIMAH" -> "RAK";
            default -> null;
        };
    }
}
