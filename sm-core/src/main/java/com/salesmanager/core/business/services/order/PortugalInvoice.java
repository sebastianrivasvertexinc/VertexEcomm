package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AddressLineType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AddressType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.AttachmentType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.DocumentReferenceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyIdentificationType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonaggregatecomponents_2.PartyType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.AccountingCostType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.CityNameType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.DocumentDescriptionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.EmbeddedDocumentBinaryObjectType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.LineIDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.LineType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.PostalZoneType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.StreetNameType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.ExtensionContentType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.UBLExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.UBLExtensionsType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.BillingSoftwareType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.DocumentReferenceExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.ObjectFactory;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.payments.PaymentType;
import org.apache.commons.lang3.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

/** Vertex FE-AP VRBL input for domestic government sales. */
public final class PortugalInvoice {
    public static final String BILLING_ID = "urn:vertexinc:vrbl:billing:1";
    private static final String FIELD_PREFIX = "pt.fiscal.";
    private static final ObjectFactory VRBL = new ObjectFactory();

    private PortugalInvoice() {}

    public static boolean isFiscalAttribute(String key) {
        return key != null && key.startsWith(FIELD_PREFIX);
    }

    public static boolean validVat(String value) {
        String vat = StringUtils.trimToEmpty(value);
        if (!vat.matches("PT[1-9][0-9]{8}")) return false;
        int sum = 0;
        for (int i = 2; i < 10; i++) {
            sum += (vat.charAt(i) - '0') * (11 - i);
        }
        int checkDigit = 11 - sum % 11;
        return (checkDigit >= 10 ? 0 : checkDigit) == vat.charAt(10) - '0';
    }

    public static boolean validPostalCode(String value) {
        return StringUtils.trimToEmpty(value).matches("[1-9][0-9]{3}-[0-9]{3}");
    }

    static void validateSeller(MerchantStore store) {
        if (!validVat(store.getVatNumber()) || store.getCurrency() == null || !"EUR".equals(store.getCurrency().getCode())
                || !validPostalCode(store.getStorepostalcode())
                || StringUtils.isAnyBlank(store.getStorename(), store.getStoreaddress(), store.getStorecity())
                || StringUtils.isAllBlank(store.getStorephone(), store.getStoreEmailAddress())) {
            throw new IllegalArgumentException("Enter the Portuguese seller's registered name, address, VAT ID, contact and EUR currency.");
        }
    }

    static void validateBuyer(Billing buyer) {
        if (buyer == null || buyer.getBuyerType() != InvoiceBuyerType.PUBLIC_AUTHORITY
                || !"PT".equals(EInvoiceRouting.countryCode(buyer.getCountry()))
                || !validVat(buyer.getVatNumber()) || !validPostalCode(buyer.getPostalCode())
                || StringUtils.isAnyBlank(buyer.getCompany(), buyer.getAddress(), buyer.getCity(), buyer.getBuyerReference())
                || buyer.getBuyerReference().trim().length() > 50) {
            throw new IllegalArgumentException("Enter the Portuguese authority's registered name, address, VAT ID and buyer reference.");
        }
    }

    static void apply(InvoiceType invoice, InvoiceExtensionType extension, Order order, boolean sample) {
        if (!"EUR".equals(invoice.getDocumentCurrencyCode().getValue())
                || order.getCurrency() == null || !"EUR".equals(order.getCurrency().getCode())) {
            throw new IllegalArgumentException("Portuguese checkout invoices require an EUR order.");
        }
        if (order.getPaymentType() != PaymentType.CREDITCARD) {
            throw new IllegalArgumentException("Portuguese checkout invoices currently support card payments.");
        }
        invoice.getCustomizationID().setValue(BILLING_ID);
        invoice.getProfileID().setValue(BILLING_ID);
        invoice.getID().setValue(field(order, "invoiceNumber", sample, "FT TEST/1", 50));
        if (!sample) {
            var issueDate = LocalDate.parse(field(order, "issueDate", false, null, 10));
            var xmlDate = invoice.getIssueDate().getValue();
            xmlDate.setYear(issueDate.getYear());
            xmlDate.setMonth(issueDate.getMonthValue());
            xmlDate.setDay(issueDate.getDayOfMonth());
            invoice.setIssueTime(null);
            invoice.getDueDate().setValue((javax.xml.datatype.XMLGregorianCalendar) xmlDate.clone());
        }
        var supplier = invoice.getAccountingSupplierParty().getParty();
        var buyer = invoice.getAccountingCustomerParty().getParty();
        extension.getRoutingDetails().setSender(supplier.getPartyTaxScheme().getFirst().getCompanyID().getValue());
        extension.setProcessDetails(null);
        var software = new BillingSoftwareType();
        software.setNumber(field(order, "softwareNumber", sample, "0000", 50));
        software.setHashCode(field(order, "hash", sample, "TEST", 200));
        software.setDescription(field(order, "softwareDescription", sample, "Illustrative billing software", 200));
        extension.setBillingSoftware(software);

        var document = new DocumentReferenceType();
        var id = new IDType();
        id.setSchemeID("ANG");
        id.setValue(field(order, "atcud", sample, "TESTONLY-1", 50));
        document.setID(id);
        var description = new DocumentDescriptionType();
        description.setValue("QR_CODE");
        document.getDocumentDescription().add(description);
        var attachment = new EmbeddedDocumentBinaryObjectType();
        attachment.setMimeCode("text/plain");
        attachment.setFilename("qr-code.txt");
        attachment.setValue(field(order, "qrContent", sample, "Synthetic QR content for FT TEST/1", 4096)
                .getBytes(StandardCharsets.UTF_8));
        document.setAttachment(new AttachmentType());
        document.getAttachment().setEmbeddedDocumentBinaryObject(attachment);
        invoice.getAdditionalDocumentReference().add(document);

        for (PartyType party : List.of(supplier, buyer)) {
            party.getPostalAddress().setCountrySubentity(null);
            addAddressLine(party.getPostalAddress());
            party.getPartyTaxScheme().getFirst().setRegistrationName(null);
            party.getPartyTaxScheme().getFirst().getCompanyID().setValue(
                    party.getPartyTaxScheme().getFirst().getCompanyID().getValue().trim());
            var legal = party.getPartyLegalEntity().getFirst().getCompanyID();
            legal.setSchemeID("0105");
            legal.setValue(legal.getValue().trim());
            var contact = party.getContact();
            contact.setID(null);
            contact.setTelefax(null);
            if (StringUtils.isBlank(contact.getTelephone().getValue())) contact.setTelephone(null);
            if (StringUtils.isBlank(contact.getElectronicMail().getValue())) contact.setElectronicMail(null);
        }
        String buyerContact = StringUtils.joinWith(" ", order.getBilling().getFirstName(), order.getBilling().getLastName()).trim();
        buyer.getContact().getName().setValue(StringUtils.defaultIfBlank(buyerContact, order.getBilling().getCompany()));
        var buyerId = new PartyIdentificationType();
        buyerId.setID(new IDType());
        buyerId.getID().setSchemeID("0105");
        buyerId.getID().setValue(buyer.getPartyTaxScheme().getFirst().getCompanyID().getValue());
        buyer.getPartyIdentification().add(buyerId);
        var shipment = invoice.getDelivery().getFirst();
        shipment.setActualDeliveryDate(null);
        var recipient = new PartyType();
        recipient.getPartyName().add(buyer.getPartyName().getFirst());
        shipment.setDeliveryParty(recipient);
        var delivery = shipment.getDeliveryLocation();
        var shipTo = order.getDelivery();
        if (shipTo != null) {
            if (!"PT".equals(EInvoiceRouting.countryCode(shipTo.getCountry())) || !validPostalCode(shipTo.getPostalCode())
                    || StringUtils.isAnyBlank(shipTo.getAddress(), shipTo.getCity())) {
                throw new IllegalArgumentException("Enter a complete Portuguese delivery address.");
            }
            var address = new AddressType();
            var billing = buyer.getPostalAddress();
            address.setCountry(billing.getCountry());
            var street = new StreetNameType();
            street.setValue(shipTo.getAddress());
            address.setStreetName(street);
            var city = new CityNameType();
            city.setValue(shipTo.getCity());
            address.setCityName(city);
            var postalCode = new PostalZoneType();
            postalCode.setValue(shipTo.getPostalCode());
            address.setPostalZone(postalCode);
            addAddressLine(address);
            delivery.setAddress(address);
        }
        invoice.getAccountingCustomerParty().setSupplierAssignedAccountID(null);
        invoice.getOrderReference().setSalesOrderID(null);
        invoice.getNote().clear();
        invoice.getPaymentTerms().clear();
        var payment = invoice.getPaymentMeans().getFirst();
        payment.getPaymentMeansCode().setName(null);
        payment.getPaymentMeansCode().setValue("48");
        payment.getPaymentID().clear();
        payment.setPayeeFinancialAccount(null);

        String commitment = field(order, "commitment", sample, "TEST-COMMITMENT", 50);
        for (var line : invoice.getInvoiceLine()) {
            if (line.getItem().getCommodityClassification().isEmpty()) {
                throw new IllegalArgumentException("Each Portuguese invoice line requires a CPV classification.");
            }
            var cost = new AccountingCostType();
            cost.setValue(commitment);
            line.setAccountingCost(cost);
            var commitmentReference = new DocumentReferenceType();
            commitmentReference.setID(new IDType());
            commitmentReference.getID().setSchemeID("VRBL:PT:COMMITMENT");
            commitmentReference.getID().setValue(commitment);
            var referenceExtension = new DocumentReferenceExtensionType();
            String lineKey = "commitmentLine." + line.getID().getValue();
            String commitmentLine = field(order, lineKey, sample, "01", 50, false);
            if (commitmentLine != null) {
                referenceExtension.setLineID(new LineIDType());
                referenceExtension.getLineID().setValue(commitmentLine);
            }
            var content = new ExtensionContentType();
            content.setAny(VRBL.createDocumentReferenceExtension(referenceExtension));
            var ublExtension = new UBLExtensionType();
            ublExtension.setExtensionContent(content);
            commitmentReference.setUBLExtensions(new UBLExtensionsType());
            commitmentReference.getUBLExtensions().getUBLExtension().add(ublExtension);
            line.getDocumentReference().add(commitmentReference);
            line.getTaxTotal().clear();
            line.getPrice().setUBLExtensions(null);
            line.setItemPriceExtension(null);
        }
    }

    private static void addAddressLine(AddressType address) {
        var line = new AddressLineType();
        line.setLine(new LineType());
        line.getLine().setValue(address.getStreetName().getValue());
        address.getAddressLine().add(line);
    }

    private static String field(Order order, String name, boolean sample, String example, int maxLength) {
        return field(order, name, sample, example, maxLength, true);
    }

    private static String field(Order order, String name, boolean sample, String example, int maxLength, boolean required) {
        if (sample) return example;
        String key = FIELD_PREFIX + name;
        var values = order.getOrderAttributes().stream().filter(attribute -> key.equals(attribute.getKey())).toList();
        if (values.isEmpty() && !required) return null;
        if (values.size() != 1 || StringUtils.isBlank(values.getFirst().getValue())
                || values.getFirst().getValue().trim().length() > maxLength) {
            throw new IllegalArgumentException("Missing or invalid Portuguese certified invoice field " + key + ".");
        }
        return values.getFirst().getValue().trim();
    }
}
