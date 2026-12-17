package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;

@Service
public class VertexFranceSandbox {
    public static final String DEFAULT_PROFILE = "Vertex Inc - End2End";
    public static final String SALES_PROFILE = "Vertex - Sales";
    public static final String PEPPOL_RECEIVER = "GENERIC_PEPPOL_UBL_FR_1p0p0";
    private static final String UBL_INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    private static final String UBL_BASIC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String UBL_AGGREGATE = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String VRBL = "urn:vertexinc:vrbl:ExtensionComponent:1";
    private static final String MESSAGES = "https://e-invoicing-message-test.vertexcloud.com/api/v1/messages";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final RequestConfig SANDBOX_REQUEST = RequestConfig.custom()
            .setRedirectsEnabled(false).setConnectionRequestTimeout(Timeout.ofSeconds(10)).build();

    private final VertexEInvoiceDocuments documents;
    private final HttpClient client;
    private final Path profileFile;

    @Autowired
    public VertexFranceSandbox(VertexEInvoiceDocuments documents) {
        this(documents, IntegrationHttpClient.CLIENT, Files.notExists(Path.of("eInvoicing.cfg"))
                ? Path.of("sm-shop", "eInvoicing.cfg") : Path.of("eInvoicing.cfg"));
    }

    VertexFranceSandbox(VertexEInvoiceDocuments documents, HttpClient client, Path profileFile) {
        this.documents = documents;
        this.client = client;
        this.profileFile = profileFile;
    }

    public UUID submitSample(String sandboxSenderId) throws IOException {
        return submitSampleWithReceipt(sandboxSenderId).messageId();
    }

    public record Submission(UUID messageId, String restCall) { }
    public record SlovakEndpoints(String seller, String buyer) implements java.io.Serializable { }

    public record StoreSubmission(Submission receipt, String buyerReference, String sender, SlovakEndpoints slovakEndpoints) {
        public StoreSubmission(Submission receipt, String buyerReference, String sender) {
            this(receipt, buyerReference, sender, null);
        }
    }

    public Submission submitSampleWithReceipt(String sandboxSenderId) throws IOException {
        JsonNode profile = profile(DEFAULT_PROFILE);
        String sender = sandboxSenderId == null || sandboxSenderId.isBlank()
                ? profile.path("FR").path("Sender").textValue() : sandboxSenderId.strip();
        byte[] xml = syntheticInvoice(sender);
        return submit(profile, xml);
    }

    public StoreSubmission submitStoreSample(Route route, MerchantStore store, TaxConfiguration configuration,
                                             String senderOverride) throws IOException {
        return submitStoreSample(route, store, configuration, senderOverride, null);
    }

    public StoreSubmission submitStoreSample(Route route, MerchantStore store, TaxConfiguration configuration,
                                             String senderOverride, String sellerVatOverride) throws IOException {
        return submitStoreSample(route, store, configuration, senderOverride, sellerVatOverride, null);
    }

    public StoreSubmission submitStoreSample(Route route, MerchantStore store, TaxConfiguration configuration,
                                             String senderOverride, String sellerVatOverride, String buyerTaxId) throws IOException {
        JsonNode profile = profile(DEFAULT_PROFILE);
        if (!(profile.path(route.country()) instanceof ObjectNode configured)) {
            throw new IllegalArgumentException("The selected profile has no sandbox settings for this country.");
        }
        ObjectNode countryProfile = configured.deepCopy();
        String sellerVat = SandboxStoreInvoice.sellerVat(route, store, sellerVatOverride);
        String sender = countryProfile.path("Sender").asText();
        SlovakEndpoints slovakEndpoints = null;
        if (route.germany() && configuration != null) {
            var recipient = route.authority() ? configuration.getGermanySandboxB2g() : configuration.getGermanySandboxB2b();
            sender = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(recipient.getSenderId()), sender);
            String scheme = StringUtils.trimToEmpty(recipient.getPeppolScheme());
            String endpoint = StringUtils.trimToEmpty(recipient.getPeppolEndpoint());
            if (!scheme.isEmpty() || !endpoint.isEmpty()) {
                countryProfile.put("ReceiverEndpointIDSchemeID", scheme);
                countryProfile.put("ReceiverEndpointID", endpoint);
            }
            if (route.authority() && StringUtils.isNotBlank(configuration.getGermanySandboxLeitwegId())) {
                countryProfile.put("LeitwegId", configuration.getGermanySandboxLeitwegId().strip().toUpperCase(Locale.ROOT));
            }
        }
        if (route == Route.SLOVAKIA_B2B) {
            boolean hasOverride = StringUtils.isNotBlank(sellerVatOverride);
            String sellerDic = hasOverride ? sellerVat.substring(2)
                    : configuration == null ? "" : StringUtils.deleteWhitespace(configuration.getSlovakiaSellerDic());
            if (hasOverride && !SlovakiaInvoice.validDic(sellerDic)) {
                throw new IllegalArgumentException("The Slovak VAT override must contain a valid DIČ for the 0245 seller endpoint.");
            }
            if (configuration == null || !SlovakiaInvoice.validSeller(configuration, store, sellerVat, sellerDic)
                    || !SlovakiaInvoice.validDic(configuration.getSlovakiaSandboxBuyerDic())) {
                throw new IllegalArgumentException("Save the Slovak seller settings and the registered sandbox buyer DIČ before sending a sample.");
            }
            sender = configuration.getSlovakiaInvoiceSender().strip();
            String buyerDic = StringUtils.deleteWhitespace(configuration.getSlovakiaSandboxBuyerDic());
            countryProfile.put("SenderEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            countryProfile.put("SenderEndpointID", sellerDic);
            countryProfile.put("ReceiverEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            countryProfile.put("ReceiverEndpointID", buyerDic);
            countryProfile.put("PayeeIban", StringUtils.deleteWhitespace(configuration.getSlovakiaPayeeIban()).toUpperCase(Locale.ROOT));
            slovakEndpoints = new SlovakEndpoints(SlovakiaInvoice.DIC_SCHEME + ":" + sellerDic,
                    SlovakiaInvoice.DIC_SCHEME + ":" + buyerDic);
        }
        sender = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(senderOverride), sender);
        byte[] template = syntheticInvoice(sender);
        var draft = switch (route) {
            case POLAND_B2B -> SandboxStoreInvoice.buildPoland(template, store, sender, sellerVat, buyerTaxId);
            case CROATIA_B2B -> SandboxStoreInvoice.buildCroatia(template, store, sender, sellerVat, buyerTaxId);
            default -> SandboxStoreInvoice.build(template, route, store, countryProfile, sender, sellerVat);
        };
        return new StoreSubmission(submit(profile, draft.xml()), draft.buyerReference(), sender, slovakEndpoints);
    }

    private Submission submit(JsonNode profile, byte[] xml) throws IOException {
        HttpPost request = new HttpPost(URI.create(MESSAGES));
        request.setEntity(new StringEntity(JSON.writeValueAsString(
                Map.of("message", Base64.getEncoder().encodeToString(xml))), ContentType.APPLICATION_JSON));
        var result = execute(profile, request);
        UUID id = VertexEInvoiceDocuments.documentId(result.path("messageId").asText());
        if (id == null) {
            throw new IOException("The Vertex sandbox did not return a message ID.");
        }
        return new Submission(id, InvoiceRestCall.format("Vertex sandbox VRBL submission", "POST", MESSAGES, 200,
                InvoiceRestCall.xml(xml), JSON.writeValueAsString(Map.of("messageId", id))));
    }

    public Submission submitCroatiaCheckout(MerchantStore store, String buyerVat, Long orderId,
                                            List<CroatiaCheckoutInvoice.Line> lines) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var settings = account.path("HR");
        String buyerOib = SandboxStoreInvoice.croatianOib(buyerVat, "sandbox buyer");
        String testBuyer = SandboxStoreInvoice.croatianOib(settings.path("AccountingCustomerPartyVAT").asText(), "configured sandbox buyer");
        if (!testBuyer.equals(buyerOib)) {
            throw new IllegalArgumentException("Use the Croatia buyer registered in the End2End sandbox profile.");
        }
        String sender = settings.path("Sender").asText();
        String sellerVat = SandboxStoreInvoice.sellerVat(Route.CROATIA_B2B, store, null);
        String key = sellerVat + ":" + store.getCode() + ":" + orderId;
        UUID invoiceId = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        String invoiceNumber = Long.toUnsignedString(invoiceId.getLeastSignificantBits()) + "/TEST/1";
        return submit(account, SandboxStoreInvoice.buildCroatia(syntheticInvoice(sender), store, sender,
                sellerVat, testBuyer, invoiceNumber, lines).xml());
    }

    public String documentExchange(UUID messageId) throws IOException {
        return documentExchange(new SandboxInvoiceReference(Route.FRANCE_PEPPOL, messageId));
    }

    public String documentExchange(SandboxInvoiceReference reference) throws IOException {
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile(reference.profileName()));
        String payload = switch (exchange.status()) {
            case 200 -> (exchange.original() == null ? "" : "Original VRBL\n" + InvoiceRestCall.xml(exchange.original()) + "\n\n")
                    + (exchange.transformed() == null ? "Vertex has not returned a transformed invoice."
                    : "Transformed invoice (" + reference.route().format() + ")\n" + InvoiceRestCall.xml(exchange.transformed()));
            case 202 -> "Invoice documents are still processing. Reopen REST calls to check again.";
            default -> "Vertex did not return the invoice documents.";
        };
        return InvoiceRestCall.format("Vertex sandbox invoice documents", "GET", endpoint, exchange.status(), "", payload);
    }

    public record GermanSample(SandboxInvoiceReference reference, String invoiceId, MessageStatus status) { }
    public record BelgianSample(SandboxInvoiceReference reference, String invoiceId, String buyerReference,
                                String buyerVat, String buyerScheme, String buyerEndpoint, MessageStatus status) { }
    public record SlovakSample(SandboxInvoiceReference reference, String invoiceId, String buyerDic, MessageStatus status) { }

    public SlovakSample verifySlovakSample(SandboxInvoiceReference reference, TaxConfiguration configuration) throws IOException {
        if (reference.route() != Route.SLOVAKIA_B2B || configuration == null
                || !SlovakiaInvoice.validDic(configuration.getSlovakiaSandboxBuyerDic())) {
            throw new IllegalArgumentException("Select the Slovak sandbox route and configure its test buyer DIČ.");
        }
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile(reference.profileName()));
        if (exchange.status() != 200 || exchange.original() == null) {
            throw new IOException("Vertex did not return the original VRBL for this message.");
        }
        Element invoice = InvoiceRestCall.parse(exchange.original());
        String invoiceId = invoiceField(invoice, "ID");
        String dic = StringUtils.deleteWhitespace(configuration.getSlovakiaSandboxBuyerDic());
        var routing = invoice.getElementsByTagNameNS(VRBL, "RoutingDetails");
        var customers = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || !invoiceId.matches("SK-SK_TEST-[0-9]+")
                || !SlovakiaInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                || routing.getLength() != 1 || customers.getLength() != 1
                || !StringUtils.trimToEmpty(configuration.getSlovakiaInvoiceSender()).equals(
                        elementText((Element) routing.item(0), VRBL, "Sender"))
                || !reference.route().receiver().equals(elementText((Element) routing.item(0), VRBL, "Receiver"))) {
            throw new IllegalArgumentException("The message does not match the selected synthetic Slovakia route.");
        }
        var buyer = (Element) customers.item(0);
        var endpoints = buyer.getElementsByTagNameNS(UBL_BASIC, "EndpointID");
        if (endpoints.getLength() != 1 || buyer.getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme").getLength() != 0
                || !dic.equals(endpoints.item(0).getTextContent().strip())
                || !SlovakiaInvoice.DIC_SCHEME.equals(((Element) endpoints.item(0)).getAttribute("schemeID"))) {
            throw new IllegalArgumentException("The invoice does not use the configured Slovak sandbox recipient.");
        }
        return new SlovakSample(reference, invoiceId, dic, messageStatus(reference));
    }

    public GermanSample verifyGermanSample(SandboxInvoiceReference reference) throws IOException {
        return verifyGermanSample(reference, null);
    }

    public GermanSample verifyGermanSample(SandboxInvoiceReference reference, String submittedSender) throws IOException {
        if (!reference.route().germany()) throw new IllegalArgumentException("Select a German sandbox route.");
        JsonNode profile = profile(reference.profileName());
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile);
        if (exchange.status() != 200 || exchange.original() == null) {
            throw new IOException("Vertex did not return the original VRBL for this message.");
        }
        Element invoice = InvoiceRestCall.parse(exchange.original());
        String invoiceId = invoiceField(invoice, "ID");
        var routing = invoice.getElementsByTagNameNS(VRBL, "RoutingDetails");
        String expectedSender = StringUtils.defaultIfBlank(submittedSender, profile.path("DE").path("Sender").asText());
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || !invoiceId.matches("DE-DE_TEST-[0-9]+") || routing.getLength() != 1 || expectedSender.isBlank()
                || !expectedSender.equals(elementText((Element) routing.item(0), VRBL, "Sender"))
                || !reference.route().receiver().equals(elementText((Element) routing.item(0), VRBL, "Receiver"))) {
            throw new IllegalArgumentException("The message does not match the selected synthetic Germany route.");
        }
        return new GermanSample(reference, invoiceId, messageStatus(reference));
    }

    public BelgianSample verifyBelgianSample(SandboxInvoiceReference reference) throws IOException {
        if (!reference.route().belgium()) throw new IllegalArgumentException("Select a Belgian sandbox route.");
        JsonNode profile = profile(reference.profileName());
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile);
        if (exchange.status() != 200 || exchange.original() == null) {
            throw new IOException("Vertex did not return the original VRBL for this message.");
        }
        Element invoice = InvoiceRestCall.parse(exchange.original());
        String invoiceId = invoiceField(invoice, "ID");
        String buyerReference = invoiceField(invoice, "BuyerReference");
        var routing = invoice.getElementsByTagNameNS(VRBL, "RoutingDetails");
        var customer = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || !invoiceId.matches("BE-BE_TEST-[0-9]+") || routing.getLength() != 1 || customer.getLength() != 1
                || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))) {
            throw new IllegalArgumentException("The message is not a synthetic Belgian invoice.");
        }
        var route = (Element) routing.item(0);
        var buyer = (Element) customer.item(0);
        var endpoints = buyer.getElementsByTagNameNS(UBL_BASIC, "EndpointID");
        var taxSchemes = buyer.getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme");
        String vat = taxSchemes.getLength() == 1
                ? elementText((Element) taxSchemes.item(0), UBL_BASIC, "CompanyID") : "";
        JsonNode belgium = profile.path("BE");
        boolean matchesBuyer = reference.route() == Route.BELGIUM_B2G
                ? buyerReference.matches("BE-SYNTHETIC-PUBLIC-PO-[0-9]+") && taxSchemes.getLength() == 0
                : buyerReference.matches("[0-9]+") && com.salesmanager.core.business.services.order.BelgiumInvoice.validVat(vat);
        if (belgium.path("Sender").asText().isBlank() || !belgium.path("Sender").asText().equals(elementText(route, VRBL, "Sender"))
                || !reference.route().receiver().equals(elementText(route, VRBL, "Receiver"))
                || !matchesBuyer || endpoints.getLength() != 1) {
            throw new IllegalArgumentException("The message does not match the selected synthetic Belgium route.");
        }
        Element buyerEndpoint = (Element) endpoints.item(0);
        String scheme = buyerEndpoint.getAttribute("schemeID");
        String buyerId = buyerEndpoint.getTextContent().strip();
        if (buyerId.isBlank() || scheme.isBlank() || !belgium.path("ReceiverEndpointID").asText().equals(buyerId)
                || !belgium.path("ReceiverEndpointIDSchemeID").asText().equals(scheme)) {
            throw new IllegalArgumentException("The invoice does not use the Belgian sandbox recipient.");
        }
        return new BelgianSample(reference, invoiceId, buyerReference, vat, scheme, buyerId, messageStatus(reference));
    }

    private static String invoiceField(Element invoice, String name) {
        for (var child = invoice.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (UBL_BASIC.equals(child.getNamespaceURI()) && name.equals(child.getLocalName())) {
                return child.getTextContent().strip();
            }
        }
        return "";
    }

    private static String elementText(Element parent, String namespace, String name) {
        var elements = parent.getElementsByTagNameNS(namespace, name);
        return elements.getLength() == 1 ? elements.item(0).getTextContent().strip() : "";
    }

    private InvoiceArchive archive(String endpoint, UUID messageId, JsonNode profile) throws IOException {
        return archive(endpoint, messageId, profile, false);
    }

    private InvoiceArchive archive(String endpoint, UUID messageId, JsonNode profile, boolean includeAcknowledgements) throws IOException {
        HttpGet request = new HttpGet(URI.create(endpoint));
        authorize(profile, request, "application/zip");
        return client.execute(request, response -> response.getCode() == 200 && response.getEntity() != null
                ? invoiceDocuments(response.getEntity().getContent(), messageId, includeAcknowledgements)
                : new InvoiceArchive(response.getCode(), null, null, null, List.of()));
    }

    private record InvoiceArchive(int status, byte[] original, byte[] transformed, byte[] fiscalisation,
                                  List<byte[]> acknowledgements) { }

    private static InvoiceArchive invoiceDocuments(InputStream input, UUID messageId, boolean includeAcknowledgements) throws IOException {
        int remaining = 2 * 1024 * 1024;
        byte[] archive = input.readNBytes(remaining + 1);
        if (archive.length > remaining) {
            throw new IOException("The Vertex archive exceeds the display limit.");
        }
        byte[] original = null;
        byte[] vrbl = null;
        byte[] transformed = null;
        byte[] fiscalisation = null;
        List<byte[]> acknowledgements = new ArrayList<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                byte[] bytes = zip.readNBytes(remaining + 1);
                if (bytes.length > remaining) {
                    throw new IOException("The Vertex archive exceeds the display limit.");
                }
                remaining -= bytes.length;
                String name = entry.getName();
                if (name.equals(messageId + "_original.xml")) {
                    original = bytes;
                } else if (name.equals(messageId + "_vrbl.xml")) {
                    vrbl = bytes;
                } else if (name.equals(messageId + "_final.xml")) {
                    transformed = bytes;
                } else if (includeAcknowledgements && name.equals(messageId + "_fiscalization.xml") && bytes.length > 0) {
                    fiscalisation = bytes;
                } else if (includeAcknowledgements && name.toLowerCase(Locale.ROOT).endsWith(".xml") && bytes.length > 0) {
                    acknowledgements.add(bytes);
                }
            }
        }
        return new InvoiceArchive(200, original == null ? vrbl : original, transformed, fiscalisation, acknowledgements);
    }

    public String status(UUID messageId) throws IOException {
        return messageStatus(messageId).label();
    }

    public static String orderReference(UUID messageId) {
        return new SandboxInvoiceReference(Route.FRANCE_PEPPOL, messageId).storedValue();
    }

    public static UUID orderMessageId(String reference) {
        var parsed = SandboxInvoiceReference.parse(reference);
        return parsed != null && parsed.route() == Route.FRANCE_PEPPOL ? parsed.messageId() : null;
    }

    public MessageStatus messageStatus(UUID messageId) throws IOException {
        return messageStatus(new SandboxInvoiceReference(Route.FRANCE_PEPPOL, messageId));
    }

    public MessageStatus messageStatus(SandboxInvoiceReference reference) throws IOException {
        var result = messageDetails(reference.messageId(), profile(reference.profileName()));
        if (reference.route() == Route.FRANCE_PEPPOL) {
            for (JsonNode event : result.path("history")) {
                if (event.path("message").asText().contains("FLOW:SUBMITTED_NOT_TRANSMITTED")) {
                    return MessageStatus.REPORTED_NOT_TRANSMITTED;
                }
            }
        }
        return readMessageStatus(result);
    }

    public CroatiaSandboxStatus croatiaStatus(UUID messageId) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var details = messageDetails(messageId, account);
        var status = readMessageStatus(details);
        List<byte[]> acknowledgements = List.of();
        if (status == MessageStatus.TRANSMITTED || status == MessageStatus.ERROR || status == MessageStatus.RETAINED) {
            try {
                acknowledgements = archive(MESSAGES + "/" + messageId + "/documents", messageId, account, true).acknowledgements();
            } catch (IOException ignored) {
                // Message details are still usable when Vertex cannot return the optional archive.
            }
        }
        return CroatiaSandboxStatus.from(status, details, acknowledgements);
    }

    public Submission submitCroatiaPayment(UUID invoiceMessageId) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var details = messageDetails(invoiceMessageId, account);
        if (readMessageStatus(details) != MessageStatus.TRANSMITTED
                || VertexEInvoiceDocuments.documentId(details.path("externalReferences").path("FISCALIZATION_ID").asText()) == null) {
            throw new IllegalArgumentException("Wait for the test invoice to be transmitted and fiscalised before reporting payment.");
        }
        var invoice = croatiaInvoice(invoiceMessageId, account).fiscalised();
        var statement = invoice.statement(ZonedDateTime.now(ZoneId.of("Europe/Zagreb")), invoiceMessageId);
        return submit(account, statement);
    }

    public record CroatiaPaymentStatus(String messageStatus, String acknowledgement, String reportingId,
                                       String requestId, String diagnostic, boolean terminal) { }

    public CroatiaPaymentStatus croatiaPaymentStatus(UUID invoiceMessageId, UUID paymentMessageId, boolean verifyInvoice)
            throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var response = messageDetails(paymentMessageId, account);
        var status = readMessageStatus(response);
        var info = response.path("messageInfo");
        var report = archive(MESSAGES + "/" + paymentMessageId + "/documents", paymentMessageId, account, true);
        if (verifyInvoice) {
            var invoice = croatiaInvoice(invoiceMessageId, account);
            boolean matches = report.original() != null ? invoice.matches(report.original())
                    : "XML_CROATIA_1p0_PAYMENTS".equals(info.path("documentTypeId").asText())
                    && invoiceMessageId.toString().equals(info.path("reference").asText());
            if (!matches) {
                throw new IllegalArgumentException("The payment report does not match the selected Croatia test invoice.");
            }
        }
        CroatiaSandboxPayment.Acknowledgement acknowledgement = null;
        for (byte[] document : report.acknowledgements()) {
            acknowledgement = CroatiaSandboxPayment.acknowledgement(document);
            if (acknowledgement != null) break;
        }
        String encoded = response.path("acknowledgment").asText();
        if (acknowledgement == null && !encoded.isBlank() && encoded.length() <= CroatiaSandboxStatus.MAX_ENCODED_ACKNOWLEDGEMENT) {
            try {
                acknowledgement = CroatiaSandboxPayment.acknowledgement(Base64.getDecoder().decode(encoded));
            } catch (IllegalArgumentException ignored) {
                // This message has no readable XML acknowledgement in its details.
            }
        }
        UUID reportingId = VertexEInvoiceDocuments.documentId(response.path("externalReferences").path("EREPORTING_ID").asText());
        String reference = reportingId == null ? "" : reportingId.toString();
        if (acknowledgement == null) return new CroatiaPaymentStatus(status.label(),
                "No payment e-report acknowledgement returned", reference, "", paymentDiagnostic(response, report.status()),
                status == MessageStatus.ERROR);
        String label = acknowledgement.accepted() ? "Payment e-report accepted by Croatian Tax Administration"
                : "Payment e-report rejected by Croatian Tax Administration";
        if (!acknowledgement.errorCode().isEmpty()) label += " (" + acknowledgement.errorCode() + ")";
        return new CroatiaPaymentStatus(status.label(), label, reference, acknowledgement.requestId(), "", true);
    }

    private static String paymentDiagnostic(JsonNode details, int archiveStatus) {
        String error = details.path("error").path("code").asText();
        if (error.matches("[A-Za-z0-9_-]{1,32}")) return "Vertex reported error code " + error + ".";
        return switch (archiveStatus) {
            case 202, 409 -> "Vertex has not released the report documents (HTTP " + archiveStatus + ").";
            case 200 -> "";
            default -> "Vertex returned HTTP " + archiveStatus + " when checking for report documents.";
        };
    }

    private record CroatiaPaymentInvoice(CroatiaSandboxPayment original, byte[] fiscalisation) {
        CroatiaSandboxPayment fiscalised() throws IOException {
            if (fiscalisation == null) throw new IOException("The Croatia invoice fiscalisation request is unavailable from Vertex.");
            return original.withFiscalisedParties(fiscalisation);
        }

        boolean matches(byte[] report) throws IOException {
            return original.matchesStatement(report) || (fiscalisation != null && fiscalised().matchesStatement(report));
        }
    }

    private CroatiaPaymentInvoice croatiaInvoice(UUID messageId, JsonNode account) throws IOException {
        var archive = archive(MESSAGES + "/" + messageId + "/documents", messageId, account, true);
        if (archive.original() == null) throw new IOException("The Croatia sandbox invoice is not available from Vertex yet.");
        return new CroatiaPaymentInvoice(CroatiaSandboxPayment.fromInvoice(archive.original()), archive.fiscalisation());
    }

    private JsonNode messageDetails(UUID messageId, JsonNode account) throws IOException {
        var request = new HttpGet(URI.create(MESSAGES + "/" + messageId + "?view=details"));
        var result = execute(account, request);
        if (!messageId.equals(VertexEInvoiceDocuments.documentId(result.path("messageInfo").path("messageId").asText()))) {
            throw new IOException("The Vertex sandbox returned a different message.");
        }
        return result;
    }

    private static MessageStatus readMessageStatus(JsonNode result) throws IOException {
        return switch (result.path("messageInfo").path("status").asText()) {
            case "PROCESSING" -> MessageStatus.PROCESSING;
            case "TRANSMITTED" -> MessageStatus.TRANSMITTED;
            case "ERROR" -> MessageStatus.ERROR;
            case "TRANSIENT_ERROR", "TRANSIENT ERROR" -> MessageStatus.TRANSIENT_ERROR;
            case "HANDLED" -> MessageStatus.HANDLED;
            case "RETAINED" -> MessageStatus.RETAINED;
            default -> throw new IOException("The Vertex sandbox returned an unrecognized status.");
        };
    }

    public enum MessageStatus {
        PROCESSING("Processing", false),
        TRANSMITTED("Transmitted", true),
        ERROR("Processing failed", true),
        TRANSIENT_ERROR("Temporary processing error", false),
        HANDLED("Handled", true),
        RETAINED("Retained", true),
        REPORTED_NOT_TRANSMITTED("Reported to the French tax authority. Buyer delivery failed.", true);

        private final String label;
        private final boolean terminal;

        MessageStatus(String label, boolean terminal) {
            this.label = label;
            this.terminal = terminal;
        }

        public String state() { return name().toLowerCase(Locale.ROOT).replace('_', '-'); }
        public String label() { return label; }
        public boolean terminal() { return terminal; }

        public static boolean isTerminalEvent(String event) {
            for (MessageStatus status : values()) {
                if (status.name().equals(event)) {
                    return status.terminal();
                }
            }
            return false;
        }
    }

    private JsonNode profile(String name) throws IOException {
        try (InputStream input = Files.newInputStream(profileFile)) {
            JsonNode profiles = JSON.readTree(input);
            JsonNode profile = profiles == null ? null : profiles.get(name);
            if (profile != null && profile.isObject()) {
                return profile;
            }
        } catch (IOException e) {
            throw new IOException("The Vertex sandbox profile could not be read.");
        }
        throw new IOException("The Vertex sandbox profile is missing: " + name + ".");
    }

    private JsonNode execute(JsonNode profile, HttpUriRequestBase request) throws IOException {
        authorize(profile, request, ContentType.APPLICATION_JSON.getMimeType());
        return client.execute(request, response -> {
            int code = response.getCode();
            if (code != 200 || response.getEntity() == null) {
                throw new IOException("The Vertex sandbox returned HTTP " + code + ".");
            }
            JsonNode body = JSON.readTree(EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));
            if (body == null || !body.isObject()) {
                throw new IOException("The Vertex sandbox returned an invalid response.");
            }
            return body;
        });
    }

    private void authorize(JsonNode profile, HttpUriRequestBase request, String accept) throws IOException {
        JsonNode generic = profile.path("GENERIC");
        TaxConfiguration configuration = new TaxConfiguration();
        configuration.setTaxEinvClientId(generic.path("eInvoicing_client_Id").textValue());
        configuration.setTaxEinvClientSecret(generic.path("eInvoicing_client_secret").textValue());
        request.setConfig(SANDBOX_REQUEST);
        request.setHeader("Accept", accept);
        request.setHeader("Authorization", "Bearer " + documents.sandboxToken(configuration));
    }

    private static byte[] syntheticInvoice(String senderId) throws IOException {
        if (senderId == null || !senderId.matches("[A-Za-z0-9_.-]{1,100}")) {
            throw new IllegalArgumentException("Enter the Vertex sandbox sender ID using letters, numbers, dots, hyphens, or underscores.");
        }
        try (InputStream template = VertexFranceSandbox.class.getResourceAsStream("/invoicing/france-b2b-sandbox.xml")) {
            if (template == null) {
                throw new IOException("The synthetic France invoice template is unavailable.");
            }
            UUID id = UUID.randomUUID();
            OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
            return new String(template.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("{{SANDBOX_SENDER}}", senderId)
                    .replace("{{PEPPOL_RECEIVER}}", PEPPOL_RECEIVER)
                    .replace("{{TEST_INVOICE_ID}}", "FR-SANDBOX-" + id.toString().substring(0, 12))
                    .replace("{{UUID}}", id.toString())
                    .replace("{{DATE}}", now.toLocalDate().toString())
                    .replace("{{TIME}}", now.format(DateTimeFormatter.ofPattern("HH:mm:ssX")))
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
}
