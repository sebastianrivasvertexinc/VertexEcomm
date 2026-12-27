package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AttachmentType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.DocumentReferenceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.ExternalReferenceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyIdentificationType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.ProjectReferenceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.DocumentDescriptionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.EndpointIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.URIType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.attributes.OrderAttribute;
import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.util.List;

/** Vertex VRBL input for domestic Greek public-authority goods invoices. */
public final class GreeceInvoice {
    private GreeceInvoice() {}

    public static boolean validVat(String value) {
        String vat = StringUtils.trimToEmpty(value);
        return vat.startsWith("EL") && validTin(vat.substring(2));
    }

    public static boolean validEndpoint(String scheme, String endpoint) {
        return "9933".equals(StringUtils.trimToEmpty(scheme)) && validTin(StringUtils.trimToEmpty(endpoint));
    }

    private static boolean validTin(String tin) {
        if (!tin.matches("[0-9]{9}") || "000000000".equals(tin)) return false;
        int sum = 0;
        for (int index = 0; index < 8; index++) {
            sum += (tin.charAt(index) - '0') << (8 - index);
        }
        return sum % 11 % 10 == tin.charAt(8) - '0';
    }

    static void validateSeller(MerchantStore store) {
        if (!validVat(store.getVatNumber()) || store.getCurrency() == null || !"EUR".equals(store.getCurrency().getCode())
                || StringUtils.isAnyBlank(store.getStorename(), store.getStoreaddress(), store.getStorecity(), store.getStorepostalcode())) {
            throw new IllegalArgumentException("Enter the Greek seller's registered name, address, EL VAT ID and EUR currency.");
        }
    }

    static void validateBuyer(Billing buyer) {
        if (buyer.getBuyerType() != InvoiceBuyerType.PUBLIC_AUTHORITY
                || !"GR".equals(EInvoiceRouting.countryCode(buyer.getCountry()))
                || !validVat(buyer.getVatNumber()) || !validEndpoint(buyer.getPeppolScheme(), buyer.getPeppolEndpoint())
                || StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(),
                    buyer.getPostalCode(), buyer.getBuyerReference())) {
            throw new IllegalArgumentException("Enter the Greek authority's name, address, EL VAT ID, 9933 endpoint and buyer reference.");
        }
    }

    private static final String INSTALLATION = "gr.aade.installationSerialNumber";
    private static final String SERIES = "gr.aade.invoiceSeries";
    private static final String MARK = "gr.aade.mark";
    private static final String INVOICE_URL = "gr.aade.invoiceUrl";
    private static final String AUTHORITY = "gr.procurement.authorityCode";
    private static final String PROJECT = "gr.procurement.projectReference";
    private static final String CONTRACT = "gr.procurement.contractReference";

    static void addSampleRegistration(Order order) {
        addAttribute(order, INSTALLATION, "99887744");
        addAttribute(order, SERIES, "AB789");
        addAttribute(order, MARK, "1234");
        addAttribute(order, INVOICE_URL, "https://example.test/mydata/invoice/1234");
        addAttribute(order, AUTHORITY, "1000.00000.0000");
        addAttribute(order, PROJECT, "2|2026ΕΠ00000001");
        addAttribute(order, CONTRACT, "0");
    }

    private static void addAttribute(Order order, String key, String value) {
        var attribute = new OrderAttribute();
        attribute.setOrder(order);
        attribute.setKey(key);
        attribute.setValue(value);
        order.getOrderAttributes().add(attribute);
    }

    private static String registrationValue(Order order, String key) {
        var values = order.getOrderAttributes().stream().filter(attribute -> key.equals(attribute.getKey())).toList();
        if (values.size() != 1 || StringUtils.isBlank(values.getFirst().getValue())) {
            throw new IllegalArgumentException("Missing or ambiguous Greek invoice field " + key + ".");
        }
        return values.getFirst().getValue().trim();
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, String sellerVat) {
        String installation = registrationValue(order, INSTALLATION);
        String series = registrationValue(order, SERIES);
        String mark = registrationValue(order, MARK);
        URI url = URI.create(registrationValue(order, INVOICE_URL));
        String authority = registrationValue(order, AUTHORITY);
        String project = registrationValue(order, PROJECT);
        String contract = registrationValue(order, CONTRACT);
        if (!installation.matches("[0-9]+") || !mark.matches("0*[1-9][0-9]*")
                || url.getHost() == null || url.getUserInfo() != null
                || !("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()))) {
            throw new IllegalArgumentException("Enter the AADE installation number, positive MARK and absolute invoice URL.");
        }
        if (!"EUR".equals(invoice.getDocumentCurrencyCode().getValue())) {
            throw new IllegalArgumentException("Greek checkout invoices require EUR.");
        }
        if (!project.matches("[123]\\|[^|\\s]+")) {
            throw new IllegalArgumentException("Enter the authority's project reference with its budget type, for example 2|2026ΕΠ00000001.");
        }
        extension.setInstallationSerialNumber(installation);
        extension.setInvoiceSeries(series);
        extension.setInvoiceSubtypeCode("VRBL:GR:1.1");
        extension.getRoutingDetails().setSender(sellerVat);
        extension.getRoutingDetails().setReceiverDetails(null);
        extension.setProcessDetails(null);
        invoice.getAdditionalDocumentReference().add(reference(mark, "VRBL:GR:MARK"));
        var urlReference = reference(mark, "VRBL:GR:INVOICEURL");
        var external = new ExternalReferenceType();
        external.setURI(new URIType());
        external.getURI().setValue(url.toASCIIString());
        urlReference.setAttachment(new AttachmentType());
        urlReference.getAttachment().setExternalReference(external);
        invoice.getAdditionalDocumentReference().add(urlReference);
        var projectReference = new ProjectReferenceType();
        projectReference.setID(id(project));
        invoice.getProjectReference().add(projectReference);
        var contractReference = new DocumentReferenceType();
        contractReference.setID(id(contract));
        invoice.getContractDocumentReference().add(contractReference);
        invoice.setOrderReference(null);

        var supplier = invoice.getAccountingSupplierParty().getParty();
        supplier.setEndpointID(new EndpointIDType());
        supplier.getEndpointID().setSchemeID("9933");
        supplier.getEndpointID().setValue(sellerVat.substring(2));
        var buyer = invoice.getAccountingCustomerParty().getParty();
        var buyerId = new PartyIdentificationType();
        buyerId.setID(id(authority));
        buyer.getPartyIdentification().add(buyerId);
        buyer.getPartyTaxScheme().getFirst().getCompanyID().setValue(order.getBilling().getVatNumber().trim());
        for (PartyType party : List.of(supplier, buyer)) {
            party.getPostalAddress().setCountrySubentity(null);
            party.getPartyLegalEntity().getFirst().setCompanyID(null);
            party.getPartyTaxScheme().getFirst().setRegistrationName(null);
        }
        invoice.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
        invoice.getDelivery().clear();
        invoice.getNote().clear();
        invoice.getPaymentMeans().clear();
        invoice.getPaymentTerms().clear();
        for (var line : invoice.getInvoiceLine()) {
            line.getTaxTotal().clear();
            line.getPrice().setUBLExtensions(null);
            line.setItemPriceExtension(null);
        }
    }

    private static DocumentReferenceType reference(String identifier, String type) {
        var reference = new DocumentReferenceType();
        reference.setID(id(identifier));
        var description = new DocumentDescriptionType();
        description.setValue(type);
        reference.getDocumentDescription().add(description);
        return reference;
    }

    private static IDType id(String value) {
        var id = new IDType();
        id.setValue(value);
        return id;
    }
}
