package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VertexFranceSandboxTest {
    private static final String SANDBOX = "https://e-invoicing-message-test.vertexcloud.com/api/v1/messages";
    private static final UUID MESSAGE_ID = UUID.fromString("70d4ec9d-33f9-47c1-94fc-91938dad7612");

    @TempDir
    Path tempDirectory;

    @Test
    void keepsRegisteredBuyerIdsAndStateCodesButNotPrivateCheckoutFields() throws Exception {
        var xml = """
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">
                  <cbc:BuyerReference>TEST-REFERENCE</cbc:BuyerReference>
                  <cac:AccountingCustomerParty><cac:Party>
                    <cac:PostalAddress><cbc:StreetName>Private Street</cbc:StreetName>
                       <cbc:CountrySubentityCode>VRBL:MY:14</cbc:CountrySubentityCode></cac:PostalAddress>
                    <cac:PartyTaxScheme><cbc:CompanyID>TEST-BUYER</cbc:CompanyID></cac:PartyTaxScheme>
                  </cac:Party></cac:AccountingCustomerParty>
                  <cac:InvoiceLine><cac:Item>
                    <cac:SellersItemIdentification><cbc:ID>CB100</cbc:ID></cac:SellersItemIdentification>
                    <cac:CommodityClassification><cbc:ItemClassificationCode>47.25.20</cbc:ItemClassificationCode></cac:CommodityClassification>
                  </cac:Item></cac:InvoiceLine>
                </Invoice>
                """;
        var invoice = InvoiceRestCall.parseDocument(xml.getBytes(StandardCharsets.UTF_8));
        var account = new ObjectMapper().createObjectNode();
        var unregistered = VertexFranceSandbox.testFields(Route.MALAYSIA_B2G, invoice, account, false);
        assertFalse(unregistered.has("BuyerTaxId"));
        assertFalse(unregistered.has("BuyerReference"));
        account.putObject("MY").put("AccountingCustomerPartyVAT", "TEST-BUYER");
        var registered = VertexFranceSandbox.testFields(Route.MALAYSIA_B2B, invoice, account, false);
        assertEquals("TEST-BUYER", registered.path("BuyerTaxId").asText());
        assertEquals("VRBL:MY:14", registered.path("BuyerState").asText());
        assertFalse(registered.toString().contains("Private Street"));
        assertEquals("TEST-REFERENCE", VertexFranceSandbox.testFields(Route.MALAYSIA_B2G, invoice, account, true)
                .path("BuyerReference").asText());
        assertEquals("47.25.20", VertexFranceSandbox.testFields(Route.CROATIA_B2B, invoice, account, true)
                .path("Classifications").path("CB100").asText());
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void onlyConfirmedMessagesReplaceTheMatchingStoreRoute(Route route) throws Exception {
        var file = profileFile();
        var json = new ObjectMapper();
        var initial = json.createObjectNode().put("Sender", "confirmed");
        var reference = new SandboxInvoiceReference(route, UUID.randomUUID());
        SuccessfulSandboxFields.stage(file, reference.messageId(), route, initial, 505);
        SuccessfulSandboxFields.finish(file, reference, VertexFranceSandbox.MessageStatus.PROCESSING);
        assertFalse(json.readTree(file.toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE)
                .has("SUCCESSFUL_TEST_FIELDS_BY_STORE"));
        SuccessfulSandboxFields.finish(file, reference, VertexFranceSandbox.MessageStatus.TRANSMITTED);
        var failed = new SandboxInvoiceReference(route, UUID.randomUUID());
        SuccessfulSandboxFields.stage(file, failed.messageId(), route, json.createObjectNode().put("Sender", "failed"), 505);
        SuccessfulSandboxFields.finish(file, failed, VertexFranceSandbox.MessageStatus.ERROR);
        var account = json.readTree(file.toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE);
        assertFalse(account.has("PENDING_TEST_FIELDS"));
        var stores = account.path("SUCCESSFUL_TEST_FIELDS_BY_STORE");
        assertEquals(initial, stores.path("505").path(route.country()).path(route.name()));
        assertFalse(stores.has("506"));
    }

    @Test
    void sendsOnlyTheBundledSyntheticInvoiceToTheFixedSandbox() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubSalesToken(documents);
        var client = mock(HttpClient.class);
        respond(client, """
                {"messageId":"70d4ec9d-33f9-47c1-94fc-91938dad7612"}
                """, request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            assertEquals("Bearer sales-sandbox-token", request.getFirstHeader("Authorization").getValue());
            assertFalse(((HttpUriRequestBase) request).getConfig().isRedirectsEnabled());
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            String xml = new String(Base64.getDecoder().decode(json.path("message").asText()), StandardCharsets.UTF_8);
            assertTrue(xml.contains("<vrbl:Sender>SALES_TEST_SENDER</vrbl:Sender>"));
            assertTrue(xml.contains("<vrbl:Receiver>GENERIC_PPF_B2B_COMPLIANCE_FR_1p0</vrbl:Receiver>"));
            assertTrue(xml.contains("<vrbl:InvoiceSubtypeCode>VRBL:FR:B1</vrbl:InvoiceSubtypeCode>"));
            assertTrue(xml.contains("VRBL-Invoice-FR-CIUS-1p0"));
            assertFalse(xml.contains("ReceiverDetails"));
            assertFalse(xml.contains("SdIReceiverCode"));
            assertFalse(xml.contains("TransmissionFormatCode"));
            assertTrue(xml.contains("<cbc:Name>Test Buyer</cbc:Name>"));
            assertTrue(xml.contains("FR46111111151"));
            assertTrue(xml.matches("(?s).*<cbc:ID>FR-B2B-[A-Za-z0-9]{6}-[A-Za-z0-9]{3}</cbc:ID>.*"));
            assertFalse(xml.contains("{{"));
        });

        Path profile = profileFile();
        var sandbox = new VertexFranceSandbox(documents, client, profile);
        var submission = sandbox.submitSampleWithReceipt("");
        assertFalse(new ObjectMapper().readTree(profile.toFile()).path(VertexFranceSandbox.SALES_PROFILE)
                .has("SUCCESSFUL_TEST_FIELDS"));
        confirmTransmission(client, sandbox, Route.FRANCE_PEPPOL);
        var saved = new ObjectMapper().readTree(profile.toFile())
                .path(VertexFranceSandbox.SALES_PROFILE).path("SUCCESSFUL_TEST_FIELDS").path("FR").path("FRANCE_PEPPOL");
        assertEquals("SALES_TEST_SENDER", saved.path("Sender").asText());
        assertFalse(saved.toString().contains("Test Buyer"));
        assertFalse(saved.toString().contains("sandbox-token"));

        respond(client, "{}", request -> {});
        assertThrows(IOException.class, () -> sandbox.submitSampleWithReceipt("FAILED_TEST_SENDER"));
        var afterFailure = new ObjectMapper().readTree(profile.toFile())
                .path(VertexFranceSandbox.SALES_PROFILE).path("SUCCESSFUL_TEST_FIELDS").path("FR").path("FRANCE_PEPPOL");
        assertEquals(saved, afterFailure);
        assertEquals(MESSAGE_ID, submission.messageId());
        assertTrue(submission.restCall().contains("POST " + SANDBOX + " - HTTP 200"));
        assertTrue(submission.restCall().contains("<cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>"));
        for (String privateValue : new String[]{"sandbox-token", "Test Buyer", "FR46111111151"}) {
            assertFalse(submission.restCall().contains(privateValue));
        }
    }

    @Test
    void showsTheOriginalAndTransformedDocumentsWithoutBuyerIdentifiersOrAttachments() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var archive = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(archive)) {
            for (String type : new String[]{"original", "final"}) {
                zip.putNextEntry(new ZipEntry(MESSAGE_ID + "_" + type + ".xml"));
                zip.write("""
                        <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2">
                            <CustomizationID>urn:fixture:%s</CustomizationID>
                            <EndpointID>BUYER-ID</EndpointID>
                            <Attachment><EmbeddedDocumentBinaryObject>PDFDATA</EmbeddedDocumentBinaryObject></Attachment>
                            <PayableAmount currencyID="EUR">19.20</PayableAmount>
                        </Invoice>
                        """.formatted(type).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            assertEquals("GET", request.getMethod());
            assertEquals(SANDBOX + "/" + MESSAGE_ID + "/documents", request.getUri().toString());
            assertEquals("application/zip", request.getFirstHeader("Accept").getValue());
            var response = new BasicClassicHttpResponse(200);
            response.setEntity(new ByteArrayEntity(archive.toByteArray(), ContentType.APPLICATION_OCTET_STREAM));
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));

        String trace = new VertexFranceSandbox(documents, client, profileFile()).documentExchange(MESSAGE_ID);
        assertTrue(trace.contains("urn:fixture:original"));
        assertTrue(trace.contains("urn:fixture:final"));
        assertTrue(trace.contains("19.20"));
        assertFalse(trace.contains("BUYER-ID"));
        assertFalse(trace.contains("PDFDATA"));
    }

    private static Stream<Arguments> storeSellerInputs() {
        return Stream.of(Route.values()).filter(route -> !route.usesRegisteredSeller()
                        && route != Route.FRANCE_CHECKOUT && route != Route.POLAND_B2B && route != Route.CROATIA_B2B)
                .flatMap(route -> Stream.of(Arguments.of(route, false), Arguments.of(route, true)));
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"BELGIUM_B2B", "BELGIUM_B2G"})
    void rendersBelgianSampleWithoutTestRegistration(Route route) throws Exception {
        var store = new MerchantStore(45, "TEST_BE", "Belgian sample seller");
        var country = new Country();
        country.setIsoCode("BE");
        store.setCountry(country);
        store.setVatNumber("BE0999000129");
        store.setStoreaddress("1 Teststraat");
        store.setStorecity("Brussels");
        store.setStorepostalcode("1000");
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(documents, client, tempDirectory.resolve("unused-profile.json"));

        var invoice = InvoiceRestCall.parse(sandbox.renderStoreSample(route, store, null, null, null, null));
        assertEquals("BE0999000129", invoice.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals("GENERIC_PEPPOL_UBL_BE_1p0p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", invoice.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", invoice.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("12.10", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        var endpoint = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "EndpointID").item(1);
        assertEquals("0208", endpoint.getAttribute("schemeID"));
        assertEquals(route.authority() ? "0999000327" : "0999000228", endpoint.getTextContent());
        assertEquals(route.authority() ? 1 : 2, invoice.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        verifyNoInteractions(documents, client);
    }

    @Test
    void retrievesTheArchiveAndReadsTheMexicoFiscalFolioFromTheDigitalStamp() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var folio = UUID.randomUUID();
        var archive = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(archive)) {
            zip.putNextEntry(new ZipEntry(MESSAGE_ID + "_final.xml"));
            zip.write(("<Comprobante xmlns:tfd=\"http://www.sat.gob.mx/TimbreFiscalDigital\">"
                    + "<tfd:TimbreFiscalDigital UUID=\"" + folio + "\"/></Comprobante>").getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            assertEquals("GET", request.getMethod());
            assertEquals(SANDBOX + "/" + MESSAGE_ID + "/documents", request.getUri().toString());
            var response = new BasicClassicHttpResponse(200);
            response.setEntity(new ByteArrayEntity(archive.toByteArray(), ContentType.APPLICATION_OCTET_STREAM));
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));

        var service = new VertexFranceSandbox(documents, client, profileFile());
        var evidence = service.sandboxDocuments(new SandboxInvoiceReference(Route.MEXICO_B2B, MESSAGE_ID));
        assertEquals(folio, evidence.mexicoFiscalFolio());
        assertEquals(archive.size(), evidence.zip().length);
        assertEquals(null, service.sandboxDocuments(new SandboxInvoiceReference(Route.POLAND_B2B, MESSAGE_ID)).mexicoFiscalFolio());
    }

    @ParameterizedTest
    @MethodSource("storeSellerInputs")
    void submitsStoreSellerDetailsAndAppliesOptionalVatOverride(Route route, boolean override) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var country = new Country();
        country.setIsoCode(route.country());
        var seller = new MerchantStore(45, "TEST_STORE", "Seller & Café");
        seller.setCountry(country);
        seller.setStoreaddress("47 Test Street");
        seller.setStorecity("Test City");
        seller.setStorepostalcode("10115");
        boolean omitContactDetails = route == Route.FRANCE_PEPPOL && override;
        seller.setStorephone(omitContactDetails ? " " : "+32 2 555 01 00");
        seller.setStoreEmailAddress(omitContactDetails ? null : "seller@example.test");
        String savedVat = switch (route.country()) {
            case "BE" -> "BE0999000129";
            case "DE" -> "DE111111125";
            case "SK" -> override ? null : "SK2020000004";
            default -> "FR88100000009";
        };
        seller.setVatNumber(savedVat);
        String effectiveVat = override ? switch (route.country()) {
            case "BE" -> "BE0999000327";
            case "DE" -> "DE123456788";
            case "SK" -> "SK2022749619";
            default -> "FR99123456789";
        } : savedVat;
        String vatInput = override ? switch (route.country()) {
            case "SK" -> " 202274 9619 ";
            case "BE" -> " be 0999 000 327 ";
            default -> effectiveVat;
        } : " ";
        String expectedIban = switch (route.country()) {
            case "DE" -> override ? "DE09000000000000000001" : "DE89370400440532013000";
            case "BE" -> override ? "BE27000000000001" : "BE03999000000126";
            case "SK" -> "SK3112000000198742637541";
            default -> "";
        };
        respond(client, """
                {"messageId":"70d4ec9d-33f9-47c1-94fc-91938dad7612"}
                """, request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            assertEquals("Bearer sandbox-token", request.getFirstHeader("Authorization").getValue());
            assertTrue(request.getEntity().getContentType().startsWith("application/json"));
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            var invoice = InvoiceRestCall.parse(Base64.getDecoder().decode(json.path("message").asText()));
            var supplier = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            assertEquals(seller.getStoreaddress(), supplier.getElementsByTagNameNS("*", "StreetName").item(0).getTextContent());
            assertEquals(seller.getStorename(), supplier.getElementsByTagNameNS("*", "Name").item(0).getTextContent());
            assertEquals(effectiveVat, supplier.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals(omitContactDetails ? 0 : 1, supplier.getElementsByTagNameNS("*", "Telephone").getLength());
            assertEquals(omitContactDetails ? 0 : 1, supplier.getElementsByTagNameNS("*", "ElectronicMail").getLength());
            assertEquals(route.receiver(), invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            var buyer = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            assertEquals(route.authority() || route == Route.SLOVAKIA_B2B ? 0 : 1,
                    buyer.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
            String total = switch (route.country()) {
                case "BE" -> "12.10";
                case "DE" -> "11.90";
                case "SK" -> "12.30";
                default -> "12.00";
            };
            var sellerEndpoint = (org.w3c.dom.Element) supplier.getElementsByTagNameNS("*", "EndpointID").item(0);
            if ("SK".equals(route.country())) {
                var buyerEndpoint = (org.w3c.dom.Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
                assertEquals("0245", sellerEndpoint.getAttribute("schemeID"));
                assertEquals(effectiveVat.substring(2), sellerEndpoint.getTextContent());
                assertEquals("0245", buyerEndpoint.getAttribute("schemeID"));
                assertEquals(route.authority() ? "2020002006" : "2020001005", buyerEndpoint.getTextContent());
                assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0",
                        invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
                assertEquals(0, invoice.getElementsByTagNameNS("*", "UUID").getLength());
            } else {
                assertEquals(switch (route.country()) {
                    case "BE" -> "0999000129";
                    case "DE" -> "END2END_DE_SENDER";
                    default -> override ? "123456789" : "100000009_10000000900017";
                }, sellerEndpoint.getTextContent());
            }
            assertEquals(total, invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
            assertEquals(route == Route.FRANCE_PEPPOL ? "10" : "58",
                    invoice.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            var accounts = invoice.getElementsByTagNameNS("*", "PayeeFinancialAccount");
            assertEquals(expectedIban.isEmpty() ? 0 : 1, accounts.getLength());
            if (!expectedIban.isEmpty()) {
                var account = (org.w3c.dom.Element) accounts.item(0);
                assertEquals(expectedIban, account.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            }
        });
        var service = new VertexFranceSandbox(documents, client, profileFile());
        var configuration = new TaxConfiguration();
        configuration.setEinvoicingSandboxInputs(java.util.Map.of("country", "FR", SandboxProfiles.SELLER, "END2END",
                SandboxProfiles.BUYER, "SALES"));
        configuration.setSlovakiaInvoiceSender("END2END_SK_SENDER");
        configuration.setSlovakiaSellerDic(override ? "" : "2020000004");
        configuration.setSlovakiaPayeeIban("SK3112000000198742637541");
        configuration.setSlovakiaSandboxBuyerDic("2020001005");
        if (override) {
            configuration.setGermanyPayeeIban(" de09 000000000000000001 ");
            configuration.setBelgiumPayeeIban(" be27 000000000001 ");
        }
        var sample = service.submitStoreSample(route, seller, configuration, null, vatInput);
        assertEquals(MESSAGE_ID, sample.receipt().messageId());
        if ("SK".equals(route.country())) {
            assertEquals("0245:" + effectiveVat.substring(2), sample.slovakEndpoints().seller());
            assertEquals(route.authority() ? "0245:2020002006" : "0245:2020001005", sample.slovakEndpoints().buyer());
        }
        assertFalse(sample.receipt().restCall().contains("seller@example.test"));
        if (!expectedIban.isEmpty()) assertFalse(sample.receipt().restCall().contains(expectedIban));
        assertFalse(sample.buyerReference().isBlank());
        assertEquals(savedVat, seller.getVatNumber());
    }

    @Test
    void sendsPolishFa3InvoiceUsingNipsAndPln() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var country = new Country();
        country.setIsoCode("PL");
        var seller = new MerchantStore(45, "PL_TEST", "Polish test seller");
        seller.setCountry(country);
        seller.setStoreaddress("Testowa 1");
        seller.setStorecity("Warszawa");
        seller.setStorepostalcode("00-001");
        seller.setStorephone("+48225550100");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber("PL1200000005");
        var service = new VertexFranceSandbox(documents, client, profileFile());

        assertThrows(IllegalArgumentException.class,
                () -> service.submitStoreSample(Route.POLAND_B2B, seller, null, null, null, "2300000004"));
        assertThrows(IllegalArgumentException.class,
                () -> service.submitStoreSample(Route.POLAND_B2B, seller, null, null, null, "2000000001"));
        verifyNoInteractions(client);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            var invoice = InvoiceRestCall.parse(Base64.getDecoder().decode(json.path("message").asText()));
            assertEquals("GENERIC_PL_KSeF-FA_3p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals("PLN", invoice.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
            var payable = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "PayableAmount").item(0);
            assertEquals("PLN", payable.getAttribute("currencyID"));
            assertEquals("12.30", payable.getTextContent());
            var priceBeforeAllowance = (org.w3c.dom.Element) invoice
                    .getElementsByTagNameNS("*", "PriceAmountBeforeAllowanceCharge").item(0);
            assertEquals("PLN", priceBeforeAllowance.getAttribute("currencyID"));
            var elements = invoice.getElementsByTagName("*");
            for (int i = 0; i < elements.getLength(); i++) {
                var element = (org.w3c.dom.Element) elements.item(i);
                if (element.hasAttribute("currencyID")) {
                    assertEquals("PLN", element.getAttribute("currencyID"), element.getTagName());
                }
            }
            assertEquals("PL1200000005", invoice.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals("2300000005", invoice.getElementsByTagNameNS("*", "CompanyID").item(1).getTextContent());
            assertEquals("Warszawa", invoice.getElementsByTagNameNS("*", "CityName").item(0).getTextContent());
            var line = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "InvoiceLine").item(0);
            assertEquals("1", line.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            assertEquals(0, invoice.getElementsByTagNameNS("*", "PlaceOfIssue").getLength());
            assertEquals(0, invoice.getElementsByTagNameNS("*", "EndpointID").getLength());
            assertEquals(0, invoice.getElementsByTagNameNS("*", "UUID").getLength());
        });
        var sample = service.submitStoreSample(Route.POLAND_B2B, seller, null, null, null, "PL 230-000-00-05");
        assertEquals(MESSAGE_ID, sample.receipt().messageId());
        assertTrue(sample.buyerReference().matches("PL-B2B-[A-Za-z0-9]{6}-[A-Za-z0-9]{3}"));
    }

    @Test
    void sendsCroatianCiusInvoiceWithOibsAndStandardVat() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var country = new Country();
        country.setIsoCode("HR");
        var store = new MerchantStore(45, "HR_TEST", "Croatian test seller");
        store.setCountry(country);
        store.setStoreaddress("Testna ulica 1");
        store.setStorecity("Zagreb");
        store.setStorepostalcode("10000");
        store.setStorephone("+38515550100");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber("HR82101375789");
        var service = new VertexFranceSandbox(documents, client, profileFile());

        var example = InvoiceRestCall.parse(service.renderStoreSample(Route.CROATIA_B2B, store, null, null, null, "65782857021"));
        assertEquals("GENERIC_HR_FISKAPLIKACIJA_1p0", example.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        verifyNoInteractions(client);

        assertThrows(IllegalArgumentException.class,
                () -> service.submitStoreSample(Route.CROATIA_B2B, store, null, null, null, "65782857020"));
        verifyNoInteractions(client);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            byte[] xml = Base64.getDecoder().decode(json.path("message").asText());
            var invoice = InvoiceRestCall.parse(xml);
            String source = new String(xml, StandardCharsets.UTF_8);
            assertTrue(source.indexOf("<vrbl:InvoiceSubtypeCode>") < source.indexOf("<vrbl:ProcessDetails>"));
            assertEquals("GENERIC_HR_FISKAPLIKACIJA_1p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals("65782857021", invoice.getElementsByTagNameNS("*", "EndpointID").item(1).getTextContent());
            assertEquals("62.90.90", invoice.getElementsByTagNameNS("*", "ItemClassificationCode").item(0).getTextContent());
            assertEquals("12.50", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        });
        var result = service.submitStoreSample(Route.CROATIA_B2B, store, null, null, null, "HR65782857021");
        assertEquals(MESSAGE_ID, result.receipt().messageId());
        assertTrue(result.buyerReference().matches("[0-9]+/TEST/1"));
    }

    @Test
    void sendsTheCheckoutSkusAndAmountsToCroatiaWithoutUsingTheLegacyReceiver() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var hr = new Country();
        hr.setIsoCode("HR");
        var store = new MerchantStore(45, "HR_TEST", "Croatian test seller");
        store.setCountry(hr);
        store.setStoreaddress("Testna ulica 1");
        store.setStorecity("Zagreb");
        store.setStorepostalcode("10000");
        store.setStorephone("+38515550100");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber("HR82101375789");
        var lines = List.of(
                new CroatiaCheckoutInvoice.Line("SUPPORT", "IT support", "Remote help & troubleshooting", "62.90.90",
                        new BigDecimal("3"), "C62", new BigDecimal("10.25"), new BigDecimal("30.75"), 25, new BigDecimal("7.69")),
                new CroatiaCheckoutInvoice.Line("SECOND", "Second product", "Second description", "58.11.11",
                        new BigDecimal("2"), "XBX", new BigDecimal("4.00"), new BigDecimal("8.00"), 5, new BigDecimal("0.40")));
        var sandbox = new VertexFranceSandbox(documents, client, profileFile());
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitCroatiaCheckout(store, "HR42523247815", 6250L, lines, com.salesmanager.core.model.payments.PaymentType.MONEYORDER));
        verifyNoInteractions(client);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals(SANDBOX, request.getUri().toString());
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            var invoice = InvoiceRestCall.parse(Base64.getDecoder().decode(json.path("message").asText()));
            assertEquals(Route.CROATIA_B2B.receiver(), invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            var invoiceLines = invoice.getElementsByTagNameNS("*", "InvoiceLine");
            assertEquals(2, invoiceLines.getLength());
            var first = (org.w3c.dom.Element) invoiceLines.item(0);
            var sellerItem = (org.w3c.dom.Element) first.getElementsByTagNameNS("*", "SellersItemIdentification").item(0);
            assertEquals("SUPPORT", sellerItem.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            assertEquals("62.90.90", first.getElementsByTagNameNS("*", "ItemClassificationCode").item(0).getTextContent());
            assertEquals("C62", ((org.w3c.dom.Element) first.getElementsByTagNameNS("*", "InvoicedQuantity").item(0)).getAttribute("unitCode"));
            var second = (org.w3c.dom.Element) invoiceLines.item(1);
            var quantity = (org.w3c.dom.Element) second.getElementsByTagNameNS("*", "InvoicedQuantity").item(0);
            assertEquals("SECOND", second.getElementsByTagNameNS("*", "SellersItemIdentification").item(0).getTextContent().strip());
            assertEquals("58.11.11", second.getElementsByTagNameNS("*", "ItemClassificationCode").item(0).getTextContent());
            assertEquals("XBX", quantity.getAttribute("unitCode"));
            assertEquals("2", quantity.getTextContent());
            assertEquals("Remote help & troubleshooting", first.getElementsByTagNameNS("*", "Description").item(0).getTextContent());
            assertEquals("3", first.getElementsByTagNameNS("*", "InvoicedQuantity").item(0).getTextContent());
            assertEquals("30.75", first.getElementsByTagNameNS("*", "LineExtensionAmount").item(0).getTextContent());
            assertEquals(2, invoice.getElementsByTagNameNS("*", "TaxSubtotal").getLength());
            assertEquals("46.84", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
            var means = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "PaymentMeansCode").item(0);
            assertEquals("ZZZ", means.getTextContent());
            assertEquals("Money order", means.getAttribute("name"));
        });
        assertEquals(MESSAGE_ID, sandbox.submitCroatiaCheckout(store, "HR65782857021", 6250L, lines, com.salesmanager.core.model.payments.PaymentType.MONEYORDER).messageId());
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"SPAIN_B2B", "SLOVENIA_B2G", "DENMARK_B2G", "ESTONIA_B2G", "FINLAND_B2G", "LITHUANIA_B2G",
            "ICELAND_B2B", "ICELAND_B2G", "LATVIA_B2G", "LUXEMBOURG_B2G"})
    void sendsTheUnchangedCheckoutXmlToTestForRegisteredPeppolParties(Route route) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        Path configuration = profileFile();
        var sandbox = new VertexFranceSandbox(documents, client, configuration);
        var country = new ObjectMapper().readTree(configuration.toFile())
                .path(VertexFranceSandbox.DEFAULT_PROFILE).path(route.country());
        String scheme = country.path("SenderEndpointIDSchemeID").asText();
        String sellerVat = country.path("AccountingSupplierPartyVAT").asText();
        String sellerEndpoint = country.path("SenderEndpointID").asText();
        String buyerEndpoint = country.path("ReceiverEndpointID").asText();
        String sender = "IS".equals(route.country()) ? sellerVat : country.path("Sender").asText();
        String buyerVat = !route.authority()
                ? "<cac:PartyTaxScheme><cbc:CompanyID>" + country.path("AccountingCustomerPartyVAT").asText()
                    + "</cbc:CompanyID></cac:PartyTaxScheme>" : "";
        String invoice = """
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2"
                         xmlns:cec="urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2"
                         xmlns:vrbl="urn:vertexinc:vrbl:ExtensionComponent:1">
                  <cec:UBLExtensions><cec:UBLExtension><cec:ExtensionContent><vrbl:InvoiceExtension>
                    <vrbl:RoutingDetails><vrbl:Sender>%s</vrbl:Sender><vrbl:Receiver>%s</vrbl:Receiver></vrbl:RoutingDetails>
                  </vrbl:InvoiceExtension></cec:ExtensionContent></cec:UBLExtension></cec:UBLExtensions>
                  <cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>
                  <cac:AccountingSupplierParty><cac:Party>
                    <cbc:EndpointID schemeID="%s">%s</cbc:EndpointID>
                    <cac:PartyTaxScheme><cbc:CompanyID>%s</cbc:CompanyID></cac:PartyTaxScheme>
                  </cac:Party></cac:AccountingSupplierParty>
                  <cac:AccountingCustomerParty><cac:Party>
                    <cbc:EndpointID schemeID="%s">%s</cbc:EndpointID>
                    %s
                  </cac:Party></cac:AccountingCustomerParty>
                </Invoice>
                """.formatted(sender, route.receiver(), scheme, sellerEndpoint, sellerVat,
                        country.path("ReceiverEndpointIDSchemeID").asText(), buyerEndpoint, buyerVat);
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                invoice.replace(buyerEndpoint, "OTHER_BUYER").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                invoice.replace(route.receiver(), "OTHER_RECEIVER").getBytes(StandardCharsets.UTF_8)));
        verifyNoInteractions(client);

        byte[] xml = invoice.getBytes(StandardCharsets.UTF_8);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            var body = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            assertArrayEquals(xml, Base64.getDecoder().decode(body.path("message").asText()));
        });
        assertEquals(MESSAGE_ID, sandbox.submitPeppolCheckout(route, xml).messageId());
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"FRANCE_CHECKOUT", "FRANCE_B2G"})
    void franceCheckoutRequiresTheRegisteredFluxProfile(Route route) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(documents, client, profileFile());
        var seller = new MerchantStore(1, "TEST", "Test Seller");
        var country = new Country();
        country.setIsoCode("FR");
        seller.setCountry(country);
        seller.setStoreaddress("1 Rue Test");
        seller.setStorecity("Paris");
        seller.setStorepostalcode("75001");
        seller.setStorephone("+33123456789");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber("FR58111111155");
        var sample = route.authority() ? route : Route.FRANCE_PEPPOL;
        byte[] xml = sandbox.renderStoreSample(sample, seller, null, null, null, null);
        String payload = new String(xml, StandardCharsets.UTF_8);
        assertEquals(route.receiver(), sandbox.checkoutReceiver(route, null));
        assertTrue(payload.contains(route.authority() ? "GENERIC_PPF_B2G_COMPLIANCE_FR_1p0" : "GENERIC_PPF_B2B_COMPLIANCE_FR_1p0"));
        for (String invalid : List.of(payload.replace("0225", "9957"), payload.replace("VRBL:FR:B1", "VRBL:FR:S1"),
                payload.replace("PMT", "PMD"), payload.replace("AAB", "AAI"),
                payload.replace(">380<", ">381<"), payload.replace("111111151", "111111152"),
                payload.replace("VRBL-Invoice-FR-CIUS-1p0", "OTHER"), payload.replace("urn:vertexinc:vrbl:billing:1", "wrong"))) {
            assertThrows(IllegalArgumentException.class,
                    () -> sandbox.submitPeppolCheckout(route, invalid.getBytes(StandardCharsets.UTF_8)));
        }
        verifyNoInteractions(documents, client);
        stubSalesToken(documents);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            assertArrayEquals(xml, Base64.getDecoder().decode(json.path("message").asText()));
        });
        var receipt = sandbox.submitPeppolCheckout(route, xml);
        assertEquals(MESSAGE_ID, receipt.messageId());
        verify(documents).sandboxToken(argThat(config -> "sales".equals(config.getTaxEinvClientId())));
        var stored = SandboxInvoiceReference.parse(receipt.reference(route).storedValue());
        assertEquals(VertexFranceSandbox.SALES_PROFILE, stored.profileName());
        assertEquals(route, stored.route());
        assertEquals(VertexFranceSandbox.DEFAULT_PROFILE, SandboxInvoiceReference.parse(
                new SandboxInvoiceReference(route, MESSAGE_ID).storedValue()).profileName());
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"SLOVAKIA_B2B", "SLOVAKIA_B2G"})
    void rendersSlovakSampleWithoutRegisteredTestParties(Route route) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(documents, client, tempDirectory.resolve("missing.json"));
        var store = new MerchantStore(10, "SK_TEST", "Synthetic Seller");
        var country = new Country();
        country.setIsoCode("SK");
        store.setCountry(country);
        store.setStoreaddress("1 Test Street");
        store.setStorecity("Bratislava");
        store.setStorepostalcode("811 01");
        store.setStorephone("+421 2 1234 5678");
        store.setStoreEmailAddress("seller@example.test");
        var invoice = InvoiceRestCall.parse(sandbox.renderStoreSample(route, store, null, null, null, null));
        assertEquals("GENERIC_PEPPOL_UBL_SK_1p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0",
                invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", invoice.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", invoice.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        var endpoints = invoice.getElementsByTagNameNS("*", "EndpointID");
        assertEquals(2, endpoints.getLength());
        assertEquals("0245", ((org.w3c.dom.Element) endpoints.item(1)).getAttribute("schemeID"));
        assertEquals(route.authority() ? "2020002006" : "2020001005", endpoints.item(1).getTextContent());
        assertEquals("12.30", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals(0, invoice.getElementsByTagNameNS("*", "ReceiverDetails").getLength());
        verifyNoInteractions(documents, client);
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"GERMANY_B2B", "GERMANY_B2G", "BELGIUM_B2B", "BELGIUM_B2G",
            "SLOVAKIA_B2B", "SLOVAKIA_B2G", "IRELAND_B2G", "UAE_B2B", "UAE_B2G"})
    void submitsNewCheckoutRoutesOnlyForTheirTestProfile(Route route) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        Path fixture = Files.createTempFile(tempDirectory, "checkout-test-profile-", ".json");
        var mapper = new ObjectMapper();
        var root = mapper.createObjectNode();
        var account = root.putObject(VertexFranceSandbox.DEFAULT_PROFILE);
        account.putObject("GENERIC").put("eInvoicing_client_Id", "end2end").put("eInvoicing_client_secret", "end2end-fixture");
        mapper.writeValue(fixture.toFile(), root);
        var sandbox = new VertexFranceSandbox(documents, client, fixture);
        var checkout = new TaxConfiguration();
        assertThrows(IllegalArgumentException.class, () -> sandbox.checkoutReceiver(route, checkout));
        verifyNoInteractions(documents, client);

        String vat = switch (route.country()) {
            case "BE" -> "BE0999000228";
            case "AE" -> "123456789012003";
            case "IE" -> "IE1234567T";
            case "SK" -> "SK2021234567";
            default -> "DE123456788";
        };
        boolean slovak = "SK".equals(route.country());
        String scheme = route.belgium() ? "0208" : "AE".equals(route.country()) ? "0235" : slovak ? "0245" : "0088";
        String seller = "AE".equals(route.country()) ? "1234567890" : slovak ? "2021234567"
                : route.belgium() ? "0999000228" : route == Route.IRELAND_B2G ? "1234567890135" : "TEST_SELLER";
        String buyer = "AE".equals(route.country()) ? "1234567891" : slovak ? "2020002006"
                : route.belgium() ? "0999000327" : route == Route.IRELAND_B2G ? "1234567890128" : "TEST_BUYER";
        String sender = route.belgium() ? vat : slovak ? "SAVED_SLOVAK_SENDER" : "TEST_SENDER";
        checkout.setSlovakiaInvoiceSender(sender);
        checkout.setSlovakiaSellerDic(seller);
        checkout.setSlovakiaSandboxBuyerDic(buyer);
        String profileSellerEndpoint = slovak ? "2020213393" : seller;
        var settings = account.putObject(route.country()).put("Sender", "TEST_SENDER").put("Receiver", "REGISTERED_TEST_RECEIVER")
                .put("SenderEndpointIDSchemeID", scheme).put("SenderEndpointID", profileSellerEndpoint)
                .put("ReceiverEndpointIDSchemeID", scheme).put("ReceiverEndpointID", route == Route.SLOVAKIA_B2B ? profileSellerEndpoint : buyer)
                .put("AccountingSupplierPartyVAT", vat).put("AccountingCustomerPartyVAT", vat);
        if ("AE".equals(route.country())) {
            String suffix = route.authority() ? "B2G" : "B2B";
            settings.put("Receiver" + suffix, "REGISTERED_TEST_RECEIVER")
                    .put("ReceiverEndpointID" + suffix, buyer).put("ReceiverEndpointIDSchemeID" + suffix, scheme)
                    .put("BuyerVat" + suffix, vat).put("BuyerReference" + suffix, "99000000-18188-18");
            checkout.setUaeSellerTradeLicense("TEST-LICENCE");
            checkout.setUaeSellerLicensingAuthority("Test Licensing Authority");
        }
        if (route == Route.SLOVAKIA_B2G) {
            mapper.writeValue(fixture.toFile(), root);
            assertThrows(IllegalArgumentException.class, () -> sandbox.checkoutReceiver(route, checkout));
            settings.put("ReceiverEndpointIDB2G", buyer).put("BuyerReferenceB2G", "99000000-18188-18");
        }
        if (route.belgium()) {
            settings.put("Receiver", route.receiver());
            if (route.authority()) {
                mapper.writeValue(fixture.toFile(), root);
                assertThrows(IllegalArgumentException.class, () -> sandbox.checkoutReceiver(route, checkout));
                settings.put("ReceiverEndpointIDB2G", buyer).put("ReceiverEndpointIDSchemeIDB2G", scheme)
                        .put("BuyerReferenceB2G", "99000000-18188-18");
            }
        }
        mapper.writeValue(fixture.toFile(), root);
        String receiver = route.profileReceiverRequired() ? "REGISTERED_TEST_RECEIVER" : route.receiver();
        assertEquals(receiver, sandbox.checkoutReceiver(route, checkout));

        String invoice = """
                <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2"
                         xmlns:vrbl="urn:vertexinc:vrbl:ExtensionComponent:1">
                  <vrbl:RoutingDetails><vrbl:Sender>%s</vrbl:Sender><vrbl:Receiver>%s</vrbl:Receiver></vrbl:RoutingDetails>
                  <cbc:CustomizationID>urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0</cbc:CustomizationID>
                  <cbc:ProfileID>urn:vertexinc:vrbl:billing:1</cbc:ProfileID>
                  <cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>
                  <cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>
                  <cbc:BuyerReference>99000000-18188-18</cbc:BuyerReference>
                  <cac:AccountingSupplierParty><cac:Party>
                    <cbc:EndpointID schemeID="%s">%s</cbc:EndpointID>
                    <cac:PartyTaxScheme><cbc:CompanyID>%s</cbc:CompanyID></cac:PartyTaxScheme>
                  </cac:Party></cac:AccountingSupplierParty>
                  <cac:AccountingCustomerParty><cac:Party>
                    <cbc:EndpointID schemeID="%s">%s</cbc:EndpointID>
                    %s
                  </cac:Party></cac:AccountingCustomerParty>
                </Invoice>
                """.formatted(sender, receiver, scheme, seller, vat, scheme, buyer, (route.authority() && !"AE".equals(route.country())) || route == Route.SLOVAKIA_B2B
                        ? "" : "<cac:PartyTaxScheme><cbc:CompanyID>" + vat + "</cbc:CompanyID></cac:PartyTaxScheme>");
        if ("AE".equals(route.country())) {
            invoice = invoice.replace("SK-PeppolBIS-3p0", "AE-1p0").replace(">EUR<", ">AED<")
                    .replace("</vrbl:RoutingDetails>", "<vrbl:ReceiverDetails>" + scheme + ":" + buyer
                            + "</vrbl:ReceiverDetails></vrbl:RoutingDetails>");
            byte[] wrongProfile = invoice.replace("VRBL-Invoice-AE-1p0", "VRBL-Invoice-AE-incorrect").getBytes(StandardCharsets.UTF_8);
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route, wrongProfile, checkout));
            verifyNoInteractions(documents, client);
        }
        if (route.belgium()) {
            invoice = invoice.replace("#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0", "");
        }
        String validInvoice = invoice;
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                validInvoice.replace(buyer, "UNREGISTERED").getBytes(StandardCharsets.UTF_8), checkout));
        if (route == Route.SLOVAKIA_B2G || route == Route.BELGIUM_B2G) {
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                    validInvoice.replace("99000000-18188-18", "OTHER-REFERENCE").getBytes(StandardCharsets.UTF_8), checkout));
        }
        if (route.belgium()) {
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                    validInvoice.replace("billing:1</cbc:CustomizationID>", "billing:2</cbc:CustomizationID>")
                            .getBytes(StandardCharsets.UTF_8), checkout));
        }
        verifyNoInteractions(documents, client);

        stubEnd2EndToken(documents);
        byte[] xml = invoice.getBytes(StandardCharsets.UTF_8);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals(SANDBOX, request.getUri().toString());
            var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
            assertArrayEquals(xml, Base64.getDecoder().decode(body.path("message").asText()));
        });
        assertEquals(MESSAGE_ID, sandbox.submitPeppolCheckout(route, xml, checkout).messageId());
        confirmTransmission(client, sandbox, route);
        var recorded = mapper.readTree(fixture.toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE)
                .path("SUCCESSFUL_TEST_FIELDS").path(route.country()).path(route.name());
        assertEquals(scheme, recorded.path("SenderEndpointIDSchemeID").asText());
        assertEquals(seller, recorded.path("SenderEndpointID").asText());
        assertEquals(scheme, recorded.path("ReceiverEndpointIDSchemeID").asText());
        assertEquals(buyer, recorded.path("ReceiverEndpointID").asText());
        if (route.profileReceiverRequired()) {
            var store = new MerchantStore(10, route.country() + "_TEST", "Synthetic Seller");
            var storeCountry = new Country();
            storeCountry.setIsoCode(route.country());
            store.setCountry(storeCountry);
            store.setVatNumber(vat);
            store.setStoreaddress("1 Test Street");
            store.setStorecity("Test City");
            store.setStorestateprovince("Dubai");
            if (route == Route.IRELAND_B2G) store.setStorepostalcode("D02 X285");
            store.setStorephone("+123456789");
            store.setStoreEmailAddress("seller@example.test");
            if ("AE".equals(route.country())) {
                var example = InvoiceRestCall.parse(new VertexFranceSandbox(documents, client, fixture.resolveSibling("missing.json"))
                        .renderStoreSample(route, store, checkout, null, null, null));
                assertEquals(route.receiver(), example.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
                assertEquals(route.authority() ? "0235:1000000002" : "0235:1000000001",
                        example.getElementsByTagNameNS("*", "ReceiverDetails").item(0).getTextContent());
                assertEquals("380", example.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
                UUID.fromString(example.getElementsByTagNameNS("*", "UUID").item(0).getTextContent());
            }
            checkout.setPeppolCheckoutPayeeIban("not an IBAN");
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitStoreSample(route, store, checkout, null));
            String expectedIban = switch (route) {
                case IRELAND_B2G -> "IE89TEST000000000001";
                case UAE_B2B, UAE_B2G -> "AE360000000000000000001";
                default -> "";
            };
            checkout.setPeppolCheckoutPayeeIban(expectedIban);
            respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
                var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
                var sample = InvoiceRestCall.parse(Base64.getDecoder().decode(body.path("message").asText()));
                assertEquals(receiver, sample.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
                var accounts = sample.getElementsByTagNameNS("*", "PayeeFinancialAccount");
                assertEquals(expectedIban.isEmpty() ? 0 : 1, accounts.getLength());
                if (!expectedIban.isEmpty()) {
                    var payeeAccount = (org.w3c.dom.Element) accounts.item(0);
                    assertEquals(expectedIban, payeeAccount.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
                    assertEquals(route == Route.IRELAND_B2G ? "58" : "30",
                            sample.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
                }
                var party = (org.w3c.dom.Element) sample.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
                assertEquals(route.authority() ? "Synthetic Public Authority" : "Synthetic Business Buyer",
                        party.getElementsByTagNameNS("*", "Name").item(0).getTextContent());
                if ("AE".equals(route.country())) {
                    var price = (org.w3c.dom.Element) sample.getElementsByTagNameNS("*", "Price").item(0);
                    var base = (org.w3c.dom.Element) price.getElementsByTagNameNS("*", "BaseQuantity").item(0);
                    var gross = (org.w3c.dom.Element) price.getElementsByTagNameNS("*", "BaseAmount").item(0);
                    assertEquals("1", base.getTextContent());
                    assertEquals("C62", base.getAttribute("unitCode"));
                    assertEquals("AED", gross.getAttribute("currencyID"));
                    assertEquals(price.getElementsByTagNameNS("*", "PriceAmount").item(0).getTextContent(), gross.getTextContent());
                    assertEquals("0", price.getElementsByTagNameNS("*", "Amount").item(0).getTextContent());
                    var entities = sample.getElementsByTagNameNS("*", "PartyLegalEntity");
                    var licence = (org.w3c.dom.Element) ((org.w3c.dom.Element) entities.item(0))
                            .getElementsByTagNameNS("*", "CompanyID").item(0);
                    assertEquals("TEST-LICENCE", licence.getTextContent());
                    assertEquals("TL", licence.getAttribute("schemeAgencyID"));
                    assertEquals("DXB", sample.getElementsByTagNameNS("*", "CountrySubentity").item(1).getTextContent());
                    assertEquals("10.50", sample.getElementsByTagNameNS("*", "TaxInclusiveLineExtensionAmount").item(0).getTextContent());
                }
            });
            assertEquals(MESSAGE_ID, sandbox.submitStoreSample(route, store, checkout, null).receipt().messageId());
            confirmTransmission(client, sandbox, route);
            var storeFields = mapper.readTree(fixture.toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE)
                    .path("SUCCESSFUL_TEST_FIELDS_BY_STORE");
            var storeRoute = storeFields.path("10").path(route.country()).path(route.name());
            assertEquals(sender, storeRoute.path("Sender").asText());
            assertEquals(seller, storeRoute.path("SenderEndpointID").asText());
            assertEquals(expectedIban, storeRoute.path("PayeeIban").asText());
            assertTrue(storeFields.path("11").isMissingNode());
        }
    }

    @Test
    void irelandStoreSampleRequiresTestRoutingAndUsesStoreVat() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var fixture = profileFile();
        var mapper = new ObjectMapper();
        var profiles = mapper.readTree(fixture.toFile());
        var account = (com.fasterxml.jackson.databind.node.ObjectNode) profiles.path(VertexFranceSandbox.DEFAULT_PROFILE);
        var sandbox = new VertexFranceSandbox(documents, client, fixture);
        var store = new MerchantStore(10, "IE_TEST", "Synthetic Irish Seller");
        var country = new Country();
        country.setIsoCode("IE");
        store.setCountry(country);
        store.setVatNumber("IE123");
        store.setStoreaddress("1 Test Street");
        store.setStorecity("Dublin");
        store.setStorepostalcode("D02 X285");
        store.setStorephone("+353 1 555 0100");
        store.setStoreEmailAddress("seller@example.test");

        var missingRoute = assertThrows(IllegalArgumentException.class,
                () -> sandbox.submitStoreSample(Route.IRELAND_B2G, store, null, null));
        assertTrue(missingRoute.getMessage().contains("Set up Ireland B2G Peppol"));

        var ireland = account.putObject("IE").put("Sender", "IE_TEST_SENDER")
                .put("SenderEndpointIDSchemeID", "9935").put("SenderEndpointID", "IE1234567T")
                .put("ReceiverEndpointIDSchemeID", "0088").put("ReceiverEndpointID", "1234567890128")
                .put("AccountingSupplierPartyVAT", "IE1234567T");
        mapper.writeValue(fixture.toFile(), profiles);
        var missingReceiver = assertThrows(IllegalArgumentException.class,
                () -> sandbox.submitStoreSample(Route.IRELAND_B2G, store, null, null));
        assertTrue(missingReceiver.getMessage().contains("registered Vertex TEST receiver for IE"));

        ireland.put("Receiver", "VRBL_PEPPOL");
        mapper.writeValue(fixture.toFile(), profiles);
        assertThrows(IllegalArgumentException.class, () -> sandbox.checkoutReceiver(Route.IRELAND_B2G, null));
        ireland.put("Receiver", "IE_TEST_RECEIVER")
                .put("ReceiverDetails", "9935:IE_TEST_ACCESS_POINT")
                .put("CustomizationID", "urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-IE-1p0")
                .put("AccountingCustomerPartyVAT", "IE1234568W");
        mapper.writeValue(fixture.toFile(), profiles);
        var wrongVat = assertThrows(IllegalArgumentException.class,
                () -> sandbox.submitStoreSample(Route.IRELAND_B2G, store, null, null));
        assertTrue(wrongVat.getMessage().contains("valid IE seller tax ID"));
        verifyNoInteractions(documents, client);

        ireland.remove("AccountingSupplierPartyVAT");
        mapper.writeValue(fixture.toFile(), profiles);
        assertEquals("IE_TEST_RECEIVER", sandbox.checkoutReceiver(Route.IRELAND_B2G, null));

        ireland.put("AccountingSupplierPartyVAT", "IE1234567T");
        mapper.writeValue(fixture.toFile(), profiles);
        store.setVatNumber("ie 7654321t");
        stubEnd2EndToken(documents);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals(SANDBOX, request.getUri().toString());
            var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
            var invoice = InvoiceRestCall.parse(Base64.getDecoder().decode(body.path("message").asText()));
            assertEquals("IE_TEST_RECEIVER", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals(0, invoice.getElementsByTagNameNS("*", "ReceiverDetails").getLength());
            assertEquals("urn:vertexinc:vrbl:billing:1",
                    invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
            assertEquals("urn:vertexinc:vrbl:billing:1",
                    invoice.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
            assertEquals("380", invoice.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertFalse(invoice.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent().isBlank());
            assertEquals(1, invoice.getElementsByTagNameNS("*", "DueDate").getLength());
            var endpoints = invoice.getElementsByTagNameNS("*", "EndpointID");
            assertEquals(2, endpoints.getLength());
            assertEquals("9935", endpoints.item(0).getAttributes().getNamedItem("schemeID").getNodeValue());
            assertEquals("IE1234567T", endpoints.item(0).getTextContent());
            var seller = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            assertEquals("IE7654321T", seller.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals("0088", endpoints.item(1).getAttributes().getNamedItem("schemeID").getNodeValue());
            assertEquals("1234567890128", endpoints.item(1).getTextContent());
            var buyer = (org.w3c.dom.Element) invoice.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            assertEquals("IE1234568W", buyer.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals("EUR", invoice.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
            assertEquals("23", invoice.getElementsByTagNameNS("*", "Percent").item(0).getTextContent());
            assertEquals("12.30", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        });
        assertEquals(MESSAGE_ID, sandbox.submitStoreSample(Route.IRELAND_B2G, store, null, null).receipt().messageId());
    }

    @ParameterizedTest
    @CsvSource({"MEXICO_B2B,BUY010101B12", "MEXICO_B2G,GOB010101A12"})
    void submitsMexicoCfdiOnlyForTheConfiguredFiscalParties(Route route, String rfc) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var configuration = profileFile();
        var mapper = new ObjectMapper();
        var all = mapper.readTree(configuration.toFile());
        var profile = (com.fasterxml.jackson.databind.node.ObjectNode) all.path(VertexFranceSandbox.DEFAULT_PROFILE);
        var sandbox = new VertexFranceSandbox(documents, client, configuration);
        var seller = new MerchantStore();
        var mexico = new Country();
        mexico.setIsoCode("MX");
        seller.setCountry(mexico);
        seller.setVatNumber("TST010101A12");
        seller.setStorepostalcode("06600");
        var buyer = new com.salesmanager.core.model.common.Billing();
        buyer.setBuyerType(route.authority() ? com.salesmanager.core.model.common.InvoiceBuyerType.PUBLIC_AUTHORITY
                : com.salesmanager.core.model.common.InvoiceBuyerType.BUSINESS);
        buyer.setCompany(route.authority() ? "Test authority" : "Buyer & Company");
        buyer.setVatNumber(rfc);
        buyer.setPostalCode("06601");
        var lines = List.of(
                new MexicoCheckoutInvoice.Line("BAG", "Travel bag", "Canvas & leather",
                        new MexicoCheckoutInvoice.Classification("53121600", "H87"), BigDecimal.valueOf(2),
                        new BigDecimal("100.00"), BigDecimal.valueOf(16), new BigDecimal("16.00")),
                new MexicoCheckoutInvoice.Line(null, "Delivery", "Delivery",
                        new MexicoCheckoutInvoice.Classification("78102200", "E48"), BigDecimal.ONE,
                        new BigDecimal("10.00"), BigDecimal.valueOf(16), new BigDecimal("1.60")));
        var issued = java.time.Instant.parse("2026-09-16T14:34:56Z");
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitMexicoCheckout(seller, buyer, 41, issued,
                lines, new BigDecimal("127.60")));
        profile.set("MX", mapper.readTree("""
                {"Sender":"TEST_CFDi","Receiver":"GENERIC_JSON_MX_1p0","AccountingSupplierPartyVAT":"TST010101A12",
                 "AccountingCustomerPartyVAT":"BUY010101B12","SellerLegalName":"Test Seller",
                 "BuyerLegalName":"Buyer & Company","SellerFiscalPostalCode":"06600","BuyerFiscalPostalCode":"06601",
                 "SellerTaxRegime":"601","BuyerTaxRegime":"601","CfdiUse":"G01","SellerTimeZone":"America/Mexico_City",
                 "BuyerRfcB2G":"GOB010101A12","BuyerLegalNameB2G":"Test authority","BuyerFiscalPostalCodeB2G":"06602",
                 "BuyerTaxRegimeB2G":"603","BuyerCfdiUseB2G":"G03"}
                """));
        // Keep the merged buyer fixture in the default buyer source as well.
        ((com.fasterxml.jackson.databind.node.ObjectNode) all.path(VertexFranceSandbox.SALES_PROFILE))
                .set("MX", profile.path("MX").deepCopy());
        mapper.writeValue(configuration.toFile(), all);
        buyer.setPostalCode("06700");
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitMexicoCheckout(seller, buyer, 41, issued,
                lines, new BigDecimal("127.60")));
        buyer.setPostalCode(route.authority() ? "06602" : "06601");
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitMexicoCheckout(seller, buyer, 41, issued,
                lines, new BigDecimal("127.61")));
        if (route.authority()) {
            buyer.setVatNumber("BUY010101B12");
            assertThrows(IllegalArgumentException.class, () -> sandbox.renderMexicoCheckout(seller, buyer, 41, issued,
                    lines, new BigDecimal("127.60")));
            buyer.setVatNumber(rfc);
        }
        assertThrows(IllegalArgumentException.class, () -> MexicoCheckoutInvoice.classifications("BAG=53121600,H87\nBAG=53121600,H87"));
        byte[] checkoutXml = sandbox.renderMexicoCheckout(seller, buyer, 41, issued, lines, new BigDecimal("127.60"));
        var wrongRoute = route.authority() ? Route.MEXICO_B2B : Route.MEXICO_B2G;
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitCheckoutVrbl(wrongRoute, checkoutXml));
        verifyNoInteractions(client);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals(SANDBOX, request.getUri().toString());
            var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
            var xml = InvoiceRestCall.parseDocument(Base64.getDecoder().decode(body.path("message").asText()));
            assertMexicoHeader(route, xml);
            assertEquals(rfc, xml.getElementsByTagNameNS("*", "CompanyID").item(1).getTextContent());
            assertEquals(route.authority() ? "VRBL:MX:G03" : "VRBL:MX:G01",
                    xml.getElementsByTagNameNS("*", "InvoiceSubtypeCode").item(0).getTextContent());
            assertEquals("08:34:56", xml.getElementsByTagNameNS("*", "IssueTime").item(0).getTextContent());
            assertEquals("VRBL:MX:PPD", xml.getElementsByTagNameNS("*", "SettlementMethod").item(0).getTextContent());
            assertEquals("Canvas & leather", xml.getElementsByTagNameNS("*", "Description").item(0).getTextContent());
            assertEquals("53121600", xml.getElementsByTagNameNS("*", "ItemClassificationCode").item(0).getTextContent());
            assertEquals("78102200", xml.getElementsByTagNameNS("*", "ItemClassificationCode").item(1).getTextContent());
            assertEquals("127.60", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        });
        assertEquals(MESSAGE_ID, sandbox.submitMexicoCheckout(seller, buyer, 41, issued,
                lines, new BigDecimal("127.60")).messageId());

        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
            var xml = InvoiceRestCall.parseDocument(Base64.getDecoder().decode(body.path("message").asText()));
            assertEquals("MXN", xml.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
            assertEquals(rfc, xml.getElementsByTagNameNS("*", "CompanyID").item(1).getTextContent());
            assertEquals("116.00", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        });
        assertEquals(MESSAGE_ID, sandbox.submitStoreSample(route, seller, null, null).receipt().messageId());
    }

    @ParameterizedTest
    @CsvSource({"MEXICO_B2B,BUY010101B12,06601", "MEXICO_B2G,GOB010101A12,06602"})
    void downloadsMexicoCfdiExampleWithoutRegisteredParties(Route route, String rfc, String postalCode) throws Exception {
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(mock(VertexEInvoiceDocuments.class), client, profileFile());
        var seller = new MerchantStore();
        var mexico = new Country();
        mexico.setIsoCode("MX");
        seller.setCountry(mexico);
        var xml = InvoiceRestCall.parseDocument(sandbox.renderStoreSample(route, seller, null, null, null, null));
        assertMexicoHeader(route, xml);
        assertEquals(rfc, xml.getElementsByTagNameNS("*", "CompanyID").item(1).getTextContent());
        assertEquals(postalCode, xml.getElementsByTagNameNS("*", "PostalZone").item(1).getTextContent());
        assertEquals("43211706", xml.getElementsByTagNameNS("*", "ItemClassificationCode").item(0).getTextContent());
        assertEquals("116.00", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        verifyNoInteractions(client);
    }

    private static void assertMexicoHeader(Route route, org.w3c.dom.Element xml) {
        assertEquals("urn:oasis:names:specification:ubl:schema:xsd:Invoice-2", xml.getNamespaceURI());
        assertEquals("GENERIC_JSON_MX_1p0", xml.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-MX-1p0",
                xml.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", xml.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", xml.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("VRBL:MX:01", xml.getElementsByTagNameNS("*", "ExportTypeCode").item(0).getTextContent());
        assertEquals("VRBL:MX:99", xml.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
        assertTrue(xml.getElementsByTagNameNS("*", "ID").item(0).getTextContent()
                .startsWith(route.authority() ? "MX-B2G-" : "MX-B2B-"));
        for (String field : List.of("EndpointID", "ReceiverDetails", "SdIReceiverCode", "TransmissionFormatCode")) {
            assertEquals(0, xml.getElementsByTagNameNS("*", field).getLength(), field);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "AUSTRALIA_B2G,AUD", "DENMARK_B2B,DKK", "DENMARK_B2G,DKK", "ESTONIA_B2G,EUR", "FINLAND_B2G,EUR",
            "FRANCE_B2G,EUR", "CROATIA_B2G,EUR", "ICELAND_B2B,ISK", "ICELAND_B2G,ISK", "LATVIA_B2G,EUR", "LUXEMBOURG_B2G,EUR",
            "LITHUANIA_B2G,EUR", "NORWAY_B2G,NOK", "POLAND_B2G,PLN", "SLOVENIA_B2G,EUR", "SPAIN_B2B,EUR", "SPAIN_B2G,EUR", "UK_B2G,GBP"})
    void sendsStandalonePeppolSamplesInTheLocalCurrency(Route route, String currency) throws Exception {
        var mapper = new ObjectMapper();
        var profileFile = profileFile();
        var settings = mapper.readTree(profileFile.toFile()).path(SandboxProfiles.forStore(route.country(), null).account()).path(route.country());
        var documents = mock(VertexEInvoiceDocuments.class);
        if (route == Route.FRANCE_B2G) stubSalesToken(documents);
        else stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        var sandbox = new VertexFranceSandbox(documents, client, profileFile);
        var country = new Country();
        country.setIsoCode(route.country());
        var seller = new MerchantStore(1, "TEST_STORE", "Test Merchant");
        seller.setCountry(country);
        seller.setStoreaddress("Test Street 11");
        seller.setStorecity("Test City");
        seller.setStorepostalcode("10001");
        seller.setStorephone("+1 800 555 0100");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber("incorrect");
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitStoreSample(route, seller, null, null));
        verifyNoInteractions(client);
        seller.setVatNumber(settings.path("AccountingSupplierPartyVAT").asText());
        TaxConfiguration config = null;
        if (route == Route.AUSTRALIA_B2G) {
            byte[] example = sandbox.renderStoreSample(route, seller, null, null, null, null);
            var xml = InvoiceRestCall.parseDocument(example);
            assertAustralianInvoice(xml);
            assertEquals("AU91888222000", xml.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            var configured = new TaxConfiguration();
            configured.setPeppolCheckoutSender("AU91888222000");
            String payload = new String(example, StandardCharsets.UTF_8);
            for (String invalid : List.of(payload.replace("TEST-AU-AUTHORITY", "UNRELATED-ORDER"),
                    payload.replace("VRBL-Invoice-AU-1p0", "VRBL-Invoice-AU-2p0"),
                    payload.replace("schemeID=\"0151\">47555222000</cbc:CompanyID>", "schemeID=\"0088\">47555222000</cbc:CompanyID>"))) {
                assertFalse(payload.equals(invalid));
                assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route,
                        invalid.getBytes(StandardCharsets.UTF_8), configured));
            }
            verifyNoInteractions(client, documents);
        }
        if ("DK".equals(route.country())) {
            var xml = InvoiceRestCall.parseDocument(sandbox.renderStoreSample(route, seller, null, null, null, null));
            assertEquals(route.receiver(), xml.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals("DK30698894", xml.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("380", xml.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            for (String id : List.of("CustomizationID", "ProfileID")) {
                assertEquals("urn:vertexinc:vrbl:billing:1", xml.getElementsByTagNameNS("*", id).item(0).getTextContent());
            }
            assertEquals("12.50", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
            assertEquals(route.authority() ? 1 : 2, xml.getElementsByTagNameNS("*", "TaxTotal").getLength());
            assertEquals(route.authority() ? 0 : 1, xml.getElementsByTagNameNS("*", "PaymentChannelCode").getLength());
            if (!route.authority()) {
                var contact = (org.w3c.dom.Element) xml.getElementsByTagNameNS("*", "Contact").item(1);
                assertTrue(contact.getElementsByTagNameNS("*", "ID").item(0).getTextContent().startsWith("TEST-"));
            }
            verifyNoInteractions(client, documents);
            config = new TaxConfiguration();
            config.setPeppolCheckoutPayeeIban("DK5000400440116243");
        }

        if ("IS".equals(route.country())) {
            var xml = InvoiceRestCall.parseDocument(sandbox.renderStoreSample(route, seller, null, null, null, null));
            assertIcelandSample(xml, route);
            verifyNoInteractions(client, documents);
        }
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            var body = mapper.readTree(EntityUtils.toString(request.getEntity()));
            var xml = InvoiceRestCall.parseDocument(Base64.getDecoder().decode(body.path("message").asText()));
            assertEquals(route.receiver(), xml.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals(currency, xml.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
            assertTrue(xml.getElementsByTagNameNS("*", "ID").item(0).getTextContent().matches(
                    route.country() + (route.authority() ? "-B2G-" : "-B2B-") + "[A-Za-z0-9]{6}-[A-Za-z0-9]{3}"));
            if (route == Route.SPAIN_B2G) {
                assertEquals("FACE-FACTURA-E", route.receiver());
                assertEquals(0, xml.getElementsByTagNameNS("*", "EndpointID").getLength());
                assertEquals("ESA28198752", xml.getElementsByTagNameNS("*", "CompanyID").item(1).getTextContent());
                assertEquals("es", xml.getElementsByTagNameNS("*", "LanguageID").item(0).getTextContent());
                assertEquals("VRBL:ES-B2G:01", xml.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            }
            if (route == Route.POLAND_B2G) {
                assertEquals("GENERIC_PEPPOL_UBL_PL_1p0p0", route.receiver());
                assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-PL-PeppolBIS-3p0",
                        xml.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
                assertEquals("PL1200000005", xml.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
                assertEquals("PL2300000005", xml.getElementsByTagNameNS("*", "EndpointID").item(1).getTextContent());
                assertEquals("23", xml.getElementsByTagNameNS("*", "Percent").item(0).getTextContent());
                assertEquals("Synthetic Public Authority", xml.getElementsByTagNameNS("*", "RegistrationName").item(1).getTextContent());
            }
            if ("IS".equals(route.country())) assertIcelandSample(xml, route);
            if (route == Route.AUSTRALIA_B2G) assertAustralianInvoice(xml);
            assertEquals(currency, ((org.w3c.dom.Element) xml.getElementsByTagNameNS("*", "PayableAmount").item(0))
                    .getAttribute("currencyID"));
            assertEquals("Test Merchant", xml.getElementsByTagNameNS("*", "RegistrationName").item(0).getTextContent());
        });
        var sample = sandbox.submitStoreSample(route, seller, config, null);
        assertEquals(MESSAGE_ID, sample.receipt().messageId());
        assertTrue(sample.buyerReference().startsWith("TEST-"));
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"JAPAN_B2B", "JAPAN_B2G"})
    void japanSamplesUseRouteSpecificRegisteredTestEndpoints(Route route) throws Exception {
        var mapper = new ObjectMapper();
        var file = profileFile();
        var profiles = mapper.readTree(file.toFile());
        var account = (com.fasterxml.jackson.databind.node.ObjectNode) profiles.path(VertexFranceSandbox.DEFAULT_PROFILE);
        var settings = account.putObject("JP");
        settings.put("Receiver", "GENERIC_PEPPOL_UBL_JP_1p0p0");
        String suffix = route.authority() ? "B2G" : "B2B";
        settings.put("AccountingSupplierPartyVAT", "T1234567890005");
        settings.put("SenderEndpointIDSchemeID", "0188").put("SenderEndpointID", "1234567890005");
        settings.put("ReceiverEndpointIDSchemeID" + suffix, route.authority() ? "0188" : "0221");
        settings.put("ReceiverEndpointID" + suffix, route.authority() ? "1234567890005" : "T1234567890124");
        settings.put("BuyerReferenceB2G", "TEST-JP-AUTHORITY");
        mapper.writeValue(file.toFile(), profiles);
        var client = mock(HttpClient.class);
        var documents = mock(VertexEInvoiceDocuments.class);
        var sandbox = new VertexFranceSandbox(documents, client, file);
        var country = new Country();
        country.setIsoCode("JP");
        var seller = new MerchantStore(1, "JP_TEST", "Japanese Seller");
        seller.setCountry(country);
        seller.setStoreaddress("1 Test Street");
        seller.setStorecity("Tokyo");
        seller.setStorepostalcode("100-0001");
        seller.setStorephone("+81 3 0000 0000");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber("T1234567890005");

        byte[] download = sandbox.renderStoreSample(route, seller, null, null, null, null);
        var invoice = InvoiceRestCall.parseDocument(download);
        assertEquals("GENERIC_PEPPOL_UBL_JP_1p0p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-JP-1p0",
                invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", invoice.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", invoice.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("JPY", invoice.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals("1", invoice.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
        assertEquals("11.00", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals(1, invoice.getElementsByTagNameNS("*", "InvoicePeriod").getLength());
        assertEquals(1, invoice.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        for (String field : List.of("SdIReceiverCode", "TransmissionFormatCode", "PaymentMeans")) {
            assertEquals(0, invoice.getElementsByTagNameNS("*", field).getLength(), field);
        }

        String xml = new String(download, StandardCharsets.UTF_8);
        for (String field : List.of("VRBL-Invoice-JP-1p0", "T1234567890005", settings.path("ReceiverEndpointID" + suffix).asText())) {
            byte[] changed = xml.replace(field, "invalid").getBytes(StandardCharsets.UTF_8);
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(route, changed));
        }
        verifyNoInteractions(client, documents);
        stubEnd2EndToken(documents);
        respond(client, "{\"messageId\":\"" + MESSAGE_ID + "\"}", request -> assertEquals(SANDBOX, request.getUri().toString()));
        assertEquals(MESSAGE_ID, sandbox.submitStoreSample(route, seller, null, null).receipt().messageId());
    }

    private static void assertAustralianInvoice(org.w3c.dom.Element xml) {
        assertEquals("urn:vertexinc:billing:1#Invoice#VRBL-Invoice-AU-1p0", xml.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:billing:1", xml.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", xml.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("AUD", xml.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals("11.00", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals(0, xml.getElementsByTagNameNS("*", "PaymentMeans").getLength());
        var parties = xml.getElementsByTagNameNS("*", "PartyLegalEntity");
        assertEquals(2, parties.getLength());
        for (int index = 0; index < parties.getLength(); index++) {
            var legal = (org.w3c.dom.Element) parties.item(index);
            var abn = (org.w3c.dom.Element) legal.getElementsByTagNameNS("*", "CompanyID").item(0);
            var endpoint = (org.w3c.dom.Element) xml.getElementsByTagNameNS("*", "EndpointID").item(index);
            assertEquals("0151", abn.getAttribute("schemeID"));
            assertEquals("0151", endpoint.getAttribute("schemeID"));
            assertEquals(index == 0 ? "91888222000" : "47555222000", abn.getTextContent());
            assertEquals(abn.getTextContent(), endpoint.getTextContent());
        }
    }

    @Test
    void spanishGovernmentReferencesUseFacturaEAndStillReadLegacyMessageIds() {
        var reference = new SandboxInvoiceReference(Route.SPAIN_B2G, MESSAGE_ID);
        assertEquals("SPAIN_FACTURAE_B2G_SANDBOX:" + MESSAGE_ID, reference.storedValue());
        assertEquals(reference, SandboxInvoiceReference.parse("SPAIN_PEPPOL_B2G_SANDBOX:" + MESSAGE_ID));
        assertEquals("FacturaE", reference.route().format());
        assertEquals("Peppol UBL", Route.SPAIN_B2B.format());
    }

    @Test
    void facturaERejectsPeppolRoutingAndUnregisteredAuthorities() throws Exception {
        var client = mock(HttpClient.class);
        var documents = mock(VertexEInvoiceDocuments.class);
        var sandbox = new VertexFranceSandbox(documents, client, profileFile());
        var store = new MerchantStore(1, "ES_TEST", "Test Seller");
        var country = new Country();
        country.setIsoCode("ES");
        store.setCountry(country);
        store.setStoreaddress("Test Street 1");
        store.setStorepostalcode("28001");
        store.setStorecity("Madrid");
        store.setStorephone("123456789");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber("ESB12345678");
        var xml = new String(sandbox.renderStoreSample(Route.SPAIN_B2G, store, null, null, null, null), StandardCharsets.UTF_8);
        for (String invalid : List.of(xml.replace("ESA28198752", "ESA12345678"),
                xml.replace("FACE-FACTURA-E", Route.SPAIN_B2B.receiver()))) {
            assertThrows(IllegalArgumentException.class, () -> sandbox.submitPeppolCheckout(
                    Route.SPAIN_B2G, invalid.getBytes(StandardCharsets.UTF_8)));
        }
        verifyNoInteractions(documents, client);
    }

    @Test
    void rejectsInvalidDanishSandboxEndpointsBeforeSubmitting() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var configuration = profileFile();
        Files.writeString(configuration, Files.readString(configuration)
                .replace("\"SenderEndpointID\": \"DK30698894\"", "\"SenderEndpointID\": \"TEST_SELLER\""));
        var sandbox = new VertexFranceSandbox(documents, client, configuration);

        var error = assertThrows(IllegalArgumentException.class,
                () -> sandbox.submitPeppolCheckout(Route.DENMARK_B2G, new byte[0]));

        assertTrue(error.getMessage().contains("registered Sender endpoint for Denmark B2G"));
        verifyNoInteractions(client, documents);
    }

    @Test
    void danishOioublCannotUseTheConfiguredGovernmentBuyer() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var configuration = profileFile();
        Files.writeString(configuration, Files.readString(configuration)
                .replace("\"ReceiverEndpointIDB2B\": \"1234567890128\"", "\"ReceiverEndpointIDB2B\": \"\""));
        var sandbox = new VertexFranceSandbox(documents, client, configuration);
        assertEquals(Route.DENMARK_B2G.receiver(), sandbox.checkoutReceiver(Route.DENMARK_B2G, null));
        assertThrows(IllegalArgumentException.class, () -> sandbox.checkoutReceiver(Route.DENMARK_B2B, null));
        verifyNoInteractions(client, documents);
    }

    @Test
    void croatianInvoiceAcknowledgementsDescribeSeparateStages() throws Exception {
        var details = new ObjectMapper().readTree("""
                {"externalReferences":{"PEPPOL_MESSAGE_ID":"as4-test-message",
                 "FISCALIZATION_ID":"8f01e59a-73a6-49f4-95a8-a854b2e00c55"}}
                """);
        var status = CroatiaSandboxStatus.from(VertexFranceSandbox.MessageStatus.TRANSMITTED, details, List.of());
        assertEquals("Transmitted to buyer access point (Vertex)", status.buyerDelivery());
        assertTrue(status.fiscalisation().contains("8f01e59a-73a6-49f4-95a8-a854b2e00c55"));
        assertEquals("Awaiting payment", status.eReporting());

        byte[] receipt = """
                <SignalMessage xmlns:eb="http://docs.oasis-open.org/ebxml-msg/ebms/v3.0/ns/core/200704/">
                  <eb:MessageInfo><eb:RefToMessageId>as4-test-message</eb:RefToMessageId></eb:MessageInfo>
                  <eb:Receipt/>
                </SignalMessage>
                """.getBytes(StandardCharsets.UTF_8);
        var acknowledged = CroatiaSandboxStatus.from(VertexFranceSandbox.MessageStatus.TRANSMITTED, details, List.of(receipt));
        assertEquals("Buyer access point acknowledged receipt (AS4)", acknowledged.buyerDelivery());
        assertEquals("Awaiting payment", acknowledged.eReporting());

        byte[] report = """
                <hr:EvidentirajNaplatuOdgovor xmlns:hr="http://www.porezna-uprava.gov.hr/fin/2024/types/eIzvjestavanje">
                  <hr:Odgovor><hr:prihvacenZahtjev>false</hr:prihvacenZahtjev></hr:Odgovor>
                </hr:EvidentirajNaplatuOdgovor>
                """.getBytes(StandardCharsets.UTF_8);
        var reportOnly = CroatiaSandboxStatus.from(VertexFranceSandbox.MessageStatus.TRANSMITTED,
                new ObjectMapper().createObjectNode(), List.of(report));
        assertEquals("No delivery confirmation returned", reportOnly.buyerDelivery());
        assertEquals("No fiscalisation acknowledgement returned", reportOnly.fiscalisation());
        assertEquals("Rejected by Croatian Tax Administration", reportOnly.eReporting());
    }

    @Test
    void paymentUsesTheIssuerAndBuyerRecordedInFiscalisation() throws Exception {
        var original = new CroatiaSandboxPayment("123/TEST/1", java.time.LocalDate.of(2026, 12, 16),
                "82101375789", "65782857021", "TEST_SENDER", new BigDecimal("48.44"));
        String fiscalisation = """
                <hr:EvidentirajERacunZahtjev xmlns:hr="http://www.porezna-uprava.gov.hr/fin/2024/types/eFiskalizacija">
                  <hr:ERacun>
                    <hr:brojDokumenta>123/TEST/1</hr:brojDokumenta><hr:datumIzdavanja>2026-12-16</hr:datumIzdavanja>
                    <hr:Izdavatelj><hr:oibPorezniBroj>42523247815</hr:oibPorezniBroj><hr:oibOperatera>82101375789</hr:oibOperatera></hr:Izdavatelj>
                    <hr:Primatelj><hr:oibPorezniBroj>65782857021</hr:oibPorezniBroj></hr:Primatelj>
                  </hr:ERacun>
                </hr:EvidentirajERacunZahtjev>
                """;
        var fiscalised = original.withFiscalisedParties(fiscalisation.getBytes(StandardCharsets.UTF_8));
        byte[] statement = fiscalised.statement(java.time.ZonedDateTime.parse("2026-12-17T05:15:00+01:00[Europe/Zagreb]"), MESSAGE_ID);
        var report = InvoiceRestCall.parse(statement);
        var parties = report.getElementsByTagNameNS("*", "AccountingSupplierParty");
        assertEquals(2, parties.getLength());
        for (int i = 0; i < parties.getLength(); i++) {
            var party = (org.w3c.dom.Element) parties.item(i);
            assertEquals("42523247815", party.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
        }
        assertEquals("48.44", report.getElementsByTagNameNS("*", "PaidAmount").item(0).getTextContent());
        assertTrue(fiscalised.matchesStatement(statement));
        assertFalse(original.matchesStatement(statement));
        assertThrows(IOException.class, () -> original.withFiscalisedParties(
                fiscalisation.replace("123/TEST/1", "124/TEST/1").getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void buildsFullPaymentForTheOriginalInvoiceAndRecognizesOnlyPaymentAcknowledgements() throws Exception {
        var invoice = new CroatiaSandboxPayment("123/TEST/1", java.time.LocalDate.of(2026, 12, 16),
                "82101375789", "65782857021", "TEST_SENDER", new java.math.BigDecimal("12.50"));
        byte[] statement = invoice.statement(java.time.ZonedDateTime.parse("2026-12-17T05:15:00+01:00[Europe/Zagreb]"), MESSAGE_ID);
        var document = InvoiceRestCall.parse(statement);
        assertTrue(invoice.matchesStatement(statement));
        assertFalse(new CroatiaSandboxPayment("124/TEST/1", invoice.invoiceDate(), invoice.sellerOib(), invoice.buyerOib(),
                invoice.sender(), invoice.amount()).matchesStatement(statement));
        assertEquals("12.50", document.getElementsByTagNameNS("*", "PaidAmount").item(0).getTextContent());
        assertEquals("2026-12-17", document.getElementsByTagNameNS("*", "PaidDate").item(0).getTextContent());

        String response = """
                <hr:EvidentirajNaplatuOdgovor xmlns:hr="http://www.porezna-uprava.gov.hr/fin/2024/types/eIzvjestavanje">
                  <hr:Odgovor><hr:idZahtjeva>test-request</hr:idZahtjeva><hr:prihvacenZahtjev>true</hr:prihvacenZahtjev></hr:Odgovor>
                </hr:EvidentirajNaplatuOdgovor>
                """;
        var acknowledgement = CroatiaSandboxPayment.acknowledgement(response.getBytes(StandardCharsets.UTF_8));
        assertEquals(new CroatiaSandboxPayment.Acknowledgement(true, "test-request", ""), acknowledgement);
        assertEquals(null, CroatiaSandboxPayment.acknowledgement(response.replace("EvidentirajNaplatuOdgovor", "EvidentirajOdbijanjeOdgovor")
                .getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void identifiesOnlyMissingSellerAddressFieldsBeforeSending() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var service = new VertexFranceSandbox(documents, client, profileFile());
        var country = new Country();
        country.setIsoCode("FR");
        var seller = new MerchantStore(45, "FR_TEST", "French test seller");
        seller.setCountry(country);
        seller.setStorecity("Paris");
        seller.setVatNumber("FR88100000009");

        var error = assertThrows(IllegalArgumentException.class,
                () -> service.submitStoreSample(Route.FRANCE_PEPPOL, seller, null, null));

        assertEquals("Fill in the missing seller fields in Store Details (street address, postal code).", error.getMessage());
        verifyNoInteractions(documents, client);
    }

    @Test
    void rejectsASlovakOverrideThatCannotBeUsedAsADicBeforeSending() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var service = new VertexFranceSandbox(documents, client, profileFile());
        var error = assertThrows(IllegalArgumentException.class,
                () -> service.submitStoreSample(Route.SLOVAKIA_B2B, new MerchantStore(), null, null, "SK2022749618"));
        assertTrue(error.getMessage().contains("0245"));
        verifyNoInteractions(documents, client);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void slovakStatusAndDocumentsUseTheProfileThatSubmittedTheMessage(boolean fromEndToEnd) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        stubSalesToken(documents);
        var client = mock(HttpClient.class);
        String stored = (fromEndToEnd ? "SLOVAKIA_PEPPOL_SANDBOX:" : "SLOVAKIA_PEPPOL_SALES_SANDBOX:") + MESSAGE_ID;
        var reference = SandboxInvoiceReference.parse(stored);
        assertEquals(stored, reference.storedValue());
        assertEquals(Route.SLOVAKIA_B2B, reference.route());
        assertEquals(fromEndToEnd, reference.equals(new SandboxInvoiceReference(Route.SLOVAKIA_B2B, MESSAGE_ID)));
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            assertEquals("GET", request.getMethod());
            assertEquals(fromEndToEnd ? "Bearer sandbox-token" : "Bearer sales-sandbox-token",
                    request.getFirstHeader("Authorization").getValue());
            var response = new BasicClassicHttpResponse(202);
            if (request.getUri().toString().equals(SANDBOX + "/" + MESSAGE_ID + "?view=details")) {
                response.setCode(200);
                response.setEntity(new StringEntity("""
                        {"messageInfo":{"messageId":"%s","status":"PROCESSING"}}
                        """.formatted(MESSAGE_ID), ContentType.APPLICATION_JSON));
            } else {
                assertEquals(SANDBOX + "/" + MESSAGE_ID + "/documents", request.getUri().toString());
                assertEquals("application/zip", request.getFirstHeader("Accept").getValue());
            }
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));

        var service = new VertexFranceSandbox(documents, client, profileFile());
        assertEquals(VertexFranceSandbox.MessageStatus.PROCESSING, service.messageStatus(reference));
        assertTrue(service.documentExchange(reference).contains("Invoice documents are still processing"));
    }

    @Test
    void refusesInvalidSenderBeforeRequestingCredentialsOrSending() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        var service = new VertexFranceSandbox(documents, client, profileFile());

        assertThrows(IllegalArgumentException.class, () -> service.submitSample("<data>"));
        verifyNoInteractions(documents, client);
    }

    @ParameterizedTest
    @EnumSource(value = SandboxInvoiceReference.Route.class, names = {"GERMANY_B2B", "GERMANY_B2G"})
    void germanStatusAndArchivesReuseTheSameCachedToken(SandboxInvoiceReference.Route route) throws Exception {
        var client = mock(HttpClient.class);
        var authRequests = new AtomicInteger();
        var reference = new SandboxInvoiceReference(route, MESSAGE_ID);
        var archive = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(archive)) {
            zip.putNextEntry(new ZipEntry(MESSAGE_ID + "_original.xml"));
            zip.write("""
                    <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2"
                         xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2"
                         xmlns:vrbl="urn:vertexinc:vrbl:ExtensionComponent:1">
                        <vrbl:RoutingDetails>
                            <vrbl:Sender>END2END_DE_SENDER</vrbl:Sender>
                            <vrbl:Receiver>%s</vrbl:Receiver>
                        </vrbl:RoutingDetails>
                        <cbc:ID>DE-DE_TEST-123</cbc:ID>
                    </Invoice>
                    """.formatted(route.receiver()).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(MESSAGE_ID + "_final.xml"));
            zip.write("""
                    <Invoice xmlns="urn:oasis:names:specification:ubl:schema:xsd:Invoice-2">
                        <DocumentCurrencyCode>EUR</DocumentCurrencyCode>
                    </Invoice>
                    """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            String url = request.getUri().toString();
            var response = new BasicClassicHttpResponse(200);
            if (url.equals("https://tokenguard.vertexcloud.com/cached/oauth/token")) {
                authRequests.incrementAndGet();
                response.setEntity(new StringEntity("{\"access_token\":\"cached-token\",\"expires_in\":3600}",
                        ContentType.APPLICATION_JSON));
            } else {
                assertEquals("Bearer cached-token", request.getFirstHeader("Authorization").getValue());
                if (url.equals(SANDBOX + "/" + MESSAGE_ID + "/documents")) {
                    assertEquals("application/zip", request.getFirstHeader("Accept").getValue());
                    response.setEntity(new ByteArrayEntity(archive.toByteArray(), ContentType.APPLICATION_OCTET_STREAM));
                } else {
                    assertEquals(SANDBOX + "/" + MESSAGE_ID + "?view=details", url);
                    response.setEntity(new StringEntity("""
                            {"messageInfo":{"messageId":"%s","status":"TRANSMITTED"}}
                            """.formatted(MESSAGE_ID), ContentType.APPLICATION_JSON));
                }
            }
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));

        var sandbox = new VertexFranceSandbox(new VertexEInvoiceDocuments(client), client, profileFile());
        var sample = sandbox.verifyGermanSample(reference);
        assertEquals("DE-DE_TEST-123", sample.invoiceId());
        assertEquals(VertexFranceSandbox.MessageStatus.TRANSMITTED, sample.status());
        assertTrue(sandbox.documentExchange(reference).contains("Transformed invoice (" + route.format() + ")"));
        assertEquals(VertexFranceSandbox.MessageStatus.TRANSMITTED, sandbox.messageStatus(reference));
        var otherRoute = route == SandboxInvoiceReference.Route.GERMANY_B2B
                ? SandboxInvoiceReference.Route.GERMANY_B2G : SandboxInvoiceReference.Route.GERMANY_B2B;
        assertThrows(IllegalArgumentException.class,
                () -> sandbox.verifyGermanSample(new SandboxInvoiceReference(otherRoute, MESSAGE_ID)));
        assertEquals(1, authRequests.get());
    }

    @Test
    void doesNotFallBackToAnotherProfile() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        var client = mock(HttpClient.class);
        Path file = Files.writeString(tempDirectory.resolve("eInvoicing.cfg"), """
                {"Vertex Inc - End2End": {"FR": {"Sender": "END2END_TEST_SENDER"}}}
                """);

        assertThrows(IOException.class, () -> new VertexFranceSandbox(documents, client, file).submitSample(null));
        verifyNoInteractions(documents, client);
    }

    @Test
    void distinguishesFranceReportingFromBuyerDelivery() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        respond(client, """
                {"messageInfo":{"messageId":"70d4ec9d-33f9-47c1-94fc-91938dad7612","status":"TRANSMITTED"},
                 "history":[{"message":"FLOW:SUBMITTED_NOT_TRANSMITTED|Test delivery failure"}]}
                """, request -> {
            assertEquals("GET", request.getMethod());
            assertEquals(SANDBOX + "/" + MESSAGE_ID + "?view=details", request.getUri().toString());
            assertEquals("Bearer sandbox-token", request.getFirstHeader("Authorization").getValue());
        });

        assertEquals("Reported to the French tax authority. Buyer delivery failed.",
                new VertexFranceSandbox(documents, client, profileFile()).status(MESSAGE_ID));
    }

    private static void assertIcelandSample(org.w3c.dom.Element xml, Route route) {
        assertEquals("GENERIC_PEPPOL_UBL_IS_1p0", xml.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("IS123456", xml.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals("380", xml.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("ISK", xml.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals("12.40", xml.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", xml.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-IS-PeppolBIS-3p0",
                xml.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        var parties = xml.getElementsByTagNameNS("*", "PartyLegalEntity");
        for (int i = 0; i < 2; i++) {
            var party = (org.w3c.dom.Element) parties.item(i);
            var id = (org.w3c.dom.Element) party.getElementsByTagNameNS("*", "CompanyID").item(0);
            var endpoint = (org.w3c.dom.Element) xml.getElementsByTagNameNS("*", "EndpointID").item(i);
            assertEquals("0196", id.getAttribute("schemeID"));
            assertEquals("0196", endpoint.getAttribute("schemeID"));
            assertEquals(i == 0 ? "4501692349" : "5002012699", id.getTextContent());
            assertEquals(id.getTextContent(), endpoint.getTextContent());
        }
        assertEquals(route.authority() ? "Synthetic Public Authority" : "Synthetic Business Buyer",
                xml.getElementsByTagNameNS("*", "RegistrationName").item(1).getTextContent());
    }

    private Path profileFile() throws IOException {
        return Files.writeString(tempDirectory.resolve("eInvoicing.cfg"), """
                {
                  "Vertex - Sales": {
                    "GENERIC": {"eInvoicing_client_Id": "sales", "eInvoicing_client_secret": "sales-fixture"},
                    "FR": {"Sender": "SALES_TEST_SENDER", "SenderEndpointIDSchemeID": "0225",
                           "SenderEndpointID": "111111155", "ReceiverEndpointIDSchemeID": "0225",
                           "ReceiverEndpointID": "111111151", "ReceiverEndpointIDB2G": "111111151_11111115100010",
                           "AccountingSupplierPartyVAT": "FR58111111155", "AccountingCustomerPartyVAT": "FR46111111151"},
                    "SK": {"Sender": "SALES_TEST_SK_SENDER", "ReceiverEndpointIDB2G": "2020002006", "BuyerReferenceB2G": "SK-AUTH-PO"}
                  },
                  "Vertex Inc - End2End": {
                    "GENERIC": {
                      "eInvoicing_client_Id": "end2end",
                      "eInvoicing_client_secret": "end2end-fixture",
                      "eInvoicing_url": "https://example.test/legacy"
                    },
                    "FR": {"Sender": "END2END_TEST_SENDER", "SenderEndpointIDSchemeID": "0225",
                           "SenderEndpointID": "100000009_10000000900017", "ReceiverEndpointIDSchemeID": "0225",
                           "ReceiverEndpointID": "200000008_20000000800017", "AccountingSupplierPartyVAT": "FR88100000009",
                           "AccountingCustomerPartyVAT": "FR37200000008"},
                    "DE": {"Sender": "END2END_DE_SENDER", "SenderEndpointIDSchemeID": "9930",
                           "SenderEndpointID": "END2END_DE_SENDER", "ReceiverEndpointIDSchemeID": "9930",
                           "ReceiverEndpointID": "END2END_DE_BUYER"},
                    "BE": {"Sender": "END2END_BE_SENDER", "Receiver": "GENERIC_PEPPOL_UBL_BE_1p0p0",
                           "SenderEndpointIDSchemeID": "0208", "SenderEndpointID": "0999000129",
                           "ReceiverEndpointIDSchemeID": "9925", "ReceiverEndpointID": "BE0999000228",
                           "AccountingCustomerPartyVAT": "BE0999000228",
                           "ReceiverEndpointIDSchemeIDB2G": "0208", "ReceiverEndpointIDB2G": "0999000327",
                           "BuyerReferenceB2G": "BE-TEST-AUTHORITY"},
                    "SK": {"Sender": "END2END_SK_SENDER", "ReceiverEndpointIDB2G": "2020002006", "BuyerReferenceB2G": "SK-AUTH-PO"},
                    "PL": {"Sender": "END2END_PL_SENDER", "Receiver": "GENERIC_PL_KSeF-FA_2p0p0",
                           "SenderEndpointIDSchemeID": "9945", "SenderEndpointID": "PL1200000005",
                           "ReceiverEndpointIDSchemeID": "9945", "ReceiverEndpointID": "PL2300000005",
                           "AccountingSupplierPartyVAT": "PL1200000005"},
                    "ES": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9920", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9920", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "ESX1234567T", "AccountingCustomerPartyVAT": "ESA28198752"},
                    "DK": {"Sender": "DK30698894", "SenderEndpointIDSchemeID": "0184", "SenderEndpointID": "DK30698894",
                           "ReceiverEndpointIDSchemeID": "0198", "ReceiverEndpointID": "DK12345678",
                           "ReceiverEndpointIDSchemeIDB2B": "0088", "ReceiverEndpointIDB2B": "1234567890128",
                           "BuyerVatB2B": "DK10000011",
                           "AccountingSupplierPartyVAT": "DK30698894"},
                    "EE": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9931", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9931", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "EE102349693"},
                    "FI": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9932", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9932", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "FI23292720"},
                    "IS": {"Receiver": "GENERIC_PEPPOL_UBL_IS_1p0", "SenderEndpointIDSchemeID": "0196",
                           "SenderEndpointID": "4501692349", "ReceiverEndpointIDSchemeID": "0196",
                           "ReceiverEndpointID": "5002012699", "AccountingSupplierPartyVAT": "IS123456",
                           "AccountingCustomerPartyVAT": "IS654321"},
                    "LV": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "0218", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "0218", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "LV00000000000"},
                    "LU": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9938", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9938", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "LU87654321"},
                    "LT": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9937", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9937", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "LT123456789"},
                    "SI": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9949", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9949", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "SI40014312", "AccountingCustomerPartyVAT": "SI18441503"},
                    "AU": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "0151", "SenderEndpointID": "91888222000",
                           "ReceiverEndpointIDSchemeID": "0151", "ReceiverEndpointID": "47555222000",
                           "Receiver": "GENERIC_PEPPOL_UBL_AU_1p0p0", "BuyerReference": "TEST-AU-AUTHORITY",
                           "AccountingSupplierPartyVAT": "91888222000", "AccountingCustomerPartyVAT": "47555222000"},
                    "NO": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "0192", "SenderEndpointID": "123456789",
                           "ReceiverEndpointIDSchemeID": "0192", "ReceiverEndpointID": "234567890",
                           "AccountingSupplierPartyVAT": "NO123456789MVA"},
                    "GB": {"Sender": "TEST_SENDER", "SenderEndpointIDSchemeID": "9932", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9932", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "GB214451234"},
                    "HR": {"Sender": "END2END_HR_SENDER", "Receiver": "GENERIC_PEPPOL_UBL_HR_1p0p0", "AccountingCustomerPartyVAT": "HR65782857021",
                           "SenderEndpointIDSchemeID": "9934", "SenderEndpointID": "TEST_SELLER",
                           "ReceiverEndpointIDSchemeID": "9934", "ReceiverEndpointID": "TEST_BUYER",
                           "AccountingSupplierPartyVAT": "HR32586971314"}
                  }
                }
                """);
    }

    @ParameterizedTest
    @ValueSource(ints = {202, 409})
    void pendingCroatianPaymentWaitsForTheInvoiceReferenceWithoutExposingUnverifiedIds(int archiveStatus) throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            var response = new BasicClassicHttpResponse(archiveStatus);
            if (request.getUri().toString().equals(SANDBOX + "/" + MESSAGE_ID + "?view=details")) {
                response.setCode(200);
                response.setEntity(new StringEntity("""
                        {"messageInfo":{"messageId":"%s","status":"PROCESSING"},
                         "externalReferences":{"EREPORTING_ID":"%s"}}
                        """.formatted(MESSAGE_ID, UUID.randomUUID()), ContentType.APPLICATION_JSON));
            } else {
                assertEquals(SANDBOX + "/" + MESSAGE_ID + "/documents", request.getUri().toString());
            }
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));
        var sandbox = new VertexFranceSandbox(documents, client, profileFile());
        var status = sandbox.croatiaPaymentStatus(UUID.randomUUID(), MESSAGE_ID, true);
        assertEquals("Processing", status.messageStatus());
        assertEquals("", status.reportingId());
        assertFalse(status.terminal());
    }

    private static void stubEnd2EndToken(VertexEInvoiceDocuments documents) throws IOException {
        when(documents.sandboxToken(argThat(config -> config != null && "end2end".equals(config.getTaxEinvClientId())
                && "end2end-fixture".equals(config.getTaxEinvClientSecret())))).thenReturn("sandbox-token");
    }

    private static void stubSalesToken(VertexEInvoiceDocuments documents) throws IOException {
        when(documents.sandboxToken(argThat(config -> config != null && "sales".equals(config.getTaxEinvClientId())
                && "sales-fixture".equals(config.getTaxEinvClientSecret())))).thenReturn("sales-sandbox-token");
    }

    private static void confirmTransmission(HttpClient client, VertexFranceSandbox sandbox, Route route) throws Exception {
        respond(client, """
                {"messageInfo":{"messageId":"%s","status":"TRANSMITTED"}}
                """.formatted(MESSAGE_ID), request -> assertEquals("GET", request.getMethod()));
        assertEquals(VertexFranceSandbox.MessageStatus.TRANSMITTED,
                sandbox.messageStatus(new SandboxInvoiceReference(route, MESSAGE_ID, "FR".equals(route.country()))));
    }

    private static void respond(HttpClient client, String body, RequestCheck check) throws Exception {
        doAnswer(invocation -> {
            ClassicHttpRequest request = invocation.getArgument(0);
            check.verify(request);
            var response = new BasicClassicHttpResponse(200);
            response.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));
            HttpClientResponseHandler<?> handler = invocation.getArgument(1);
            return handler.handleResponse(response);
        }).when(client).execute(any(ClassicHttpRequest.class), any(HttpClientResponseHandler.class));
    }

    @FunctionalInterface
    private interface RequestCheck {
        void verify(ClassicHttpRequest request) throws Exception;
    }
}
