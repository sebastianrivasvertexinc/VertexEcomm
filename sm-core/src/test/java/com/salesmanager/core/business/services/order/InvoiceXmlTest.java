package com.salesmanager.core.business.services.order;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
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
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InvoiceXmlTest {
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
            case "Sender", "SenderEndpointID" -> "VERTEX_PROD_END2END_COR_A_UNIT1";
            case "Receiver" -> "GENERIC_PEPPOL_UBL_FR_1p0p0";
            case "ReceiverEndpointID" -> "VERTEX_PROD_SALES_COR_A_UNIT1";
            case "SenderEndpointIDSchemeID", "ReceiverEndpointIDSchemeID" -> "9957";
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
            store.setVatNumber("FR88100000009");
            store.setStoreaddress("1 Rue Test");
            store.setStorecity("Paris");
            store.setStorepostalcode("75001");
            Order order = frenchOrder(store, "FR37 200 000 008");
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
            configuration.setFranceB2bSender("TEST-SENDER");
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
            goods.setTaxes(new ArrayList<>(List.of(vat)));
            tax.data.getlineItems().add(goods);

            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            verifyNoInteractions(electronicInvoices);
            var invoice = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                    .parse(invoiceDirectory.resolve("eInvXMLfile_FR-FR_TEST-6250_FR.xml").toFile());
            assertEquals("VERTEX_PROD_END2END_COR_A_UNIT1", invoice.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
            assertEquals("GENERIC_PEPPOL_UBL_FR_1p0p0", invoice.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
            assertEquals("9957:VERTEX_PROD_SALES_COR_A_UNIT1", invoice.getElementsByTagNameNS("*", "ReceiverDetails").item(0).getTextContent());
            assertEquals(0, invoice.getElementsByTagNameNS("*", "InvoiceSubtypeCode").getLength());
            assertEquals("5.50", invoice.getElementsByTagNameNS("*", "Percent").item(0).getTextContent());
            Element buyer = (Element) invoice.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            Element buyerEndpoint = (Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
            assertEquals("VERTEX_PROD_SALES_COR_A_UNIT1", buyerEndpoint.getTextContent());
            assertEquals("9957", buyerEndpoint.getAttribute("schemeID"));
            assertEquals("FR37 200 000 008", buyer.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            assertEquals("Test Buyer", buyer.getElementsByTagNameNS("*", "RegistrationName").item(0).getTextContent());
            Element supplier = (Element) invoice.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            assertEquals("FR88100000009", supplier.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            Element supplierEndpoint = (Element) supplier.getElementsByTagNameNS("*", "EndpointID").item(0);
            assertEquals("VERTEX_PROD_END2END_COR_A_UNIT1", supplierEndpoint.getTextContent());
            assertEquals("9957", supplierEndpoint.getAttribute("schemeID"));
            assertEquals("invoice@example.test", buyer.getElementsByTagNameNS("*", "ElectronicMail").item(0).getTextContent());
            assertEquals("10", invoice.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            assertEquals("VRBL:FR:TP01", invoice.getElementsByTagNameNS("*", "PaymentTermsCode").item(0).getTextContent());
            Element paymentTerms = (Element) invoice.getElementsByTagNameNS("*", "PaymentTerms").item(0);
            assertEquals("Due on Delivery", paymentTerms.getElementsByTagNameNS("*", "Note").item(0).getTextContent());

            configuration.setFranceB2bPreview(false);
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            configuration.setFranceB2bPreview(true);
            order.getBilling().setIsVatValid("false");
            assertNull(service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory));
            verifyNoInteractions(electronicInvoices);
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
        buyer.setPeppolScheme("9925");
        buyer.setPeppolEndpoint("VERTEX_PROD_SALES_COR_A_UNIT1");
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
        config.setBelgiumInvoiceSender("VERTEX_PROD_END2END_COR_A_UNIT1");
        config.setBelgiumSellerPeppolScheme("9925");
        config.setBelgiumSellerPeppolEndpoint("VERTEX_PROD_END2END_COR_A_UNIT1");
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
        buyer.setBuyerReference(authority ? "BE-SYNTHETIC-PUBLIC-PO-" + orderId : null);
        tax.destinationCountry = "FR";
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        tax.destinationCountry = "BE";
        buyer.setBuyerType(null);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        assertFalse(Files.exists(path));
        buyer.setBuyerType(type);
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals(BelgiumInvoice.RECEIVER, doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("60.50", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        assertEquals(authority ? buyer.getBuyerReference() : Long.toString(orderId),
                doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
        var party = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
        assertEquals(hasVat ? 1 : 0, party.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        assertEquals("0", javax.xml.xpath.XPathFactory.newInstance().newXPath()
                .evaluate("count(//*[not(*) and not(normalize-space())])", doc));
        if (samplesDirectory != null) {
            Path samples = Files.createDirectories(Path.of(samplesDirectory));
            Files.copy(path, samples.resolve(authority ? "belgium-b2g-vrbl.xml" : "belgium-b2b-vrbl.xml"),
                    StandardCopyOption.REPLACE_EXISTING);
        }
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
    }

    @Test
    void generatesASlovakPeppolDraftForADomesticBusinessWithoutVat() throws Exception {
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
        service.createElectronicInvoice(order, customer, tax, store, null, invoiceDirectory);
        verifyNoInteractions(electronicInvoices);

        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(path.toFile());
        assertEquals(SlovakiaInvoice.RECEIVER, doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals(SlovakiaInvoice.CUSTOMIZATION, doc.getElementsByTagNameNS("*", "CustomizationID").item(0).getTextContent());
        assertEquals("12.30", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        var buyer = (Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
        var endpoint = (Element) buyer.getElementsByTagNameNS("*", "EndpointID").item(0);
        assertEquals("0245", endpoint.getAttribute("schemeID"));
        assertEquals("2020001005", endpoint.getTextContent());
        assertEquals(0, buyer.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        assertEquals("0", javax.xml.xpath.XPathFactory.newInstance().newXPath()
                .evaluate("count(//*[not(*) and not(normalize-space())])", doc));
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
