package com.salesmanager.shop.store.controller.order.facade;

import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.InvoiceClassificationCatalog;
import com.salesmanager.core.business.services.order.InvoiceClassificationRule;
import com.salesmanager.core.business.services.order.InvoiceLineCodes;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.model.order.ShopOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.ServletRequestDataBinder;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GermanyCheckoutBuyerTest {
    @Test
    void malaysiaValidatesSellerAndBothSelectedStatesBeforeCommit() {
        store.getCountry().setIsoCode("MY");
        store.setStorestateprovince("Kuala Lumpur");
        billing.setCountry("MY");
        billing.setZone("MY-10");
        billing.setBuyerType(InvoiceBuyerType.BUSINESS);
        var delivery = new Address();
        delivery.setCountry("MY");
        delivery.setZone("MY-01");
        order.getCustomer().setDelivery(delivery);
        order.setShipToDeliveryAddress(true);
        assertFalse(order.isShipToBillingAdress());
        facade.validateMalaysiaStates(order, store, errors, messages);
        assertFalse(errors.hasErrors());
        store.setStorestateprovince("unknown");
        billing.setZone("MY-17");
        delivery.setZone("US-CA");
        facade.validateMalaysiaStates(order, store, errors, messages);
        assertTrue(errors.hasGlobalErrors());
        assertTrue(errors.hasFieldErrors("customer.billing.stateProvince"));
        assertTrue(errors.hasFieldErrors("customer.delivery.stateProvince"));
        order.setShipToDeliveryAddress(false);
        assertTrue(order.isShipToBillingAdress());
    }

    private final MerchantStore store = new MerchantStore();
    private final Address billing = new Address();
    private final OrderFacadeImpl facade = new OrderFacadeImpl();
    private final TaxConfiguration configuration = new TaxConfiguration();
    private final ShopOrder order = new ShopOrder();
    private final BeanPropertyBindingResult errors = new BeanPropertyBindingResult(order, "order");
    private final Map<String, String> messages = new LinkedHashMap<>();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void italyCheckoutUsesSdIWithoutAPeppolScheme(boolean authority) throws Exception {
        store.getCountry().setIsoCode("IT");
        billing.setCountry("IT");
        configuration.setPeppolCheckoutPreview(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", "IT"));
        billing.setCompany("Example organization");
        billing.setAddress("2 Example Street");
        billing.setCity("Rome");
        billing.setPostalCode("00100");
        billing.setVatNumber(authority ? "12345678901" : "IT02188520544");
        billing.setBuyerType(authority ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS);
        endpoint("9920", authority ? " abc123 " : " abc1234 ");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors(), errors::toString);
        assertNull(billing.getPeppolScheme());
        assertEquals(authority ? "ABC123" : "ABC1234", billing.getPeppolEndpoint());

        billing.setPeppolEndpoint(authority ? "ABC1234" : "ABC123");
        billing.setVatNumber("invalid");
        billing.setPostalCode("001");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
        assertTrue(errors.hasFieldErrors("customer.billing.address"));
    }

    @Test
    void swedishCheckoutAcceptsGovernmentWithoutVatAndRejectsInvalidRouting() throws Exception {
        store.getCountry().setIsoCode("SE");
        billing.setCountry("SE");
        configuration.setPeppolCheckoutPreview(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", "SE"));
        billing.setCompany("Example public authority");
        billing.setAddress("2 Example Street");
        billing.setCity("Stockholm");
        billing.setPostalCode("115 21");
        billing.setBuyerType(InvoiceBuyerType.BUSINESS);
        endpoint("0007", "1111111322");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertNull(billing.getBuyerType());
        assertNull(billing.getPeppolEndpoint());
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setBuyerReference("AUTH-42");
        endpoint("0007", "1111111322");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors(), errors::toString);
        endpoint("0088", "7300010000002");
        billing.setBuyerReference(" ");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
    }

    @Test
    void dutchCheckoutRequiresAnAuthorityWithAValidEndpoint() throws Exception {
        store.getCountry().setIsoCode("NL");
        billing.setCountry("NL");
        configuration.setPeppolCheckoutPreview(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", "NL"));
        billing.setCompany("Gemeente");
        billing.setVatNumber("NL001474273B01");
        billing.setBuyerType(InvoiceBuyerType.BUSINESS);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertNull(billing.getBuyerType());
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setBuyerReference("NL-PO-21");
        endpoint("0190", "00000001876543210000");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors());
        endpoint("9944", "VERTEX_TEST");
        billing.setBuyerReference(" ");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
    }

    @Test
    void validatesSerbianBusinessRegistrationAndDerivesTheEndpoint() throws Exception {
        store.getCountry().setIsoCode("RS");
        configuration.setPeppolCheckoutPreview(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", "RS"));
        billing.setCountry("RS");
        billing.setCompany("Example buyer");
        billing.setAddress("2 Example Street");
        billing.setCity("Belgrade");
        billing.setPostalCode("11000");
        billing.setVatNumber("RS234567894");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.companyRegistrationNumber"));

        billing.setCompanyRegistrationNumber(" 01234560 ");
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors(), valid::toString);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertEquals("01234560", billing.getCompanyRegistrationNumber());
        assertEquals("9948", billing.getPeppolScheme());
        assertEquals("234567894", billing.getPeppolEndpoint());

        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        var government = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, government, new LinkedHashMap<>());
        assertTrue(government.hasFieldErrors("customer.billing.buyerType"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CREDITCARD", "MONEYORDER", "COD", "PAYPAL", "INVOICE", "DIRECTBANK", "FREE", "UNKNOWN"})
    void validatesDutchPaymentBeforeOrderPlacement(String method) throws Exception {
        store.getCountry().setIsoCode("NL");
        billing.setCountry("NL");
        configuration.setPeppolCheckoutPreview(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", "NL", "nlPaymentMeans", "48"));
        billing.setCompany("Gemeente");
        billing.setVatNumber("NL001474273B01");
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setBuyerReference("AUTH-21");
        endpoint("0190", "00000001876543210000");
        var taxes = mock(TaxServiceVtx.class);
        when(taxes.checkoutInvoiceSeller(store)).thenReturn(store);
        when(taxes.getTaxConfiguration(store)).thenReturn(configuration);
        ReflectionTestUtils.setField(facade, "taxService", taxes);
        order.setPaymentMethodType(method);
        facade.validateCheckoutInvoice(order, store, errors, messages);
        boolean rejected = List.of("FREE", "UNKNOWN", "DIRECTBANK").contains(method);
        assertEquals(rejected, errors.hasErrors(), errors::toString);
        assertEquals(rejected, messages.containsKey("invoicePayment"));
        if (method.equals("DIRECTBANK")) {
            configuration.setPeppolCheckoutPayeeIban("NL91ABNA0417164300");
            var valid = new BeanPropertyBindingResult(order, "order");
            facade.validateCheckoutInvoice(order, store, valid, new LinkedHashMap<>());
            assertFalse(valid.hasErrors(), valid::toString);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        Country germany = new Country();
        germany.setIsoCode("DE");
        store.setCountry(germany);
        billing.setCountry("DE");
        PersistableCustomer customer = new PersistableCustomer();
        customer.setBilling(billing);
        order.setCustomer(customer);
        configuration.setGermanyInvoicePreview(true);
        TaxServiceVtx taxService = mock(TaxServiceVtx.class);
        when(taxService.getTaxConfiguration(store)).thenReturn(configuration);
        ReflectionTestUtils.setField(facade, "taxService", taxService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DE", "BE", "AE"})
    void summaryCheckboxOverridesBusinessVatAndCanBeCleared(String country) throws Exception {
        store.getCountry().setIsoCode(country);
        billing.setCountry(country);
        configuration.setPeppolCheckoutSandbox(true);
        billing.setCompany("Test Organization");
        billing.setBuyerReference("PO-42");
        billing.setLeitwegId("99-112345-73");
        switch (country) {
            case "BE" -> {
                billing.setVatNumber("BE0999000228");
                endpoint("0208", "0999000228");
            }
            case "AE" -> {
                billing.setVatNumber("100000000000003");
                endpoint("0235", "1234567890");
            }
            default -> {
                billing.setVatNumber("DE123456788");
                endpoint("9930", "DE123456788");
            }
        }
        bindSummaryCheckbox(true);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, true, errors, messages);
        assertFalse(errors.hasErrors(), messages::toString);
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, billing.getBuyerType());

        bindSummaryCheckbox(false);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, true, errors, messages);
        assertFalse(errors.hasErrors(), messages::toString);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertEquals("BE".equals(country) ? "PO-42" : null, billing.getBuyerReference());
        assertNull(billing.getLeitwegId());
    }

    private void bindSummaryCheckbox(boolean checked) {
        var request = new MockHttpServletRequest();
        request.addParameter("_customer.billing.buyerType", "on");
        if (checked) request.addParameter("customer.billing.buyerType", "PUBLIC_AUTHORITY");
        var binder = new ServletRequestDataBinder(order, "order");
        binder.bind(request);
        assertFalse(binder.getBindingResult().hasErrors());
    }

    @ParameterizedTest
    @ValueSource(strings = {"MX", "SK"})
    void sellerWithoutGovernmentInvoicingRejectsGovernmentSelection(String country) throws Exception {
        store.getCountry().setIsoCode(country);
        billing.setCountry(country);
        configuration.setPeppolCheckoutSandbox(!"SK".equals(country));
        configuration.setCroatiaCheckoutSandbox(true);
        billing.setCompany("Test Organization");
        bindSummaryCheckbox(true);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerType"));
    }

    @Test
    void authorityRequiresDomesticBillingAndDelivery() throws Exception {
        bindSummaryCheckbox(true);
        billing.setCountry("BE");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerType"));

        billing.setCountry("DE");
        var delivery = new Address();
        delivery.setCountry("BE");
        order.getCustomer().setDelivery(delivery);
        order.setShipToDeliveryAddress(true);
        var separate = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanCheckoutVat(order, true, separate, messages);
        assertTrue(separate.hasFieldErrors("customer.billing.buyerType"));
    }

    @Test
    void uncheckedGovernmentOnlyCheckoutDoesNotInferAnAuthorityFromCompanyOrVat() throws Exception {
        store.getCountry().setIsoCode("GB");
        billing.setCountry("GB");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setCompany("Test Organization");
        billing.setVatNumber("GB123456789");
        bindSummaryCheckbox(false);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors());
        assertNull(billing.getBuyerType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GR", "MY", "NL", "PT", "RO", "SA", "SE"})
    void countryProfilesUseTheSelectedBuyerAndRequireGovernmentReferences(String code) throws Exception {
        store.getCountry().setIsoCode(code);
        billing.setCountry(code);
        configuration.setPeppolCheckoutSandbox(true);
        configuration.setEinvoicingSandboxInputs(Map.of("country", code));
        billing.setCompany("Test buyer");
        billing.setVatNumber("NL".equals(code) ? "NL001474273B01" : "TEST123");
        if ("NL".equals(code)) endpoint("9944", billing.getVatNumber());
        else if ("GR".equals(code)) {
            billing.setVatNumber("EL987654324");
            billing.setAddress("2 Example Street");
            billing.setCity("Athens");
            billing.setPostalCode("105 58");
            endpoint("9933", "997001671");
        }
        else if ("PT".equals(code)) {
            billing.setVatNumber("PT987654322");
            billing.setAddress("2 Example Street");
            billing.setCity("Amadora");
            billing.setPostalCode("2610-011");
            endpoint("0002", "legacy-endpoint");
        }
        else if ("RO".equals(code)) {
            billing.setVatNumber(" 87654329 ");
            billing.setAddress("2 Example Street");
            billing.setCity("Constanta");
            billing.setPostalCode("900001");
            billing.setStateProvince("RO-CT");
            endpoint("9947", "old-endpoint");
        }
        else if ("SE".equals(code)) {
            billing.setVatNumber("SE111111132200");
            billing.setAddress("2 Example Street");
            billing.setCity("Stockholm");
            billing.setPostalCode("115 21");
            endpoint("0007", "1111111322");
        }
        else endpoint("0088", "1234567890128");
        bindSummaryCheckbox(true);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
        var valid = new BeanPropertyBindingResult(order, "order");
        billing.setBuyerReference("PO-441");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, billing.getBuyerType());
        if ("RO".equals(code)) {
            assertEquals("87654329", billing.getVatNumber());
            assertNull(billing.getPeppolScheme());
            assertNull(billing.getPeppolEndpoint());
            billing.setStateProvince("RO-B");
            var invalid = new BeanPropertyBindingResult(order, "order");
            facade.validateGermanyBuyer(billing, store, invalid, new LinkedHashMap<>());
            assertTrue(invalid.hasFieldErrors("customer.billing.address"));
            billing.setStateProvince("RO-CT");
        }
        if ("PT".equals(code)) {
            assertNull(billing.getPeppolScheme());
            assertNull(billing.getPeppolEndpoint());
            billing.setVatNumber("PT987654321");
            var invalid = new BeanPropertyBindingResult(order, "order");
            facade.validateGermanyBuyer(billing, store, invalid, new LinkedHashMap<>());
            assertTrue(invalid.hasFieldErrors("customer.billing.vatNumber"));
            billing.setVatNumber("PT987654322");
        }
        bindSummaryCheckbox(false);
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
        assertNull(billing.getBuyerReference());
        if (List.of("GR", "NL", "PT", "SE").contains(code)) assertNull(billing.getBuyerType());
        else assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void mexicoCheckoutUsesTheDedicatedRfcInsteadOfTheGenericVatInput(boolean authority) throws Exception {
        store.getCountry().setIsoCode("MX");
        billing.setCountry("MX");
        configuration.setMexicoCheckoutSandbox(true);
        billing.setCompany("Mexican buyer");
        bindSummaryCheckbox(authority);
        endpoint("0192", "stale");
        billing.setVatNumber(",BUY010101B12");
        billing.setMexicoCfdiRfc("BUY010101B12");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors());
        assertEquals("BUY010101B12", billing.getVatNumber());
        assertEquals(authority ? InvoiceBuyerType.PUBLIC_AUTHORITY : InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertNull(billing.getPeppolScheme());
        assertNull(billing.getPeppolEndpoint());
        facade.validateGermanCheckoutVat(order, null, errors, messages);
        assertFalse(errors.hasErrors());

        billing.setMexicoCfdiRfc("invalid");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.mexicoCfdiRfc"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"HR", "FR", "MX"})
    void nonPeppolRoutesKeepBusinessTypeAndRequireLocalIdentifiers(String code) throws Exception {
        store.getCountry().setIsoCode(code);
        billing.setCountry(code);
        configuration.setCroatiaCheckoutPreview(true);
        configuration.setMexicoCheckoutPreview(true);
        configuration.setFranceB2bPreview(true);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertNull(billing.getBuyerType());
        assertFalse(errors.hasErrors());
        billing.setCompany("Company UK Ltd");
        billing.setVatNumber("HR".equals(code) ? "HR65782857021" : "FR12345678901");
        billing.setMexicoCfdiRfc("BUY010101B12");
        endpoint("0088", "stale");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertNull(billing.getPeppolEndpoint());
        assertFalse(errors.hasErrors(), messages::toString);
        billing.setVatNumber("HR".equals(code) ? "HR12345678901" : null);
        billing.setMexicoCfdiRfc(null);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing." + ("MX".equals(code) ? "mexicoCfdiRfc" : "vatNumber")));
    }

    @Test
    void croatianPickupChecksTheDefaultCatalogBeforePayment() throws Exception {
        var hq = new MerchantStore(1, "DEFAULT", "Vertex HQ");
        store.getCountry().setIsoCode("HR");
        store.setVatNumber("HR82101375789");
        billing.setCountry("HR");
        billing.setCompany("Company UK Ltd");
        billing.setVatNumber("HR65782857021");
        configuration.setCroatiaCheckoutSandbox(true);
        configuration.setCroatiaCheckoutKpd("CB100=47.25.20");
        var product = new Product();
        product.setSku("CB101");
        var item = new ShoppingCartItem();
        item.setProduct(product);
        order.setShoppingCartItems(List.of(item));
        order.setShippingModule("storePickUp");
        var taxes = mock(TaxServiceVtx.class);
        when(taxes.checkoutInvoiceSeller(hq)).thenReturn(store);
        when(taxes.getTaxConfiguration(store)).thenReturn(configuration);
        ReflectionTestUtils.setField(facade, "taxService", taxes);
        var catalog = mock(InvoiceClassificationCatalog.class);
        ReflectionTestUtils.setField(facade, "invoiceCodes", catalog);
        var rule = InvoiceClassificationRule.HR;
        when(catalog.resolve(hq, store, "HR", InvoiceBuyerType.BUSINESS, configuration,
                List.of("CB101"), order.getOrderTotalSummary(), "storePickUp"))
                .thenThrow(new IllegalArgumentException("Missing Croatia KPD for CB101"))
                .thenReturn(new InvoiceLineCodes(rule, Map.of("CB101", rule.validate("47.25.20", "C62"))));
        try (var fields = org.mockito.Mockito.mockStatic(HardcodedValueFetcher.class)) {
            fields.when(() -> HardcodedValueFetcher.sandboxValue("HR", "AccountingCustomerPartyVAT")).thenReturn("65782857021");
            facade.validateCheckoutInvoice(order, hq, errors, messages);
            assertEquals("Missing Croatia KPD for CB101", messages.get("invoiceClassification"));
            assertTrue(errors.hasGlobalErrors());
            var valid = new BeanPropertyBindingResult(order, "order");
            facade.validateCheckoutInvoice(order, hq, valid, new LinkedHashMap<>());
            assertFalse(valid.hasErrors(), valid::toString);
            assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        }
    }

    @Test
    void derivesBusinessWithoutASelectionAndIgnoresAClientVatClaim() throws Exception {
        billing.setCompany("Test Business");
        billing.setVatNumber("DE123456788");
        billing.setPeppolScheme("9930");
        billing.setPeppolEndpoint("DE123456788");
        billing.setIsVatValid("true");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertFalse(errors.hasErrors());

        facade.validateGermanCheckoutVat(order, null, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
        assertNull(billing.getIsVatValid());

        facade.validateGermanCheckoutVat(order, true,
                new BeanPropertyBindingResult(order, "order"), new LinkedHashMap<>());
        assertEquals("true", billing.getIsVatValid());
    }

    @Test
    void blankOrganizationIsPersonalAndPartiallyFilledOrganizationMustBeCompleted() throws Exception {
        billing.setBuyerType(InvoiceBuyerType.BUSINESS);
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertNull(billing.getBuyerType());
        assertFalse(errors.hasErrors());

        billing.setCompany("Test Business");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
        assertNull(billing.getBuyerType());

        billing.setCompany(null);
        billing.setVatNumber("DE123456788");
        var missingBusiness = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, missingBusiness, new LinkedHashMap<>());
        assertTrue(missingBusiness.hasFieldErrors("customer.billing.company"));
        assertNull(billing.getBuyerType());
    }

    @Test
    void belgianBusinessUsesVerifiedVatAndAnEnterpriseEndpoint() throws Exception {
        configureBelgium();
        billing.setCompany("Test Business");
        billing.setVatNumber("BE0999000228");
        billing.setPeppolScheme("0208");
        billing.setPeppolEndpoint("0999000228");

        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertFalse(errors.hasErrors());
        facade.validateGermanCheckoutVat(order, true, errors, messages);
        assertEquals("true", billing.getIsVatValid());

        billing.setPeppolEndpoint("0999000200");
        billing.setVatNumber("BE0999000200");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
    }

    @Test
    void belgianAuthorityRequiresItsBuyerReferenceAndCanOmitVat() throws Exception {
        configureBelgium();
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        billing.setPeppolScheme("0208");
        billing.setPeppolEndpoint("0999000228");
        billing.setBuyerReference("  PO-TEST-123  ");
        billing.setLeitwegId("99-112345-73");

        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, null, errors, messages);
        assertFalse(errors.hasErrors());
        assertEquals("PO-TEST-123", billing.getBuyerReference());
        assertNull(billing.getLeitwegId());

        billing.setBuyerReference(" ");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
    }

    @Test
    void spanishBuyerUsesBusinessVatAndPeppolEndpoint() throws Exception {
        store.getCountry().setIsoCode("ES");
        billing.setCountry("ES");
        configuration.setPeppolCheckoutPreview(true);
        billing.setCompany("Test Business");
        billing.setVatNumber("ESA12345678");
        billing.setPeppolScheme("0088");
        billing.setPeppolEndpoint("1234567890128");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, true, errors, messages);

        assertFalse(errors.hasErrors());
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertEquals("true", billing.getIsVatValid());
    }

    @Test
    void spanishAuthorityUsesTaxIdAndReferenceWithoutPeppol() throws Exception {
        store.getCountry().setIsoCode("ES");
        billing.setCountry("ES");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
        billing.setBuyerReference("ES-PO-42");
        billing.setVatNumber("ESA28198752");
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
    }

    @ParameterizedTest
    @ValueSource(strings = {"FR", "HR", "SI", "AU", "DK", "EE", "IS", "LV", "LU", "FI", "LT", "NO", "GB", "IE", "AE"})
    void peppolAuthorityRequiresBuyerReferenceAndCanOmitVat(String country) throws Exception {
        store.getCountry().setIsoCode(country);
        billing.setCountry(country);
        configuration.setPeppolCheckoutSandbox(true);
        configuration.setPeppolCheckoutSender("TEST_SENDER");
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        switch (country) {
            case "FR" -> endpoint("0225", "200000008_20000000800017");
            case "IS" -> endpoint("0196", "1234567890");
            case "AU" -> endpoint("0151", "47555222000");
            case "NO" -> endpoint("0192", "974760673");
            case "AE" -> endpoint("0235", "1234567890");
            default -> endpoint("0088", "1234567890128");
        }
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));

        billing.setBuyerReference("  PO-42  ");
        if ("AU".equals(country)) {
            endpoint("0088", "1234567890128");
            billing.setVatNumber("47555222001");
            var invalid = new BeanPropertyBindingResult(order, "order");
            facade.validateGermanyBuyer(billing, store, invalid, new LinkedHashMap<>());
            assertTrue(invalid.hasFieldErrors("customer.billing.peppolEndpoint"));
            assertTrue(invalid.hasFieldErrors("customer.billing.vatNumber"));
            endpoint("0151", "47555222000");
            billing.setVatNumber(null);
        }
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        facade.validateGermanCheckoutVat(order, null, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
        assertEquals("PO-42", billing.getBuyerReference());
        assertNull(billing.getVatNumber());
        assertNull(billing.getLeitwegId());
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, billing.getBuyerType());
    }

    @Test
    void icelandRequiresAKennitalaEndpoint() throws Exception {
        store.getCountry().setIsoCode("IS");
        billing.setCountry("IS");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        billing.setBuyerReference("PO-42");
        endpoint("0188", "OTHER_BUYER");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        endpoint("0196", "5002012699");
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
    }

    @Test
    void japanCheckoutUsesRegisteredEndpointsWithOptionalBuyerVat() throws Exception {
        store.getCountry().setIsoCode("JP");
        billing.setCountry("JP");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setCompany("Japanese buyer");
        billing.setAddress("2 Test Street");
        billing.setCity("Tokyo");
        billing.setPostalCode("100-0001");
        endpoint("0221", "1234567890124");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));

        endpoint("0221", "T1234567890124");
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        facade.validateGermanCheckoutVat(order, null, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors(), valid::toString);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());

        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        endpoint("0188", "1234567890124");
        var authority = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, authority, new LinkedHashMap<>());
        assertTrue(authority.hasFieldErrors("customer.billing.buyerReference"));
    }

    private void endpoint(String scheme, String id) {
        billing.setPeppolScheme(scheme);
        billing.setPeppolEndpoint(id);
    }

    @Test
    void emiratesBusinessUsesTheTrnAndPeppolEndpointWithoutEuropeanVatVerification() throws Exception {
        store.getCountry().setIsoCode("AE");
        billing.setCountry("AE");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setCompany("Test Business");
        billing.setVatNumber("100000000000003");
        endpoint("0235", "1234567890");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, null, errors, messages);
        assertFalse(errors.hasErrors());
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertEquals("1234567890", billing.getPeppolEndpoint());
    }

    @ParameterizedTest
    @CsvSource({"0235, 1234567890, true", "0235, 2234567890, false", "0088, 1234567890128, false"})
    void emiratesBusinessWithoutTrnUsesItsRegisteredEndpoint(String scheme, String id, boolean valid) throws Exception {
        store.getCountry().setIsoCode("AE");
        billing.setCountry("AE");
        configuration.setPeppolCheckoutSandbox(true);
        billing.setCompany("Test Business");
        endpoint(scheme, id);

        facade.validateGermanyBuyer(billing, store, errors, messages);

        assertEquals(valid, !errors.hasErrors(), messages::toString);
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
    }

    private void configureBelgium() {
        store.getCountry().setIsoCode("BE");
        billing.setCountry("BE");
        configuration.setBelgiumInvoicePreview(true);
    }

    @Test
    void slovakBusinessUsesDicAndCanOmitVat() throws Exception {
        store.getCountry().setIsoCode("SK");
        billing.setCountry("SK");
        configuration.setSlovakiaInvoicePreview(true);
        billing.setCompany("Test Business");
        billing.setPeppolScheme("9950");
        billing.setPeppolEndpoint(" 2020001005 ");
        billing.setIsVatValid("true");

        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, null, errors, messages);

        assertFalse(errors.hasErrors());
        assertEquals(InvoiceBuyerType.BUSINESS, billing.getBuyerType());
        assertEquals("0245", billing.getPeppolScheme());
        assertEquals("2020001005", billing.getPeppolEndpoint());
        assertNull(billing.getIsVatValid());

        billing.setPeppolEndpoint("2020001006");
        billing.setVatNumber("SK2020001005");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        facade.validateGermanCheckoutVat(order, false, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));
        assertTrue(errors.hasFieldErrors("customer.billing.vatNumber"));
    }

    @Test
    void slovakAuthorityKeepsItsTypeAndRequiresDicAndBuyerReference() throws Exception {
        store.getCountry().setIsoCode("SK");
        billing.setCountry("SK");
        configuration.setSlovakiaInvoicePreview(true);
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        billing.setPeppolEndpoint("2020001006");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));
        assertTrue(errors.hasFieldErrors("customer.billing.peppolEndpoint"));

        billing.setPeppolEndpoint(" 2020002006 ");
        billing.setBuyerReference(" SK-AUTHORITY-PO ");
        var valid = new org.springframework.validation.BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new java.util.HashMap<>());
        assertFalse(valid.hasErrors());
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, billing.getBuyerType());
        assertEquals("0245", billing.getPeppolScheme());
        assertEquals("2020002006", billing.getPeppolEndpoint());
        assertEquals("SK-AUTHORITY-PO", billing.getBuyerReference());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "DE123456788")
    void governmentRequiresLeitwegIdAndKeepsOptionalVat(String vat) throws Exception {
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        billing.setVatNumber(vat);
        billing.setPeppolScheme("0204");
        billing.setPeppolEndpoint("99-112345-73");
        billing.setLeitwegId(" 99-112345-73 ");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors());
        assertEquals(InvoiceBuyerType.PUBLIC_AUTHORITY, billing.getBuyerType());
        assertEquals(vat, billing.getVatNumber());
        assertEquals("99-112345-73", billing.getLeitwegId());

        facade.validateGermanCheckoutVat(order, null, errors, messages);
        assertFalse(errors.hasErrors());

        billing.setLeitwegId("");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.leitwegId"));

        billing.setLeitwegId("99-112345-00");
        var invalidChecksum = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, invalidChecksum, new LinkedHashMap<>());
        assertTrue(invalidChecksum.hasFieldErrors("customer.billing.leitwegId"));
    }
}
