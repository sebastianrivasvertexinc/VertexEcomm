package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.*;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.*;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import org.apache.commons.lang3.StringUtils;


final class PeppolOrderInvoice {
    record Seller(String sender, String scheme, String endpoint, String vat, String iban) { }

    private PeppolOrderInvoice() {
    }

    static String invoiceSetting(String key) {
        return switch (key) {
            case "InvoiceTypeCode" -> "380";
            case "TaxCategoryId" -> "S";
            case "TaxSchemeID" -> "VAT";
            case "DecimalScale", "DecimalScalePercent" -> "2";
            default -> "";
        };
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, MerchantStore store,
            String receiver, Seller seller, String buyerReference) {
        invoice.setIssueTime(null);
        invoice.getNote().clear();
        var routing = extension.getRoutingDetails();
        routing.setSender(seller.sender().trim());
        routing.setReceiver(receiver);
        var billing = order.getBilling();
        var supplier = invoice.getAccountingSupplierParty().getParty();
        supplier.getPartyName().getFirst().getName().setValue(store.getStorename());
        boolean facturaE = Route.SPAIN_B2G.receiver().equals(receiver);
        supplier.setEndpointID(facturaE ? null : endpoint(seller.scheme(), seller.endpoint()));
        supplier.getPartyTaxScheme().getFirst().getCompanyID().setValue(compact(seller.vat()));
        supplier.getPartyLegalEntity().getFirst().setCompanyID(null);
        supplier.getPostalAddress().setCountrySubentity(null);
        supplier.getContact().setTelefax(null);

        var buyer = invoice.getAccountingCustomerParty().getParty();
        buyer.setEndpointID(facturaE ? null : endpoint(billing.getPeppolScheme(), billing.getPeppolEndpoint()));
        buyer.getPartyName().getFirst().getName().setValue(billing.getCompany().trim());
        buyer.getPartyLegalEntity().getFirst().getRegistrationName().setValue(billing.getCompany().trim());
        buyer.getPartyLegalEntity().getFirst().setCompanyID(null);
        buyer.getPostalAddress().setCountrySubentity(null);
        if (StringUtils.isBlank(billing.getTelephone())) {
            buyer.getContact().setTelephone(null);
        }
        if (StringUtils.isBlank(order.getCustomerEmailAddress())) {
            buyer.getContact().setElectronicMail(null);
        }
        invoice.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
        buyer.getPartyTaxScheme().clear();
        if (facturaE || EInvoiceRouting.verifiedBusiness(billing)) {
            buyer.getPartyTaxScheme().add(vatScheme(billing.getVatNumber()));
        }
        invoice.getBuyerReference().setValue(buyerReference);

        var delivery = invoice.getDelivery().getFirst();
        delivery.setActualDeliveryDate(null);
        var shipTo = order.getDelivery();
        if (shipTo != null && shipTo.getCountry() != null) {
            var address = new AddressType();
            address.setStreetName(new StreetNameType());
            address.getStreetName().setValue(shipTo.getAddress());
            address.setCityName(new CityNameType());
            address.getCityName().setValue(shipTo.getCity());
            address.setPostalZone(new PostalZoneType());
            address.getPostalZone().setValue(shipTo.getPostalCode());
            address.setCountry(new CountryType());
            address.getCountry().setIdentificationCode(new IdentificationCodeType());
            address.getCountry().getIdentificationCode().setValue(shipTo.getCountry().getIsoCode());
            delivery.getDeliveryLocation().setAddress(address);
        }

        var payment = invoice.getPaymentMeans().getFirst();
        payment.getPaymentMeansCode().setValue("58");
        payment.getPaymentMeansCode().setName(null);
        payment.getPaymentID().getFirst().setValue(invoice.getID().getValue());
        payment.getPayeeFinancialAccount().getID().setValue(compact(seller.iban()));
        payment.getPayeeFinancialAccount().getName().setValue(store.getStorename());
        payment.getPayeeFinancialAccount().setFinancialInstitutionBranch(null);
        invoice.getPaymentTerms().clear();
    }

    static String compact(String value) {
        return StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(java.util.Locale.ROOT);
    }

    static PartyTaxSchemeType vatScheme(String number) {
        var vat = new PartyTaxSchemeType();
        vat.setCompanyID(new CompanyIDType());
        vat.getCompanyID().setValue(compact(number));
        vat.setTaxScheme(new TaxSchemeType());
        vat.getTaxScheme().setID(new IDType());
        vat.getTaxScheme().getID().setValue("VAT");
        return vat;
    }

    private static EndpointIDType endpoint(String scheme, String id) {
        var endpoint = new EndpointIDType();
        endpoint.setSchemeID(scheme.trim());
        endpoint.setValue(id.trim());
        return endpoint;
    }
}
