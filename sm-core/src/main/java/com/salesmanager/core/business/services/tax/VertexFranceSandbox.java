package com.salesmanager.core.business.services.tax;

import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.order.PortugalInvoice;
import com.salesmanager.core.business.services.order.RomaniaInvoice;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.business.services.order.DutchCheckoutPayment;
import com.salesmanager.core.business.services.order.DutchSandboxOptions;
import com.salesmanager.core.model.payments.PaymentType;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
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
import java.util.function.Predicate;
import java.util.zip.ZipInputStream;

@Service
public class VertexFranceSandbox {
    public static final String DEFAULT_PROFILE = "Vertex Inc - End2End";
    public static final String SALES_PROFILE = "Vertex - Sales";
    private static final String UBL_INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    private static final String UBL_BASIC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final String UBL_AGGREGATE = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String VRBL = "urn:vertexinc:vrbl:ExtensionComponent:1";
    private static final String MESSAGES = "https://e-invoicing-message-test.vertexcloud.com/api/v1/messages";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Logger LOGGER = LoggerFactory.getLogger(VertexFranceSandbox.class);
    private static final RequestConfig SANDBOX_REQUEST = RequestConfig.custom()
            .setRedirectsEnabled(false).setConnectionRequestTimeout(Timeout.ofSeconds(10)).build();

    private final VertexEInvoiceDocuments documents;
    private final HttpClient client;
    private final Path profileFile;

    @Autowired
    public VertexFranceSandbox(VertexEInvoiceDocuments documents) {
        this(documents, IntegrationHttpClient.CLIENT, SuccessfulSandboxFields.profilePath());
    }

    VertexFranceSandbox(VertexEInvoiceDocuments documents, HttpClient client, Path profileFile) {
        this.documents = documents;
        this.client = client;
        this.profileFile = profileFile;
    }

    public UUID submitSample(String sandboxSenderId) throws IOException {
        return submitSampleWithReceipt(sandboxSenderId).messageId();
    }

    public record Submission(UUID messageId, String restCall, boolean salesAccount) {
        public Submission(UUID messageId, String restCall) { this(messageId, restCall, false); }

        public SandboxInvoiceReference reference(Route route) {
            return new SandboxInvoiceReference(route, messageId, salesAccount);
        }
    }
    public record SlovakEndpoints(String seller, String buyer) implements java.io.Serializable { }

    public record StoreSubmission(Submission receipt, String buyerReference, String sender, SlovakEndpoints slovakEndpoints) {
        public StoreSubmission(Submission receipt, String buyerReference, String sender) {
            this(receipt, buyerReference, sender, null);
        }
    }

    public Submission submitSampleWithReceipt(String sandboxSenderId) throws IOException {
        var profile = account(Route.FRANCE_PEPPOL, null);
        String sender = sandboxSenderId == null || sandboxSenderId.isBlank()
                ? profile.settings().path("FR").path("Sender").textValue() : sandboxSenderId.strip();
        var invoice = InvoiceRestCall.parse(syntheticInvoice(sender));
        var france = profile.settings().path("FR");
        for (String prefix : new String[]{"Sender", "Receiver"}) {
            String role = "Sender".equals(prefix) ? "AccountingSupplierParty" : "AccountingCustomerParty";
            var party = SandboxStoreInvoice.at(invoice, role + "/Party");
            SandboxStoreInvoice.at(party, "EndpointID").setTextContent(france.path(prefix + "EndpointID").asText());
            SandboxStoreInvoice.at(party, "PartyTaxScheme/CompanyID").setTextContent(france.path(role + "VAT").asText());
        }
        SandboxStoreInvoice.simplifyFranceSample(invoice);
        FranceFlux.apply(invoice, Route.FRANCE_PEPPOL, null);
        byte[] xml = SandboxStoreInvoice.serialize(invoice);
        return submitInvoice(profile, Route.FRANCE_PEPPOL, xml, null, true);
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
        var profile = account(route, configuration);
        StoreDraft sample = buildStoreSample(profile.settings(), route, store, configuration, senderOverride, sellerVatOverride, buyerTaxId);
        var receipt = sample.peppolSettings() == null ? submitInvoice(profile, route, sample.xml(), store.getId(), true)
                : submitPeppol(profile, route, sample.xml(), sample.peppolSettings(), store.getId(), true);
        return new StoreSubmission(receipt, sample.buyerReference(), sample.sender(), sample.slovakEndpoints());
    }

    public byte[] renderStoreSample(Route route, MerchantStore store, TaxConfiguration configuration,
                                    String sender, String sellerVat, String buyerTaxId) throws IOException {
        if (route.mexico()) return renderMexicoSample(route, store);
        if (route.belgium()) {
            String vat = SandboxStoreInvoice.sellerVat(route, store, sellerVat);
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", "0208").put("SenderEndpointID", vat.substring(2));
            example.put("ReceiverEndpointIDSchemeID", "0208").put("ReceiverEndpointID", route.authority() ? "0999000327" : "0999000228");
            if (!route.authority()) example.put("AccountingCustomerPartyVAT", "BE0999000228");
            return SandboxStoreInvoice.build(syntheticInvoice(vat), route, store, example, vat, vat,
                    sandboxPayeeIban(route, configuration), configuration).xml();
        }
        if (route == Route.AUSTRALIA_B2G) {
            String abn = StringUtils.deleteWhitespace(StringUtils.defaultString(store.getVatNumber()));
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", "0151").put("SenderEndpointID", abn);
            example.put("ReceiverEndpointIDSchemeID", "0151").put("ReceiverEndpointID", "47555222000");
            example.put("AccountingCustomerPartyVAT", "47555222000").put("BuyerReference", "TEST-AU-AUTHORITY");
            String exampleSender = "AU" + abn;
            return SandboxStoreInvoice.buildPeppol(syntheticInvoice(exampleSender), route, store, example,
                    exampleSender, "", configuration).xml();
        }
        if ("AE".equals(route.country())) {
            var example = JSON.createObjectNode();
            example.put("Receiver", route.receiver()).put("SenderEndpointIDSchemeID", "0235").put("SenderEndpointID", "1000000000");
            example.put("ReceiverEndpointIDSchemeID", "0235").put("ReceiverEndpointID", route.authority() ? "1000000002" : "1000000001");
            example.put("BuyerReference", "TEST-AE-AUTHORITY");
            example.put("SellerTradeLicense", "TEST-LICENCE").put("SellerLicensingAuthority", "Synthetic Licensing Authority");
            return SandboxStoreInvoice.buildPeppol(syntheticInvoice("TEST_AE_SELLER"), route, store, example,
                    "TEST_AE_SELLER", "AE360000000000000000001", configuration).xml();
        }
        if ("JP".equals(route.country())) {
            String senderId = PeppolCheckoutInvoice.japanSender(store.getVatNumber());
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", "0188").put("SenderEndpointID", senderId);
            example.put("ReceiverEndpointIDSchemeID", route.authority() ? "0188" : "0221");
            example.put("ReceiverEndpointID", route.authority() ? "1234567890005" : "T1234567890124");
            example.put("BuyerReference", "TEST-JP-AUTHORITY");
            return SandboxStoreInvoice.buildPeppol(syntheticInvoice(senderId), route, store, example,
                    senderId, "", configuration).xml();
        }
        if ("IS".equals(route.country())) {
            String vat = StringUtils.deleteWhitespace(StringUtils.defaultString(store.getVatNumber())).toUpperCase(Locale.ROOT);
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", "0196").put("SenderEndpointID", "4501692349");
            example.put("ReceiverEndpointIDSchemeID", "0196").put("ReceiverEndpointID", "5002012699");
            example.put("AccountingCustomerPartyVAT", "IS654321");
            return SandboxStoreInvoice.buildPeppol(syntheticInvoice(vat), route, store, example, vat,
                    "IS140159260076545510730339", configuration).xml();
        }
        if ("DK".equals(route.country())) {
            String vat = StringUtils.deleteWhitespace(StringUtils.defaultString(store.getVatNumber())).toUpperCase(Locale.ROOT);
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", "0184").put("SenderEndpointID", vat);
            example.put("ReceiverEndpointIDSchemeID", "0088").put("ReceiverEndpointID", "1234567890128");
            example.put("AccountingCustomerPartyVAT", "DK10000011");
            return SandboxStoreInvoice.buildPeppol(syntheticInvoice(vat), route, store, example, vat,
                    "DK5000400440116243", configuration).xml();
        }
        if ("SK".equals(route.country())) {
            var example = JSON.createObjectNode();
            example.put("SenderEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME).put("SenderEndpointID", "2020000004");
            example.put("ReceiverEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME)
                    .put("ReceiverEndpointID", route.authority() ? "2020002006" : "2020001005");
            if (route.authority()) example.put("BuyerReference", "SK-TEST-AUTHORITY");
            return SandboxStoreInvoice.build(syntheticInvoice("SK2020000004"), route, store, example,
                    "SK2020000004", "SK2020000004", "SK3112000000198742637541", configuration).xml();
        }
        var profile = account(route, configuration);
        String buyer = StringUtils.defaultIfBlank(buyerTaxId,
                profile.settings().path(route.country()).path("AccountingCustomerPartyVAT").asText());
        return buildStoreSample(profile.settings(), route, store, configuration, sender, sellerVat, buyer).xml();
    }

    private record TestAccount(SandboxProfiles profiles, JsonNode settings) { }

    private TestAccount account(Route route, TaxConfiguration configuration) throws IOException {
        var profiles = SandboxProfiles.forStore(route.country(), configuration);
        var account = profile(profiles.account());
        if (!(account.path(route.country()) instanceof ObjectNode settings)) {
            throw new IllegalArgumentException("Set up " + route.label() + " in the selected Vertex TEST profile before sending.");
        }
        if (!profiles.account().equals(profiles.buyerSource())) {
            var buyer = profile(profiles.buyerSource()).path(route.country());
            if (!buyer.isObject()) throw new IllegalArgumentException("Missing TEST buyer profile for " + route.country() + ".");
            settings.remove(settings.properties().stream().map(java.util.Map.Entry::getKey)
                    .filter(SandboxProfiles::buyerField).toList());
            buyer.properties().forEach(field -> {
                if (SandboxProfiles.buyerField(field.getKey())) settings.set(field.getKey(), field.getValue());
            });
        }
        if (route == Route.FRANCE_B2G && settings.hasNonNull("ReceiverEndpointIDB2G")) {
            settings.put("ReceiverEndpointID", settings.path("ReceiverEndpointIDB2G").asText());
        }
        return new TestAccount(profiles, account);
    }

    private record StoreDraft(byte[] xml, String buyerReference, String sender,
                              SlovakEndpoints slovakEndpoints, JsonNode peppolSettings) { }

    private StoreDraft buildStoreSample(JsonNode profile, Route route, MerchantStore store, TaxConfiguration configuration,
                                        String senderOverride, String sellerVatOverride, String buyerTaxId) throws IOException {
        if (route == Route.PORTUGAL_B2G) throw new IllegalArgumentException("Use the Portugal B2G country profile download.");
        if ("NL".equals(route.country())) throw new IllegalArgumentException("Use the Dutch B2G country profile.");
        if (route == Route.FRANCE_CHECKOUT) throw new IllegalArgumentException("Choose the France synthetic invoice route.");
        if (!(profile.path(route.country()) instanceof ObjectNode configured)) {
            throw new IllegalArgumentException("Set up " + route.label() + " in the selected Vertex TEST profile before sending.");
        }
        if (route.mexico()) {
            return buildMexicoSample(route, configured, store);
        }
        if (route == Route.FRANCE_B2G && (configuration == null || StringUtils.isBlank(configuration.getPeppolCheckoutPayeeIban()))) {
            var defaults = new TaxConfiguration();
            defaults.setPeppolCheckoutPayeeIban(HardcodedValueFetcher.checkoutTestValue("FR", "PayeeIban"));
            defaults.setFranceB2gPayeeBic(HardcodedValueFetcher.checkoutTestValue("FR", "PayeeBic"));
            if (configuration != null) {
                defaults.setFranceB2bLatePaymentNote(configuration.getFranceB2bLatePaymentNote());
                defaults.setFranceB2bRecoveryFeeNote(configuration.getFranceB2bRecoveryFeeNote());
                defaults.setFranceB2bDiscountNote(configuration.getFranceB2bDiscountNote());
            }
            configuration = defaults;
        }
        String payeeIban = sandboxPayeeIban(route, configuration);
        if (route.peppolSample()) {
            var settings = checkoutSettings(profile, route, configuration);
            String sender = settings.path("Sender").asText();
            var draft = SandboxStoreInvoice.buildPeppol(syntheticInvoice(sender), route, store, settings, sender, payeeIban, configuration);
            return new StoreDraft(draft.xml(), draft.buyerReference(), sender, null, settings);
        }
        ObjectNode countryProfile = configured.deepCopy();
        applySellerInputs(countryProfile, route, configuration);
        if (route == Route.FRANCE_PEPPOL && SandboxProfiles.forStore("FR", configuration).salesSeller()) {
            sellerVatOverride = StringUtils.defaultIfBlank(sellerVatOverride, configured.path("AccountingSupplierPartyVAT").asText());
        }
        String sellerVat = SandboxStoreInvoice.sellerVat(route, store, sellerVatOverride);
        if (route.belgium()) {
            countryProfile.put("AccountingSupplierPartyVAT", sellerVat);
            applyBelgianCheckoutSettings(countryProfile, route);
            var draft = SandboxStoreInvoice.build(syntheticInvoice(sellerVat), route, store, countryProfile,
                    sellerVat, sellerVat, payeeIban, configuration);
            return new StoreDraft(draft.xml(), draft.buyerReference(), sellerVat, null, countryProfile);
        }
        String sender = countryProfile.path("Sender").asText();
        SlovakEndpoints slovakEndpoints = null;
        ObjectNode slovakAuthority = null;
        if (route.germany() && configuration != null) {
            var recipient = route.authority() ? configuration.getGermanySandboxB2g() : configuration.getGermanySandboxB2b();
            sender = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(recipient.getSenderId()), sender);
            applyGermanRecipient(countryProfile, route, configuration);
        }
        if ("SK".equals(route.country())) {
            boolean hasOverride = StringUtils.isNotBlank(sellerVatOverride);
            String sellerDic = hasOverride ? sellerVat.substring(2)
                    : configuration == null ? "" : StringUtils.deleteWhitespace(configuration.getSlovakiaSellerDic());
            if (hasOverride && !SlovakiaInvoice.validDic(sellerDic)) {
                throw new IllegalArgumentException("The Slovak VAT override must contain a valid DIČ for the 0245 seller endpoint.");
            }
            if (configuration == null || !SlovakiaInvoice.validSeller(configuration, store, sellerVat, sellerDic)
                    || (!route.authority() && !SlovakiaInvoice.validDic(configuration.getSlovakiaSandboxBuyerDic()))) {
                throw new IllegalArgumentException("Save the Slovak seller settings and the registered sandbox buyer DIČ before sending a sample.");
            }
            sender = configuration.getSlovakiaInvoiceSender().strip();
            if (route.authority()) {
                applySlovakAuthority(countryProfile, configured);
                countryProfile.put("AccountingSupplierPartyVAT", sellerVat);
                countryProfile.put("Sender", sender);
                slovakAuthority = countryProfile;
            }
            String buyerDic = route.authority() ? countryProfile.path("ReceiverEndpointID").asText()
                    : StringUtils.deleteWhitespace(configuration.getSlovakiaSandboxBuyerDic());
            countryProfile.put("SenderEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            countryProfile.put("SenderEndpointID", sellerDic);
            countryProfile.put("ReceiverEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            countryProfile.put("ReceiverEndpointID", buyerDic);
            slovakEndpoints = new SlovakEndpoints(SlovakiaInvoice.DIC_SCHEME + ":" + sellerDic,
                    SlovakiaInvoice.DIC_SCHEME + ":" + buyerDic);
        }
        sender = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(senderOverride), sender);
        byte[] template = syntheticInvoice(sender);
        var draft = switch (route) {
            case POLAND_B2B -> SandboxStoreInvoice.buildPoland(template, store, sender, sellerVat, buyerTaxId);
            case CROATIA_B2B -> SandboxStoreInvoice.buildCroatia(template, store, sender, sellerVat, buyerTaxId);
            default -> SandboxStoreInvoice.build(template, route, store, countryProfile, sender, sellerVat, payeeIban, configuration);
        };
        return new StoreDraft(draft.xml(), draft.buyerReference(), sender, slovakEndpoints, slovakAuthority);
    }

    private static String sandboxPayeeIban(Route route, TaxConfiguration configuration) {
        if (configuration == null) return "";
        String value = switch (route.country()) {
            case "DE" -> configuration.getGermanyPayeeIban();
            case "BE" -> configuration.getBelgiumPayeeIban();
            case "SK" -> configuration.getSlovakiaPayeeIban();
            case "AU", "JP" -> "";
            default -> route.peppolCheckout() || route.profileReceiverRequired()
                    ? configuration.getPeppolCheckoutPayeeIban() : "";
        };
        String iban = StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toUpperCase(Locale.ROOT);
        if (!iban.isEmpty() && !PeppolCheckoutInvoice.validPayeeIban(iban)) {
            throw new IllegalArgumentException("Enter a valid payee IBAN for this sandbox invoice.");
        }
        return iban;
    }

    private Submission submitInvoice(TestAccount account, Route route, byte[] xml, Integer storeId, boolean sample) throws IOException {
        Submission result = submit(account.settings(), xml);
        Submission submission = new Submission(result.messageId(), result.restCall(), account.profiles().salesSeller());
        try {
            var fields = testFields(route, InvoiceRestCall.parseDocument(xml), account.settings(), sample);
            // Keep same-account experiments out of the default cross-account presets.
            if (account.profiles().salesSeller() != account.profiles().salesBuyer()) {
                SuccessfulSandboxFields.stage(profileFile, submission.messageId(), route, fields, storeId, account.profiles().account());
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not stage Vertex TEST fields for {}", route.name(), e);
        }
        return submission;
    }

    static ObjectNode testFields(Route route, Element invoice, JsonNode profile, boolean sample) {
        var fields = JSON.createObjectNode();
        addTestField(fields, "Sender", elementText(invoice, VRBL, "Sender"));
        addTestField(fields, "Receiver", elementText(invoice, VRBL, "Receiver"));
        addTestEndpoint(fields, invoice, "AccountingSupplierParty", "Sender");
        addTestEndpoint(fields, invoice, "AccountingCustomerParty", "Receiver");
        addTestTaxId(fields, invoice, "AccountingSupplierParty", "SellerTaxId");
        addTestTaxId(fields, invoice, "AccountingCustomerParty", "BuyerTaxId");
        var settings = profile.path(route.country());
        String buyerField = route == Route.MEXICO_B2G ? "BuyerRfcB2G" : "AccountingCustomerPartyVAT";
        // Admin samples use synthetic parties. Never turn an arbitrary checkout tax ID into a public default.
        if (!sample
                && !fields.path("BuyerTaxId").asText().equalsIgnoreCase(settings.path(buyerField).asText())) {
            fields.remove("BuyerTaxId");
        }
        var accounts = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "PayeeFinancialAccount");
        if (accounts.getLength() == 1) {
            String iban = elementText((Element) accounts.item(0), UBL_BASIC, "ID").replaceAll("\\s+", "");
            if (iban.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}")) {
                fields.put("PayeeIban", iban);
            }
        }
        String reference = invoiceField(invoice, "BuyerReference");
        if (route.authority() && (sample || route == Route.GERMANY_B2G && GermanyInvoice.validLeitwegId(reference)
                || reference.equals(settings.path(route == Route.SLOVAKIA_B2G ? "BuyerReferenceB2G" : "BuyerReference").asText())
                || reference.equals(profile.path("CHECKOUT_TEST_DEFAULTS").path(route.country()).path("BuyerReference").asText()))) {
            addTestField(fields, "BuyerReference", reference);
        }
        if ("MY".equals(route.country())) {
            addState(fields, invoice, "AccountingSupplierParty", "SellerState");
            addState(fields, invoice, "AccountingCustomerParty", "BuyerState");
            addState(fields, invoice, "DeliveryLocation", "DeliveryState");
        }
        if (route == Route.CROATIA_B2B || route.mexico()) {
            var lines = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "InvoiceLine");
            for (int i = 0; i < lines.getLength(); i++) {
                var line = (Element) lines.item(i);
                var ids = line.getElementsByTagNameNS(UBL_AGGREGATE, "SellersItemIdentification");
                if (ids.getLength() != 1) continue;
                String sku = elementText((Element) ids.item(0), UBL_BASIC, "ID");
                if (sku.isEmpty() || sku.length() > 100 || StringUtils.containsAny(sku, "=\r\n")) continue;
                String code = elementText(line, UBL_BASIC, "ItemClassificationCode");
                if (route.mexico()) {
                    var quantity = (Element) line.getElementsByTagNameNS(UBL_BASIC, "InvoicedQuantity").item(0);
                    if (quantity == null) continue;
                    code += "," + quantity.getAttribute("unitCode");
                    if (!code.matches("[0-9]{8},[A-Z0-9]{2,3}")) continue;
                } else if (!code.matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{2}")) continue;
                fields.withObjectProperty("Classifications").put(sku, code);
            }
        }
        return fields;
    }

    private static void addState(ObjectNode fields, Element invoice, String party, String key) {
        var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, party);
        if (parties.getLength() != 1) return;
        String code = elementText((Element) parties.item(0), UBL_BASIC, "CountrySubentityCode");
        if (code.matches("VRBL:MY:(0[1-9]|1[0-6])")) fields.put(key, code);
    }

    private MessageStatus recordStatus(SandboxInvoiceReference reference, MessageStatus status) {
        try {
            SuccessfulSandboxFields.finish(profileFile, reference, status);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not update Vertex TEST fields for {}", reference.route(), e);
        }
        return status;
    }

    private static void addTestTaxId(ObjectNode fields, Element invoice, String party, String key) {
        var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, party);
        if (parties.getLength() == 1) {
            var taxSchemes = ((Element) parties.item(0)).getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme");
            if (taxSchemes.getLength() == 1) {
                addTestField(fields, key, elementText((Element) taxSchemes.item(0), UBL_BASIC, "CompanyID"));
            }
        }
    }

    private static void addTestEndpoint(ObjectNode fields, Element invoice, String party, String prefix) {
        var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, party);
        if (parties.getLength() != 1) return;
        var endpoints = ((Element) parties.item(0)).getElementsByTagNameNS(UBL_BASIC, "EndpointID");
        if (endpoints.getLength() != 1) return;
        var endpoint = (Element) endpoints.item(0);
        String scheme = endpoint.getAttribute("schemeID");
        String id = endpoint.getTextContent().strip();
        if (StringUtils.isNoneBlank(scheme, id)) {
            addTestField(fields, prefix + "EndpointIDSchemeID", scheme);
            addTestField(fields, prefix + "EndpointID", id);
        }
    }

    private static void addTestField(ObjectNode fields, String key, String value) {
        if (!value.isBlank() && value.length() <= 100) fields.put(key, value);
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

    public StoreSubmission submitProfileExample(Route route, byte[] xml, Integer storeId) throws IOException {
        return submitProfileExample(route, xml, storeId, null);
    }

    public StoreSubmission submitProfileExample(Route route, byte[] xml, Integer storeId, TaxConfiguration configuration) throws IOException {
        if (route == Route.SERBIA_B2B) {
            throw new IllegalArgumentException("The Serbia example uses synthetic registration data and is available as a local XML download.");
        }
        if (route == Route.PORTUGAL_B2G) {
            throw new IllegalArgumentException("The Portugal example uses synthetic fiscal data and is available as a local XML download.");
        }
        if (route == Route.GREECE_B2G) {
            throw new IllegalArgumentException("The Greece example uses synthetic AADE data and is available as a local XML download.");
        }
        var invoice = InvoiceRestCall.parseDocument(xml);
        return new StoreSubmission(submitCountryProfile(route, xml, storeId, true, configuration), invoiceField(invoice, "BuyerReference"),
                elementText(invoice, VRBL, "Sender"));
    }

    public Submission submitCountryProfile(Route route, byte[] xml, Integer storeId) throws IOException {
        return submitCountryProfile(route, xml, storeId, null);
    }

    public Submission submitCountryProfile(Route route, byte[] xml, Integer storeId, TaxConfiguration configuration) throws IOException {
        return submitCountryProfile(route, xml, storeId, false, configuration);
    }

    private Submission submitCountryProfile(Route route, byte[] xml, Integer storeId, boolean sample, TaxConfiguration configuration) throws IOException {
        if (!route.countryProfile()) throw new IllegalArgumentException("Select a country profile route.");
        var account = account(route, configuration);
        var settings = account.settings().path(route.country());
        var invoice = InvoiceRestCall.parseDocument(xml);
        if (route == Route.PORTUGAL_B2G) {
            if (!matchesPortugalProfile(invoice, route, settings)) {
                throw new IllegalArgumentException("Check the Portuguese B2G receiver, registered VAT IDs and authority reference in Vertex TEST.");
            }
            return submitInvoice(account, route, xml, storeId, sample);
        }
        if ("RO".equals(route.country())) {
            if (!matchesRomaniaProfile(invoice, route, settings) || (sample && !matchesRomaniaExampleBuyer(invoice, route, settings))) {
                throw new IllegalArgumentException("Check the Romanian seller VAT ID and route-specific buyer tax ID and reference in Vertex TEST.");
            }
            return submitInvoice(account, route, xml, storeId, sample);
        }
        if ("IT".equals(route.country())) {
            if (!matchesItalyProfile(invoice, route, settings)) {
                throw new IllegalArgumentException("Check the Italian seller VAT ID, buyer tax ID and registered SdI code in Vertex TEST.");
            }
            return submitInvoice(account, route, xml, storeId, sample);
        }
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || (route == Route.SERBIA_B2B && (!"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "CustomizationID"))
                    || !"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "ProfileID"))
                    || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                    || !"RSD".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                    || !matchesSandboxParty(invoice, settings, "AccountingSupplierParty", "Sender", true)
                    || !matchesSandboxParty(invoice, settings, "AccountingCustomerParty", "Receiver", true)))
                || (route == Route.NETHERLANDS_B2G && !dutchInvoice(invoice, sample))
                || (route == Route.GREECE_B2G && (!"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "CustomizationID"))
                    || !"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "ProfileID"))
                    || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                    || !"VRBL:GR:1.1".equals(elementText(invoice, VRBL, "InvoiceSubtypeCode"))
                    || !matchesSandboxParty(invoice, settings, "AccountingSupplierParty", "Sender", true)
                    || !matchesSandboxParty(invoice, settings, "AccountingCustomerParty", "Receiver", true)))
                || (route == Route.SWEDEN_B2G && (!"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "CustomizationID"))
                    || !"urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "ProfileID"))
                    || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                    || invoice.getElementsByTagNameNS(VRBL, "SdIReceiverCode").getLength() != 0
                    || invoice.getElementsByTagNameNS(VRBL, "TransmissionFormatCode").getLength() != 0))
                || !route.receiver().equals(settings.path("Receiver").asText())
                || !route.receiver().equals(elementText(invoice, VRBL, "Receiver"))
                || !matchesSandboxSetting(settings, "Sender", elementText(invoice, VRBL, "Sender"))
                || !matchesSandboxSetting(settings, "InvoiceTypeCode", invoiceField(invoice, "InvoiceTypeCode"))
                || !matchesProfileParty(invoice, settings, "AccountingSupplierParty", "Sender")
                || !(route == Route.SWEDEN_B2G
                    ? matchesSandboxParty(invoice, settings, "AccountingCustomerParty", "Receiver", false)
                    : matchesProfileParty(invoice, settings, "AccountingCustomerParty", "Receiver"))
                || (route.authority() && StringUtils.isBlank(invoiceField(invoice, "BuyerReference")))) {
            throw new IllegalArgumentException("Check the registered sender, seller, buyer and receiver for " + route.label() + " in Vertex TEST.");
        }
        return submitInvoice(account, route, xml, storeId, sample);
    }

    private static boolean matchesPortugalProfile(Element invoice, Route route, JsonNode settings) {
        String sellerVat = elementText(invoice, VRBL, "Sender");
        return UBL_INVOICE.equals(invoice.getNamespaceURI()) && "Invoice".equals(invoice.getLocalName())
                && route.receiver().equals(settings.path("Receiver").asText())
                && route.receiver().equals(elementText(invoice, VRBL, "Receiver"))
                && PortugalInvoice.BILLING_ID.equals(invoiceField(invoice, "CustomizationID"))
                && PortugalInvoice.BILLING_ID.equals(invoiceField(invoice, "ProfileID"))
                && "380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                && "EUR".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                && invoice.getElementsByTagNameNS(UBL_BASIC, "EndpointID").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "ReceiverDetails").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "SdIReceiverCode").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "TransmissionFormatCode").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "BillingSoftware").getLength() == 1
                && invoice.getElementsByTagNameNS(UBL_BASIC, "EmbeddedDocumentBinaryObject").getLength() == 1
                && PortugalInvoice.validVat(sellerVat)
                && matchesSandboxSetting(settings, "AccountingSupplierPartyVAT", sellerVat)
                && matchesProfileVat(invoice, settings, "AccountingSupplierParty")
                && matchesProfileVat(invoice, settings, "AccountingCustomerParty")
                && matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference"));
    }

    // The Dutch profile accepts checkout invoices only. Credit notes use code 381.
    private static boolean dutchInvoice(Element invoice, boolean sample) {
        String version = elementText(invoice, UBL_BASIC, "UBLVersionID");
        String payment = elementText(invoice, UBL_BASIC, "PaymentMeansCode");
        String billing = "urn:vertexinc:vrbl:billing:1";
        return billing.equals(invoiceField(invoice, "CustomizationID"))
                && billing.equals(invoiceField(invoice, "ProfileID"))
                && "380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                && (sample ? DutchSandboxOptions.VERSIONS.contains(version) && DutchSandboxOptions.PAYMENTS.contains(payment)
                           : "2.1".equals(version) && dutchCheckoutPayment(invoice, payment))
                && invoice.getElementsByTagNameNS(VRBL, "SdIReceiverCode").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "TransmissionFormatCode").getLength() == 0;
    }

    private static boolean dutchCheckoutPayment(Element invoice, String code) {
        var accounts = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "PayeeFinancialAccount");
        if (invoice.getElementsByTagNameNS(UBL_AGGREGATE, "CardAccount").getLength() != 0
                || invoice.getElementsByTagNameNS(UBL_AGGREGATE, "PaymentMandate").getLength() != 0) return false;
        return switch (code) {
            case "48" -> accounts.getLength() == 0;
            case "57" -> {
                var references = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "OrderReference");
                yield accounts.getLength() == 0 && references.getLength() == 1
                        && elementText((Element) references.item(0), UBL_BASIC, "ID").matches("TEST-NL-PO-[1-9][0-9]*");
            }
            case "30" -> accounts.getLength() == 1 && DutchCheckoutPayment.validAccount(
                    elementText((Element) accounts.item(0), UBL_BASIC, "ID"));
            default -> false;
        };
    }

    private static boolean matchesRomaniaExampleBuyer(Element invoice, Route route, JsonNode settings) {
        String suffix = route.authority() ? "B2G" : "B2B";
        var buyer = (Element) invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty").item(0);
        return matchesSandboxSetting(settings, "BuyerName" + suffix, elementText(buyer, UBL_BASIC, "RegistrationName"))
                && matchesSandboxSetting(settings, "BuyerStreet" + suffix, elementText(buyer, UBL_BASIC, "StreetName"))
                && matchesSandboxSetting(settings, "BuyerCity" + suffix, elementText(buyer, UBL_BASIC, "CityName"))
                && matchesSandboxSetting(settings, "BuyerPostalCode" + suffix, elementText(buyer, UBL_BASIC, "PostalZone"))
                && matchesSandboxSetting(settings, "BuyerState" + suffix, elementText(buyer, UBL_BASIC, "CountrySubentity"));
    }

    private static boolean matchesRomaniaProfile(Element invoice, Route route, JsonNode settings) {
        String seller = RomaniaInvoice.taxId(settings.path("AccountingSupplierPartyVAT").asText());
        String buyer = RomaniaInvoice.taxId(settings.path(route.authority() ? "BuyerTaxIdB2G" : "BuyerTaxIdB2B").asText());
        String reference = settings.path("BuyerReferenceB2G").asText().trim();
        var buyers = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
        if (buyers.getLength() != 1 || !RomaniaInvoice.validBuyerTaxId(buyer)) return false;
        var buyerParty = (Element) buyers.item(0);
        var tax = buyerParty.getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme");
        var legal = buyerParty.getElementsByTagNameNS(UBL_AGGREGATE, "PartyLegalEntity");

        return UBL_INVOICE.equals(invoice.getNamespaceURI()) && "Invoice".equals(invoice.getLocalName())
                && route.receiver().equals(settings.path("Receiver").asText())
                && route.receiver().equals(elementText(invoice, VRBL, "Receiver"))
                && seller.matches("RO[1-9][0-9]{1,9}") && seller.equals(elementText(invoice, VRBL, "Sender"))
                && matchesProfileVat(invoice, settings, "AccountingSupplierParty")
                && RomaniaInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                && RomaniaInvoice.PROFILE.equals(invoiceField(invoice, "ProfileID"))
                && RomaniaInvoice.SALES_INVOICE.equals(invoiceField(invoice, "InvoiceTypeCode"))
                && "RON".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                && invoice.getElementsByTagNameNS(UBL_BASIC, "EndpointID").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "ReceiverDetails").getLength() == 0
                && (buyer.startsWith("RO")
                    ? tax.getLength() == 1 && buyer.equals(elementText((Element) tax.item(0), UBL_BASIC, "CompanyID"))
                    : tax.getLength() == 0 && legal.getLength() == 1
                        && buyer.equals(elementText((Element) legal.item(0), UBL_BASIC, "CompanyID")))
                && (!route.authority() || !reference.isBlank() && reference.equals(invoiceField(invoice, "BuyerReference")));
    }

    private static boolean matchesItalyProfile(Element invoice, Route route, JsonNode settings) {
        String sellerVat = elementText(invoice, VRBL, "Sender");
        String sdi = elementText(invoice, VRBL, "SdIReceiverCode");
        return UBL_INVOICE.equals(invoice.getNamespaceURI()) && "Invoice".equals(invoice.getLocalName())
                && route.receiver().equals(settings.path("Receiver").asText())
                && route.receiver().equals(elementText(invoice, VRBL, "Receiver"))
                && CountryProfileInvoice.italyFormat(route).equals(elementText(invoice, VRBL, "TransmissionFormatCode"))
                && CountryProfileInvoice.italySdi(route.authority(), sdi)
                && matchesSandboxSetting(settings, CountryProfileInvoice.italySdiField(route), sdi)
                && "urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "CustomizationID"))
                && "urn:vertexinc:vrbl:billing:1".equals(invoiceField(invoice, "ProfileID"))
                && "VRBL:IT:TD01".equals(invoiceField(invoice, "InvoiceTypeCode"))
                && invoice.getElementsByTagNameNS(UBL_BASIC, "EndpointID").getLength() == 0
                && invoice.getElementsByTagNameNS(VRBL, "ReceiverDetails").getLength() == 0
                && matchesSandboxSetting(settings, "AccountingSupplierPartyVAT", sellerVat)
                && matchesProfileVat(invoice, settings, "AccountingSupplierParty")
                && matchesItalyBuyer(invoice, settings);
    }

    private static boolean matchesItalyBuyer(Element invoice, JsonNode settings) {
        if (settings.path("BuyerFiscalCode").asText("").isBlank()) {
            return matchesProfileVat(invoice, settings, "AccountingCustomerParty");
        }
        var buyers = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
        if (buyers.getLength() != 1) return false;
        var buyer = (Element) buyers.item(0);
        if (buyer.getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme").getLength() != 0) return false;
        var identifiers = buyer.getElementsByTagNameNS(UBL_AGGREGATE, "PartyIdentification");
        if (identifiers.getLength() != 1) return false;
        var ids = ((Element) identifiers.item(0)).getElementsByTagNameNS(UBL_BASIC, "ID");
        return ids.getLength() == 1 && "0210".equals(((Element) ids.item(0)).getAttribute("schemeID"))
                && matchesSandboxSetting(settings, "BuyerFiscalCode", ids.item(0).getTextContent().strip());
    }

    private static boolean matchesProfileParty(Element invoice, JsonNode settings, String partyName, String prefix) {
        if (StringUtils.isNotBlank(settings.path(prefix + "EndpointID").asText())) {
            return matchesSandboxParty(invoice, settings, partyName, prefix, true);
        }
        return matchesProfileVat(invoice, settings, partyName);
    }

    private static boolean matchesProfileVat(Element invoice, JsonNode settings, String partyName) {
        var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, partyName);
        if (parties.getLength() != 1) return false;
        var tax = ((Element) parties.item(0)).getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme");
        return tax.getLength() == 1 && matchesSandboxSetting(settings, partyName + "VAT",
                elementText((Element) tax.item(0), UBL_BASIC, "CompanyID"));
    }

    public Submission submitPeppolCheckout(Route route, byte[] xml) throws IOException {
        return submitPeppolCheckout(route, xml, null);
    }

    public Submission submitPeppolCheckout(Route route, byte[] xml, TaxConfiguration configuration) throws IOException {
        return submitPeppolCheckout(route, xml, configuration, null);
    }

    public Submission submitPeppolCheckout(Route route, byte[] xml, TaxConfiguration configuration, Integer storeId) throws IOException {
        if (!route.supportsPeppolCheckout()) {
            throw new IllegalArgumentException("Select a Peppol checkout sandbox route.");
        }
        var account = account(route, configuration);
        return submitPeppol(account, route, xml, checkoutSettings(account.settings(), route, configuration), storeId, false);
    }

    public String checkoutReceiver(Route route, TaxConfiguration configuration) throws IOException {
        var settings = checkoutSettings(account(route, configuration).settings(), route, configuration);
        return route.profileReceiverRequired() ? settings.path("Receiver").asText() : route.receiver();
    }

    private JsonNode checkoutSettings(JsonNode account, Route route, TaxConfiguration configuration) {
        if (!(account.path(route.country()) instanceof ObjectNode configured)) {
            throw new IllegalArgumentException("Set up " + route.label() + " in the selected Vertex TEST profile before sending.");
        }
        ObjectNode settings = configured.deepCopy();
        applySellerInputs(settings, route, configuration);
        if (route.belgium()) {
            applyBelgianCheckoutSettings(settings, route);
            return settings;
        }
        if ("DK".equals(route.country())) {
            if (route == Route.DENMARK_B2B) {
                for (String field : List.of("ReceiverEndpointID", "ReceiverEndpointIDSchemeID")) {
                    settings.put(field, configured.path(field + "B2B").asText());
                }
                settings.put("AccountingCustomerPartyVAT", configured.path("BuyerVatB2B").asText());
            }
            String vat = settings.path("AccountingSupplierPartyVAT").asText();
            if (!PeppolCheckoutInvoice.validVat("DK", vat) || !vat.equals(settings.path("Sender").asText())) {
                throw new IllegalArgumentException("Configure the seller VAT ID as the Vertex TEST sender for " + route.label() + ".");
            }
            for (String party : List.of("Sender", "Receiver")) {
                if (!PeppolCheckoutInvoice.validDenmarkEndpoint(route, settings.path(party + "EndpointIDSchemeID").asText(),
                        settings.path(party + "EndpointID").asText())) {
                    throw new IllegalArgumentException("Configure the registered " + party + " endpoint for " + route.label() + " in Vertex TEST.");
                }
            }
            if (route == Route.DENMARK_B2B && !PeppolCheckoutInvoice.validVat("DK", settings.path("AccountingCustomerPartyVAT").asText())) {
                throw new IllegalArgumentException("Configure BuyerVatB2B for Denmark OIOUBL in Vertex TEST.");
            }
            return settings;
        }
        if (route.germany() && configuration != null) applyGermanRecipient(settings, route, configuration);
        if ("SK".equals(route.country())) {
            String sellerDic = configuration == null ? "" : StringUtils.deleteWhitespace(configuration.getSlovakiaSellerDic());
            String buyerDic = configuration == null ? "" : StringUtils.deleteWhitespace(configuration.getSlovakiaSandboxBuyerDic());
            if (!SlovakiaInvoice.validDic(sellerDic)) {
                throw new IllegalArgumentException("Save the registered Slovak seller DIČ before enabling TEST checkout.");
            }
            if (!route.authority() && !SlovakiaInvoice.validDic(buyerDic)) {
                throw new IllegalArgumentException("Save the registered Slovak sandbox buyer DIČ before enabling TEST checkout.");
            }
            settings.put("SenderEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            settings.put("SenderEndpointID", sellerDic);
            settings.put("ReceiverEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
            settings.put("ReceiverEndpointID", buyerDic);
            putInput(settings, "Sender", configuration.getSlovakiaInvoiceSender());
            if (route.authority()) applySlovakAuthority(settings, configured);
            return settings;
        }
        var country = PeppolCheckoutInvoice.Country.forCode(route.country());
        if (country == PeppolCheckoutInvoice.Country.AE) {
            String suffix = route.authority() ? "B2G" : "B2B";
            for (String field : List.of("ReceiverEndpointIDSchemeID", "ReceiverEndpointID", "BuyerReference")) {
                settings.put(field, configured.path(field + suffix).asText().strip());
            }
            settings.put("Receiver", configured.path("Receiver" + suffix).asText().strip());
            settings.put("AccountingCustomerPartyVAT", configured.path("BuyerVat" + suffix).asText().strip());
            if (configuration != null) {
                putInput(settings, "SellerTradeLicense", configuration.getUaeSellerTradeLicense());
                putInput(settings, "SellerLicensingAuthority", configuration.getUaeSellerLicensingAuthority());
            }
            if (!PeppolCheckoutInvoice.validIrelandReceiver(settings.path("Receiver").asText())
                    || !PeppolCheckoutInvoice.validVat("AE", settings.path("AccountingSupplierPartyVAT").asText())
                    || !PeppolCheckoutInvoice.validUaeBuyerTax(settings.path("ReceiverEndpointID").asText(),
                            settings.path("AccountingCustomerPartyVAT").asText())
                    || !StringUtils.isNoneBlank(settings.path("Sender").asText(), settings.path("SellerTradeLicense").asText(),
                            settings.path("SellerLicensingAuthority").asText())
                    || (route.authority() && settings.path("BuyerReference").asText().isBlank())) {
                throw new IllegalArgumentException("Configure the registered UAE TEST receiver, seller and buyer for " + route.label() + ".");
            }
        }
        if (country == PeppolCheckoutInvoice.Country.JP) {
            String suffix = route.authority() ? "B2G" : "B2B";
            for (String field : List.of("ReceiverEndpointID", "ReceiverEndpointIDSchemeID", "BuyerReference")) {
                settings.put(field, configured.path(field + suffix).asText().strip());
            }
            String sellerVat = settings.path("AccountingSupplierPartyVAT").asText();
            String buyerVat = configured.path("BuyerVat" + suffix).asText().strip();
            String sender = PeppolCheckoutInvoice.japanSender(sellerVat);
            if (sender.isEmpty() || !route.receiver().equals(settings.path("Receiver").asText())
                    || (route.authority() && settings.path("BuyerReference").asText().isBlank())
                    || (!buyerVat.isEmpty() && !PeppolCheckoutInvoice.validVat("JP", buyerVat))) {
                throw new IllegalArgumentException("Configure the Japan TEST seller registration, receiver and recipient details.");
            }
            settings.put("Sender", sender);
            settings.put("AccountingCustomerPartyVAT", buyerVat);
        }
        if (country == PeppolCheckoutInvoice.Country.IS) {
            String vat = settings.path("AccountingSupplierPartyVAT").asText();
            if (!PeppolCheckoutInvoice.validVat("IS", vat) || !route.receiver().equals(settings.path("Receiver").asText())) {
                throw new IllegalArgumentException("Configure the registered Iceland seller VAT and receiver in Vertex TEST.");
            }
            if (!route.authority() && !PeppolCheckoutInvoice.validVat("IS", settings.path("AccountingCustomerPartyVAT").asText())) {
                throw new IllegalArgumentException("Configure the registered Iceland business buyer VAT in Vertex TEST.");
            }
            settings.put("Sender", vat);
        }
        if (route == Route.SPAIN_B2G) {
            if (!PeppolCheckoutInvoice.validVat("ES", settings.path("AccountingCustomerPartyVAT").asText())) {
                throw new IllegalArgumentException("Configure the Spanish public authority tax ID in the Vertex TEST profile.");
            }
            return settings;
        }
        if (route == Route.FRANCE_CHECKOUT) {
            for (String prefix : new String[]{"Sender", "Receiver"}) {
                String vat = settings.path("Sender".equals(prefix) ? "AccountingSupplierPartyVAT" : "AccountingCustomerPartyVAT").asText();
                String id = settings.path(prefix + "EndpointID").asText();
                if (!FranceFlux.endpoint(settings.path(prefix + "EndpointIDSchemeID").asText(), id, false)
                        || !id.startsWith(FranceFlux.siren(vat))) {
                    throw new IllegalArgumentException("Configure France TEST endpoints with scheme 0225 and the corresponding SIREN.");
                }
            }
            return settings;
        }
        if (!validCheckoutEndpoint(country, settings, "Sender") || !validCheckoutEndpoint(country, settings, "Receiver")) {
            throw new IllegalArgumentException("Configure valid seller and buyer Peppol endpoints for "
                    + route.country() + " in the selected TEST profile.");
        }
        if (route == Route.AUSTRALIA_B2G && (!route.receiver().equals(settings.path("Receiver").asText())
                || !PeppolCheckoutInvoice.validVat("AU", settings.path("AccountingSupplierPartyVAT").asText())
                || !PeppolCheckoutInvoice.validVat("AU", settings.path("AccountingCustomerPartyVAT").asText())
                || settings.path("BuyerReference").asText().isBlank())) {
            throw new IllegalArgumentException("Configure the registered Australian TEST receiver, seller and buyer ABNs, and buyer reference.");
        }
        String receiver = settings.path("Receiver").asText();
        if (route.profileReceiverRequired() && (route == Route.IRELAND_B2G
                ? !PeppolCheckoutInvoice.validIrelandReceiver(receiver) : !receiver.matches("[A-Za-z0-9_.-]{1,100}"))) {
            throw new IllegalArgumentException("Configure the registered Vertex TEST receiver for " + route.country() + ".");
        }
        if (route.profileReceiverRequired() && country != PeppolCheckoutInvoice.Country.AE && !route.authority()
                && !PeppolCheckoutInvoice.validVat(route.country(), settings.path("AccountingCustomerPartyVAT").asText())) {
            throw new IllegalArgumentException("Configure the registered Vertex TEST buyer tax ID for " + route.country() + ".");
        }
        return settings;
    }

    private static void applyBelgianCheckoutSettings(ObjectNode settings, Route route) {
        if (route.authority()) {
            for (String field : List.of("ReceiverEndpointID", "ReceiverEndpointIDSchemeID", "BuyerReference")) {
                settings.put(field, settings.path(field + "B2G").asText().strip());
            }
            settings.put("AccountingCustomerPartyVAT", settings.path("BuyerVatB2G").asText().strip());
        }
        String vat = settings.path("AccountingSupplierPartyVAT").asText();
        String buyerVat = settings.path("AccountingCustomerPartyVAT").asText();
        if (!BelgiumInvoice.validVat(vat) || !route.receiver().equals(settings.path("Receiver").asText())
                || (route.authority() ? (!buyerVat.isBlank() && !BelgiumInvoice.validVat(buyerVat)) || settings.path("BuyerReference").asText().isBlank()
                                     : !BelgiumInvoice.validVat(buyerVat))) {
            throw new IllegalArgumentException("Configure the Belgian TEST receiver, seller VAT, and buyer details for " + route.label() + ".");
        }
        for (String party : List.of("Sender", "Receiver")) {
            if (!BelgiumInvoice.validEndpoint(settings.path(party + "EndpointIDSchemeID").asText(),
                    settings.path(party + "EndpointID").asText())) {
                throw new IllegalArgumentException("Configure the registered Belgian TEST " + party + " endpoint for " + route.label() + ".");
            }
        }
        settings.put("Sender", StringUtils.deleteWhitespace(vat).toUpperCase(Locale.ROOT));
        settings.put("AccountingSupplierPartyVAT", settings.path("Sender").asText());
        settings.put("AccountingCustomerPartyVAT", StringUtils.deleteWhitespace(buyerVat).toUpperCase(Locale.ROOT));
    }

    private static void applySlovakAuthority(ObjectNode settings, JsonNode profile) {
        String dic = profile.path("ReceiverEndpointIDB2G").asText().strip();
        String reference = profile.path("BuyerReferenceB2G").asText().strip();
        String vat = profile.path("BuyerVatB2G").asText().strip();
        if (!SlovakiaInvoice.validDic(dic) || reference.isBlank() || (!vat.isEmpty() && !SlovakiaInvoice.validVat(vat))) {
            throw new IllegalArgumentException("Configure the registered Slovak TEST authority DIČ, buyer reference and any VAT ID.");
        }
        settings.put("ReceiverEndpointIDSchemeID", SlovakiaInvoice.DIC_SCHEME);
        settings.put("ReceiverEndpointID", dic);
        settings.put("BuyerReference", reference);
        settings.put("AccountingCustomerPartyVAT", vat);
    }

    private static void applySellerInputs(ObjectNode settings, Route route, TaxConfiguration configuration) {
        if (configuration == null || route == Route.FRANCE_B2G) return;
        if (route.germany()) {
            putSellerInputs(settings, configuration.getGermanyInvoiceSender(), configuration.getGermanySellerPeppolScheme(),
                    configuration.getGermanySellerPeppolEndpoint());
        } else if (route.belgium()) {
            putSellerInputs(settings, null, configuration.getBelgiumSellerPeppolScheme(),
                    configuration.getBelgiumSellerPeppolEndpoint());
        } else if (route.peppolCheckout() || route.profileReceiverRequired()) {
            putSellerInputs(settings, configuration.getPeppolCheckoutSender(), configuration.getPeppolCheckoutSellerScheme(),
                    configuration.getPeppolCheckoutSellerEndpoint());
        }
    }

    private static void putSellerInputs(ObjectNode settings, String sender, String scheme, String endpoint) {
        putInput(settings, "Sender", sender);
        putInput(settings, "SenderEndpointIDSchemeID", scheme);
        putInput(settings, "SenderEndpointID", endpoint);
    }

    private static void putInput(ObjectNode settings, String field, String value) {
        if (StringUtils.isNotBlank(value)) settings.put(field, value.strip());
    }

    private static void applyGermanRecipient(ObjectNode settings, Route route, TaxConfiguration configuration) {
        var recipient = route.authority() ? configuration.getGermanySandboxB2g() : configuration.getGermanySandboxB2b();
        if (StringUtils.isNotBlank(recipient.getPeppolScheme()) || StringUtils.isNotBlank(recipient.getPeppolEndpoint())) {
            settings.put("ReceiverEndpointIDSchemeID", StringUtils.trimToEmpty(recipient.getPeppolScheme()));
            settings.put("ReceiverEndpointID", StringUtils.trimToEmpty(recipient.getPeppolEndpoint()));
        }
        if (route.authority() && StringUtils.isNotBlank(configuration.getGermanySandboxLeitwegId())) {
            settings.put("LeitwegId", configuration.getGermanySandboxLeitwegId().strip().toUpperCase(Locale.ROOT));
        }
    }

    private static boolean validCheckoutEndpoint(PeppolCheckoutInvoice.Country country, JsonNode settings, String prefix) {
        String scheme = settings.path(prefix + "EndpointIDSchemeID").asText();
        String endpoint = settings.path(prefix + "EndpointID").asText();
        if ("Sender".equals(prefix) && country != null) return PeppolCheckoutInvoice.validSellerEndpoint(country, scheme, endpoint);
        return country == null ? GermanyInvoice.validEndpoint(scheme, endpoint)
                : PeppolCheckoutInvoice.validEndpoint(country, scheme, endpoint);
    }

    private Submission submitPeppol(TestAccount account, Route route, byte[] xml, JsonNode settings, Integer storeId, boolean sample)
            throws IOException {
        var invoice = InvoiceRestCall.parseDocument(xml);
        var routing = invoice.getElementsByTagNameNS(VRBL, "RoutingDetails");
        String receiver = route.profileReceiverRequired() ? settings.path("Receiver").asText() : route.receiver();
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || routing.getLength() != 1 || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                || !receiver.equals(elementText((Element) routing.item(0), VRBL, "Receiver"))
                || !matchesSandboxSetting(settings, "Sender", elementText((Element) routing.item(0), VRBL, "Sender"))
                || (route == Route.SPAIN_B2G
                    ? !SpainFacturaE.matchesTestParties(invoice, settings.path("AccountingCustomerPartyVAT").asText())
                    : !matchesSandboxSeller(invoice, settings, route)
                        || !matchesSandboxParty(invoice, settings, "AccountingCustomerParty", "Receiver",
                                !route.authority() && route != Route.SLOVAKIA_B2B && !"JP".equals(route.country()) && !"AE".equals(route.country())
                                || (route == Route.SLOVAKIA_B2G || "JP".equals(route.country()) || "AE".equals(route.country()) || route == Route.BELGIUM_B2G)
                                    && !settings.path("AccountingCustomerPartyVAT").asText().isBlank()))
                || (route.belgium() && (!BelgiumInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                        || !BelgiumInvoice.PROFILE.equals(invoiceField(invoice, "ProfileID"))
                        || !"EUR".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                        || invoiceField(invoice, "BuyerReference").isBlank()
                        || (route.authority() && !matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference")))))
                || ("SK".equals(route.country()) && (!SlovakiaInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                        || !SlovakiaInvoice.PROFILE.equals(invoiceField(invoice, "ProfileID"))))
                || ("JP".equals(route.country()) && (!PeppolCheckoutInvoice.JP_CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                        || !PeppolCheckoutInvoice.JP_PROFILE.equals(invoiceField(invoice, "ProfileID"))
                        || !"JPY".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                        || (route.authority() && !matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference")))))
                || ("AE".equals(route.country()) && (!PeppolCheckoutInvoice.AE_CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                        || !PeppolCheckoutInvoice.AE_PROFILE.equals(invoiceField(invoice, "ProfileID"))
                        || !"AED".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                        || !(settings.path("ReceiverEndpointIDSchemeID").asText() + ":" + settings.path("ReceiverEndpointID").asText())
                                .equals(elementText((Element) routing.item(0), VRBL, "ReceiverDetails"))
                        || (route.authority() && !matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference")))))
                || (route == Route.AUSTRALIA_B2G && (!PeppolCheckoutInvoice.AU_CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                        || !PeppolCheckoutInvoice.AU_PROFILE.equals(invoiceField(invoice, "ProfileID"))
                        || !"AUD".equals(invoiceField(invoice, "DocumentCurrencyCode"))
                        || !matchesLegalAbn(invoice, settings, "AccountingSupplierParty")
                        || !matchesLegalAbn(invoice, settings, "AccountingCustomerParty")
                        || !matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference"))))
                || (route == Route.SLOVAKIA_B2G && !matchesSandboxSetting(settings, "BuyerReference", invoiceField(invoice, "BuyerReference")))
                || (route == Route.GERMANY_B2G && !StringUtils.defaultIfBlank(settings.path("LeitwegId").asText(),
                        settings.path("BuyerReference").asText("99000000-18188-18")).equals(invoiceField(invoice, "BuyerReference")))) {
            throw new IllegalArgumentException("Use the registered sender, seller and buyer for this route in the selected TEST profile.");
        }
        if (route == Route.FRANCE_CHECKOUT || route == Route.FRANCE_B2G) {
            FranceFlux.validate(invoice, route);
        }
        return submitInvoice(account, route, xml, storeId, sample);
    }

    private static boolean matchesLegalAbn(Element invoice, JsonNode settings, String partyName) {
        var party = (Element) invoice.getElementsByTagNameNS(UBL_AGGREGATE, partyName).item(0);
        var entities = party.getElementsByTagNameNS(UBL_AGGREGATE, "PartyLegalEntity");
        if (entities.getLength() != 1) return false;
        var ids = ((Element) entities.item(0)).getElementsByTagNameNS(UBL_BASIC, "CompanyID");
        if (ids.getLength() != 1) return false;
        var id = (Element) ids.item(0);
        return "0151".equals(id.getAttribute("schemeID"))
                && id.getTextContent().equals(StringUtils.deleteWhitespace(settings.path(partyName + "VAT").asText()));
    }

    private static boolean matchesSandboxSeller(Element invoice, JsonNode settings, Route route) {
        if (route.peppolSample() && !"AE".equals(route.country()) && !"DK".equals(route.country()) && !"IS".equals(route.country()) && !"JP".equals(route.country())) {
            return matchesSandboxParty(invoice, settings, "AccountingSupplierParty", "Sender", true,
                    vat -> SandboxStoreInvoice.validPeppolSellerVat(route, vat));
        }
        return matchesSandboxParty(invoice, settings, "AccountingSupplierParty", "Sender", true);
    }

    private static boolean matchesSandboxParty(Element invoice, JsonNode settings, String partyName,
                                                String endpointPrefix, boolean requiresVat) {
        return matchesSandboxParty(invoice, settings, partyName, endpointPrefix, requiresVat,
                vat -> StringUtils.deleteWhitespace(vat).equalsIgnoreCase(settings.path(partyName + "VAT").asText()));
    }

    private static boolean matchesSandboxParty(Element invoice, JsonNode settings, String partyName,
                                                String endpointPrefix, boolean requiresVat, Predicate<String> validVat) {
        var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, partyName);
        if (parties.getLength() != 1) return false;
        var party = (Element) parties.item(0);
        var endpoints = party.getElementsByTagNameNS(UBL_BASIC, "EndpointID");
        if (endpoints.getLength() != 1) return false;
        var endpoint = (Element) endpoints.item(0);
        var taxSchemes = party.getElementsByTagNameNS(UBL_AGGREGATE, "PartyTaxScheme");
        String vat = taxSchemes.getLength() == 1 ? elementText((Element) taxSchemes.item(0), UBL_BASIC, "CompanyID") : "";
        boolean vatMatches = taxSchemes.getLength() == 0 && !requiresVat
                || !vat.isBlank() && validVat.test(vat);
        return vatMatches
                && matchesSandboxSetting(settings, endpointPrefix + "EndpointIDSchemeID", endpoint.getAttribute("schemeID"))
                && matchesSandboxSetting(settings, endpointPrefix + "EndpointID", endpoint.getTextContent().strip());
    }

    private static boolean matchesSandboxSetting(JsonNode settings, String field, String value) {
        return !value.isBlank() && value.equals(settings.path(field).asText());
    }

    public Submission submitMexicoCheckout(MerchantStore store, Billing buyer, long orderId, Instant issued,
                                           List<MexicoCheckoutInvoice.Line> lines, BigDecimal total) throws IOException {
        return submitMexicoCheckout(store, buyer, orderId, issued, lines, total, null);
    }

    public Submission submitMexicoCheckout(MerchantStore store, Billing buyer, long orderId, Instant issued,
                                           List<MexicoCheckoutInvoice.Line> lines, BigDecimal total,
                                           TaxConfiguration configuration) throws IOException {
        return submitCheckoutVrbl(MexicoCheckoutInvoice.route(buyer.getBuyerType()),
                renderMexicoCheckout(store, buyer, orderId, issued, lines, total, configuration), store.getId(), configuration);
    }

    public byte[] renderMexicoCheckout(MerchantStore store, Billing buyer, long orderId, Instant issued,
                                       List<MexicoCheckoutInvoice.Line> lines, BigDecimal total) throws IOException {
        return renderMexicoCheckout(store, buyer, orderId, issued, lines, total, null);
    }

    public byte[] renderMexicoCheckout(MerchantStore store, Billing buyer, long orderId, Instant issued,
                                       List<MexicoCheckoutInvoice.Line> lines, BigDecimal total,
                                       TaxConfiguration configuration) throws IOException {
        var settings = account(MexicoCheckoutInvoice.route(buyer.getBuyerType()), configuration).settings().path("MX");
        return MexicoCheckoutInvoice.build(settings, store, buyer, orderId, issued, lines, total);
    }

    private byte[] renderMexicoSample(Route route, MerchantStore store) throws IOException {
        requireMexicoStore(store);
        var seller = new MerchantStore();
        seller.setCountry(store.getCountry());
        seller.setVatNumber("TST010101A12");
        seller.setStorepostalcode("06600");
        var settings = JSON.createObjectNode()
                .put("Sender", seller.getVatNumber()).put("Receiver", route.receiver())
                .put("AccountingSupplierPartyVAT", seller.getVatNumber()).put("SellerLegalName", "EMISOR DE PRUEBA")
                .put("SellerFiscalPostalCode", "06600").put("SellerTaxRegime", "601")
                .put("SellerTimeZone", "America/Mexico_City")
                .put("AccountingCustomerPartyVAT", "BUY010101B12").put("BuyerLegalName", "COMPRADOR DE PRUEBA")
                .put("BuyerFiscalPostalCode", "06601").put("BuyerTaxRegime", "601").put("CfdiUse", "G03")
                .put("BuyerRfcB2G", "GOB010101A12").put("BuyerLegalNameB2G", "AUTORIDAD DE PRUEBA")
                .put("BuyerFiscalPostalCodeB2G", "06602").put("BuyerTaxRegimeB2G", "603").put("BuyerCfdiUseB2G", "G03");
        return buildMexicoSample(route, settings, seller).xml();
    }

    private static void requireMexicoStore(MerchantStore store) {
        if (store.getCountry() == null || !"MX".equalsIgnoreCase(store.getCountry().getIsoCode())) {
            throw new IllegalArgumentException("Choose a Mexican merchant store.");
        }
    }

    private StoreDraft buildMexicoSample(Route route, JsonNode settings, MerchantStore store) throws IOException {
        requireMexicoStore(store);
        var buyer = new Billing();
        var type = route.authority() ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS;
        buyer.setBuyerType(type);
        buyer.setCompany(settings.path(MexicoCheckoutInvoice.fiscalField(type, "BuyerLegalName")).asText());
        buyer.setVatNumber(settings.path(MexicoCheckoutInvoice.fiscalField(type, "AccountingCustomerPartyVAT")).asText());
        buyer.setPostalCode(settings.path(MexicoCheckoutInvoice.fiscalField(type, "BuyerFiscalPostalCode")).asText());
        String invoiceNumber = InvoiceMessageReference.sample(route);
        var item = new MexicoCheckoutInvoice.Line("SYNTHETIC", "Test keyboard", "Synthetic test item",
                new MexicoCheckoutInvoice.Classification("43211706", "H87"), BigDecimal.ONE,
                new BigDecimal("100.00"), BigDecimal.valueOf(16), new BigDecimal("16.00"));
        byte[] xml = MexicoCheckoutInvoice.build(settings, store, buyer, invoiceNumber, Instant.now(),
                List.of(item), new BigDecimal("116.00"));
        return new StoreDraft(xml, invoiceNumber, settings.path("Sender").asText(), null, null);
    }

    public Submission submitCroatiaCheckout(MerchantStore store, String buyerVat, Long orderId,
                                            List<CroatiaCheckoutInvoice.Line> lines, PaymentType paymentType) throws IOException {
        return submitCheckoutVrbl(Route.CROATIA_B2B, renderCroatiaCheckout(store, buyerVat, orderId, lines, paymentType), store.getId());
    }

    public byte[] renderCroatiaCheckout(MerchantStore store, String buyerVat, Long orderId,
                                        List<CroatiaCheckoutInvoice.Line> lines, PaymentType paymentType) throws IOException {
        var settings = profile(DEFAULT_PROFILE).path("HR");
        String buyerOib = SandboxStoreInvoice.croatianOib(buyerVat, "sandbox buyer");
        String testBuyer = SandboxStoreInvoice.croatianOib(settings.path("AccountingCustomerPartyVAT").asText(), "configured sandbox buyer");
        if (!testBuyer.equals(buyerOib)) {
            throw new IllegalArgumentException("Use the Croatia buyer registered in the selected TEST profile.");
        }
        String sender = settings.path("Sender").asText();
        String sellerVat = SandboxStoreInvoice.sellerVat(Route.CROATIA_B2B, store, null);
        String key = sellerVat + ":" + store.getCode() + ":" + orderId;
        UUID invoiceId = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
        String invoiceNumber = Long.toUnsignedString(invoiceId.getLeastSignificantBits()) + "/TEST/1";
        return SandboxStoreInvoice.buildCroatia(syntheticInvoice(sender), store, sender, sellerVat, testBuyer, invoiceNumber, lines, paymentType).xml();
    }

    public Submission submitCheckoutVrbl(Route route, byte[] xml) throws IOException {
        return submitCheckoutVrbl(route, xml, null);
    }

    public Submission submitCheckoutVrbl(Route route, byte[] xml, Integer storeId) throws IOException {
        return submitCheckoutVrbl(route, xml, storeId, null);
    }

    public Submission submitCheckoutVrbl(Route route, byte[] xml, Integer storeId, TaxConfiguration configuration) throws IOException {
        if (route != Route.CROATIA_B2B && !route.mexico()) {
            throw new IllegalArgumentException("Choose the Croatia or Mexico checkout route.");
        }
        var account = account(route, configuration);
        if (route.mexico()) {
            var invoice = InvoiceRestCall.parseDocument(xml);
            var settings = account.settings().path("MX");
            var buyerType = route.authority() ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS;
            String buyerRfc = settings.path(MexicoCheckoutInvoice.fiscalField(buyerType, "AccountingCustomerPartyVAT")).asText();
            var parties = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
            if (!MexicoCheckoutInvoice.validRfc(buyerRfc) || parties.getLength() != 1
                    || !buyerRfc.equalsIgnoreCase(elementText((Element) parties.item(0), UBL_BASIC, "CompanyID"))
                    || !route.receiver().equals(settings.path("Receiver").asText())
                    || !route.receiver().equals(elementText(invoice, VRBL, "Receiver"))
                    || !matchesSandboxSetting(settings, "Sender", elementText(invoice, VRBL, "Sender"))
                    || !MexicoCheckoutInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                    || !MexicoCheckoutInvoice.PROFILE.equals(invoiceField(invoice, "ProfileID"))
                    || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                    || !invoiceField(invoice, "ID").startsWith(route.authority() ? "MX-B2G-" : "MX-B2B-")) {
                throw new IllegalArgumentException("Check the Mexico CFDI checkout route and TEST fiscal parties.");
            }
        }
        return submitInvoice(account, route, xml, storeId, false);
    }

    public byte[] originalVrbl(SandboxInvoiceReference reference) throws IOException {
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile(reference.profileName()));
        if (exchange.status() == 202 || exchange.status() == 404) return null;
        if (exchange.status() != 200) throw new IOException("Vertex did not return the original VRBL.");
        return exchange.original();
    }

    public record SandboxDocuments(byte[] zip, UUID mexicoFiscalFolio) { }

    public SandboxDocuments sandboxDocuments(SandboxInvoiceReference reference) throws IOException {
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile(reference.profileName()), true);
        if (exchange.status() == 202 || exchange.status() == 404) return null;
        if (exchange.status() != 200) throw new IOException("Vertex did not return the message documents.");
        UUID folio = reference.route().mexico() ? mexicoFiscalFolio(exchange.transformed()) : null;
        return new SandboxDocuments(exchange.zip(), folio);
    }

    private static UUID mexicoFiscalFolio(byte[] xml) {
        if (xml == null) return null;
        try {
            var invoice = InvoiceRestCall.parse(xml);
            var stamps = invoice.getElementsByTagNameNS("http://www.sat.gob.mx/TimbreFiscalDigital", "TimbreFiscalDigital");
            return stamps.getLength() == 1 ? VertexEInvoiceDocuments.documentId(((Element) stamps.item(0)).getAttribute("UUID")) : null;
        } catch (IOException e) {
            return null;
        }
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
        return verifySlovakSample(reference, configuration == null ? null : configuration.getSlovakiaInvoiceSender(),
                configuration == null ? null : configuration.getSlovakiaSandboxBuyerDic());
    }

    public SlovakSample verifySlovakSample(SandboxInvoiceReference reference, String sender, String buyerDic) throws IOException {
        if (reference.route() != Route.SLOVAKIA_B2B || !SlovakiaInvoice.validDic(buyerDic)) {
            throw new IllegalArgumentException("Select the Slovak sandbox route and configure its test buyer DIČ.");
        }
        String endpoint = MESSAGES + "/" + reference.messageId() + "/documents";
        var exchange = archive(endpoint, reference.messageId(), profile(reference.profileName()));
        if (exchange.status() != 200 || exchange.original() == null) {
            throw new IOException("Vertex did not return the original VRBL for this message.");
        }
        Element invoice = InvoiceRestCall.parse(exchange.original());
        String invoiceId = invoiceField(invoice, "ID");
        String dic = StringUtils.deleteWhitespace(buyerDic);
        var routing = invoice.getElementsByTagNameNS(VRBL, "RoutingDetails");
        var customers = invoice.getElementsByTagNameNS(UBL_AGGREGATE, "AccountingCustomerParty");
        if (!UBL_INVOICE.equals(invoice.getNamespaceURI()) || !"Invoice".equals(invoice.getLocalName())
                || !InvoiceMessageReference.matchesSample(reference.route(), invoiceId)
                || !SlovakiaInvoice.CUSTOMIZATION.equals(invoiceField(invoice, "CustomizationID"))
                || !"380".equals(invoiceField(invoice, "InvoiceTypeCode"))
                || routing.getLength() != 1 || customers.getLength() != 1
                || !StringUtils.trimToEmpty(sender).equals(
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
                || !InvoiceMessageReference.matchesSample(reference.route(), invoiceId) || routing.getLength() != 1 || expectedSender.isBlank()
                || !expectedSender.equals(elementText((Element) routing.item(0), VRBL, "Sender"))
                || !reference.route().receiver().equals(elementText((Element) routing.item(0), VRBL, "Receiver"))) {
            throw new IllegalArgumentException("The message does not match the selected synthetic Germany route.");
        }
        return new GermanSample(reference, invoiceId, messageStatus(reference));
    }

    public BelgianSample verifyBelgianSample(SandboxInvoiceReference reference) throws IOException {
        return verifyBelgianSample(reference, null);
    }

    public BelgianSample verifyBelgianSample(SandboxInvoiceReference reference, String submittedSender) throws IOException {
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
                || !InvoiceMessageReference.matchesSample(reference.route(), invoiceId) || routing.getLength() != 1 || customer.getLength() != 1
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
                ? (buyerReference.matches("BE-SYNTHETIC-PUBLIC-PO-[0-9]+") && taxSchemes.getLength() == 0)
                    || (matchesSandboxSetting(belgium, "BuyerReferenceB2G", buyerReference)
                        && belgium.path("BuyerVatB2G").asText().equalsIgnoreCase(vat))
                : buyerReference.matches("[0-9]+") && BelgiumInvoice.validVat(vat);
        String expectedSender = StringUtils.defaultIfBlank(submittedSender, belgium.path("Sender").asText());
        if (expectedSender.isBlank() || !expectedSender.equals(elementText(route, VRBL, "Sender"))
                || !reference.route().receiver().equals(elementText(route, VRBL, "Receiver"))
                || !matchesBuyer || endpoints.getLength() != 1) {
            throw new IllegalArgumentException("The message does not match the selected synthetic Belgium route.");
        }
        Element buyerEndpoint = (Element) endpoints.item(0);
        String scheme = buyerEndpoint.getAttribute("schemeID");
        String buyerId = buyerEndpoint.getTextContent().strip();
        boolean historicalRecipient = belgium.path("ReceiverEndpointID").asText().equals(buyerId)
                && belgium.path("ReceiverEndpointIDSchemeID").asText().equals(scheme);
        boolean authorityRecipient = reference.route().authority()
                && belgium.path("ReceiverEndpointIDB2G").asText().equals(buyerId)
                && belgium.path("ReceiverEndpointIDSchemeIDB2G").asText().equals(scheme);
        if (buyerId.isBlank() || scheme.isBlank() || !(historicalRecipient || authorityRecipient)) {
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
                : new InvoiceArchive(response.getCode(), null, null, null, List.of(), null));
    }

    private record InvoiceArchive(int status, byte[] original, byte[] transformed, byte[] fiscalisation,
                                  List<byte[]> acknowledgements, byte[] zip) { }

    private static InvoiceArchive invoiceDocuments(InputStream input, UUID messageId, boolean includeAcknowledgements) throws IOException {
        int remaining = 2 * 1024 * 1024;
        byte[] archive = input.readNBytes(remaining + 1);
        if (archive.length > remaining) {
            throw new IOException("The Vertex archive exceeds the display limit.");
        }
        if (archive.length < 4 || archive[0] != 'P' || archive[1] != 'K') {
            throw new IOException("Vertex did not return a ZIP archive.");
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
        return new InvoiceArchive(200, original == null ? vrbl : original, transformed, fiscalisation, acknowledgements, archive);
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
        if (reference.route() == Route.FRANCE_PEPPOL || reference.route() == Route.FRANCE_CHECKOUT) {
            for (JsonNode event : result.path("history")) {
                if (event.path("message").asText().contains("FLOW:SUBMITTED_NOT_TRANSMITTED")) {
                    return recordStatus(reference, MessageStatus.REPORTED_NOT_TRANSMITTED);
                }
            }
        }
        return recordStatus(reference, readMessageStatus(result));
    }

    public CroatiaSandboxStatus croatiaStatus(UUID messageId) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var details = messageDetails(messageId, account);
        var status = recordStatus(new SandboxInvoiceReference(Route.CROATIA_B2B, messageId), readMessageStatus(details));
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
        return sendCroatiaPayment(prepareCroatiaPayment(invoiceMessageId)
                .statement(ZonedDateTime.now(ZoneId.of("Europe/Zagreb")), invoiceMessageId));
    }

    CroatiaSandboxPayment prepareCroatiaPayment(UUID invoiceMessageId) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var details = messageDetails(invoiceMessageId, account);
        if (!details.path("externalReferences").path("EREPORTING_ID").asText("").isBlank()) {
            throw new IllegalArgumentException("This sandbox invoice already has an e-reporting reference.");
        }
        if (readMessageStatus(details) != MessageStatus.TRANSMITTED
                || VertexEInvoiceDocuments.documentId(details.path("externalReferences").path("FISCALIZATION_ID").asText()) == null) {
            throw new IllegalArgumentException("Wait for the test invoice to be transmitted and fiscalised before reporting payment.");
        }
        return croatiaInvoice(invoiceMessageId, account).fiscalised();
    }

    boolean canRetryCroatiaTimestamp(UUID invoiceId, UUID failedId) throws IOException {
        var account = profile(DEFAULT_PROFILE);
        var details = messageDetails(failedId, account);
        if (!isCroatiaTimestampFailure(invoiceId, details)) return false;
        var documents = archive(MESSAGES + "/" + failedId + "/documents", failedId, account, true);
        // Vertex returns 409 for an unreleased archive after this pre-transmission failure.
        return documents.status() == 409 || (documents.status() == 200 && documents.acknowledgements().isEmpty()
                && documents.original() != null && croatiaInvoice(invoiceId, account).matches(documents.original()));
    }

    static boolean isCroatiaTimestampFailure(UUID invoiceId, JsonNode details) {
        var info = details.path("messageInfo");
        var error = details.path("error");
        var diagnostic = error.path("message").asText("");
        var ack = details.path("acknowledgment");
        return "ERROR".equals(info.path("status").asText())
                && "XML_CROATIA_1p0_PAYMENTS".equals(info.path("documentTypeId").asText())
                && invoiceId.toString().equals(info.path("reference").asText())
                && "335".equals(error.path("code").asText())
                && diagnostic.contains("cvc-pattern-valid") && diagnostic.contains("datumVrijemeSlanja")
                && (ack.isNull() || (ack.isTextual() && ack.asText().isBlank()))
                && (details.path("externalReferences").isNull() || (details.path("externalReferences").isObject()
                    && !details.path("externalReferences").hasNonNull("EREPORTING_ID")));
    }

    Submission sendCroatiaPayment(byte[] statement) throws IOException {
        return submit(profile(DEFAULT_PROFILE), statement);
    }

    static final String NO_PAYMENT_RECEIPT = "No payment e-report acknowledgement returned";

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
            String type = info.path("documentTypeId").asText("");
            String reference = info.path("reference").asText("");
            boolean paymentType = "XML_CROATIA_1p0_PAYMENTS".equals(type);
            boolean linked = invoiceMessageId.toString().equals(reference);
            // Vertex can publish the status before the archive and reference. Do not expose
            // an acknowledgement or identifiers until the invoice link can be verified.
            if (report.original() == null && !status.terminal()
                    && (type.isBlank() || paymentType) && (reference.isBlank() || linked)
                    && (type.isBlank() || reference.isBlank())) {
                return new CroatiaPaymentStatus(status.label(), "Awaiting payment e-report acknowledgement",
                        "", "", "", false);
            }
            var invoice = croatiaInvoice(invoiceMessageId, account);
            boolean matches = report.original() != null ? invoice.matches(report.original()) : paymentType && linked;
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
                status == MessageStatus.ERROR ? NO_PAYMENT_RECEIPT
                        : "Awaiting payment e-report acknowledgement",
                reference, "", paymentDiagnostic(response, report.status()), status == MessageStatus.ERROR);
        String label = acknowledgement.accepted() ? "Payment e-report accepted by Croatian Tax Administration"
                : "Payment e-report rejected by Croatian Tax Administration";
        if (!acknowledgement.errorCode().isEmpty()) label += " (" + acknowledgement.errorCode() + ")";
        // The acknowledgement can arrive before transport completes and EREPORTING_ID is populated.
        return new CroatiaPaymentStatus(status.label(), label, reference, acknowledgement.requestId(), "", status.terminal());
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
                    .replace("{{RECEIVER}}", FranceFlux.BUSINESS)
                    .replace("{{TEST_INVOICE_ID}}", InvoiceMessageReference.sample(Route.FRANCE_PEPPOL))
                    .replace("{{UUID}}", id.toString())
                    .replace("{{DATE}}", now.toLocalDate().toString())
                    .replace("{{TIME}}", now.format(DateTimeFormatter.ofPattern("HH:mm:ssX")))
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
}
