package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.availability.ProductStockService;
import com.salesmanager.core.business.services.order.ordertotal.OrderTotalService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonbasiccomponents_2.IDType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.ExtensionContentType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.UBLExtensionType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.commonextensioncomponents_2.UBLExtensionsType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.InvoiceType;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.oasis.names.specification.ubl.schema.xsd.invoice_2.ObjectFactory;
import com.salesmanager.core.business.services.tax.ecosio.vrbl.vertexinc.vrbl.extensioncomponent._1.InvoiceExtensionType;
import com.salesmanager.core.business.services.tax.taxamo.Invoice;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.business.services.tax.vertex.Product;
import com.salesmanager.core.business.services.tax.vertex.Quantity;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalcResp;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxItem;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.order.CheckoutInvoiceOutcome;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.OrderTotalVariation;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.w3c.dom.Element;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InvoiceXmlTest {
    @Test
    void sandboxPartiesDoNotEnableOrReplaceRegularInvoiceRoutes() {
        var settings = new org.json.JSONObject().put("Sender", "Shared").put("AccountingSupplierPartyVAT", "TEST");
        settings.put("LegacyInvoice", new org.json.JSONObject().put("AccountingSupplierPartyVAT", "Original"));
        assertEquals("Original", HardcodedValueFetcher.invoiceValue(settings, "AccountingSupplierPartyVAT", false));
        assertEquals("TEST", HardcodedValueFetcher.invoiceValue(settings, "AccountingSupplierPartyVAT", true));
        assertEquals("Shared", HardcodedValueFetcher.invoiceValue(settings, "Sender", false));
        settings.put("SandboxOnly", true);
        assertEquals("", HardcodedValueFetcher.invoiceValue(settings, "Sender", false));
        assertEquals("", HardcodedValueFetcher.invoiceValue(settings, "AccountingSupplierPartyVAT", false));
        assertEquals("Shared", HardcodedValueFetcher.invoiceValue(settings, "Sender", true));
    }

    @TempDir
    Path invoiceDirectory;

    @Test
    void marshalsInvoiceWithUblAndVrblPrefixes() throws Exception {
        InvoiceType invoice = new InvoiceType();
        IDType id = new IDType();
        id.setValue("INV-1");
        invoice.setID(id);

        InvoiceExtensionType vrbl = new InvoiceExtensionType();
        vrbl.setInvoiceSeries("WEB");
        ExtensionContentType content = new ExtensionContentType();
        content.setAny(vrbl);
        UBLExtensionType extension = new UBLExtensionType();
        extension.setExtensionContent(content);
        UBLExtensionsType extensions = new UBLExtensionsType();
        extensions.getUBLExtension().add(extension);
        invoice.setUBLExtensions(extensions);

        StringWriter output = new StringWriter();
        OrderServiceImpl.createInvoiceMarshaller().marshal(new ObjectFactory().createInvoice(invoice), output);
        String xml = output.toString();

        assertTrue(xml.contains("<ubl:Invoice "), xml);
        assertTrue(xml.contains("<cbc:ID>INV-1</cbc:ID>"), xml);
        assertTrue(xml.contains("<cec:ExtensionContent>"), xml);
        assertTrue(xml.contains("<vrbl:InvoiceExtension>"), xml);
        assertTrue(xml.contains("<vrbl:InvoiceSeries>WEB</vrbl:InvoiceSeries>"), xml);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL, false", "' N/A ', false", "FR12345678901, false", "NULL, true"}, nullValues = "NULL")
    void submitsFrenchInvoiceWithOptionalBuyerVatAndSupportingPdf(String buyerVat, boolean pdfForbidden) throws Exception {
        UUID documentId = UUID.fromString("e72fd21e-f6aa-11f1-aa1f-4da7d8a90bd4");
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> submission = new AtomicReference<>();
        AtomicReference<String> statusAuthorization = new AtomicReference<>();
        AtomicInteger authRequests = new AtomicInteger();
        AtomicInteger pdfRequests = new AtomicInteger();
        AtomicReference<String> pdfQuery = new AtomicReference<>();
        server.createContext("/taxamo-invoice.pdf", exchange -> {
            pdfQuery.set(exchange.getRequestURI().getRawQuery());
            if (pdfRequests.incrementAndGet() == 1 || pdfForbidden) {
                exchange.sendResponseHeaders(pdfForbidden ? 403 : 404, -1);
                exchange.close();
                return;
            }
            respond(exchange, "%PDF-1.4");
        });
        server.createContext("/auth", exchange -> {
            authRequests.incrementAndGet();
            respond(exchange, "{\"access_token\":\"test-token\",\"expires_in\":300}");
        });
        server.createContext("/invoices", exchange -> {
            submission.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, "{\"documentId\":\"" + documentId + "\"}");
        });
        server.createContext("/invoices/" + documentId, exchange -> {
            statusAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, "{\"documentId\":\"" + documentId + "\",\"status\":\"InProgress\"}");
        });
        server.start();
        try (var countryConfig = mockStatic(HardcodedValueFetcher.class, invocation -> switch (
                invocation.<String>getArgument(1)) {
            case "Sender" -> "LEGACY_PRIVATE_TEST_SENDER";
            case "AccountingCustomerPartyVAT" -> "FR_FALLBACK";
            case "DecimalScale", "DecimalScalePercent" -> "2";
            default -> "";
        })) {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            TaxConfiguration configuration = new TaxConfiguration();
            configuration.setTaxAuthURL(baseUrl + "/auth");
            configuration.setTaxEinvURL(baseUrl + "/invoices");
            configuration.setTaxEinvClientId("client");
            configuration.setTaxEinvClientSecret("secret");
            MerchantStore store = new MerchantStore();
            store.setStorename("Test Store");
            TaxServiceVtx taxService = mock(TaxServiceVtx.class);
            when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
            Invoice conversion = new Invoice();
            conversion.currency_code = "EUR";
            conversion.amount = BigDecimal.ONE;
            when(taxService.currencyConversion(store, "FR", null, BigDecimal.ONE)).thenReturn(conversion);

            OrderServiceImpl service = new OrderServiceImpl(mock(OrderRepository.class),
                    mock(OrderProductDownloadRepository.class));
            ReflectionTestUtils.setField(service, "taxService", taxService);
            VertexEInvoiceDocuments electronicInvoices = new VertexEInvoiceDocuments();
            ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);
            Order order = frenchOrder(store, buyerVat);
            store.setCountry(order.getBilling().getCountry());
            Customer customer = new Customer();
            customer.setBilling(order.getBilling());
            var french = new Language();
            french.setCode("fr");
            customer.setDefaultLanguage(french);
            var orderedProduct = new OrderProduct();
            orderedProduct.setSku("CB100");
            orderedProduct.setProductName("Sac de voyage");
            order.getOrderProducts().add(orderedProduct);
            var catalogProduct = new com.salesmanager.core.model.catalog.product.Product();
            var description = new ProductDescription();
            description.setLanguage(french);
            description.setDescription("<p>Coton &amp; cuir</p><p>Fabrication locale.</p>");
            catalogProduct.getDescriptions().add(description);
            var products = mock(ProductService.class);
            when(products.getByCode("CB100", store)).thenReturn(catalogProduct);
            ReflectionTestUtils.setField(service, "productService", products);

            VtxTaxCalc tax = new VtxTaxCalc();
            tax.data = new VtxTaxCalcResp();
            LineItem merchandise = line("CB100", new BigDecimal("10"), 3);
            merchandise.product.value = "CB100";
            VtxTaxItem vat = new VtxTaxItem();
            vat.nominalRate = 0.20;
            vat.taxable = 10;
            merchandise.setTaxes(new ArrayList<>(List.of(vat)));
            tax.data.getlineItems().add(merchandise);
            tax.data.getlineItems().add(line("SHIPPING", BigDecimal.ZERO, 1));

            assertEquals(documentId.toString(), service.createElectronicInvoice(order, customer, tax, store,
                    baseUrl + "/taxamo-invoice.pdf?access=test", invoiceDirectory));
            assertEquals(VertexEInvoiceDocuments.Status.IN_PROGRESS, electronicInvoices.status(configuration, documentId));
            assertEquals("Bearer test-token", statusAuthorization.get());
            assertEquals(1, authRequests.get());
            assertEquals(pdfForbidden ? 1 : 2, pdfRequests.get());
            assertEquals("access=test", pdfQuery.get());
            var invoice = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(invoiceDirectory.resolve("eInvXMLfile_6250_FR.xml").toFile());
            assertEquals("FR-B2C-000000-4tm", invoice.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            assertEquals(pdfForbidden ? 0 : 1, invoice.getElementsByTagNameNS("*", "Attachment").getLength());
            Element customerParty = (Element) invoice.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            var companyIds = customerParty.getElementsByTagNameNS("*", "CompanyID");
            String expectedVat = "FR12345678901".equals(buyerVat) ? buyerVat : "FR_FALLBACK";
            assertEquals(expectedVat, companyIds.item(0).getTextContent());
            assertEquals(expectedVat, companyIds.item(1).getTextContent());
            assertEquals("3.33", invoice.getElementsByTagNameNS("*", "PriceAmount").item(0).getTextContent());
            var invoiceLines = invoice.getElementsByTagNameNS("*", "InvoiceLine");
            assertEquals(2, invoiceLines.getLength());
            assertEquals(0, ((Element) invoiceLines.item(1)).getElementsByTagNameNS("*", "TaxTotal").getLength());
            assertNotNull(submission.get());
            assertTrue(submission.get().contains(expectedVat));
            String body = submission.get();
            String payload = body.substring(body.indexOf("\r\n\r\n") + 4, body.lastIndexOf("\r\n--"));
            var posted = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8)));
            var postedLines = posted.getElementsByTagNameNS("*", "InvoiceLine");
            var productLine = (Element) postedLines.item(0);
            var item = (Element) productLine.getElementsByTagNameNS("*", "Item").item(0);
            assertEquals("Sac de voyage", item.getElementsByTagNameNS("*", "Name").item(0).getTextContent());
            assertEquals("Coton & cuir Fabrication locale.", item.getElementsByTagNameNS("*", "Description").item(0).getTextContent());
            var sellerId = (Element) item.getElementsByTagNameNS("*", "SellersItemIdentification").item(0);
            assertEquals("CB100", sellerId.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            var quantity = (Element) productLine.getElementsByTagNameNS("*", "InvoicedQuantity").item(0);
            assertEquals("3.00", quantity.getTextContent());
            assertEquals("C62", quantity.getAttribute("unitCode"));
            assertEquals("10.00", productLine.getElementsByTagNameNS("*", "LineExtensionAmount").item(0).getTextContent());
            assertEquals("2.00", productLine.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
            assertEquals(0, ((Element) postedLines.item(1)).getElementsByTagNameNS("*", "SellersItemIdentification").getLength());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void generatesDomesticFranceB2bVrblAsALocalPreview() throws Exception {
        try (var countryConfig = mockStatic(HardcodedValueFetcher.class, invocation -> switch (
                invocation.<String>getArgument(1)) {
            case "DecimalScale", "DecimalScalePercent" -> "2";
            case "SenderEndpointID" -> "111111155";
            case "Sender" -> "VERTEX_PROD_SALES_COR_A_UNIT1";
            case "Receiver" -> "GENERIC_PEPPOL_UBL_FR_1p0p0";
            case "ReceiverEndpointID" -> "111111151";
            case "SenderEndpointIDSchemeID", "ReceiverEndpointIDSchemeID" -> "0225";
            case "PaymentMeansValue" -> "10";
            case "PaymentTermsCode" -> "VRBL:FR:TP01";
            case "PaymentTermsNote" -> "Due on Delivery";
            case "TaxCategoryId" -> "S";
            case "TaxSchemeID" -> "VAT";
            default -> "";
        })) {
            MerchantStore store = new MerchantStore();
            store.setCode("FR_TEST");
            store.setStorename("Test Seller");
            store.setVatNumber("FR58111111155");
            store.setStoreaddress("1 Rue Test");
            store.setStorecity("Paris");
            store.setStorepostalcode("75001");
            Order order = frenchOrder(store, "FR46 111 111 151");
            store.setCountry(order.getBilling().getCountry());
            order.getBilling().setCompany("Test Buyer");
            order.getBilling().setIsVatValid("true");
            order.getBilling().setAddress("2 Rue Test");
            order.getBilling().setCity("Lyon");
            order.getBilling().setPostalCode("69001");
            Customer customer = new Customer();
            customer.setBilling(order.getBilling());

            TaxConfiguration configuration = new TaxConfiguration();
            configuration.setFranceB2bPreview(true);
            configuration.setFranceB2bLatePaymentNote("TEST interest & fees");
            TaxServiceVtx taxService = mock(TaxServiceVtx.class);
            when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
            OrderServiceImpl service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
            VertexEInvoiceDocuments electronicInvoices = mock(VertexEInvoiceDocuments.class);
            ReflectionTestUtils.setField(service, "taxService", taxService);
            ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);

            VtxTaxCalc tax = new VtxTaxCalc();
            tax.data = new VtxTaxCalcResp();
            LineItem goods = line("TEST_GOODS", new BigDecimal("10"), 1);
            VtxTaxItem vat = new VtxTaxItem();
            vat.nominalRate = 0.055;
            vat.taxable = 10;
            vat.calculatedTax = 0.55;
            order.setTotal(new BigDecimal("10.55"));
            goods.setTaxes(new ArrayList<>(List.of(vat)));
            tax.data.getlineItems().add(goods);

            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            verifyNoInteractions(electronicInvoices);
            var invoice = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(invoiceDirectory.resolve("eInvXMLfile_FR-FR_TEST-6250_FR.xml").toFile());
            assertEquals("FR-B2B-000000-4tm", invoice.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", invoice.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("GENERIC_PPF_B2B_COMPLIANCE_FR_1p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertFranceGoods(invoice);
            assertEquals("TEST interest & fees", invoice.getElementsByTagNameNS("urn:vertexinc:vrbl:ExtensionComponent:1", "Note").item(1).getTextContent());
            assertEquals("5.50", invoice.getElementsByTagNameNS("*", "Percent").item(0).getTextContent());
            Element buyer = (Element) invoice.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            Element buyerEndpoint = (Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
            assertEquals("111111151", buyerEndpoint.getTextContent());
            assertEquals("0225", buyerEndpoint.getAttribute("schemeID"));
            assertEquals("FR46111111151", buyer.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals("Test Buyer", buyer.getElementsByTagNameNS("*", "RegistrationName").item(0).getTextContent());
            Element supplier = (Element) invoice.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            assertEquals("FR58111111155", supplier.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            Element supplierEndpoint = (Element) supplier.getElementsByTagNameNS("*", "EndpointID").item(0);
            assertEquals("111111155", supplierEndpoint.getTextContent());
            assertEquals("0225", supplierEndpoint.getAttribute("schemeID"));
            assertEquals("invoice@example.test", buyer.getElementsByTagNameNS("*", "ElectronicMail").item(0).getTextContent());
            assertEquals("10", invoice.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());

            configuration.setFranceB2bPreview(false);
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            configuration.setFranceB2bPreview(true);
            order.getBilling().setIsVatValid("false");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            verifyNoInteractions(electronicInvoices);
            order.getBilling().setIsVatValid("true");
            configuration.setFranceB2bPreview(false);
            assertSpecializedCheckoutSubmission(Route.FRANCE_CHECKOUT, service, taxService, configuration, order, customer, store, tax);
        }
    }

    private static void assertFranceGoods(org.w3c.dom.Document doc) {
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-FR-CIUS-1p0",
                doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("VRBL:FR:B1", doc.getElementsByTagNameNS("*", "InvoiceSubtypeCode").item(0).getTextContent());
        for (String field : List.of("ReceiverDetails", "SdIReceiverCode", "TransmissionFormatCode", "PaymentTermsCode", "TaxLevelCode")) {
            assertEquals(0, doc.getElementsByTagNameNS("*", field).getLength(), field);
        }
        var notes = doc.getElementsByTagNameNS("urn:vertexinc:vrbl:ExtensionComponent:1", "Note");
        for (var code : List.of("PMT", "PMD", "AAB")) {
            int count = 0;
            for (int i = 0; i < notes.getLength(); i++) {
                var note = (Element) notes.item(i);
                if (code.equals(note.getAttribute("code"))) {
                    assertFalse(note.getTextContent().isBlank());
                    count++;
                }
            }
            assertEquals(1, count, code);
        }
        var registrations = doc.getElementsByTagNameNS("*", "PartyLegalEntity");
        assertEquals(2, registrations.getLength());
        for (int i = 0; i < 2; i++) {
            var company = (Element) ((Element) registrations.item(i)).getElementsByTagNameNS("*", "CompanyID").item(0);
            assertEquals("0002", company.getAttribute("schemeID"));
            assertEquals(i == 0 ? "111111155" : "111111151", company.getTextContent());
        }
    }

    @Test
    void selectsTheDomesticCountryOnlyForVerifiedBusinessOrders() {
        MerchantStore store = new MerchantStore();
        Order order = frenchOrder(store, "FR37200000008");
        store.setCountry(order.getBilling().getCountry());
        order.getBilling().setCompany("Test Buyer");
        VtxTaxCalc tax = new VtxTaxCalc();
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));
        order.getBilling().setIsVatValid("false");
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));

        order.getBilling().setIsVatValid("true");
        assertEquals("FR", EInvoiceRouting.configuredCountry(order, store, tax));
        tax.physicalOriginCountry = "DE";
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));
        tax.physicalOriginCountry = "FR";
        tax.destinationCountry = "DE";
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));
        tax.destinationCountry = null;

        Country germany = new Country();
        germany.setIsoCode("DE");
        Delivery delivery = new Delivery();
        delivery.setCountry(germany);
        order.setDelivery(delivery);
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));
        order.getBilling().setCountry(germany);
        order.getBilling().setVatNumber("DE123456789");
        assertNull(EInvoiceRouting.configuredCountry(order, store, tax));
        store.setCountry(germany);
        tax.physicalOriginCountry = "DE";
        assertEquals("DE", EInvoiceRouting.configuredCountry(order, store, tax));
    }

    @ParameterizedTest
    @CsvSource({"BUSINESS, 1, true", "PUBLIC_AUTHORITY, 2, false"})
    void generatesBelgianPeppolDraftForDomesticOrders(InvoiceBuyerType type, long sampleNumber, boolean hasVat)
            throws Exception {
        boolean authority = type == InvoiceBuyerType.PUBLIC_AUTHORITY;
        String samplesDirectory = System.getProperty("belgium.invoice.samples");
        long orderId = samplesDirectory == null ? sampleNumber : System.currentTimeMillis() * 10 + sampleNumber;
        var store = new MerchantStore();
        store.setCode("BE_TEST");
        store.setStorename("Synthetic Belgian Supplier");
        store.setStoreaddress("1 Teststraat");
        store.setStorecity("Brussels");
        store.setStorepostalcode("1000");
        store.setStorephone("+32 2 555 01 00");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber("BE0999000129");
        var order = frenchOrder(store, hasVat ? "BE0999000228" : null);
        order.setId(orderId);
        order.setCustomerId(null);
        order.setCustomerEmailAddress("buyer@example.test");
        var buyer = order.getBilling();
        buyer.getCountry().setIsoCode("BE");
        store.setCountry(buyer.getCountry());
        buyer.setCompany(authority ? "Synthetic Belgian Public Authority" : "Synthetic Belgian Business");
        buyer.setAddress("2 Teststraat");
        buyer.setCity("Brussels");
        buyer.setPostalCode("1000");
        buyer.setBuyerType(type);
        buyer.setPeppolScheme(authority ? "0208" : "9925");
        buyer.setPeppolEndpoint(authority ? "0999000327" : "BE0999000228");
        var delivery = new Delivery();
        delivery.setCountry(buyer.getCountry());
        delivery.setAddress(buyer.getAddress());
        delivery.setCity(buyer.getCity());
        delivery.setPostalCode(buyer.getPostalCode());
        order.setDelivery(delivery);
        var customer = new Customer();
        customer.setBilling(buyer);

        var config = new TaxConfiguration();
        config.setBelgiumInvoicePreview(true);
        config.setBelgiumSellerPeppolScheme("0208");
        config.setBelgiumSellerPeppolEndpoint("0999000129");
        config.setBelgiumPayeeIban("BE03999000000126");
        var taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(config);
        var service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        var electronicInvoices = mock(VertexEInvoiceDocuments.class);
        ReflectionTestUtils.setField(service, "taxService", taxService);
        ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);

        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = "BE";
        tax.destinationCountry = "BE";
        tax.data = new VtxTaxCalcResp();
        var goods = line("Synthetic goods", new BigDecimal("50.00"), 1);
        var vat = new VtxTaxItem();
        vat.nominalRate = 0.21;
        vat.taxable = 50.00;
        goods.setTaxes(new ArrayList<>(List.of(vat)));
        tax.data.getlineItems().add(goods);

        Path path = invoiceDirectory.resolve("eInvXMLfile_BE-BE_TEST-" + orderId + "_BE.xml");
        buyer.setIsVatValid(null);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setIsVatValid(hasVat ? "true" : null);
        buyer.setBuyerReference(authority ? "BE-SYNTHETIC-PUBLIC-PO-" + orderId : "BE-BUYER-ACCOUNTS");
        tax.destinationCountry = "FR";
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        tax.destinationCountry = "BE";
        buyer.setBuyerType(null);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setBuyerType(type);
        String endpoint = buyer.getPeppolEndpoint();
        buyer.setPeppolEndpoint("VERTEX_TEST_ALIAS");
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setPeppolEndpoint(endpoint);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals(BelgiumInvoice.RECEIVER, doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("BE0999000129", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("EUR", doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS("*", "UUID").getLength());
        assertEquals(0, doc.getElementsByTagNameNS("*", "TransmissionFormatCode").getLength());
        assertEquals(0, doc.getElementsByTagNameNS("*", "SdIReceiverCode").getLength());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("60.50", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals(buyer.getBuyerReference(),
                doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
        var party = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
        var buyerEndpoint = (Element) party.getElementsByTagNameNS("*", "EndpointID").item(0);
        assertEquals(endpoint, buyerEndpoint.getTextContent());
        assertEquals(buyer.getPeppolScheme(), buyerEndpoint.getAttribute("schemeID"));
        assertEquals(hasVat ? 1 : 0, party.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        assertEquals("0", javax.xml.xpath.XPathFactory.newInstance().newXPath()
                .evaluate("count(//*[not(*) and not(normalize-space())])", doc));
        if (samplesDirectory != null) {
            Path samples = Files.createDirectories(Path.of(samplesDirectory));
            Files.copy(path, samples.resolve(authority ? "belgium-b2g-vrbl.xml" : "belgium-b2b-vrbl.xml"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        config.setBelgiumInvoicePreview(false);
        assertSpecializedCheckoutSubmission(authority ? Route.BELGIUM_B2G : Route.BELGIUM_B2B,
                service, taxService, config, order, customer, store, tax);
    }

    @ParameterizedTest
    @CsvSource({
            "AU, AUD, PUBLIC_AUTHORITY, 91888222000, , 0.10, 45.12, GENERIC_PEPPOL_UBL_AU_1p0p0, PO-42",
            "ES, EUR, PUBLIC_AUTHORITY, ESB12345678, ES9121000418450200051332, 0.21, 49.63, FACE-FACTURA-E, PO-42",
            "ES, EUR, BUSINESS, ESB12345678, ES9121000418450200051332, 0.21, 49.63, GENERIC_PEPPOL_UBL_ES_1p0p0, 765",
            "SI, EUR, PUBLIC_AUTHORITY, SI12345678, SI73263000012039086, 0.22, 50.04, GENERIC_PEPPOL_UBL_SI_1p0p0, PO-42",
            "DK, DKK, PUBLIC_AUTHORITY, DK30698894, DK5000400440116243, 0.25, 51.28, GENERIC_PEPPOL_UBL_DK_1p0p0, PO-42",
            "DK, DKK, BUSINESS, DK30698894, DK5000400440116243, 0.25, 51.28, GENERIC_DK_OIOUBL_2p0, 765",
            "EE, EUR, PUBLIC_AUTHORITY, EE102349693, EE382200221020145685, 0.24, 50.86, GENERIC_PEPPOL_UBL_EE_1p0p0, PO-42",
            "FI, EUR, PUBLIC_AUTHORITY, FI23292720, FI2112345600000785, 0.255, 51.48, GENERIC_PEPPOL_UBL_FI_1p0p0, PO-42",
            "FR, EUR, PUBLIC_AUTHORITY, FR58111111155, FR1420041010050500013M02606, 0.20, 49.22, GENERIC_PPF_B2G_COMPLIANCE_FR_1p0, PO-42",
            "HR, EUR, PUBLIC_AUTHORITY, HR32586971314, HR1210010051863000160, 0.25, 51.28, GENERIC_PEPPOL_UBL_HR_1p0p0, PO-42",
            "IS, ISK, BUSINESS, IS123456, IS140159260076545510730339, 0.24, 50.86, GENERIC_PEPPOL_UBL_IS_1p0, 765",
            "IS, ISK, PUBLIC_AUTHORITY, IS123456, IS140159260076545510730339, 0.24, 50.86, GENERIC_PEPPOL_UBL_IS_1p0, PO-42",
            "JP, JPY, BUSINESS, T1234567890005, '', 0.08, 43.00, GENERIC_PEPPOL_UBL_JP_1p0p0, 765",
            "JP, JPY, PUBLIC_AUTHORITY, T1234567890005, '', 0.10, 44.00, GENERIC_PEPPOL_UBL_JP_1p0p0, PO-42",
            "LV, EUR, PUBLIC_AUTHORITY, LV00000000000, LV80BANK0000435195001, 0.21, 49.63, GENERIC_PEPPOL_UBL_LV_1p0p0, PO-42",
            "LU, EUR, PUBLIC_AUTHORITY, LU87654321, LU280019400644750000, 0.17, 47.99, GENERIC_PEPPOL_UBL_LU_1p0, PO-42",
            "LT, EUR, PUBLIC_AUTHORITY, LT123456789, LT437044060012345678, 0.21, 49.63, GENERIC_PEPPOL_UBL_LT_1p0p0, PO-42",
            "NO, NOK, PUBLIC_AUTHORITY, NO974760673MVA, NO9386011117947, 0.25, 51.28, GENERIC_PEPPOL_UBL_NO_1p0p0, PO-42",
            "GB, GBP, PUBLIC_AUTHORITY, GB123456789, GB29NWBK60161331926819, 0.20, 49.22, GENERIC_PEPPOL_UBL_GB_1p0p0, PO-42",
            "IE, EUR, PUBLIC_AUTHORITY, IE1234567T, IE29AIBK93115212345678, 0.23, 50.45, GENERIC_PEPPOL_UBL_IE_1p0, PO-42",
            "AE, AED, BUSINESS, 123456789012003, AE070331234567890123456, 0.05, 231.00, GENERIC_PEPPOL_AE_1p0, 765",
            "AE, AED, PUBLIC_AUTHORITY, 123456789012003, AE070331234567890123456, 0.05, 212.10, GENERIC_PEPPOL_AE_1p0, PO-42"})
    void generatesPeppolDraftsFromCheckoutLines(String code, String currencyCode, InvoiceBuyerType buyerType,
            String sellerVat, String iban, double rate, String total, String receiver, String reference) throws Exception {
        var country = new Country();
        country.setIsoCode(code);
        var store = new MerchantStore();
        store.setCountry(country);
        store.setCode("TEST");
        store.setStorename("Test Seller");
        store.setStoreaddress("1 Test Street");
        store.setStorecity("Test City");
        store.setStorepostalcode("1000");
        store.setStorephone("+123456789");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber(sellerVat);
        if ("AE".equals(code)) store.setStorestateprovince("Dubai");
        var buyer = new Billing();
        buyer.setCountry(country);
        buyer.setCompany("Test Buyer");
        buyer.setAddress("2 Test Street");
        buyer.setCity("Test City");
        buyer.setPostalCode("1001");
        buyer.setBuyerType(buyerType);
        if ("AE".equals(code)) buyer.setState("Abu Dhabi");
        String scheme = switch (code) {
            case "FR" -> "0225";
            case "IS" -> "0196";
            case "JP" -> "0188";
            case "AU" -> "0151";
            case "NO" -> "0192";
            case "AE" -> "0235";
            default -> "0088";
        };
        buyer.setPeppolScheme(scheme);
        buyer.setPeppolEndpoint(switch (code) {
            case "FR" -> "111111151_11111115100010";
            case "AU" -> "47555222000";
            case "IS" -> "5002012699";
            case "JP" -> "1234567890124";
            case "NO" -> "974760673";
            case "AE" -> "1234567890";
            default -> "1234567890128";
        });
        if (buyerType == InvoiceBuyerType.BUSINESS) {
            buyer.setVatNumber(switch (code) {
                case "AE" -> "100000000000003";
                case "DK" -> "DK10000011";
                case "IS" -> "IS654321";
                case "JP" -> null;
                default -> "ESA12345678";
            });
            buyer.setIsVatValid(List.of("AE", "JP").contains(code) ? null : "true");
        } else {
            buyer.setBuyerReference(reference);
            if ("ES".equals(code)) {
                buyer.setVatNumber("ESA28198752");
                buyer.setPeppolScheme(null);
                buyer.setPeppolEndpoint(null);
            }
        }
        var currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance(currencyCode));
        var order = new Order();
        order.setId(765L);
        order.setMerchant(store);
        order.setCurrency(currency);
        order.setBilling(buyer);
        order.setDatePurchased(new Date());
        order.setTotal(new BigDecimal(total));
        var orderedProduct = new OrderProduct();
        boolean uae = "AE".equals(code);
        orderedProduct.setSku(uae ? "UAE_NK035" : "BAG");
        orderedProduct.setProductName(uae ? "Chic vintage DeVille" : "Travel bag");
        orderedProduct.setOneTimeCharge(new BigDecimal(uae ? "60.00" : "JP".equals(code) ? "12.00" : "12.34"));
        orderedProduct.setProductQuantity(uae ? (buyerType == InvoiceBuyerType.BUSINESS ? 1 : 2) : 3);
        order.getOrderProducts().add(orderedProduct);

        var language = new Language();
        language.setCode("en");
        var customer = new Customer();
        customer.setBilling(buyer);
        customer.setDefaultLanguage(language);
        var merchandise = new com.salesmanager.core.model.catalog.product.Product();
        var description = new ProductDescription();
        description.setLanguage(language);
        description.setDescription("<p>Canvas &amp; leather</p>");
        merchandise.getDescriptions().add(description);
        var products = mock(ProductService.class);
        when(products.getByCode(orderedProduct.getSku(), store)).thenReturn(merchandise);

        var goods = line("Bags", orderedProduct.getOneTimeCharge()
                .multiply(BigDecimal.valueOf(orderedProduct.getProductQuantity())), orderedProduct.getProductQuantity());
        goods.product.value = orderedProduct.getSku();
        var shipping = line("SHIPPING", new BigDecimal("4.00"), 1);
        var committedLines = new ArrayList<>(List.of(goods));
        var cartItems = new ArrayList<ShoppingCartItem>();
        var cartItem = new ShoppingCartItem();
        cartItem.setProductId(uae ? 1001L : 1L);
        cartItem.setQuantity(orderedProduct.getProductQuantity());
        cartItems.add(cartItem);
        if (uae) {
            var laptopBag = new OrderProduct();
            laptopBag.setSku("UAE_NK124");
            laptopBag.setProductName("Vintage laptop bag");
            laptopBag.setOneTimeCharge(new BigDecimal("78.00"));
            laptopBag.setProductQuantity(buyerType == InvoiceBuyerType.BUSINESS ? 2 : 1);
            order.getOrderProducts().add(laptopBag);

            var laptopBagTax = line("Bags", laptopBag.getOneTimeCharge()
                    .multiply(BigDecimal.valueOf(laptopBag.getProductQuantity())), laptopBag.getProductQuantity());
            laptopBagTax.product.value = laptopBag.getSku();
            committedLines.add(laptopBagTax);

            var laptopBagCartItem = new ShoppingCartItem();
            laptopBagCartItem.setProductId(1002L);
            laptopBagCartItem.setQuantity(laptopBag.getProductQuantity());
            cartItems.add(laptopBagCartItem);
        }
        committedLines.add(shipping);
        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = code;
        tax.destinationCountry = code;
        tax.data = new VtxTaxCalcResp();
        for (var line : committedLines) {
            var vat = new VtxTaxItem();
            vat.nominalRate = rate;
            vat.taxable = line.extendedPrice.doubleValue();
            vat.calculatedTax = line.extendedPrice.multiply(BigDecimal.valueOf(rate))
                    .setScale("JP".equals(code) ? 0 : 2, java.math.RoundingMode.HALF_UP).doubleValue();
            line.setTaxes(new ArrayList<>(List.of(vat)));
            tax.data.getlineItems().add(line);
        }
        var config = new TaxConfiguration();
        config.setPeppolCheckoutPreview(true);
        config.setPeppolCheckoutSender("FR".equals(code) ? "VERTEX_PROD_SALES_COR_A_UNIT1" : "test-sender");
        config.setPeppolCheckoutSellerScheme(scheme);
        config.setPeppolCheckoutSellerEndpoint(switch (code) {
            case "FR" -> "111111155";
            case "AU" -> sellerVat;
            case "IS" -> "4501692349";
            case "JP" -> "1234567890005";
            case "NO" -> "974760673";
            case "AE" -> "1000000000";
            default -> "1234567890135";
        });
        if ("FR".equals(code)) config.setFranceB2gPayeeBic("PSSTFRPP");
        config.setPeppolCheckoutPayeeIban(iban);
        var taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(config);
        var service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        var electronicInvoices = mock(VertexEInvoiceDocuments.class);
        ReflectionTestUtils.setField(service, "taxService", taxService);
        ReflectionTestUtils.setField(service, "productService", products);
        ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);

        var path = invoiceDirectory.resolve("eInvXMLfile_" + code + "-TEST-765_" + code + ".xml");
        if (uae) {
            order.setPaymentType(buyerType == InvoiceBuyerType.BUSINESS ? PaymentType.CREDITCARD : PaymentType.DIRECTBANK);
            store.setStorepostalcode(null);
            buyer.setPostalCode("");
            config.setUaeSellerTradeLicense("TL-123");
            config.setUaeSellerLicensingAuthority("Test Licensing Authority");
            var codes = new java.util.HashMap<String, InvoiceClassificationRule.Value>();
            for (var product : order.getOrderProducts())
                codes.put(product.getSku(), new InvoiceClassificationRule.Value("420221", "C62"));
            order.setInvoiceLineCodes(new InvoiceLineCodes(InvoiceClassificationRule.AE, codes).snapshot());
        }
        buyer.setBuyerType("JP".equals(code) || uae ? null
                : buyerType == InvoiceBuyerType.BUSINESS ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setBuyerType(buyerType);
        if ("AU".equals(code)) {
            assertEquals(new CheckoutInvoiceOptions(false, true), CheckoutInvoiceOptions.forSeller(code, config));
            buyer.setBuyerReference(null);
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            buyer.setBuyerReference(reference);
            buyer.setPeppolEndpoint("47555222001");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            buyer.setPeppolEndpoint("47555222000");
            buyer.setVatNumber("47555222001");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            buyer.setVatNumber(null);
            assertFalse(Files.exists(path));
        }
        if ("IS".equals(code)) {
            assertEquals(new CheckoutInvoiceOptions(true, true), CheckoutInvoiceOptions.forSeller(code, config));
            buyer.setPostalCode(" ");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            buyer.setPostalCode("1001");
            buyer.setPeppolScheme("0188");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            buyer.setPeppolScheme("0196");
            buyer.setVatNumber("IS654321");
            buyer.setIsVatValid("true");
        }
        if ("IE".equals(code)) {
            assertEquals(new CheckoutInvoiceOptions(false, true), CheckoutInvoiceOptions.forSeller(code, config));
            buyer.setBuyerReference(" ");
            service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
            assertFalse(Files.exists(path));
            buyer.setBuyerReference(reference);
            buyer.setPeppolEndpoint("1234567890129");
            service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
            assertFalse(Files.exists(path));
            buyer.setPeppolEndpoint("1234567890128");
            buyer.setVatNumber("IE1234568W");
        }
        goods.product.value = "UNORDERED";
        assertThrows(IllegalStateException.class,
                () -> service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
        goods.product.value = orderedProduct.getSku();
        goods.quantity.value = orderedProduct.getProductQuantity() + 1;
        assertThrows(IllegalStateException.class,
                () -> service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
        goods.quantity.value = orderedProduct.getProductQuantity();
        goods.extendedPrice = goods.extendedPrice.add(BigDecimal.ONE);
        shipping.extendedPrice = shipping.extendedPrice.subtract(BigDecimal.ONE);
        assertThrows(IllegalStateException.class,
                () -> service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
        goods.extendedPrice = goods.extendedPrice.subtract(BigDecimal.ONE);
        shipping.extendedPrice = shipping.extendedPrice.add(BigDecimal.ONE);
        assertFalse(Files.exists(path));

        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);
        assertTrue(order.getOrderHistory().stream().anyMatch(entry -> CheckoutInvoiceOutcome.DRAFT_SAVED.name().equals(entry.getEinvoiceEvent())));

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals(receiver, doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals(code + (buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY ? "-B2G-" : "-B2B-") + "000000-0l9",
                doc.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
        assertEquals(reference, doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
        if ("AU".equals(code)) {
            assertEquals("urn:vertexinc:billing:1#Invoice#VRBL-Invoice-AU-1p0", doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
            assertEquals("urn:vertexinc:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            var parties = doc.getElementsByTagNameNS("*", "PartyLegalEntity");
            assertEquals(2, parties.getLength());
            for (int index = 0; index < parties.getLength(); index++) {
                var legal = (Element) parties.item(index);
                var abn = (Element) legal.getElementsByTagNameNS("*", "CompanyID").item(0);
                var endpoint = (Element) doc.getElementsByTagNameNS("*", "EndpointID").item(index);
                assertEquals("0151", abn.getAttribute("schemeID"));
                assertEquals("0151", endpoint.getAttribute("schemeID"));
                assertEquals(index == 0 ? sellerVat : "47555222000", abn.getTextContent());
                assertEquals(abn.getTextContent(), endpoint.getTextContent());
            }
            for (String field : List.of("ReceiverDetails", "PaymentMeans", "OrderReference", "ItemPriceExtension")) {
                assertEquals(0, doc.getElementsByTagNameNS("*", field).getLength(), field);
            }
            var schemes = doc.getElementsByTagNameNS("*", "TaxScheme");
            for (int index = 0; index < schemes.getLength(); index++) {
                assertEquals("GST", schemes.item(index).getTextContent().strip());
            }
        }
        if ("JP".equals(code)) {
            assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-JP-1p0",
                    doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
            assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertEquals("1234567890005", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("T1234567890005", doc.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals(1, doc.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
            assertEquals(doc.getElementsByTagNameNS("*", "IssueDate").item(0).getTextContent(),
                    doc.getElementsByTagNameNS("*", "StartDate").item(0).getTextContent());
            var endpoints = doc.getElementsByTagNameNS("*", "EndpointID");
            assertEquals(2, endpoints.getLength());
            for (int i = 0; i < endpoints.getLength(); i++) {
                assertEquals("0188", ((Element) endpoints.item(i)).getAttribute("schemeID"));
            }
            assertEquals(rate == 0.08 ? "3" : "4", doc.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
            var category = (Element) doc.getElementsByTagNameNS("*", "ClassifiedTaxCategory").item(0);
            assertEquals(rate == 0.08 ? "AA" : "S", category.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            for (String field : List.of("SdIReceiverCode", "TransmissionFormatCode", "ReceiverDetails", "PaymentMeans")) {
                assertEquals(0, doc.getElementsByTagNameNS("*", field).getLength(), field);
            }
        }
        if ("IE".equals(code)) assertIrelandInvoice(doc);
        if ("FR".equals(code)) {
            assertFranceGoods(doc);
            assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("111111155", doc.getElementsByTagNameNS("*", "EndpointID").item(0).getTextContent());
            assertEquals("111111151_11111115100010", doc.getElementsByTagNameNS("*", "EndpointID").item(1).getTextContent());
            assertEquals("58", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            var bank = (Element) doc.getElementsByTagNameNS("*", "FinancialInstitutionBranch").item(0);
            assertEquals("PSSTFRPP", bank.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            var po = (Element) doc.getElementsByTagNameNS("*", "OrderReference").item(0);
            assertEquals(reference, po.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            var parties = doc.getElementsByTagNameNS("*", "PartyIdentification");
            assertEquals(2, parties.getLength());
            for (int i = 0; i < 2; i++) {
                var id = (Element) ((Element) parties.item(i)).getElementsByTagNameNS("*", "ID").item(0);
                assertEquals("0009", id.getAttribute("schemeID"));
                assertEquals(i == 0 ? "11111115500011" : "11111115100010", id.getTextContent());
            }
        }
        if ("ES".equals(code)) {
            boolean government = buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY;
            assertEquals(government ? 0 : 2, doc.getElementsByTagNameNS("*", "EndpointID").getLength());
            assertEquals(government ? "VRBL:ES-B2G:04" : "58", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            var quantity = (Element) doc.getElementsByTagNameNS("*", "InvoicedQuantity").item(0);
            assertEquals(government ? "VRBL:ES-B2G:01" : "C62", quantity.getAttribute("unitCode"));
            if (government) {
                assertEquals("es", doc.getElementsByTagNameNS("*", "LanguageID").item(0).getTextContent());
                var category = (Element) doc.getElementsByTagNameNS("*", "TaxCategory").item(0);
                var schemeElement = (Element) category.getElementsByTagNameNS("*", "TaxScheme").item(0);
                assertEquals("VRBL:ES-B2G:01", schemeElement.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            }
        }
        if ("IS".equals(code)) {
            assertEquals("IS123456", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertEquals("31", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            var buyerParty = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            var buyerTaxes = buyerParty.getElementsByTagNameNS("*", "PartyTaxScheme");
            assertEquals(1, buyerTaxes.getLength());
            assertEquals("IS654321", ((Element) buyerTaxes.item(0)).getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            for (String field : List.of("ReceiverDetails", "SdIReceiverCode", "TransmissionFormatCode")) {
                assertEquals(0, doc.getElementsByTagNameNS("*", field).getLength(), field);
            }
            var parties = doc.getElementsByTagNameNS("*", "PartyLegalEntity");
            for (int i = 0; i < 2; i++) {
                var id = (Element) ((Element) parties.item(i)).getElementsByTagNameNS("*", "CompanyID").item(0);
                assertEquals("0196", id.getAttribute("schemeID"));
                assertEquals(i == 0 ? "4501692349" : "5002012699", id.getTextContent());
                var endpoint = (Element) doc.getElementsByTagNameNS("*", "EndpointID").item(i);
                assertEquals("0196", endpoint.getAttribute("schemeID"));
                assertEquals(id.getTextContent(), endpoint.getTextContent());
            }
        }
        if ("IS".equals(code) || "LU".equals(code)) {
            assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-" + code + "-PeppolBIS-3p0",
                    doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        }
        if (uae) {
            assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-AE-1p0",
                    doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
            assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertEquals("true", doc.getElementsByTagNameNS("*", "SupplyThroughEcommerceIndicator").item(0).getTextContent());
            var gross = doc.getElementsByTagNameNS("*", "TaxInclusiveLineExtensionAmount");
            assertTrue(gross.getLength() > 0);
            assertEquals(buyerType == InvoiceBuyerType.BUSINESS ? "63.00" : "126.00", gross.item(0).getTextContent());
            assertEquals("AED", ((Element) gross.item(0)).getAttribute("currencyID"));
            boolean bankTransfer = buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY;
            assertEquals(bankTransfer ? "30" : "54", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            assertEquals(bankTransfer ? 1 : 0, doc.getElementsByTagNameNS("*", "PayeeFinancialAccount").getLength());
            var legal = (Element) doc.getElementsByTagNameNS("*", "PartyLegalEntity").item(0);
            var licence = (Element) legal.getElementsByTagNameNS("*", "CompanyID").item(0);
            assertEquals("TL-123", licence.getTextContent());
            assertEquals("TL", licence.getAttribute("schemeAgencyID"));
            assertEquals("Test Licensing Authority", licence.getAttribute("schemeAgencyName"));
            var classifications = doc.getElementsByTagNameNS("*", "ItemClassificationCode");
            assertEquals(order.getOrderProducts().size(), classifications.getLength());
            assertEquals("HS", ((Element) classifications.item(0)).getAttribute("listID"));
            assertEquals("G", doc.getElementsByTagNameNS("*", "CommodityCode").item(0).getTextContent());
        }
        assertEquals(currencyCode, doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals(total, doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        if ("DK".equals(code)) {
            boolean business = buyerType == InvoiceBuyerType.BUSINESS;
            for (String id : List.of("CustomizationID", "ProfileID")) {
                assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", id).item(0).getTextContent());
            }
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertEquals(sellerVat, doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals(0, doc.getElementsByTagNameNS("*", "TransmissionFormatCode").getLength());
            assertEquals(0, doc.getElementsByTagNameNS("*", "SdIReceiverCode").getLength());
            assertEquals(0, doc.getElementsByTagNameNS("*", "ReceiverDetails").getLength());
            assertEquals(business ? 1 : 0, doc.getElementsByTagNameNS("*", "PaymentChannelCode").getLength());
            if (business) {
                assertEquals("DK:BANK", doc.getElementsByTagNameNS("*", "PaymentChannelCode").item(0).getTextContent());
                var buyerLegalEntity = (Element) doc.getElementsByTagNameNS("*", "PartyLegalEntity").item(1);
                assertEquals("DK10000011", buyerLegalEntity.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
                var buyerContact = (Element) doc.getElementsByTagNameNS("*", "Contact").item(1);
                assertEquals("-", buyerContact.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            }
            var supplier = (Element) doc.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            var legalEntity = (Element) supplier.getElementsByTagNameNS("*", "PartyLegalEntity").item(0);
            var registration = (Element) legalEntity.getElementsByTagNameNS("*", "CompanyID").item(0);
            assertEquals("0184", registration.getAttribute("schemeID"));
            assertEquals(sellerVat, registration.getTextContent());
            assertEquals("42", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            var account = (Element) doc.getElementsByTagNameNS("*", "PayeeFinancialAccount").item(0);
            assertEquals("0440116243", account.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
            var branch = (Element) account.getElementsByTagNameNS("*", "FinancialInstitutionBranch").item(0);
            assertEquals("0040", branch.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
        }
        if ("AE".equals(code)) {
            assertEquals("0235:1234567890", doc.getElementsByTagNameNS("*", "ReceiverDetails").item(0).getTextContent());
            assertEquals("DXB", doc.getElementsByTagNameNS("*", "CountrySubentity").item(0).getTextContent());
            assertEquals("AUH", doc.getElementsByTagNameNS("*", "CountrySubentity").item(1).getTextContent());
            assertEquals(0, doc.getElementsByTagNameNS("*", "PostalZone").getLength());
            var legalEntities = doc.getElementsByTagNameNS("*", "PartyLegalEntity");
            assertEquals(0, ((Element) legalEntities.item(1)).getElementsByTagNameNS("*", "CompanyID").getLength());
            var prices = doc.getElementsByTagNameNS("*", "Price");
            assertEquals(3, prices.getLength());
            for (int i = 0; i < prices.getLength(); i++) {
                var price = (Element) prices.item(i);
                var base = (Element) price.getElementsByTagNameNS("*", "BaseQuantity").item(0);
                var gross = (Element) price.getElementsByTagNameNS("*", "BaseAmount").item(0);
                assertEquals("1", base.getTextContent());
                assertEquals("C62", base.getAttribute("unitCode"));
                assertEquals("AED", gross.getAttribute("currencyID"));
                assertEquals(price.getElementsByTagNameNS("*", "PriceAmount").item(0).getTextContent(), gross.getTextContent());
                assertEquals("0", price.getElementsByTagNameNS("*", "Amount").item(0).getTextContent());
            }
        }
        var lines = doc.getElementsByTagNameNS("*", "InvoiceLine");
        assertEquals(committedLines.size(), lines.getLength());
        var product = (Element) lines.item(0);
        assertCheckoutProductLine(product, orderedProduct, goods, !List.of("AU", "JP").contains(code));
        assertEquals("Canvas & leather", product.getElementsByTagNameNS("*", "Description").item(0).getTextContent());
        if (uae) {
            var laptopBag = order.getOrderProducts().stream().filter(item -> "UAE_NK124".equals(item.getSku())).findFirst().orElseThrow();
            assertCheckoutProductLine((Element) lines.item(1), laptopBag, committedLines.get(1));
        }
        var shippingLine = (Element) lines.item(lines.getLength() - 1);
        assertEquals("4.00", shippingLine.getElementsByTagNameNS("*", "LineExtensionAmount").item(0).getTextContent());
        if ("AU".equals(code)) {
            assertEquals(0, shippingLine.getElementsByTagNameNS("*", "TaxAmount").getLength());
            assertEquals("4.10", doc.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
        } else if ("JP".equals(code)) {
            assertEquals(0, shippingLine.getElementsByTagNameNS("*", "TaxAmount").getLength());
        } else {
            assertEquals(BigDecimal.valueOf(shipping.getTaxes().getFirst().getTaxAmount()).setScale(2).toPlainString(),
                    shippingLine.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
        }

        var countryProfile = PeppolCheckoutInvoice.Country.forCode(code);
        when(taxService.checkoutInvoiceSeller(store)).thenReturn(store);
        ReflectionTestUtils.setField(service, "invoiceCodes", new InvoiceClassificationCatalog());
        if (!countryProfile.canSubmit()) {
            assertNull(order.getEInvoiceId());
            return;
        }
        config.setPeppolCheckoutPreview(false);
        config.setPeppolCheckoutSandbox(true);
        var checkout = spy(service);
        customer.setId(123L);
        for (var item : cartItems) {
            when(products.getById(item.getProductId())).thenReturn(merchandise);
        }
        var summary = new OrderTotalSummary();
        when(taxService.commitTax(order, customer, store, summary)).thenReturn(tax);
        doReturn("https://example.test/invoice.pdf").when(checkout)
                .createInvoice(order, customer, tax.data.getlineItems(), store, null);
        var sandbox = mock(VertexFranceSandbox.class);
        var messageId = UUID.randomUUID();
        var route = switch (code) {
            case "ES" -> buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? SandboxInvoiceReference.Route.SPAIN_B2G : SandboxInvoiceReference.Route.SPAIN_B2B;
            case "AE" -> buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? SandboxInvoiceReference.Route.UAE_B2G : SandboxInvoiceReference.Route.UAE_B2B;
            case "DK" -> buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? SandboxInvoiceReference.Route.DENMARK_B2G : SandboxInvoiceReference.Route.DENMARK_B2B;
            case "IS" -> buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? Route.ICELAND_B2G : Route.ICELAND_B2B;
            case "JP" -> buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY ? Route.JAPAN_B2G : Route.JAPAN_B2B;
            default -> countryProfile.sandboxRoute;
        };
        var sandboxReference = new SandboxInvoiceReference(route, messageId);
        if (route.profileReceiverRequired()) {
            when(sandbox.checkoutReceiver(route, config)).thenReturn("REGISTERED_TEST_RECEIVER");
        }
        when(sandbox.submitPeppolCheckout(eq(route), any(byte[].class), eq(config), eq(store.getId()))).thenAnswer(call -> {
            byte[] submitted = call.getArgument(1);
            if (route.profileReceiverRequired()) {
                var invoice = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                        .parse(new java.io.ByteArrayInputStream(submitted));
                assertEquals("REGISTERED_TEST_RECEIVER", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
                if ("IE".equals(code)) assertIrelandInvoice(invoice);
                assertEquals(total, invoice.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
                var submittedLines = invoice.getElementsByTagNameNS("*", "InvoiceLine");
                assertCheckoutProductLine((Element) submittedLines.item(0), orderedProduct, goods);
                if (uae) {
                    var laptopBag = order.getOrderProducts().stream().filter(item -> "UAE_NK124".equals(item.getSku())).findFirst().orElseThrow();
                    assertCheckoutProductLine((Element) submittedLines.item(1), laptopBag, committedLines.get(1));
                }
            } else {
                assertArrayEquals(Files.readAllBytes(path), submitted);
            }
            return new VertexFranceSandbox.Submission(messageId, "Vertex TEST trace");
        });
        merchandise.setMerchantStore(store);
        configureCheckoutPayment(checkout);
        ReflectionTestUtils.setField(checkout, "franceSandbox", sandbox);

        tax.destinationCountry = "FR".equals(code) ? "BE" : "FR";
        checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
        assertNull(order.getEInvoiceId());
        verifyNoInteractions(sandbox);

        tax.destinationCountry = code;
        if ("IE".equals(code) || "AU".equals(code)) {
            buyer.setBuyerType(InvoiceBuyerType.BUSINESS);
            buyer.setIsVatValid("true");
            if ("AU".equals(code)) buyer.setVatNumber("47555222000");
            config.setPeppolCheckoutSandbox(false);
            assertNull(checkout.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
            assertNull(order.getEInvoiceId());
            verifyNoInteractions(sandbox, electronicInvoices);
            config.setPeppolCheckoutSandbox(true);
            checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
            assertNull(order.getEInvoiceId());
            verifyNoInteractions(sandbox, electronicInvoices);
            buyer.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        }
        checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
        assertEquals(sandboxReference, SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("Vertex TEST trace", order.getEInvoiceRestCall());
        assertTrue(order.getOrderHistory().stream().anyMatch(entry -> entry.getComments() != null
                && entry.getComments().contains(messageId.toString())));
        verify(sandbox).submitPeppolCheckout(eq(route), any(byte[].class), eq(config), eq(store.getId()));
        if (route.profileReceiverRequired()) verify(sandbox).checkoutReceiver(route, config);

        checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
        verifyNoMoreInteractions(sandbox);
        verifyNoInteractions(electronicInvoices);

        if ("FI".equals(code)) {
            order.setEInvoiceId(null);
            order.setEInvoiceRestCall(null);
            order.getOrderHistory().clear();
            store.setId(Integer.MAX_VALUE);
            config.setPeppolCheckoutPreview(true);
            org.mockito.Mockito.doThrow(new java.io.IOException("Test submission unavailable"))
                    .when(sandbox).submitPeppolCheckout(eq(route), any(byte[].class), eq(config), eq(store.getId()));
            try {
                checkout.processOrder(order, customer, cartItems, summary, new Payment(), store);
                assertNull(order.getEInvoiceId());
                assertArrayEquals(Files.readAllBytes(path), Files.readAllBytes(CheckoutVrblDraft.find(order)));
                assertTrue(order.getOrderHistory().stream().anyMatch(entry -> CheckoutInvoiceOutcome.DRAFT_SAVED.name().equals(entry.getEinvoiceEvent())));
                assertTrue(order.getOrderHistory().stream().anyMatch(entry -> CheckoutInvoiceOutcome.SUBMISSION_FAILED.name().equals(entry.getEinvoiceEvent())));
            } finally {
                Files.deleteIfExists(Path.of("checkout-vrbl", Integer.toString(Integer.MAX_VALUE), order.getId() + ".xml"));
            }
        }
        config.setPeppolCheckoutPreview(false);
        assertDefaultCartSubmission(route, checkout, taxService, config, order, customer, store, tax, cartItems, merchandise);
    }

    @ParameterizedTest
    @CsvSource({
            "BUSINESS, 6251, GENERIC_PEPPOL_UBL_DE, 9930, VERTEX_PROD_END2END_COR_A_UNIT1, '', true",
            "PUBLIC_AUTHORITY, 6252, GENERIC_PEPPOL_UBL_DE_XRECHNUNG_3p0p1, 0204, 99-112345-73, 99-112345-73, false",
            "PUBLIC_AUTHORITY, 6253, GENERIC_PEPPOL_UBL_DE_XRECHNUNG_3p0p1, 9930, VERTEX_PROD_SALES_COR_A_UNIT1, 99000000-18188-18, false",
            "PUBLIC_AUTHORITY, 6254, GENERIC_PEPPOL_UBL_DE_XRECHNUNG_3p0p1, 0204, 99-112345-73, 99-112345-73, true"})
    void generatesGermanPeppolDraftForEachBuyerType(InvoiceBuyerType buyerType, long orderId,
            String receiver, String scheme, String endpoint, String leitwegId, boolean hasVat) throws Exception {
        boolean authority = buyerType == InvoiceBuyerType.PUBLIC_AUTHORITY;
        String samplesDirectory = System.getProperty("germany.invoice.samples");
        if (samplesDirectory != null) {
            orderId += System.currentTimeMillis() * 10;
        }
        MerchantStore store = new MerchantStore();
        store.setCode("DE_TEST");
        store.setStorename("Synthetic German Supplier");
        store.setStoreaddress("1 Musterweg");
        store.setStorecity("Berlin");
        store.setStorepostalcode("10115");
        store.setStorephone("+49 30 5550100");
        store.setStoreEmailAddress("seller@example.test");

        Order order = frenchOrder(store, hasVat ? "DE123456788" : null);
        order.setId(orderId);
        order.setCustomerId(null);
        Billing buyer = order.getBilling();
        buyer.getCountry().setIsoCode("DE");
        store.setCountry(buyer.getCountry());
        buyer.setCompany(authority ? "Synthetic Public Authority" : "Synthetic Business Buyer");
        buyer.setAddress("2 Musterweg");
        buyer.setCity("Bonn");
        buyer.setPostalCode("53111");
        buyer.setBuyerType(buyerType);
        buyer.setPeppolScheme(scheme);
        buyer.setPeppolEndpoint(endpoint);
        buyer.setLeitwegId("99-112345-00");
        Delivery delivery = new Delivery();
        delivery.setCountry(buyer.getCountry());
        delivery.setAddress("3 Musterweg");
        delivery.setCity("Cologne");
        delivery.setPostalCode("50667");
        order.setDelivery(delivery);
        Customer customer = new Customer();
        customer.setBilling(buyer);

        TaxConfiguration config = new TaxConfiguration();
        config.setGermanyInvoicePreview(true);
        config.setGermanyInvoiceSender("VERTEX_PROD_END2END_COR_A_UNIT1");
        store.setVatNumber("DE111111125");
        config.setGermanySellerPeppolScheme("9930");
        config.setGermanySellerPeppolEndpoint("VERTEX_PROD_END2END_COR_A_UNIT1");
        config.setGermanyPayeeIban("DE89 3704 0044 0532 0130 00");
        TaxServiceVtx taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(config);
        OrderServiceImpl service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        VertexEInvoiceDocuments electronicInvoices = mock(VertexEInvoiceDocuments.class);
        ReflectionTestUtils.setField(service, "taxService", taxService);
        ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);

        VtxTaxCalc tax = new VtxTaxCalc();
        tax.physicalOriginCountry = "DE";
        tax.destinationCountry = "DE";
        tax.data = new VtxTaxCalcResp();
        LineItem goods = line("Synthetic goods", new BigDecimal("59.49"), 1);
        VtxTaxItem vat = new VtxTaxItem();
        vat.nominalRate = 0.19;
        vat.taxable = 59.49;
        goods.setTaxes(new ArrayList<>(List.of(vat)));
        tax.data.getlineItems().add(goods);

        Path path = invoiceDirectory.resolve("eInvXMLfile_DE-DE_TEST-" + orderId + "_DE.xml");
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        if (authority) {
            buyer.setLeitwegId(leitwegId);
        }
        if (hasVat) {
            buyer.setIsVatValid("true");
        }
        tax.destinationCountry = "FR";
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        tax.destinationCountry = "DE";
        buyer.setBuyerType(null);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setBuyerType(buyerType);
        config.setGermanyInvoicePreview(false);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        config.setGermanyInvoicePreview(true);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals(receiver, doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("VERTEX_PROD_END2END_COR_A_UNIT1", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS("*", "ReceiverDetails").getLength());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("0", javax.xml.xpath.XPathFactory.newInstance().newXPath()
                .evaluate("count(//*[not(*) and not(normalize-space())])", doc));
        assertEquals("70.79", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals("11.30", doc.getElementsByTagNameNS("*", "TaxAmount").item(0).getTextContent());
        assertEquals("58", doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS("*", "OrderReference").getLength());
        Element deliveryLocation = (Element) doc.getElementsByTagNameNS("*", "DeliveryLocation").item(0);
        assertEquals("50667", deliveryLocation.getElementsByTagNameNS("*", "PostalZone").item(0).getTextContent());
        Element buyerParty = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
        var endpointElement = (Element) buyerParty.getElementsByTagNameNS("*", "EndpointID").item(0);
        assertEquals(endpoint, endpointElement.getTextContent());
        assertEquals(scheme, endpointElement.getAttribute("schemeID"));
        assertEquals(buyer.getCompany(), buyerParty.getElementsByTagNameNS("*", "RegistrationName").item(0).getTextContent());
        var buyerTaxSchemes = buyerParty.getElementsByTagNameNS("*", "PartyTaxScheme");
        assertEquals(hasVat ? 1 : 0, buyerTaxSchemes.getLength());
        if (hasVat) {
            assertEquals("DE123456788", ((Element) buyerTaxSchemes.item(0))
                    .getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
        }
        var references = doc.getElementsByTagNameNS("*", "BuyerReference");
        assertEquals(1, references.getLength());
        assertEquals(authority ? leitwegId : Long.toString(orderId), references.item(0).getTextContent());

        if (samplesDirectory != null && "9930".equals(scheme)) {
            Path samples = Files.createDirectories(Path.of(samplesDirectory));
            Files.copy(path, samples.resolve("germany-" + (authority ? "b2g" : "b2b") + ".xml"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
        config.setGermanyInvoicePreview(false);
        assertSpecializedCheckoutSubmission(authority ? Route.GERMANY_B2G : Route.GERMANY_B2B,
                service, taxService, config, order, customer, store, tax);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = Route.class, names = {"SLOVAKIA_B2B", "SLOVAKIA_B2G"})
    void generatesSlovakPeppolDraftAndSubmitsThroughTheSelectedTestRoute(Route route) throws Exception {
        var store = new MerchantStore();
        store.setCode("SK_TEST");
        store.setStorename("Synthetic Slovak Seller");
        store.setStoreaddress("1 Testovacia");
        store.setStorecity("Bratislava");
        store.setStorepostalcode("811 02");
        store.setStorephone("+421 2 1234 5678");
        store.setStoreEmailAddress("seller@example.test");
        store.setVatNumber("SK2020000004");

        var order = frenchOrder(store, null);
        order.setCustomerId(null);
        var billing = order.getBilling();
        billing.getCountry().setIsoCode("SK");
        store.setCountry(billing.getCountry());
        billing.setCompany("Synthetic Slovak Buyer");
        billing.setAddress("2 Testovacia");
        billing.setCity("Bratislava");
        billing.setPostalCode("811 02");
        billing.setBuyerType(InvoiceBuyerType.BUSINESS);
        billing.setPeppolScheme("0245");
        billing.setPeppolEndpoint("2020001005");
        if (route.authority()) billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        var customer = new Customer();
        customer.setBilling(billing);

        var configuration = new TaxConfiguration();
        configuration.setSlovakiaInvoicePreview(true);
        configuration.setSlovakiaInvoiceSender("END2END_SK_SENDER");
        configuration.setSlovakiaSellerDic("2020000004");
        configuration.setSlovakiaPayeeIban("SK3112000000198742637541");
        var taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
        var service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        var electronicInvoices = mock(VertexEInvoiceDocuments.class);
        ReflectionTestUtils.setField(service, "taxService", taxService);
        ReflectionTestUtils.setField(service, "electronicInvoices", electronicInvoices);

        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = "SK";
        tax.destinationCountry = "CZ";
        tax.data = new VtxTaxCalcResp();
        var goods = line("Synthetic goods", new BigDecimal("10.00"), 1);
        var vat = new VtxTaxItem();
        vat.nominalRate = 0.23;
        vat.taxable = 10.00;
        goods.setTaxes(new ArrayList<>(List.of(vat)));
        tax.data.getlineItems().add(goods);

        var path = invoiceDirectory.resolve("eInvXMLfile_SK-SK_TEST-6250_SK.xml");
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        tax.destinationCountry = "SK";
        if (route.authority()) {
            service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
            assertFalse(Files.exists(path));
            billing.setBuyerReference("SK-AUTHORITY-PO");
            billing.setVatNumber("SK2020001005");
            billing.setIsVatValid("true");
        }
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals("GENERIC_PEPPOL_UBL_SK_1p0", doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1#Invoice#VRBL-Invoice-SK-PeppolBIS-3p0",
                doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", "ProfileID").item(0).getTextContent());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals(route.authority() ? "SK-AUTHORITY-PO" : order.getId().toString(),
                doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS("*", "ReceiverDetails").getLength());
        assertEquals("12.30", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        var buyer = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
        var endpoint = (Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
        assertEquals("0245", endpoint.getAttribute("schemeID"));
        assertEquals("2020001005", endpoint.getTextContent());
        assertEquals(route.authority() ? 1 : 0, buyer.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        if (route.authority()) assertEquals("SK2020001005", buyer.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
        assertEquals("0", javax.xml.xpath.XPathFactory.newInstance().newXPath()
                .evaluate("count(//*[not(*) and not(normalize-space())])", doc));
        configuration.setSlovakiaInvoicePreview(false);
        assertSpecializedCheckoutSubmission(route, service, taxService, configuration, order, customer, store, tax);
    }

    private void assertSpecializedCheckoutSubmission(Route route, OrderServiceImpl service, TaxServiceVtx taxService,
            TaxConfiguration config, Order order, Customer customer, MerchantStore store, VtxTaxCalc tax) throws Exception {
        var checkout = spy(service);
        var sandbox = mock(VertexFranceSandbox.class);
        var messageId = UUID.randomUUID();
        var receipt = new VertexFranceSandbox.Submission(messageId, "Vertex TEST trace");
        when(sandbox.submitPeppolCheckout(eq(route), any(byte[].class), eq(config), eq(store.getId()))).thenReturn(receipt);
        var summary = new OrderTotalSummary();
        customer.setId(123L);
        when(taxService.commitTax(order, customer, store, summary)).thenReturn(tax);
        doReturn("https://example.test/invoice.pdf").when(checkout)
                .createInvoice(order, customer, tax.data.getlineItems(), store, null);
        configureCheckoutPayment(checkout);
        ReflectionTestUtils.setField(checkout, "franceSandbox", sandbox);
        var products = mock(ProductService.class);
        var product = new com.salesmanager.core.model.catalog.product.Product();
        product.setMerchantStore(store);
        when(products.getById(1L)).thenReturn(product);
        ReflectionTestUtils.setField(checkout, "productService", products);
        var item = new ShoppingCartItem();
        item.setProductId(1L);
        item.setQuantity(1);
        config.setPeppolCheckoutSandbox(true);
        checkout.processOrder(order, customer, List.of(item), summary, new Payment(), store);
        assertEquals(new SandboxInvoiceReference(route, messageId), SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("Vertex TEST trace", order.getEInvoiceRestCall());
        assertTrue(order.getOrderHistory().stream().anyMatch(entry -> entry.getComments() != null
                && entry.getComments().contains(messageId.toString())));
        if ("SK".equals(route.country())) {
            var payload = org.mockito.ArgumentCaptor.forClass(byte[].class);
            verify(sandbox).submitPeppolCheckout(eq(route), payload.capture(), eq(config), eq(store.getId()));
            var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(payload.getValue()));
            assertEquals("GENERIC_PEPPOL_UBL_SK_1p0", doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
            assertEquals(route.authority() ? "SK-AUTHORITY-PO" : order.getId().toString(),
                    doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
            assertEquals("12.30", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        }
        assertDefaultCartSubmission(route, checkout, taxService, config, order, customer, store, tax, List.of(item), product);
    }

    private void assertDefaultCartSubmission(Route route, OrderServiceImpl checkout, TaxServiceVtx taxes,
            TaxConfiguration config, Order order, Customer customer, MerchantStore seller, VtxTaxCalc tax,
            List<ShoppingCartItem> cart, com.salesmanager.core.model.catalog.product.Product product) throws Exception {
        var storefront = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "Headquarters");
        var us = new Country();
        us.setIsoCode("US");
        storefront.setCountry(us);
        var usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        storefront.setCurrency(usd);
        seller.setCurrency(order.getCurrency());
        order.setCurrency(usd);
        if (order.getTotal() == null || order.getTotal().signum() == 0) {
            order.setTotal(tax.data.getlineItems().stream().map(line -> line.extendedPrice.add(
                    BigDecimal.valueOf(line.getTaxes().stream().mapToDouble(VtxTaxItem::getTaxAmount).sum())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        var conversion = new Invoice();
        conversion.currency_code = seller.getCurrency().getCode();
        conversion.amount = order.getTotal().multiply(BigDecimal.valueOf(2));
        when(taxes.currencyConversion(eq(storefront), eq(route.country()), any(), eq(order.getTotal()))).thenReturn(conversion);
        product.setMerchantStore(storefront);
        order.setMerchant(storefront);
        order.setEInvoiceId(null);
        order.setEInvoiceRestCall(null);
        order.getOrderHistory().clear();
        var summary = new OrderTotalSummary();
        when(taxes.commitTax(order, customer, storefront, summary)).thenAnswer(call -> {
            order.setInvoiceMerchant(seller);
            return tax;
        });
        doReturn("https://example.test/invoice.pdf").when(checkout)
                .createInvoice(order, customer, tax.data.getlineItems(), storefront, null);
        var sandbox = mock(VertexFranceSandbox.class);
        ReflectionTestUtils.setField(checkout, "franceSandbox", sandbox);
        var id = UUID.randomUUID();
        var receipt = new VertexFranceSandbox.Submission(id, "Routed checkout");
        if (route.mexico()) {
            when(sandbox.submitMexicoCheckout(eq(seller), eq(order.getBilling()), eq(order.getId()),
                    any(), any(), eq(conversion.amount), eq(config))).thenReturn(receipt);
        } else {
            if (route.profileReceiverRequired()) when(sandbox.checkoutReceiver(route, config)).thenReturn("REGISTERED_TEST_RECEIVER");
            when(sandbox.submitPeppolCheckout(eq(route), any(byte[].class), eq(config), eq(seller.getId()))).thenReturn(receipt);
        }
        checkout.processOrder(order, customer, cart, summary, new Payment(), storefront);
        assertEquals(new SandboxInvoiceReference(route, id), SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertSame(storefront, order.getMerchant());
        assertSame(seller, order.invoiceSeller());
        assertSame(usd, order.getCurrency());
        verify(taxes).currencyConversion(eq(storefront), eq(route.country()), any(), eq(order.getTotal()));
        checkout.processOrder(order, customer, cart, summary, new Payment(), storefront);
        if (route.mexico()) {
            verify(sandbox).submitMexicoCheckout(eq(seller), eq(order.getBilling()), eq(order.getId()),
                    any(), any(), eq(conversion.amount), eq(config));
        } else {
            var xml = org.mockito.ArgumentCaptor.forClass(byte[].class);
            verify(sandbox).submitPeppolCheckout(eq(route), xml.capture(), eq(config), eq(seller.getId()));
            var invoice = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(new java.io.ByteArrayInputStream(xml.getValue()));
            assertEquals(conversion.currency_code, invoice.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
            if (route.profileReceiverRequired()) verify(sandbox).checkoutReceiver(route, config);
        }
        verifyNoMoreInteractions(sandbox);
    }

    private static void assertIrelandInvoice(org.w3c.dom.Document doc) {
        String cbc = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
        String cac = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS(cbc, "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS(cbc, "ProfileID").item(0).getTextContent());
        assertEquals("380", doc.getElementsByTagNameNS(cbc, "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("EUR", doc.getElementsByTagNameNS(cbc, "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals("PO-42", doc.getElementsByTagNameNS(cbc, "BuyerReference").item(0).getTextContent());
        for (String field : List.of("IssueDate", "DueDate")) {
            assertNotNull(doc.getElementsByTagNameNS(cbc, field).item(0));
        }
        for (String field : List.of("ReceiverDetails", "SdIReceiverCode", "TransmissionFormatCode")) {
            assertEquals(0, doc.getElementsByTagNameNS("urn:vertexinc:vrbl:ExtensionComponent:1", field).getLength());
        }
        for (String name : List.of("AccountingSupplierParty", "AccountingCustomerParty")) {
            boolean seller = "AccountingSupplierParty".equals(name);
            var party = (Element) doc.getElementsByTagNameNS(cac, name).item(0);
            var endpoint = (Element) party.getElementsByTagNameNS(cbc, "EndpointID").item(0);
            assertEquals("0088", endpoint.getAttribute("schemeID"));
            assertEquals(seller ? "1234567890135" : "1234567890128", endpoint.getTextContent());
            assertEquals(seller ? "IE1234567T" : "IE1234568W", party.getElementsByTagNameNS(cbc, "CompanyID").item(0).getTextContent());
            assertEquals("IE", party.getElementsByTagNameNS(cbc, "IdentificationCode").item(0).getTextContent());
            assertFalse(party.getElementsByTagNameNS(cbc, "RegistrationName").item(0).getTextContent().isBlank());
        }
        assertEquals("50.45", doc.getElementsByTagNameNS(cbc, "PayableAmount").item(0).getTextContent());
    }

    private void configureCheckoutPayment(OrderServiceImpl checkout) {
        ReflectionTestUtils.setField(checkout, "paymentService", mock(PaymentService.class));
        ReflectionTestUtils.setField(checkout, "productStock", mock(ProductStockService.class));
        ReflectionTestUtils.setField(checkout, "orderTransactions",
                org.springframework.transaction.support.TransactionOperations.withoutTransaction());
    }

    private static Order frenchOrder(MerchantStore store, String buyerVat) {
        Country france = new Country();
        france.setIsoCode("FR");
        Billing billing = new Billing();
        billing.setCountry(france);
        billing.setVatNumber(buyerVat);
        billing.setFirstName("Test");
        billing.setLastName("Customer");
        Currency currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("EUR"));
        Order order = new Order();
        order.setId(6250L);
        order.setCustomerId(50L);
        order.setCustomerEmailAddress("invoice@example.test");
        order.setBilling(billing);
        order.setCurrency(currency);
        order.setDatePurchased(new Date());
        order.setMerchant(store);
        return order;
    }

    @Test
    void danishPeppolEndpointFormatsDistinguishCvrFromSeNumber() {
        var country = PeppolCheckoutInvoice.Country.DK;
        assertTrue(PeppolCheckoutInvoice.validEndpoint(country, "0184", "30698894"));
        assertTrue(PeppolCheckoutInvoice.validEndpoint(country, "0184", "DK30698894"));
        assertFalse(PeppolCheckoutInvoice.validEndpoint(country, "0198", "30698894"));
        assertTrue(PeppolCheckoutInvoice.validEndpoint(country, "0198", "DK30698894"));
        assertFalse(PeppolCheckoutInvoice.validDenmarkEndpoint(SandboxInvoiceReference.Route.DENMARK_B2B, "0198", "DK30698894"));
        assertTrue(PeppolCheckoutInvoice.validDenmarkEndpoint(SandboxInvoiceReference.Route.DENMARK_B2B, "0184", "DK30698894"));
        assertTrue(PeppolCheckoutInvoice.validEndpoint(country, "0088", "1234567890128"));
        assertFalse(PeppolCheckoutInvoice.validEndpoint(country, "0088", "1234567890129"));
        assertFalse(PeppolCheckoutInvoice.validEndpoint(country, "9930", "DK30698894"));
    }

    @ParameterizedTest
    @CsvSource({"3.78,3.79", "3.77,3.76", "4.05,4.05"})
    void croatianCheckoutAndInvoiceUseTheSameRoundedLines(String converted, String expected) throws Exception {
        var hq = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "HQ");
        var usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        hq.setCurrency(usd);
        var seller = new MerchantStore(503, "HR_EINV_TEST", "Seller");
        var hr = new Country();
        hr.setIsoCode("HR");
        seller.setCountry(hr);
        var eur = new Currency();
        eur.setCurrency(java.util.Currency.getInstance("EUR"));
        seller.setCurrency(eur);
        var order = new Order();
        order.setMerchant(hq);
        order.setCurrency(usd);
        var buyer = new Billing();
        buyer.setCountry(hr);
        buyer.setCompany("Business");
        buyer.setVatNumber("HR65782857021");
        buyer.setBuyerType(InvoiceBuyerType.BUSINESS);
        order.setBilling(buyer);
        var customer = new Customer();
        customer.setBilling(buyer);
        var settings = new TaxConfiguration();
        settings.setCroatiaCheckoutSandbox(true);
        var calculation = new VtxTaxCalc();
        calculation.data = new VtxTaxCalcResp();
        var cart = new OrderSummary();
        var items = new ArrayList<ShoppingCartItem>();
        for (String sku : List.of("CB100", "CB101")) {
            var item = new ShoppingCartItem();
            item.setItemPrice(new BigDecimal(sku.equals("CB100") ? "1.25" : "1.99"));
            item.setQuantity(1);
            items.add(item);
            var product = new OrderProduct();
            product.setSku(sku);
            product.setProductName(sku);
            product.setProductQuantity(1);
            order.getOrderProducts().add(product);
            var line = line("Drinks", item.getItemPrice(), 1);
            line.product.value = sku;
            var vat = new VtxTaxItem();
            vat.nominalRate = 0.25;
            line.totalTax = new BigDecimal(sku.equals("CB100") ? "0.31" : "0.50");
            vat.calculatedTax = line.totalTax.doubleValue();
            line.setTaxes(new ArrayList<>(List.of(vat)));
            calculation.data.getlineItems().add(line);
        }
        cart.setProducts(items);
        var taxes = mock(TaxServiceVtx.class);
        var language = new Language();
        when(taxes.calculateTax(cart, customer, hq, language)).thenReturn(calculation);
        when(taxes.checkoutInvoiceSeller(hq)).thenReturn(seller);
        when(taxes.getTaxConfiguration(seller)).thenReturn(settings);
        var conversion = new Invoice();
        conversion.currency_code = "EUR";
        conversion.amount = new BigDecimal(converted);
        when(taxes.currencyConversion(hq, "HR", null, new BigDecimal("4.05"))).thenReturn(conversion);
        var totals = mock(OrderTotalService.class);
        when(totals.findOrderTotalVariation(cart, customer, hq, language)).thenReturn(mock(OrderTotalVariation.class));
        var service = new OrderServiceImpl(mock(OrderRepository.class), null);
        ReflectionTestUtils.setField(service, "taxService", taxes);
        ReflectionTestUtils.setField(service, "shippingService", mock(ShippingService.class));
        ReflectionTestUtils.setField(service, "orderTotalService", totals);
        ReflectionTestUtils.setField(service, "productService", mock(ProductService.class));
        var catalog = spy(new InvoiceClassificationCatalog());
        var rule = InvoiceClassificationRule.HR;
        var value = rule.validate("47.25.20", "C62");
        doReturn(java.util.Map.of("CB100", value, "CB101", value)).when(catalog)
                .approved(rule, java.util.Set.of("CB100", "CB101"));
        ReflectionTestUtils.setField(service, "invoiceCodes", catalog);

        var quote = service.caculateOrderTotal(cart, customer, hq, language);
        assertEquals(new BigDecimal("4.05"), quote.getTotal());
        assertEquals(new BigDecimal(expected), quote.getTotalLocal());
        order.setTotal(quote.getTotal());
        ReflectionTestUtils.invokeMethod(service, "resolveInvoiceProducts", order, hq, quote);
        assertNotNull(order.getInvoiceExchangeRate());
        conversion.amount = BigDecimal.TEN; // A later conversion must not change the accepted quote.
        List<com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice.Line> lines =
                ReflectionTestUtils.invokeMethod(service, "croatiaCheckoutLines", order, customer, calculation, seller, settings);
        assertEquals(quote.getTotalLocal(), lines.stream().map(l -> l.net().add(l.vat())).reduce(BigDecimal.ZERO, BigDecimal::add));
        verify(taxes).currencyConversion(hq, "HR", null, order.getTotal());

        buyer.setCompany(null);
        conversion.amount = new BigDecimal(converted);
        var retail = service.caculateOrderTotal(cart, customer, hq, language);
        assertEquals(conversion.amount, retail.getTotalLocal());
        assertNull(retail.getInvoiceExchangeRate());
    }

    @Test
    void mixedCroatiaOrderMatchesEachCommittedLineBySkuAndFreezesTheCatalogSelection() throws Exception {
        var hq = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "Headquarters");
        var seller = new MerchantStore(503, "HR_TEST", "Seller");
        var hr = new Country();
        hr.setIsoCode("HR");
        seller.setCountry(hr);
        var eur = new Currency();
        eur.setCurrency(java.util.Currency.getInstance("EUR"));
        seller.setCurrency(eur);
        var order = new Order();
        order.setMerchant(hq);
        order.setCurrency(eur);
        order.setTotal(new BigDecimal("15.00"));
        var buyer = new Billing();
        buyer.setCountry(hr);
        buyer.setCompany("Business customer");
        buyer.setVatNumber("HR65782857021");
        order.setBilling(buyer);
        var customer = new Customer();
        customer.setBilling(buyer);
        var config = new TaxConfiguration();
        config.setCroatiaCheckoutSandbox(true);
        var taxes = mock(TaxServiceVtx.class);
        when(taxes.checkoutInvoiceSeller(hq)).thenReturn(seller);
        when(taxes.getTaxConfiguration(seller)).thenReturn(config);
        var catalog = spy(new InvoiceClassificationCatalog());
        var service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        ReflectionTestUtils.setField(service, "taxService", taxes);
        ReflectionTestUtils.setField(service, "productService", mock(ProductService.class));
        ReflectionTestUtils.setField(service, "invoiceCodes", catalog);
        for (var sku : List.of("NEW-PACK", "NEW-BAG")) {
            var product = new OrderProduct();
            product.setSku(sku);
            product.setProductName("Same display name");
            product.setProductQuantity(sku.equals("NEW-PACK") ? 2 : 1);
            order.getOrderProducts().add(product);
        }
        var rule = InvoiceClassificationRule.HR;
        var summary = new OrderTotalSummary();
        var shipping = new com.salesmanager.core.model.order.OrderTotal();
        shipping.setOrderTotalCode("order.total.shipping");
        shipping.setValue(new BigDecimal("2.00"));
        summary.setTotals(List.of(shipping));
        var keys = java.util.Set.of("NEW-PACK", "NEW-BAG", "SHIPPING");
        doReturn(java.util.Map.of("NEW-PACK", rule.validate("47.24.02", "XBX"),
                "NEW-BAG", rule.validate("47.72.02", "C62"), "SHIPPING", rule.validate("53.20.01", "E48")))
                .when(catalog).approved(rule, keys);
        ReflectionTestUtils.invokeMethod(service, "resolveInvoiceProducts", order, hq, summary);
        assertSame(seller, order.invoiceSeller());
        assertEquals(InvoiceBuyerType.BUSINESS, buyer.getBuyerType());
        verify(catalog).approved(rule, keys);
        doReturn(java.util.Map.of()).when(catalog).approved(rule, keys);
        ReflectionTestUtils.invokeMethod(service, "resolveInvoiceProducts", order, hq, summary);
        var calculation = new VtxTaxCalc();
        calculation.data = new VtxTaxCalcResp();
        var bag = line("Goods", new BigDecimal("4.00"), 1);
        bag.product.value = "NEW-BAG";
        var freight = line("SHIPPING", new BigDecimal("2.00"), 1);
        freight.product.value = "carrier";
        var pack = line("Goods", new BigDecimal("6.00"), 2);
        pack.product.value = "NEW-PACK";
        for (var item : List.of(bag, freight, pack)) {
            var tax = new VtxTaxItem();
            tax.nominalRate = 0.25;
            tax.calculatedTax = item.extendedPrice.doubleValue() / 4;
            item.setTaxes(new ArrayList<>(List.of(tax)));
            calculation.data.getlineItems().add(item);
        }
        List<com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice.Line> lines =
                ReflectionTestUtils.invokeMethod(service, "croatiaCheckoutLines", order, customer, calculation, seller, config);
        assertEquals(List.of("47.72.02", "53.20.01", "47.24.02"), lines.stream().map(l -> l.classification()).toList());
        assertEquals(List.of("C62", "E48", "XBX"), lines.stream().map(l -> l.unit()).toList());
        assertEquals(new BigDecimal("2"), lines.getLast().quantity());
        assertEquals(new BigDecimal("3"), lines.getLast().unitPrice());
    }

    @Test
    void defaultCheckoutUsesCroatianPhysicalOriginAndConvertsOnlyTheInvoice() throws Exception {
        var usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        var eur = new Currency();
        eur.setCurrency(java.util.Currency.getInstance("EUR"));
        var storefront = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "US HQ");
        storefront.setCurrency(usd);
        var us = new Country();
        us.setIsoCode("US");
        storefront.setCountry(us);
        var seller = new MerchantStore(503, "HR_EINV_TEST", "Croatian seller");
        var hr = new Country();
        hr.setIsoCode("HR");
        seller.setCurrency(eur);
        seller.setCountry(hr);

        var buyer = new Billing();
        buyer.setCompany("Croatian buyer");
        buyer.setCountry(hr);
        buyer.setVatNumber("HR12345678901");
        buyer.setIsVatValid("true");
        var customer = new Customer();
        customer.setId(123L);
        customer.setBilling(buyer);
        var order = new Order();
        order.setId(7851L);
        order.setMerchant(storefront);
        order.setCurrency(usd);
        order.setTotal(new BigDecimal("11.25"));
        order.setBilling(buyer);
        var purchased = new OrderProduct();
        purchased.setSku("CB100");
        purchased.setProductName("Storefront product");
        purchased.setProductQuantity(9);
        purchased.setOneTimeCharge(BigDecimal.ONE);
        order.getOrderProducts().add(purchased);
        var cartItem = new ShoppingCartItem();
        cartItem.setProductId(1L);
        cartItem.setQuantity(9);
        var products = mock(ProductService.class);
        var product = new com.salesmanager.core.model.catalog.product.Product();
        product.setMerchantStore(storefront);
        when(products.getById(1L)).thenReturn(product);
        when(products.getByCode("CB100", storefront)).thenReturn(product);

        var summary = new OrderTotalSummary();
        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = "HR";
        tax.destinationCountry = "HR";
        tax.data = new VtxTaxCalcResp();
        var goods = line("Goods", new BigDecimal("9.00"), 9);
        goods.product.value = "CB100";
        var vat = new VtxTaxItem();
        vat.taxable = 9;
        vat.nominalRate = 0.25;
        vat.calculatedTax = 2.25;
        goods.setTaxes(new ArrayList<>(List.of(vat)));
        tax.data.getlineItems().add(goods);
        var taxes = mock(TaxServiceVtx.class);
        when(taxes.commitTax(order, customer, storefront, summary)).thenAnswer(call -> {
            order.setInvoiceMerchant(seller);
            return tax;
        });
        var config = new TaxConfiguration();
        config.setCroatiaCheckoutKpd("CB100=12.34.56");
        when(taxes.checkoutInvoiceSeller(storefront)).thenReturn(seller);
        when(taxes.getTaxConfiguration(seller)).thenReturn(config);
        var conversion = new Invoice();
        conversion.currency_code = "EUR";
        conversion.amount = new BigDecimal("9.00");
        when(taxes.currencyConversion(storefront, "HR", null, order.getTotal())).thenReturn(conversion);
        var checkout = spy(new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class)));
        configureCheckoutPayment(checkout);
        doReturn("https://example.test/invoice.pdf").when(checkout)
                .createInvoice(order, customer, tax.data.getlineItems(), storefront, null);
        var sandbox = mock(VertexFranceSandbox.class);
        var id = UUID.randomUUID();
        when(sandbox.submitCroatiaCheckout(eq(seller), eq(buyer.getVatNumber()), eq(order.getId()), any(), eq(order.getPaymentType())))
                .thenAnswer(call -> {
                    List<com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice.Line> lines = call.getArgument(3);
                    var item = lines.getFirst();
                    assertEquals("47.25.20", item.classification());
                    assertEquals("Storefront product", item.name());
                    assertEquals(new BigDecimal("7.20"), item.net());
                    assertEquals(new BigDecimal("1.80"), item.vat());
                    assertEquals(new BigDecimal("0.8"), item.unitPrice());
                    return new VertexFranceSandbox.Submission(id, "HR test trace");
                });
        ReflectionTestUtils.setField(checkout, "taxService", taxes);
        ReflectionTestUtils.setField(checkout, "productService", products);
        ReflectionTestUtils.setField(checkout, "franceSandbox", sandbox);

        var catalog = spy(new InvoiceClassificationCatalog());
        doReturn(java.util.Map.of("CB100", InvoiceClassificationRule.HR.retailExample()))
                .when(catalog).approved(eq(InvoiceClassificationRule.HR), any());
        ReflectionTestUtils.setField(checkout, "invoiceCodes", catalog);
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
        verifyNoInteractions(sandbox);
        config.setCroatiaCheckoutSandbox(true);
        buyer.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
        verifyNoInteractions(sandbox);
        buyer.setBuyerType(InvoiceBuyerType.BUSINESS);
        conversion.currency_code = "USD";
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
        verifyNoInteractions(sandbox);
        conversion.currency_code = "EUR";
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
        assertEquals(new SandboxInvoiceReference(SandboxInvoiceReference.Route.CROATIA_B2B, id),
                SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("47.25.20", InvoiceLineCodes.read(order.getInvoiceLineCodes(), InvoiceClassificationRule.HR)
                .line("CB100").code());
        assertEquals(storefront, order.getMerchant());
        assertEquals(seller, order.invoiceSeller());
        assertEquals(usd, order.getCurrency());
        assertEquals(new BigDecimal("11.25"), order.getTotal());
        assertEquals(new BigDecimal("9.00"), goods.extendedPrice);
        assertEquals(2.25, vat.calculatedTax);
        verify(sandbox).submitCroatiaCheckout(eq(seller), eq(buyer.getVatNumber()), eq(order.getId()), any(), eq(order.getPaymentType()));

        // When both options are enabled, send the exact draft once, even if checkout is revisited.
        order.setEInvoiceId(null);
        order.setId(8001L);
        storefront.setId(Integer.MAX_VALUE);
        config.setCroatiaCheckoutPreview(true);
        byte[] xml = "<Invoice/>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var receipt = UUID.randomUUID();
        when(sandbox.renderCroatiaCheckout(eq(seller), eq(buyer.getVatNumber()), eq(order.getId()), any(), eq(order.getPaymentType())))
                .thenReturn(xml);
        when(sandbox.submitCheckoutVrbl(Route.CROATIA_B2B, xml, seller.getId())).thenReturn(new VertexFranceSandbox.Submission(receipt, "HR test trace"));
        try {
            checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
            assertEquals(new SandboxInvoiceReference(Route.CROATIA_B2B, receipt), SandboxInvoiceReference.parse(order.getEInvoiceId()));
            assertArrayEquals(xml, Files.readAllBytes(CheckoutVrblDraft.find(order)));
            checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), storefront);
            verify(sandbox).renderCroatiaCheckout(eq(seller), eq(buyer.getVatNumber()), eq(order.getId()), any(), eq(order.getPaymentType()));
            verify(sandbox).submitCheckoutVrbl(Route.CROATIA_B2B, xml, seller.getId());
            verifyNoMoreInteractions(sandbox);
        } finally {
            Files.deleteIfExists(Path.of("checkout-vrbl", Integer.toString(Integer.MAX_VALUE), "8001.xml"));
        }
    }

    @ParameterizedTest
    @CsvSource({"BUSINESS,MEXICO_B2B", "PUBLIC_AUTHORITY,MEXICO_B2G"})
    void checkoutSubmitsMexicoCfdiUsingClassifiedProductsAndDeliveryOnlyOnce(InvoiceBuyerType buyerType, Route mexicoRoute)
            throws Exception {
        var mexico = new Country();
        mexico.setIsoCode("MX");
        var store = new MerchantStore();
        store.setCountry(mexico);
        store.setCode("MX_EINV_TEST");
        var buyer = new Billing();
        buyer.setCountry(mexico);
        buyer.setCompany("Buyer & Company");
        buyer.setVatNumber("BUY010101B12");
        buyer.setPostalCode("06601");
        var currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("MXN"));
        var order = new Order();
        order.setId(7757L);
        order.setMerchant(store);
        order.setCurrency(currency);
        order.setBilling(buyer);
        order.setDatePurchased(new Date());
        order.setTotal(new BigDecimal("127.60"));
        order.setPaymentType(com.salesmanager.core.model.payments.PaymentType.MONEYORDER);
        var orderedProduct = new OrderProduct();
        orderedProduct.setSku("BAG");
        orderedProduct.setProductName("Travel bag");
        orderedProduct.setProductQuantity(2);
        order.getOrderProducts().add(orderedProduct);

        var customer = new Customer();
        customer.setId(123L);
        customer.setBilling(buyer);
        var language = new Language();
        language.setCode("en");
        customer.setDefaultLanguage(language);
        var product = new com.salesmanager.core.model.catalog.product.Product();
        var products = mock(ProductService.class);
        when(products.getByCode("BAG", store)).thenReturn(product);
        when(products.getById(1L)).thenReturn(product);
        var cartItem = new ShoppingCartItem();
        cartItem.setProductId(1L);
        cartItem.setQuantity(2);

        var goods = line("BAG", new BigDecimal("100.00"), 2);
        goods.product.value = "BAG";
        var shipping = line("SHIPPING", new BigDecimal("10.00"), 1);
        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = "MX";
        tax.destinationCountry = "MX";
        tax.data = new VtxTaxCalcResp();
        for (var item : List.of(goods, shipping)) {
            var iva = new VtxTaxItem();
            iva.nominalRate = 0.16;
            iva.taxable = item.extendedPrice.doubleValue();
            iva.calculatedTax = item.extendedPrice.multiply(new BigDecimal("0.16")).doubleValue();
            iva.taxType = "VAT";
            item.setTaxes(new ArrayList<>(List.of(iva)));
            tax.data.getlineItems().add(item);
        }
        var config = new TaxConfiguration();
        config.setMexicoCheckoutSandbox(true);
        config.setMexicoCheckoutSat("BAG=53121600,H87");
        buyer.setBuyerType(buyerType);
        var summary = new OrderTotalSummary();
        var taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(config);
        when(taxService.commitTax(order, customer, store, summary)).thenReturn(tax);
        var checkout = spy(new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class)));
        doReturn("https://example.test/invoice.pdf").when(checkout)
                .createInvoice(order, customer, tax.data.getlineItems(), store, null);
        var sandbox = mock(VertexFranceSandbox.class);
        var id = UUID.randomUUID();
        when(sandbox.submitMexicoCheckout(eq(store), eq(buyer), eq(7757L), any(), any(), eq(order.getTotal()), eq(config)))
                .thenAnswer(call -> {
                    List<com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice.Line> lines = call.getArgument(4);
                    assertEquals(2, lines.size());
                    assertEquals("Travel bag", lines.getFirst().name());
                    assertEquals("53121600", lines.getFirst().classification().productCode());
                    assertEquals("78102200", lines.getLast().classification().productCode());
                    assertEquals(new BigDecimal("1.60"), lines.getLast().vat());
                    return new VertexFranceSandbox.Submission(id, "Mexico TEST trace");
                });
        product.setMerchantStore(store);
        configureCheckoutPayment(checkout);
        ReflectionTestUtils.setField(checkout, "taxService", taxService);
        ReflectionTestUtils.setField(checkout, "productService", products);
        ReflectionTestUtils.setField(checkout, "franceSandbox", sandbox);

        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), store);
        assertNull(order.getEInvoiceId());
        verifyNoInteractions(sandbox);

        config.setMexicoCheckoutSat("BAG=53121600,H87\nSHIPPING=78102200,E48");
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), store);
        assertEquals(new SandboxInvoiceReference(mexicoRoute, id),
                SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("Mexico TEST trace", order.getEInvoiceRestCall());
        checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), store);
        verify(sandbox).submitMexicoCheckout(eq(store), eq(buyer), eq(7757L), any(), any(), eq(order.getTotal()), eq(config));
        verifyNoMoreInteractions(sandbox);

        store.setId(Integer.MAX_VALUE);
        order.setEInvoiceId(null);
        config.setMexicoCheckoutSandbox(false);
        config.setMexicoCheckoutPreview(true);
        byte[] xml = "<Invoice/>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(sandbox.renderMexicoCheckout(eq(store), eq(buyer), eq(7757L), any(), any(), eq(order.getTotal()), eq(config)))
                .thenReturn(xml);
        try {
            checkout.processOrder(order, customer, List.of(cartItem), summary, new Payment(), store);
            assertNull(order.getEInvoiceId());
            assertArrayEquals(xml, Files.readAllBytes(CheckoutVrblDraft.find(order)));
            verify(sandbox).renderMexicoCheckout(eq(store), eq(buyer), eq(7757L), any(), any(), eq(order.getTotal()), eq(config));
            verifyNoMoreInteractions(sandbox);
        } finally {
            Files.deleteIfExists(Path.of("checkout-vrbl", Integer.toString(Integer.MAX_VALUE), "7757.xml"));
        }
        config.setMexicoCheckoutPreview(false);
        config.setMexicoCheckoutSandbox(true);
        assertDefaultCartSubmission(mexicoRoute, checkout, taxService, config, order, customer, store,
                tax, List.of(cartItem), product);
    }

    private static void assertCheckoutProductLine(Element line, OrderProduct product, LineItem committed) {
        assertCheckoutProductLine(line, product, committed, true);
    }

    private static void assertCheckoutProductLine(Element line, OrderProduct product, LineItem committed, boolean includeTaxAmount) {
        assertEquals(product.getProductName(), line.getElementsByTagNameNS("*", "Name").item(0).getTextContent());
        var itemId = (Element) line.getElementsByTagNameNS("*", "SellersItemIdentification").item(0);
        assertEquals(product.getSku(), itemId.getElementsByTagNameNS("*", "ID").item(0).getTextContent());
        assertEquals(BigDecimal.valueOf(product.getProductQuantity()).setScale(2).toPlainString(),
                line.getElementsByTagNameNS("*", "InvoicedQuantity").item(0).getTextContent());
        assertEquals(product.getOneTimeCharge().setScale(6).toPlainString(),
                line.getElementsByTagNameNS("*", "PriceAmount").item(0).getTextContent());
        assertEquals(committed.extendedPrice.toPlainString(),
                line.getElementsByTagNameNS("*", "LineExtensionAmount").item(0).getTextContent());
        var taxAmounts = line.getElementsByTagNameNS("*", "TaxAmount");
        if (includeTaxAmount) {
            assertEquals(BigDecimal.valueOf(committed.getTaxes().getFirst().getTaxAmount()).setScale(2).toPlainString(),
                    taxAmounts.item(0).getTextContent());
        } else {
            assertEquals(0, taxAmounts.getLength());
        }
    }

    private static LineItem line(String code, BigDecimal price, int quantity) {
        LineItem line = new LineItem();
        line.product = new Product();
        line.product.productClass = code;
        line.extendedPrice = price;
        line.quantity = new Quantity();
        line.quantity.value = quantity;
        return line;
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        try (exchange) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
