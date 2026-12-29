package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CitySubdivisionNameType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;
import java.util.Set;

/** Vertex VRBL input for domestic RO e-Factura sales invoices. */
public final class RomaniaInvoice {
    public static final String PROFILE = "urn:vertexinc:vrbl:billing:1";
    public static final String CUSTOMIZATION = PROFILE + "#Invoice#VRBL-Invoice-RO-1p0";
    public static final String SALES_INVOICE = "380";

    private static final Set<String> COUNTIES = Set.of("AB", "AG", "AR", "B", "BC", "BH", "BN", "BR", "BT", "BV",
            "BZ", "CJ", "CL", "CS", "CT", "CV", "DB", "DJ", "GJ", "GL", "GR", "HD", "HR", "IF", "IL", "IS",
            "MH", "MM", "MS", "NT", "OT", "PH", "SB", "SJ", "SM", "SV", "TL", "TM", "TR", "VL", "VN", "VS");

    private RomaniaInvoice() {}

    public static String taxId(String value) {
        return StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT);
    }

    public static boolean validBuyerTaxId(String value) {
        return taxId(value).matches("(RO)?[1-9][0-9]{1,9}");
    }

    private static String zoneCode(Zone zone) {
        return zone == null ? null : zone.getCode();
    }

    private static String county(String zone, String state) {
        String code = StringUtils.trimToEmpty(StringUtils.defaultIfBlank(zone, state))
                .toUpperCase(Locale.ROOT).replaceFirst("^RO-", "");
        if (!COUNTIES.contains(code)) {
            throw new IllegalArgumentException("Enter the Romanian county as an ISO code such as RO-CT or RO-B.");
        }
        return "RO-" + code;
    }

    public static void validateAddress(String street, String city, String postalCode, String zone, String state) {
        if (StringUtils.isAnyBlank(street, city) || !StringUtils.trimToEmpty(postalCode).matches("[0-9]{6}")) {
            throw new IllegalArgumentException("Enter the Romanian street, city and six-digit postal code.");
        }
        if ("RO-B".equals(county(zone, state)) && !postalCode.trim().matches("0[1-6][0-9]{4}")) {
            throw new IllegalArgumentException("Enter a Bucharest postal code beginning with the sector prefix 01 to 06.");
        }
    }

    static void validateSeller(MerchantStore seller) {
        if (!taxId(seller.getVatNumber()).matches("RO[1-9][0-9]{1,9}")
                || seller.getCurrency() == null || !"RON".equals(seller.getCurrency().getCode())
                || StringUtils.isBlank(seller.getStorename())) {
            throw new IllegalArgumentException("Set the Romanian seller name, RO VAT ID and RON currency in Store Details.");
        }
        validateAddress(seller.getStoreaddress(), seller.getStorecity(), seller.getStorepostalcode(),
                zoneCode(seller.getZone()), seller.getStorestateprovince());
    }

    static void validateBuyer(Billing buyer) {
        if (!validBuyerTaxId(buyer.getVatNumber())) {
            throw new IllegalArgumentException("Enter the Romanian buyer VAT ID with its RO prefix or the fiscal code without a prefix.");
        }
        validateAddress(buyer.getAddress(), buyer.getCity(), buyer.getPostalCode(), zoneCode(buyer.getZone()), buyer.getState());
    }

    static void useConfiguredExampleBuyer(Route route, TaxConfiguration config, Billing buyer) {
        String suffix = route.authority() ? "B2G" : "B2B";
        String id = HardcodedValueFetcher.sandboxValue("RO", "BuyerTaxId" + suffix, config);
        String name = HardcodedValueFetcher.sandboxValue("RO", "BuyerName" + suffix, config);
        String street = HardcodedValueFetcher.sandboxValue("RO", "BuyerStreet" + suffix, config);
        String city = HardcodedValueFetcher.sandboxValue("RO", "BuyerCity" + suffix, config);
        String postal = HardcodedValueFetcher.sandboxValue("RO", "BuyerPostalCode" + suffix, config);
        String state = HardcodedValueFetcher.sandboxValue("RO", "BuyerState" + suffix, config);
        String reference = HardcodedValueFetcher.sandboxValue("RO", "BuyerReferenceB2G", config);
        if (!validBuyerTaxId(id) || StringUtils.isAnyBlank(name, street, city, postal, state)
                || route.authority() && reference.isBlank()) return;

        buyer.setVatNumber(id);
        buyer.setCompany(name);
        buyer.setAddress(street);
        buyer.setCity(city);
        buyer.setPostalCode(postal);
        buyer.setState(state);
        buyer.setBuyerReference(route.authority() ? reference : null);
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, MerchantStore seller, Billing billing) {
        invoice.getCustomizationID().setValue(CUSTOMIZATION);
        invoice.getProfileID().setValue(PROFILE);
        String sellerVat = taxId(seller.getVatNumber());
        extension.getRoutingDetails().setSender(sellerVat);
        extension.getRoutingDetails().setReceiverDetails(null);
        extension.setProcessDetails(null);

        var supplier = invoice.getAccountingSupplierParty().getParty();
        var buyer = invoice.getAccountingCustomerParty().getParty();
        applyAddress(supplier, zoneCode(seller.getZone()), seller.getStorestateprovince());
        applyAddress(buyer, zoneCode(billing.getZone()), billing.getState());
        supplier.getPartyTaxScheme().getFirst().getCompanyID().setValue(sellerVat);
        supplier.getPartyLegalEntity().getFirst().setCompanyID(null);

        String buyerId = taxId(billing.getVatNumber());
        var legal = buyer.getPartyLegalEntity().getFirst();
        if (buyerId.startsWith("RO")) {
            buyer.getPartyTaxScheme().getFirst().getCompanyID().setValue(buyerId);
            String registration = StringUtils.trimToNull(billing.getCompanyRegistrationNumber());
            if (registration == null) legal.setCompanyID(null);
            else legal.getCompanyID().setValue(registration);
        } else {
            buyer.getPartyTaxScheme().clear();
            legal.getCompanyID().setValue(buyerId);
        }

        invoice.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
        if (StringUtils.isBlank(billing.getBuyerReference())) invoice.setBuyerReference(null);
        invoice.getNote().clear();
        invoice.getDelivery().clear();
        invoice.getPaymentMeans().clear();
        invoice.getPaymentTerms().clear();
        for (var line : invoice.getInvoiceLine()) {
            line.getTaxTotal().clear();
            line.getPrice().setUBLExtensions(null);
            line.setItemPriceExtension(null);
        }
    }

    private static void applyAddress(PartyType party, String zone, String state) {
        var address = party.getPostalAddress();
        String code = county(zone, state);
        address.getCountrySubentity().setValue(code);
        String postal = address.getPostalZone().getValue().trim();
        address.getPostalZone().setValue(postal);
        if ("RO-B".equals(code)) {
            var sector = new CitySubdivisionNameType();
            sector.setValue("VRBL:RO:SECTOR" + postal.charAt(1));
            address.setCitySubdivisionName(sector);
        }
    }
}
