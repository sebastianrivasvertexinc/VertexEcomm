package com.salesmanager.shop.admin.controller.tax;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.tax.taxamo.Invoice;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.business.services.tax.vertex.Product;
import com.salesmanager.core.business.services.tax.vertex.Quantity;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalc;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxCalcResp;
import com.salesmanager.core.business.services.tax.vertex.VtxTaxItem;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.payments.PaymentType;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import com.salesmanager.core.business.services.order.OrderServiceImpl;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CountryProfileInvoiceTest {
    static Stream<Route> profiles() {
        return Stream.of(Route.values()).filter(Route::countryProfile);
    }

    @ParameterizedTest
    @MethodSource("profiles")
    void rendersTheConfiguredFormatLocallyWithMerchantAndBuyer(Route route) throws Exception {
        var country = new Country();
        country.setIsoCode(route.country());
        var seller = new MerchantStore(42, route.country() + "_TEST", "Example merchant");
        seller.setCountry(country);
        seller.setStoreaddress("1 Example Street");
        seller.setStorecity("MY".equals(route.country()) ? "Kuala Lumpur" : "Example City");
        seller.setStorepostalcode("12345");
        seller.setVatNumber(switch (route) {
            case NETHERLANDS_B2G -> "NL856611190B01";
            case SWEDEN_B2G -> "SE111111133000";
            case ITALY_B2B, ITALY_B2G -> "IT02188520544";
            default -> "TEST-42";
        });
        var currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance(new java.util.Locale.Builder().setRegion(route.country()).build()));
        seller.setCurrency(currency);
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSender("TEST-SENDER");
        config.setPeppolCheckoutPreview(true);
        config.setEinvoicingSandboxInputs(Map.of("country", route.country()));
        assertTrue(CountryProfileInvoice.enabled(route.country(), config));
        assertFalse(CountryProfileInvoice.enabled(route.country().equals("IT") ? "GR" : "IT", config));

        var service = new OrderServiceImpl(mock(OrderRepository.class), null);
        var xml = service.renderCountryProfileExample(seller, config, route);
        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        assertEquals(route.receiver(), doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals(route == Route.SWEDEN_B2G || "IT".equals(route.country()) ? seller.getVatNumber() : "TEST-SENDER",
                doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals(currency.getCode(), doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertTrue(doc.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0).getTextContent().contains(seller.getVatNumber()));
        assertTrue(doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0).getTextContent()
                .contains(route.authority() ? "Example public authority" : "Example business"));
        if (route == Route.SWEDEN_B2G) {
            verifySwedishXml(doc, "0007", "1111111322", "25", "125.00");
            assertEquals(2, doc.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
            assertThrows(IllegalArgumentException.class, () -> service.renderCountryProfileExample(seller, config, Route.SWEDEN_B2B));
            config.setPeppolCheckoutSellerScheme("0198");
            config.setPeppolCheckoutSellerEndpoint("1111111330");
            assertThrows(IllegalArgumentException.class, () -> service.renderCountryProfileExample(seller, config, route));
            config.setPeppolCheckoutSellerScheme(null);
            config.setPeppolCheckoutSellerEndpoint(null);
        }
        if (route == Route.NETHERLANDS_B2G) {
            verifyDutch(doc, "57", true);
            seller.setStorepostalcode(" ");
            assertThrows(IllegalArgumentException.class, () -> service.renderCountryProfileExample(seller, config, route));
            seller.setStorepostalcode("1234 AB");
            config.setPeppolCheckoutSellerScheme("0106");
            config.setPeppolCheckoutSellerEndpoint("87654321");
            var kvkXml = service.renderCountryProfileExample(seller, config, route);
            var kvk = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(new ByteArrayInputStream(kvkXml));
            assertEquals("87654321", kvk.getElementsByTagNameNS("*", "EndpointID").item(0).getTextContent());
            assertEquals("87654321", ((org.w3c.dom.Element) kvk.getElementsByTagNameNS("*", "PartyLegalEntity").item(0))
                    .getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            config.setPeppolCheckoutSellerScheme(null);
            config.setPeppolCheckoutSellerEndpoint(null);
            assertEquals("121.00", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        }
        var ref = new SandboxInvoiceReference(route, UUID.randomUUID());
        assertEquals(ref, SandboxInvoiceReference.parse(ref.storedValue()));

        if ("IT".equals(route.country())) {
            String sdi = route.authority() ? "O92KTP" : "DGVTLYE";
            verifyItalyXml(doc, route, sdi);
            var settings = com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                    .put("Receiver", route.receiver())
                    .put("AccountingSupplierPartyVAT", seller.getVatNumber())
                    .put("AccountingCustomerPartyVAT",
                            HardcodedValueFetcher.sandboxValue("IT", "AccountingCustomerPartyVAT", config));
            assertEquals(Boolean.FALSE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class,
                    "matchesItalyProfile", doc.getDocumentElement(), route, settings));
            settings.put(CountryProfileInvoice.italySdiField(route), sdi);
            assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class,
                    "matchesItalyProfile", doc.getDocumentElement(), route, settings));
            assertEquals("122.00", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
            var options = com.salesmanager.core.business.services.order.CheckoutInvoiceOptions.forSeller("IT", config);
            assertTrue(options.business());
            assertTrue(options.government());
            verifyCheckout(service, seller, config, ref, PaymentType.CREDITCARD);
        }

        if (route == Route.NETHERLANDS_B2G) {
            config.setEinvoicingSandboxInputs(Map.of("country", "NL", "nlUblVersion", "2.4",
                    "nlPaymentMeans", "59", "nlPurchaseOrder", "SAMPLE-ONLY"));
            config.setPeppolCheckoutPayeeIban("nl91 abna 0417 1643 00");
            for (var type : List.of(PaymentType.CREDITCARD, PaymentType.DIRECTBANK, PaymentType.MONEYORDER,
                    PaymentType.COD, PaymentType.PAYPAL, PaymentType.INVOICE)) {
                verifyCheckout(service, seller, config, ref, type);
                config.setPeppolCheckoutSellerScheme(null);
                config.setPeppolCheckoutSellerEndpoint(null);
            }
        } else if (!"IT".equals(route.country())) {
            verifyCheckout(service, seller, config, ref, null);
        }
    }

    @org.junit.jupiter.api.Test
    void swedenOffersOnlyGovernmentInvoicingAndKeepsHistoricalReferences() {
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSandbox(true);
        config.setEinvoicingSandboxInputs(Map.of("country", "SE"));
        var options = com.salesmanager.core.business.services.order.CheckoutInvoiceOptions.forSeller("SE", config);
        assertFalse(options.business());
        assertTrue(options.government());
        assertNull(CountryProfileInvoice.route("SE", false));
        var stored = "SE_B2B_PROFILE_SANDBOX:" + UUID.randomUUID();
        var reference = SandboxInvoiceReference.parse(stored);
        assertEquals(Route.SWEDEN_B2B, reference.route());
        assertEquals(stored, reference.storedValue());
        assertThrows(IllegalArgumentException.class, () -> new VertexFranceSandbox(null)
                .submitCountryProfile(Route.SWEDEN_B2B, new byte[0], 42));
        assertFalse(CountryProfileInvoice.validEndpoint("SE", "0198", "1111111322"));
        assertFalse(CountryProfileInvoice.validEndpoint("SE", "0007", "0007:1111111322"));
        assertFalse(CountryProfileInvoice.validEndpoint("SE", "0088", "1111111322"));
    }

    private void verifySwedishXml(org.w3c.dom.Document doc, String buyerScheme, String buyerEndpoint,
                                  String vatRate, String payable) {
        assertEquals("urn:oasis:names:specification:ubl:schema:xsd:Invoice-2", doc.getDocumentElement().getNamespaceURI());
        assertEquals("GENERIC_PEPPOL_UBL_SE_1p0p0", doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("SE111111133000", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        for (String id : List.of("CustomizationID", "ProfileID")) {
            assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", id).item(0).getTextContent());
        }
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("SEK", doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals(vatRate, doc.getElementsByTagNameNS("*", "Percent").item(0).getTextContent());
        assertEquals(payable, doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        var endpoints = doc.getElementsByTagNameNS("*", "EndpointID");
        assertEquals(2, endpoints.getLength());
        assertEquals("0007", ((org.w3c.dom.Element) endpoints.item(0)).getAttribute("schemeID"));
        assertEquals("1111111330", endpoints.item(0).getTextContent());
        assertEquals(buyerScheme, ((org.w3c.dom.Element) endpoints.item(1)).getAttribute("schemeID"));
        assertEquals(buyerEndpoint, endpoints.item(1).getTextContent());
        for (String required : List.of("ID", "IssueDate", "DueDate", "BuyerReference", "RegistrationName",
                "IdentificationCode", "TaxTotal", "LegalMonetaryTotal", "InvoiceLine", "InvoicedQuantity", "PriceAmount")) {
            assertFalse(doc.getElementsByTagNameNS("*", required).item(0).getTextContent().isBlank(), required);
        }
        for (String absent : List.of("SdIReceiverCode", "TransmissionFormatCode", "TaxLevelCode", "PaymentTermsCode",
                "CountrySubentity", "PayeeFinancialAccount", "ItemPriceExtension")) {
            assertEquals(0, doc.getElementsByTagNameNS("*", absent).getLength(), absent);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.1", "2.4"})
    void dutchSampleTransmitsTheDeclaredVersionAndPaymentDetails(String version) throws Exception {
        var country = new Country();
        country.setIsoCode("NL");
        var seller = new MerchantStore(42, "NL_TEST", "Example merchant");
        seller.setCountry(country);
        seller.setStoreaddress("Teststraat 1");
        seller.setStorecity("Amsterdam");
        seller.setStorepostalcode("1011 AB");
        seller.setVatNumber("NL856611190B01");
        var currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("EUR"));
        seller.setCurrency(currency);
        var service = new OrderServiceImpl(mock(OrderRepository.class), null);
        var config = new TaxConfiguration();
        for (String code : List.of("30", "48", "49", "57", "58", "59")) {
            config.setEinvoicingSandboxInputs(Map.of("country", "NL", "nlUblVersion", version,
                    "nlPaymentMeans", code, "nlPurchaseOrder", "PO-42 & 43"));
            var xml = service.renderCountryProfileExample(seller, config, Route.NETHERLANDS_B2G);
            var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class,
                    "dutchInvoice", doc.getDocumentElement(), true));
            assertEquals(version, doc.getElementsByTagNameNS("*", "UBLVersionID").item(0).getTextContent());
            assertEquals(code, doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
            assertEquals("PO-42 & 43", doc.getElementsByTagNameNS("*", "OrderReference").item(0).getTextContent().strip());
            assertEquals("AUTH-DEPT-123", doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
            assertEquals("48".equals(code) ? 1 : 0, doc.getElementsByTagNameNS("*", "CardAccount").getLength());
            if ("48".equals(code)) {
                assertEquals("4242", doc.getElementsByTagNameNS("*", "PrimaryAccountNumberID").item(0).getTextContent());
            }
            assertEquals(List.of("30", "58").contains(code) ? 1 : 0,
                    doc.getElementsByTagNameNS("*", "PayeeFinancialAccount").getLength());
            assertEquals(List.of("49", "59").contains(code) ? 1 : 0,
                    doc.getElementsByTagNameNS("*", "PaymentMandate").getLength());
            doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).setTextContent("10");
            assertEquals(Boolean.FALSE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class,
                    "dutchInvoice", doc.getDocumentElement(), true));
        }
    }

    private void verifyDutch(org.w3c.dom.Document doc, String expectedCode, boolean sample) {
        assertEquals(Boolean.TRUE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class, "dutchInvoice", doc.getDocumentElement(), sample));
        for (String id : List.of("CustomizationID", "ProfileID")) {
            assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS("*", id).item(0).getTextContent());
        }
        assertEquals("GENERIC_PEPPOL_UBL_NL_1p0p0", doc.getElementsByTagNameNS("*", "Receiver").item(0).getTextContent());
        assertEquals("380", doc.getElementsByTagNameNS("*", "InvoiceTypeCode").item(0).getTextContent());
        assertEquals(expectedCode, doc.getElementsByTagNameNS("*", "PaymentMeansCode").item(0).getTextContent());
        for (String absent : List.of("SdIReceiverCode", "TransmissionFormatCode", "TaxLevelCode", "PaymentTermsCode",
                "CountrySubentity", "PaymentMandate", "CardAccount", "PriceExtension", "ItemPriceExtension")) {
            assertEquals(0, doc.getElementsByTagNameNS("*", absent).getLength(), absent);
        }
        assertEquals(1, doc.getElementsByTagNameNS("*", "TaxTotal").getLength());
        assertEquals(1, doc.getElementsByTagNameNS("*", "ClassifiedTaxCategory").getLength());
        assertEquals(1, doc.getElementsByTagNameNS("*", "TaxInclusiveAmount").getLength());
        for (int i = 0; i < 2; i++) {
            var endpoint = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "EndpointID").item(i);
            assertEquals("9930", endpoint.getAttribute("schemeID"));
            assertEquals(i == 0 ? "VERTEX_PROD_END2END_COR_A_UNIT1" : "VERTEX_PROD_SALES_COR_A_UNIT1", endpoint.getTextContent());
            var tax = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "PartyTaxScheme").item(i);
            assertEquals(i == 0 ? "NL856611190B01" : "NL001474273B01",
                    tax.getElementsByTagNameNS("*", "CompanyID").item(0).getTextContent());
            var legal = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "PartyLegalEntity").item(i);
            var id = (org.w3c.dom.Element) legal.getElementsByTagNameNS("*", "CompanyID").item(0);
            assertEquals(i == 0 ? "0106" : "0190", id.getAttribute("schemeID"));
            assertEquals(i == 0 ? "12345678" : "00000001876543210000", id.getTextContent());
            for (String field : List.of("StreetName", "CityName", "PostalZone", "RegistrationName")) {
                assertFalse(doc.getElementsByTagNameNS("*", field).item(i).getTextContent().isBlank(), field);
            }
        }
    }

    @org.junit.jupiter.api.Test
    void irelandProfileProvidesOnlySandboxRouting() {
        assertEquals("", HardcodedValueFetcher.getHardcodedValue("IE", "Sender"));
        assertEquals("", HardcodedValueFetcher.getHardcodedValue("IE", "Receiver"));
        assertEquals(Route.IRELAND_B2G.receiver(), HardcodedValueFetcher.sandboxValue("IE", "Receiver"));
        assertEquals("", HardcodedValueFetcher.sandboxValue("IE", "ReceiverDetails"));
        assertEquals("", HardcodedValueFetcher.sandboxValue("IE", "CustomizationID"));
        for (String party : List.of("Sender", "Receiver")) {
            assertTrue(PeppolCheckoutInvoice.validEndpoint(PeppolCheckoutInvoice.Country.IE,
                    HardcodedValueFetcher.sandboxValue("IE", party + "EndpointIDSchemeID"),
                    HardcodedValueFetcher.sandboxValue("IE", party + "EndpointID")));
        }
    }

    @org.junit.jupiter.api.Test
    void dutchRegisteredAliasesAreOnlyUsedForTestInvoices() {
        assertEquals("9944", HardcodedValueFetcher.getHardcodedValue("NL", "SenderEndpointIDSchemeID"));
        assertEquals("NL856611190B01", HardcodedValueFetcher.getHardcodedValue("NL", "SenderEndpointID"));
        assertEquals("9944", HardcodedValueFetcher.getHardcodedValue("NL", "ReceiverEndpointIDSchemeID"));
        assertEquals("NL001474273B01", HardcodedValueFetcher.getHardcodedValue("NL", "ReceiverEndpointID"));
        assertEquals("TEST-NL-PO-001", HardcodedValueFetcher.getHardcodedValue("NL", "BuyerReference"));
    }

    @org.junit.jupiter.api.Test
    void dutchBusinessIsHistoricalOnly() {
        assertNull(CountryProfileInvoice.route("NL", false));
        assertEquals(Route.NETHERLANDS_B2G, CountryProfileInvoice.route("NL", true));
        String stored = "NL_B2B_PROFILE_SANDBOX:" + UUID.randomUUID();
        var ref = SandboxInvoiceReference.parse(stored);
        assertEquals(Route.NETHERLANDS_B2B, ref.route());
        assertEquals(stored, ref.storedValue());
        assertThrows(IllegalArgumentException.class, () -> new VertexFranceSandbox(null).submitCountryProfile(
                ref.route(), new byte[0], 42));
        assertTrue(CountryProfileInvoice.validEndpoint("NL", "0106", "12345678"));
        assertTrue(CountryProfileInvoice.validEndpoint("NL", "0190", "00000001876543210000"));
        assertFalse(CountryProfileInvoice.validEndpoint("NL", "0106", "NL856611190B01"));
        assertFalse(CountryProfileInvoice.validEndpoint("NL", "9944", "VERTEX_TEST"));
        assertFalse(CountryProfileInvoice.validEndpoint("NL", "9930", "RANDOM_ALIAS"));
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.validateDutchBuyer(
                "9930", "VERTEX_PROD_END2END_COR_A_UNIT1", "NL001474273B01"));
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.validateDutchBuyer(
                "9930", "VERTEX_PROD_SALES_COR_A_UNIT1", "NL123456789B01"));
        assertFalse(CountryProfileInvoice.validEndpoint("NL", "9999", "12345678"));
        assertThrows(IllegalArgumentException.class, () -> CountryProfileInvoice.validateDutchBuyer(
                "9944", "NL001474273B01", "NL123456789B01"));
    }

    private static void verifyItalyXml(org.w3c.dom.Document doc, Route route, String sdi) {
        String vrbl = "urn:vertexinc:vrbl:ExtensionComponent:1";
        String basic = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
        assertEquals("GENERIC_IT_FatturaPA_1p2p2", doc.getElementsByTagNameNS(vrbl, "Receiver").item(0).getTextContent());
        assertEquals(route.authority() ? "VRBL:IT:FPA12" : "VRBL:IT:FPR12",
                doc.getElementsByTagNameNS(vrbl, "TransmissionFormatCode").item(0).getTextContent());
        assertEquals(sdi, doc.getElementsByTagNameNS(vrbl, "SdIReceiverCode").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS(basic, "CustomizationID").item(0).getTextContent());
        assertEquals("urn:vertexinc:vrbl:billing:1", doc.getElementsByTagNameNS(basic, "ProfileID").item(0).getTextContent());
        assertEquals("VRBL:IT:TD01", doc.getElementsByTagNameNS(basic, "InvoiceTypeCode").item(0).getTextContent());
        assertEquals("VRBL:IT:RF01", doc.getElementsByTagNameNS(basic, "TaxLevelCode").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS(basic, "EndpointID").getLength());
        assertEquals(0, doc.getElementsByTagNameNS(vrbl, "ReceiverDetails").getLength());
        assertEquals("VRBL:IT:TP02", doc.getElementsByTagNameNS(vrbl, "PaymentTermsCode").item(0).getTextContent());
        assertEquals("VRBL:IT:MP08", doc.getElementsByTagNameNS(basic, "PaymentMeansCode").item(0).getTextContent());
        assertEquals(0, doc.getElementsByTagNameNS("*", "PayeeFinancialAccount").getLength());
        assertEquals(2, doc.getElementsByTagNameNS(basic, "PostalZone").getLength());
        assertEquals(1, doc.getElementsByTagNameNS(vrbl, "PriceAmountBeforeAllowanceCharge").getLength());
    }

    private void verifyCheckout(OrderServiceImpl service, MerchantStore seller, TaxConfiguration config,
                                SandboxInvoiceReference ref, PaymentType type) throws Exception {
        var route = ref.route();
        config.setPeppolCheckoutPreview(false);
        config.setPeppolCheckoutSandbox(true);
        var billing = new Billing();
        billing.setCountry(seller.getCountry());
        billing.setCompany("Checkout organization");
        if ("MY".equals(route.country())) {
            var zone = new com.salesmanager.core.model.reference.zone.Zone();
            zone.setCode("MY-10");
            billing.setZone(zone);
            billing.setCity("Shah Alam");
        }
        billing.setBuyerType(route.authority() ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS);
        billing.setBuyerReference(route.authority() ? "AUTH-421" : null);
        billing.setVatNumber("TEST-123");
        if (route == Route.NETHERLANDS_B2G) {
            billing.setVatNumber("NL001474273B01");
            billing.setAddress("Voorbeeldstraat 1");
            billing.setCity("Amsterdam");
            billing.setPostalCode("1011 AB");
        }
        billing.setIsVatValid("true");
        billing.setPeppolScheme(HardcodedValueFetcher.sandboxValue(route.country(), "ReceiverEndpointIDSchemeID"));
        billing.setPeppolEndpoint(HardcodedValueFetcher.sandboxValue(route.country(), "ReceiverEndpointID"));
        boolean sweden = route == Route.SWEDEN_B2G;
        boolean italy = "IT".equals(route.country());
        if (italy) {
            billing.setVatNumber(route.authority() ? "IT00123456789" : "12345678901");
            billing.setAddress("2 Example Street");
            billing.setCity("Rome");
            billing.setPostalCode("00100");
            billing.setBuyerReference(null);
            billing.setPeppolScheme("9920");
            billing.setPeppolEndpoint(route.authority() ? "  abc123 " : " abc1234 ");
        }
        if (sweden) {
            billing.setVatNumber(null);
            billing.setAddress("2 Example Street");
            billing.setCity("Stockholm");
            billing.setPostalCode("115 21");
            billing.setPeppolScheme("0088");
            billing.setPeppolEndpoint("7300010000001");
        }
        if (route == Route.NETHERLANDS_B2G && type == PaymentType.MONEYORDER) {
            config.setPeppolCheckoutSellerScheme("9944");
            config.setPeppolCheckoutSellerEndpoint(seller.getVatNumber());
            billing.setPeppolScheme("9944");
            billing.setPeppolEndpoint(billing.getVatNumber());
        }
        var customer = new Customer();
        customer.setBilling(billing);
        var storefront = new MerchantStore(1, "DEFAULT", "Headquarters");
        var usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        storefront.setCurrency(usd);
        var order = new Order();
        order.setMerchant(storefront);
        order.setInvoiceMerchant(seller);
        order.setPaymentType(type);
        order.setBilling(billing);
        var rule = com.salesmanager.core.business.services.order.InvoiceClassificationRule.forRoute(
                seller.getCountry().getIsoCode(), billing.getBuyerType());
        if (rule != null && rule.required) {
            order.setInvoiceLineCodes(new com.salesmanager.core.business.services.order.InvoiceLineCodes(
                    rule, Map.of("CB100", rule.retailExample())).snapshot());
        }
        if ("MY".equals(route.country())) {
            var delivery = new com.salesmanager.core.model.common.Delivery();
            delivery.setCountry(seller.getCountry());
            delivery.setAddress("1 Jalan Test");
            delivery.setCity("Johor Bahru");
            delivery.setPostalCode("80000");
            var zone = new com.salesmanager.core.model.reference.zone.Zone();
            zone.setCode("MY-01");
            delivery.setZone(zone);
            order.setDelivery(delivery);
        }
        order.setId(type == PaymentType.COD ? 2002L : 2001L);
        order.setDatePurchased(new Date());
        order.setCurrency(usd);
        order.setTotal(new BigDecimal(sweden ? "12.50" : "12.00"));
        var calc = new VtxTaxCalc();
        calc.data = new VtxTaxCalcResp();
        calc.physicalOriginCountry = route.country();
        calc.destinationCountry = route.country();
        var line = new LineItem();
        line.product = new Product();
        line.product.value = "CB100";
        line.product.productClass = "Test item";
        line.quantity = new Quantity();
        line.quantity.value = 1;
        line.extendedPrice = BigDecimal.TEN;
        var vat = new VtxTaxItem();
        vat.nominalRate = sweden ? 0.25 : 0.2;
        vat.taxable = 10.0;
        vat.calculatedTax = sweden ? 2.5 : 2.0;
        line.setTaxes(new ArrayList<>(List.of(vat)));
        calc.data.getlineItems().add(line);

        var taxes = mock(TaxServiceVtx.class);
        when(taxes.getTaxConfiguration(seller)).thenReturn(config);
        var conversion = new Invoice();
        conversion.currency_code = seller.getCurrency().getCode();
        conversion.amount = new BigDecimal("24.00");
        when(taxes.currencyConversion(eq(storefront), eq(route.country()), any(), eq(order.getTotal()))).thenReturn(conversion);
        var sandbox = mock(VertexFranceSandbox.class);
        var receipt = new VertexFranceSandbox.Submission(ref.messageId(), "test receipt");
        when(sandbox.submitCountryProfile(eq(route), any(byte[].class), eq(seller.getId()), eq(config))).thenReturn(receipt);
        ReflectionTestUtils.setField(service, "taxService", taxes);
        ReflectionTestUtils.setField(service, "franceSandbox", sandbox);
        for (int attempt = 0; attempt < 2; attempt++) {
            ReflectionTestUtils.invokeMethod(service, "processElectronicInvoice", order, customer, calc, seller, null, false);
        }
        assertEquals(ref, SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("test receipt", order.getEInvoiceRestCall());
        assertSame(usd, order.getCurrency());
        var payload = ArgumentCaptor.forClass(byte[].class);
        verify(sandbox).submitCountryProfile(eq(route), payload.capture(), eq(seller.getId()), eq(config));
        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(payload.getValue()));
        if (italy) {
            verifyItalyXml(doc, route, route.authority() ? "ABC123" : "ABC1234");
            assertEquals(0, doc.getElementsByTagNameNS("*", "BuyerReference").getLength());
            assertEquals(route.authority() ? 2 : 1, doc.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
            if (!route.authority()) {
                var partyId = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "PartyIdentification").item(0);
                var id = (org.w3c.dom.Element) partyId.getElementsByTagNameNS("*", "ID").item(0);
                assertEquals("0210", id.getAttribute("schemeID"));
                assertEquals("12345678901", id.getTextContent());
            }
            billing.setPeppolEndpoint(route.authority() ? "ABC1234" : "ABC123");
            assertThrows(IllegalArgumentException.class, () -> ReflectionTestUtils.invokeMethod(
                    service, "renderProfileInvoice", order, customer, calc, seller, config, route, Map.of(), null));
        }
        if (sweden) {
            verifySwedishXml(doc, "0088", "7300010000001", "25", "24.00");
            assertEquals(1, doc.getElementsByTagNameNS("*", "PartyTaxScheme").getLength());
        }
        if (route == Route.NETHERLANDS_B2G) {
            String expected = type == PaymentType.CREDITCARD ? "48" : type == PaymentType.DIRECTBANK ? "30" : "57";
            verifyDutch(doc, expected, false);
            assertSame(type, order.getPaymentType());
            assertEquals("2.1", doc.getElementsByTagNameNS("*", "UBLVersionID").item(0).getTextContent());
            var accounts = doc.getElementsByTagNameNS("*", "PayeeFinancialAccount");
            assertEquals(type == PaymentType.DIRECTBANK ? 1 : 0, accounts.getLength());
            if (type == PaymentType.DIRECTBANK) assertEquals("NL91ABNA0417164300", accounts.item(0).getTextContent().strip());
            var references = doc.getElementsByTagNameNS("*", "OrderReference");
            if ("57".equals(expected)) {
                assertEquals(type == PaymentType.COD ? "TEST-NL-PO-2002" : "TEST-NL-PO-2001",
                        references.item(0).getTextContent().strip());
                references.item(0).getParentNode().removeChild(references.item(0));
                assertEquals(Boolean.FALSE, ReflectionTestUtils.invokeMethod(VertexFranceSandbox.class,
                        "dutchInvoice", doc.getDocumentElement(), false));
            } else assertEquals(0, references.getLength());
            assertFalse(doc.getDocumentElement().getTextContent().contains("SAMPLE-ONLY"));
        }
        assertEquals(conversion.currency_code, doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertEquals("24.00", doc.getElementsByTagNameNS("*", "PayableAmount").item(0).getTextContent());
        if (rule != null && rule.required) {
            var classification = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "ItemClassificationCode").item(0);
            assertEquals("MY".equals(route.country()) ? "VRBL:MY:CLASS" : "STI", classification.getAttribute("listID"));
            assertEquals("MY".equals(route.country()) ? "022" : "15982000-5", classification.getTextContent());
        }
        if ("MY".equals(route.country())) {
            var supplier = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0);
            var buyer = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0);
            var delivery = (org.w3c.dom.Element) doc.getElementsByTagNameNS("*", "DeliveryLocation").item(0);
            assertEquals("VRBL:MY:14", supplier.getElementsByTagNameNS("*", "CountrySubentityCode").item(0).getTextContent());
            assertEquals("VRBL:MY:10", buyer.getElementsByTagNameNS("*", "CountrySubentityCode").item(0).getTextContent());
            assertEquals("VRBL:MY:01", delivery.getElementsByTagNameNS("*", "CountrySubentityCode").item(0).getTextContent());
            assertEquals("Johor Bahru", delivery.getElementsByTagNameNS("*", "CityName").item(0).getTextContent());
            assertEquals("80000", delivery.getElementsByTagNameNS("*", "PostalZone").item(0).getTextContent());
            assertEquals("Shah Alam", buyer.getElementsByTagNameNS("*", "CityName").item(0).getTextContent());
        }
        if (route.authority() && !italy) {
            assertEquals("AUTH-421", doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
        }
    }
}
