package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.FranceFlux;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AddressType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AllowanceChargeType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.BranchType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PeriodType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.AmountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.BaseAmountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.BaseQuantityType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.ChargeIndicatorType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CompanyIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CountrySubentityType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.EndDateType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.PaymentChannelCodeType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyIdentificationType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.StartDateType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.TaxInclusiveLineExtensionAmountType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Locale;

public final class PeppolCheckoutInvoice {
    public static final String AE_PROFILE = "urn:vertexinc:vrbl:billing:1";
    public static final String AE_CUSTOMIZATION = AE_PROFILE + "#Invoice#VRBL-Invoice-AE-1p0";
    public static final String JP_CUSTOMIZATION = "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-JP-1p0";
    public static final String JP_PROFILE = "urn:vertexinc:vrbl:billing:1";
    public static final String AU_CUSTOMIZATION = "urn:vertexinc:billing:1#Invoice#VRBL-Invoice-AU-1p0";
    public static final String AU_PROFILE = "urn:vertexinc:billing:1";
    private static final int[] ABN_WEIGHTS = {10, 1, 3, 5, 7, 9, 11, 13, 15, 17, 19};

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
        JP("JPY", "japan", Route.JAPAN_B2G, Route.JAPAN_B2G.receiver()),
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
            return this != ES && this != AE && this != DK && this != IS && this != JP;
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
            case AU -> validAustralianAbn(value);
            case ES -> value.matches("ES[A-Z0-9][0-9]{7}[A-Z0-9]");
            case SI -> value.matches("SI[0-9]{8}");
            case DK -> value.matches("DK[0-9]{8}");
            case EE -> value.matches("EE[0-9]{9}");
            case FR -> value.matches("FR[A-Z0-9]{2}[0-9]{9}");
            case HR -> value.matches("HR[0-9]{11}");
            case FI -> value.matches("FI[0-9]{8}");
            case JP -> value.matches("T[0-9]{13}");
            case IS -> value.matches("IS[0-9]{5,6}");
            case LV -> value.matches("LV[0-9]{11}");
            case LU -> value.matches("LU[0-9]{8}");
            case LT -> value.matches("LT([0-9]{9}|[0-9]{12})");
            case NO -> value.matches("NO[0-9]{9}MVA");
            case GB -> value.matches("GB([0-9]{9}([0-9]{3})?|(GD|HA)[0-9]{3})");
            case IE -> value.matches("IE([0-9]{7}[A-Z]{1,2}|[0-9][A-Z][0-9]{5}[A-Z])");
            case AE -> value.matches("1[0-9]{12}03");
        };
    }

    private static boolean validAustralianAbn(String value) {
        if (!value.matches("[0-9]{11}")) return false;
        int sum = -10;
        for (int index = 0; index < ABN_WEIGHTS.length; index++) {
            sum += (value.charAt(index) - '0') * ABN_WEIGHTS[index];
        }
        return sum % 89 == 0;
    }

    public static boolean validSeller(TaxConfiguration configuration, MerchantStore store) {
        Country country = Country.forCode(EInvoiceRouting.countryCode(store.getCountry()));
        if (country == null) return false;
        String iban = PeppolOrderInvoice.compact(configuration.getPeppolCheckoutPayeeIban());
        return (country == Country.IS || country == Country.JP || StringUtils.isNotBlank(configuration.getPeppolCheckoutSender()))
                && StringUtils.isNoneBlank(store.getStorename(),
                store.getStoreaddress(), store.getStorecity(),
                store.getStorephone(), store.getStoreEmailAddress())
                && (country == Country.AE ? emirate(store.getZone(), store.getStorestateprovince()) != null
                        && StringUtils.isNoneBlank(configuration.getUaeSellerTradeLicense(), configuration.getUaeSellerLicensingAuthority())
                        : StringUtils.isNotBlank(store.getStorepostalcode()))
                && validVat(country.name(), store.getVatNumber())
                && validSellerEndpoint(country, configuration.getPeppolCheckoutSellerScheme(), configuration.getPeppolCheckoutSellerEndpoint())
                && (country != Country.FR || (!FranceFlux.bic(configuration).isEmpty()
                        && configuration.getPeppolCheckoutSellerEndpoint().trim().startsWith(FranceFlux.siren(store.getVatNumber()))))
                && (country == Country.AU || country == Country.JP || country == Country.AE && iban.isEmpty() || (iban.matches(switch (country) {
                    case AU, JP -> "";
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
            case AU -> "0151".equals(scheme.trim()) && validAustralianAbn(endpoint.trim());
            case AE -> "0235".equals(scheme.trim()) && endpoint.trim().matches("[0-9]{10}");
            case DK -> switch (scheme.trim()) {
                case "0184" -> endpoint.trim().matches("(?:DK)?[0-9]{8}");
                case "0198" -> endpoint.trim().matches("DK[0-9]{8}");
                case "0088" -> validGln(endpoint.trim());
                default -> false;
            };
            case JP -> switch (scheme.trim()) {
                case "0188" -> endpoint.trim().matches("[0-9]{13}");
                case "0221" -> endpoint.trim().matches("T[0-9]{13}");
                default -> false;
            };
            case IS -> "0196".equals(scheme.trim()) && endpoint.trim().matches("[0-9]{10}");
            case NO -> "0192".equals(scheme.trim()) && endpoint.trim().matches("[0-9]{9}");
            case IE -> switch (scheme.trim()) {
                case "9935" -> endpoint.trim().equals(PeppolOrderInvoice.compact(endpoint)) && validVat("IE", endpoint);
                case "0088" -> validGln(endpoint.trim());
                default -> false;
            };
            default -> true;
        };
    }

    public static boolean validDenmarkEndpoint(Route route, String scheme, String endpoint) {
        return validEndpoint(Country.DK, scheme, endpoint)
                && (route != Route.DENMARK_B2B || "0088".equals(scheme.trim())
                    || ("0184".equals(scheme.trim()) && endpoint.trim().startsWith("DK")));
    }

    static boolean validGln(String value) {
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
                        && (!StringUtils.isNoneBlank(delivery.getAddress(), delivery.getCity())
                            || emirate(delivery.getZone(), delivery.getState()) == null))
                || !validUaeBuyerTax(buyer.getPeppolEndpoint(), buyer.getVatNumber())
                || (order.getPaymentType() == PaymentType.DIRECTBANK && StringUtils.isBlank(configuration.getPeppolCheckoutPayeeIban()))
                || tax.data.getlineItems().stream().anyMatch(line -> line.getTaxes().getFirst().getNominalRate() != 0.05))) {
            return null;
        }
        if (country == Country.JP) {
            if (StringUtils.isNotBlank(buyer.getVatNumber()) && !validVat("JP", buyer.getVatNumber())) return null;
            if (tax.data.getlineItems().stream().anyMatch(line -> {
                double rate = line.getTaxes().getFirst().getNominalRate();
                return rate != 0.08 && rate != 0.10;
            })) return null;
            if (buyer.getBuyerType() == InvoiceBuyerType.BUSINESS) return country;
        }
        if (buyer.getBuyerType() == InvoiceBuyerType.BUSINESS && !country.authorityOnly()
                && (country == Country.AE || validVat(country.name(), buyer.getVatNumber()))
                && (country != Country.DK || (validDenmarkEndpoint(Route.DENMARK_B2B,
                        buyer.getPeppolScheme(), buyer.getPeppolEndpoint())
                    && validDenmarkEndpoint(Route.DENMARK_B2B, configuration.getPeppolCheckoutSellerScheme(),
                            configuration.getPeppolCheckoutSellerEndpoint())))
                && (country == Country.AE || EInvoiceRouting.verifiedBusiness(buyer))) {
            return country;
        }
        if (buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                && StringUtils.isNotBlank(buyer.getBuyerReference())
                && (country != Country.AU || StringUtils.isBlank(buyer.getVatNumber()) || validVat("AU", buyer.getVatNumber()))
                && (country != Country.IS || StringUtils.isBlank(buyer.getVatNumber()) || validVat("IS", buyer.getVatNumber()))
                && (country != Country.FR || buyer.getBuyerReference().trim().length() <= 50)) {
            return country;
        }
        return null;
    }

    static boolean supportsReceiver(String receiver) {
        if (Route.SPAIN_B2G.receiver().equals(receiver) || Route.DENMARK_B2B.receiver().equals(receiver)) return true;
        for (Country country : Country.values()) {
            if (country.receiver.equals(receiver)) return true;
        }
        return false;
    }

    public static boolean validBuyerEndpoint(Country country, String scheme, String endpoint) {
        return validEndpoint(country, scheme, endpoint);
    }

    public static boolean validUaeBuyerTax(String endpoint, String vat) {
        return StringUtils.isBlank(vat)
                ? StringUtils.trimToEmpty(endpoint).matches("1[0-9]{9}") : validVat("AE", vat);
    }

    private static CompanyIDType icelandRegistration(String endpoint) {
        var registration = new CompanyIDType();
        registration.setSchemeID("0196");
        registration.setValue(endpoint.trim());
        return registration;
    }

    private static CompanyIDType australianRegistration(String abn) {
        var registration = new CompanyIDType();
        registration.setSchemeID("0151");
        registration.setValue(PeppolOrderInvoice.compact(abn));
        return registration;
    }

    public static String japanSender(String vat) {
        return validVat("JP", vat) ? PeppolOrderInvoice.compact(vat).substring(1) : "";
    }

    public static String peppolBisCustomization(String country) {
        return "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-" + country + "-PeppolBIS-3p0";
    }

    static Path previewDirectory(Country country) {
        return Path.of(country.directory + "-invoice-preview");
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            TaxConfiguration configuration, Country country, String receiver) {
        String sender = switch (country) {
            case JP -> japanSender(store.getVatNumber());
            case IS -> PeppolOrderInvoice.compact(store.getVatNumber());
            default -> configuration.getPeppolCheckoutSender();
        };
        var seller = new PeppolOrderInvoice.Seller(sender,
                configuration.getPeppolCheckoutSellerScheme(), configuration.getPeppolCheckoutSellerEndpoint(),
                store.getVatNumber(), configuration.getPeppolCheckoutPayeeIban());
        String buyerReference = order.getBilling().getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY
                ? order.getBilling().getBuyerReference().trim() : order.getId().toString();
        PeppolOrderInvoice.apply(invoice, extension, order, store, receiver, seller, buyerReference);
        if (country == Country.JP) {
            invoice.getCustomizationID().setValue(JP_CUSTOMIZATION);
            invoice.getProfileID().setValue(JP_PROFILE);
            var period = new PeriodType();
            period.setStartDate(new StartDateType());
            period.setEndDate(new EndDateType());
            period.getStartDate().setValue(invoice.getIssueDate().getValue());
            period.getEndDate().setValue(invoice.getIssueDate().getValue());
            invoice.getInvoicePeriod().add(period);
            extension.getRoutingDetails().setReceiverDetails(null);
            invoice.getPaymentMeans().clear();
            var buyerTax = invoice.getAccountingCustomerParty().getParty().getPartyTaxScheme();
            buyerTax.clear();
            if (validVat("JP", order.getBilling().getVatNumber())) {
                buyerTax.add(PeppolOrderInvoice.vatScheme(order.getBilling().getVatNumber()));
            }
            for (var line : invoice.getInvoiceLine()) {
                line.getTaxTotal().clear();
                line.getPrice().setUBLExtensions(null);
                line.setItemPriceExtension(null);
            }
        }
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
            extension.getRoutingDetails().setReceiverDetails(null);
            invoice.getAccountingSupplierParty().getParty().getPartyLegalEntity().getFirst()
                    .setCompanyID(icelandRegistration(seller.endpoint()));
            invoice.getAccountingCustomerParty().getParty().getPartyLegalEntity().getFirst()
                    .setCompanyID(icelandRegistration(buyer.getPeppolEndpoint()));
            var buyerTaxSchemes = invoice.getAccountingCustomerParty().getParty().getPartyTaxScheme();
            if (buyerTaxSchemes.isEmpty() && validVat("IS", buyer.getVatNumber())) {
                buyerTaxSchemes.add(PeppolOrderInvoice.vatScheme(buyer.getVatNumber()));
            }
            invoice.getPaymentMeans().getFirst().getPaymentMeansCode().setValue("31");
        }
        if (country == Country.NO || country == Country.GB) {
            invoice.getPaymentMeans().getFirst().getPaymentMeansCode().setValue("30");
        }
        if (country == Country.AU) {
            invoice.getCustomizationID().setValue(AU_CUSTOMIZATION);
            invoice.getProfileID().setValue(AU_PROFILE);
            extension.getRoutingDetails().setReceiverDetails(null);
            invoice.getPaymentMeans().clear();
            var supplier = invoice.getAccountingSupplierParty().getParty();
            var buyer = invoice.getAccountingCustomerParty().getParty();
            supplier.getPartyLegalEntity().getFirst().setCompanyID(australianRegistration(seller.vat()));
            var billing = order.getBilling();
            String buyerAbn = StringUtils.defaultIfBlank(billing.getVatNumber(), billing.getPeppolEndpoint());
            buyer.getPartyLegalEntity().getFirst().setCompanyID(australianRegistration(buyerAbn));
            supplier.getPartyTaxScheme().getFirst().getTaxScheme().getID().setValue("GST");
            buyer.getPartyTaxScheme().clear();
            for (var line : invoice.getInvoiceLine()) {
                line.getTaxTotal().clear();
                line.getPrice().setUBLExtensions(null);
                line.setItemPriceExtension(null);
            }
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
            boolean oioubl = Route.DENMARK_B2B.receiver().equals(receiver);
            var supplier = invoice.getAccountingSupplierParty().getParty();
            var buyer = invoice.getAccountingCustomerParty().getParty();
            var billing = order.getBilling();
            extension.getRoutingDetails().setSender(PeppolOrderInvoice.compact(seller.vat()));
            extension.getRoutingDetails().setReceiverDetails(null);
            addDenmarkPartyId(supplier, PeppolOrderInvoice.compact(seller.vat()));
            if (StringUtils.isAllBlank(billing.getFirstName(), billing.getLastName())) buyer.getContact().setName(null);
            if (oioubl) {
                var contactId = new IDType();
                contactId.setValue(StringUtils.defaultIfBlank(StringUtils.trimToNull(order.getCustomerEmailAddress()), "-"));
                buyer.getContact().setID(contactId);
            }
            if (validVat("DK", billing.getVatNumber())) {
                String vat = PeppolOrderInvoice.compact(billing.getVatNumber());
                var registration = new CompanyIDType();
                registration.setSchemeID("0184");
                registration.setValue(vat);
                buyer.getPartyLegalEntity().getFirst().setCompanyID(registration);
                if (buyer.getPartyTaxScheme().isEmpty()) buyer.getPartyTaxScheme().add(PeppolOrderInvoice.vatScheme(vat));
                if (oioubl) addDenmarkPartyId(buyer, vat);
            }
            var payment = invoice.getPaymentMeans().getFirst();
            payment.getPaymentMeansCode().setValue("42");
            if (oioubl) {
                var channel = new PaymentChannelCodeType();
                channel.setValue("DK:BANK");
                payment.setPaymentChannelCode(channel);
            }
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
            invoice.getCustomizationID().setValue(AE_CUSTOMIZATION);
            invoice.getProfileID().setValue(AE_PROFILE);
            extension.setSupplyThroughEcommerceIndicator(true);
            var payment = invoice.getPaymentMeans().getFirst();
            payment.getPaymentMeansCode().setValue(switch (order.getPaymentType()) {
                case DIRECTBANK -> "30";
                case CREDITCARD -> "54";
                case PAYPAL -> "68";
                case null, default -> "1";
            });
            if (order.getPaymentType() != PaymentType.DIRECTBANK) payment.setPayeeFinancialAccount(null);
            var licence = new CompanyIDType();
            licence.setValue(configuration.getUaeSellerTradeLicense().trim());
            licence.setSchemeAgencyID("TL");
            licence.setSchemeAgencyName(configuration.getUaeSellerLicensingAuthority().trim());
            supplierParty.getPartyLegalEntity().getFirst().setCompanyID(licence);
            addUaePriceDetails(invoice);
            extension.getRoutingDetails().setReceiverDetails(buyer.getPeppolScheme().trim() + ":" + buyer.getPeppolEndpoint().trim());
            setEmirate(supplierParty.getPostalAddress(), emirate(store.getZone(), store.getStorestateprovince()));
            setEmirate(buyerParty.getPostalAddress(), emirate(buyer.getZone(), buyer.getState()));
            var delivery = order.getDelivery();
            if (delivery != null && delivery.getCountry() != null) {
                setEmirate(invoice.getDelivery().getFirst().getDeliveryLocation().getAddress(),
                        emirate(delivery.getZone(), delivery.getState()));
            } else {
                invoice.getDelivery().getFirst().getDeliveryLocation().setAddress(buyerParty.getPostalAddress());
            }
            buyerParty.getPartyTaxScheme().clear();
            if (validVat(country.name(), buyer.getVatNumber())) {
                buyerParty.getPartyTaxScheme().add(PeppolOrderInvoice.vatScheme(buyer.getVatNumber()));
            }
        }
    }

    private static void addDenmarkPartyId(PartyType party, String vat) {
        var identification = new PartyIdentificationType();
        var id = new IDType();
        id.setSchemeID("0184");
        id.setValue(vat);
        identification.setID(id);
        party.getPartyIdentification().add(identification);
    }

    private static void addUaePriceDetails(InvoiceType invoice) {
        for (var line : invoice.getInvoiceLine()) {
            var gross = new TaxInclusiveLineExtensionAmountType();
            gross.setValue(line.getLineExtensionAmount().getValue()
                    .add(line.getTaxTotal().getFirst().getTaxAmount().getValue()));
            gross.setCurrencyID(line.getLineExtensionAmount().getCurrencyID());
            line.setTaxInclusiveLineExtensionAmount(gross);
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
        if (address.getPostalZone() != null && StringUtils.isBlank(address.getPostalZone().getValue())) {
            address.setPostalZone(null);
        }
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
