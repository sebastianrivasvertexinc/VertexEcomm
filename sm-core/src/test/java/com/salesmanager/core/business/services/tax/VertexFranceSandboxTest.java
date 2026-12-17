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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VertexFranceSandboxTest {
    private static final String SANDBOX = "https://e-invoicing-message-test.vertexcloud.com/api/v1/messages";
    private static final UUID MESSAGE_ID = UUID.fromString("70d4ec9d-33f9-47c1-94fc-91938dad7612");

    @TempDir
    Path tempDirectory;

    @Test
    void sendsOnlyTheBundledSyntheticInvoiceToTheFixedSandbox() throws Exception {
        var documents = mock(VertexEInvoiceDocuments.class);
        stubEnd2EndToken(documents);
        var client = mock(HttpClient.class);
        respond(client, """
                {"messageId":"70d4ec9d-33f9-47c1-94fc-91938dad7612"}
                """, request -> {
            assertEquals("POST", request.getMethod());
            assertEquals(SANDBOX, request.getUri().toString());
            assertEquals("Bearer sandbox-token", request.getFirstHeader("Authorization").getValue());
            assertFalse(((HttpUriRequestBase) request).getConfig().isRedirectsEnabled());
            var json = new ObjectMapper().readTree(EntityUtils.toString(request.getEntity()));
            String xml = new String(Base64.getDecoder().decode(json.path("message").asText()), StandardCharsets.UTF_8);
            assertTrue(xml.contains("<vrbl:Sender>END2END_TEST_SENDER</vrbl:Sender>"));
            assertTrue(xml.contains("<vrbl:Receiver>GENERIC_PEPPOL_UBL_FR_1p0p0</vrbl:Receiver>"));
            assertTrue(xml.contains("<vrbl:ReceiverDetails>9957:VERTEX_PROD_SALES_COR_A_UNIT1</vrbl:ReceiverDetails>"));
            assertTrue(xml.contains("<cbc:EndpointID schemeID=\"9957\">END2END_TEST_SENDER</cbc:EndpointID>"));
            assertTrue(xml.contains("<cbc:EndpointID schemeID=\"9957\">VERTEX_PROD_SALES_COR_A_UNIT1</cbc:EndpointID>"));
            assertTrue(xml.contains("<vrbl:PaymentTermsCode>VRBL:FR:TP01</vrbl:PaymentTermsCode>"));
            assertTrue(xml.contains("<cbc:Name>Test Buyer</cbc:Name>"));
            assertTrue(xml.contains("FR37200000008"));
            assertTrue(xml.contains("FR-SANDBOX-"));
            assertFalse(xml.contains("{{"));
        });

        var submission = new VertexFranceSandbox(documents, client, profileFile()).submitSampleWithReceipt("");
        assertEquals(MESSAGE_ID, submission.messageId());
        assertTrue(submission.restCall().contains("POST " + SANDBOX + " - HTTP 200"));
        assertTrue(submission.restCall().contains("<cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>"));
        for (String privateValue : new String[]{"sandbox-token", "Test Buyer", "FR37200000008"}) {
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
        return Stream.of(Route.values()).filter(route -> route != Route.POLAND_B2B && route != Route.CROATIA_B2B)
                .flatMap(route -> Stream.of(Arguments.of(route, false), Arguments.of(route, true)));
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
                default -> "10.55";
            };
            var sellerEndpoint = (org.w3c.dom.Element) supplier.getElementsByTagNameNS("*", "EndpointID").item(0);
            if (route == Route.SLOVAKIA_B2B) {
                var buyerEndpoint = (org.w3c.dom.Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
                assertEquals("0245", sellerEndpoint.getAttribute("schemeID"));
                assertEquals(effectiveVat.substring(2), sellerEndpoint.getTextContent());
                assertEquals("0245", buyerEndpoint.getAttribute("schemeID"));
                assertEquals("2020001005", buyerEndpoint.getTextContent());
                assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0",
                        invoice.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
                assertEquals(0, invoice.getElementsByTagNameNS("*", "UUID").getLength());
            } else {
                assertEquals(switch (route.country()) {
                    case "BE" -> "END2END_BE_SENDER";
                    case "DE" -> "END2END_DE_SENDER";
                    default -> "END2END_TEST_SENDER";
                }, sellerEndpoint.getTextContent());
            }
            assertEquals(total, invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
            assertEquals(route == Route.FRANCE_PEPPOL ? "10" : "58",
                    invoice.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
        });
        var service = new VertexFranceSandbox(documents, client, profileFile());
        var configuration = new TaxConfiguration();
        configuration.setSlovakiaInvoiceSender("END2END_SK_SENDER");
        configuration.setSlovakiaSellerDic(override ? "" : "2020000004");
        configuration.setSlovakiaPayeeIban("SK3112000000198742637541");
        configuration.setSlovakiaSandboxBuyerDic("2020001005");
        var sample = service.submitStoreSample(route, seller, configuration, null, vatInput);
        assertEquals(MESSAGE_ID, sample.receipt().messageId());
        if (route == Route.SLOVAKIA_B2B) {
            assertEquals("0245:" + effectiveVat.substring(2), sample.slovakEndpoints().seller());
            assertEquals("0245:2020001005", sample.slovakEndpoints().buyer());
        }
        assertFalse(sample.receipt().restCall().contains("seller@example.test"));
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
        assertTrue(sample.buyerReference().startsWith("PL-TEST-"));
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
                        new BigDecimal("2"), "C62", new BigDecimal("4.00"), new BigDecimal("8.00"), 5, new BigDecimal("0.40")));
        var sandbox = new VertexFranceSandbox(documents, client, profileFile());
        assertThrows(IllegalArgumentException.class, () -> sandbox.submitCroatiaCheckout(store, "HR42523247815", 6250L, lines));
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
            assertEquals("Remote help & troubleshooting", first.getElementsByTagNameNS("*", "Description").item(0).getTextContent());
            assertEquals("3", first.getElementsByTagNameNS("*", "InvoicedQuantity").item(0).getTextContent());
            assertEquals("30.75", first.getElementsByTagNameNS("*", "LineExtensionAmount").item(0).getTextContent());
            assertEquals(2, invoice.getElementsByTagNameNS("*", "TaxSubtotal").getLength());
            assertEquals("46.84", invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        });
        assertEquals(MESSAGE_ID, sandbox.submitCroatiaCheckout(store, "HR65782857021", 6250L, lines).messageId());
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
        assertEquals("No e-reporting acknowledgement returned", status.eReporting());

        byte[] receipt = """
                <SignalMessage xmlns:eb="http://docs.oasis-open.org/ebxml-msg/ebms/v3.0/ns/core/200704/">
                  <eb:MessageInfo><eb:RefToMessageId>as4-test-message</eb:RefToMessageId></eb:MessageInfo>
                  <eb:Receipt/>
                </SignalMessage>
                """.getBytes(StandardCharsets.UTF_8);
        var acknowledged = CroatiaSandboxStatus.from(VertexFranceSandbox.MessageStatus.TRANSMITTED, details, List.of(receipt));
        assertEquals("Buyer access point acknowledged receipt (AS4)", acknowledged.buyerDelivery());
        assertEquals("No e-reporting acknowledgement returned", acknowledged.eReporting());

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
                {"Vertex - Sales": {"FR": {"Sender": "SALES_TEST_SENDER"}}}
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

    private Path profileFile() throws IOException {
        return Files.writeString(tempDirectory.resolve("eInvoicing.cfg"), """
                {
                  "Vertex - Sales": {
                    "GENERIC": {"eInvoicing_client_Id": "sales", "eInvoicing_client_secret": "sales-fixture"},
                    "FR": {"Sender": "SALES_TEST_SENDER"},
                    "SK": {"Sender": "SALES_TEST_SK_SENDER"}
                  },
                  "Vertex Inc - End2End": {
                    "GENERIC": {
                      "eInvoicing_client_Id": "end2end",
                      "eInvoicing_client_secret": "end2end-fixture",
                      "eInvoicing_url": "https://example.test/legacy"
                    },
                    "FR": {"Sender": "END2END_TEST_SENDER", "SenderEndpointIDSchemeID": "9957",
                           "SenderEndpointID": "END2END_TEST_SENDER", "ReceiverEndpointIDSchemeID": "9957",
                           "ReceiverEndpointID": "VERTEX_PROD_SALES_COR_A_UNIT1"},
                    "DE": {"Sender": "END2END_DE_SENDER", "SenderEndpointIDSchemeID": "9930",
                           "SenderEndpointID": "END2END_DE_SENDER", "ReceiverEndpointIDSchemeID": "9930",
                           "ReceiverEndpointID": "END2END_DE_BUYER"},
                    "BE": {"Sender": "END2END_BE_SENDER", "SenderEndpointIDSchemeID": "9925",
                           "SenderEndpointID": "END2END_BE_SENDER", "ReceiverEndpointIDSchemeID": "9925",
                           "ReceiverEndpointID": "END2END_BE_BUYER"},
                    "SK": {"Sender": "END2END_SK_SENDER"},
                    "PL": {"Sender": "END2END_PL_SENDER", "Receiver": "GENERIC_PL_KSeF-FA_2p0p0"},
                    "HR": {"Sender": "END2END_HR_SENDER", "Receiver": "GENERIC_PEPPOL_UBL_HR_1p0p0", "AccountingCustomerPartyVAT": "HR65782857021"}
                  }
                }
                """);
    }

    private static void stubEnd2EndToken(VertexEInvoiceDocuments documents) throws IOException {
        when(documents.sandboxToken(argThat(config -> config != null && "end2end".equals(config.getTaxEinvClientId())
                && "end2end-fixture".equals(config.getTaxEinvClientSecret())))).thenReturn("sandbox-token");
    }

    private static void stubSalesToken(VertexEInvoiceDocuments documents) throws IOException {
        when(documents.sandboxToken(argThat(config -> config != null && "sales".equals(config.getTaxEinvClientId())
                && "sales-fixture".equals(config.getTaxEinvClientSecret())))).thenReturn("sales-sandbox-token");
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
