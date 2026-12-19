package com.salesmanager.shop.store.controller.order.facade;

import com.salesmanager.core.business.services.tax.TaxServiceVtx;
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
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.BeanPropertyBindingResult;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GermanyCheckoutBuyerTest {
    private final MerchantStore store = new MerchantStore();
    private final Address billing = new Address();
    private final OrderFacadeImpl facade = new OrderFacadeImpl();
    private final TaxConfiguration configuration = new TaxConfiguration();
    private final ShopOrder order = new ShopOrder();
    private final BeanPropertyBindingResult errors = new BeanPropertyBindingResult(order, "order");
    private final Map<String, String> messages = new LinkedHashMap<>();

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

    @Test
    void mexicoCheckoutUsesTheDedicatedRfcInsteadOfTheGenericVatInput() throws Exception {
        store.getCountry().setIsoCode("MX");
        billing.setCountry("MX");
        configuration.setMexicoCheckoutSandbox(true);
        billing.setVatNumber(",BUY010101B12");
        billing.setMexicoCfdiRfc("BUY010101B12");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertFalse(errors.hasErrors());
        assertEquals("BUY010101B12", billing.getVatNumber());

        billing.setMexicoCfdiRfc("invalid");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.mexicoCfdiRfc"));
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
    void slovenianAuthorityRequiresBuyerReferenceAndCanOmitVat() throws Exception {
        store.getCountry().setIsoCode("SI");
        billing.setCountry("SI");
        configuration.setPeppolCheckoutPreview(true);
        billing.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        billing.setCompany("Test Authority");
        billing.setPeppolScheme("0088");
        billing.setPeppolEndpoint("1234567890128");
        facade.validateGermanyBuyer(billing, store, errors, messages);
        assertTrue(errors.hasFieldErrors("customer.billing.buyerReference"));

        billing.setBuyerReference("  PO-42  ");
        var valid = new BeanPropertyBindingResult(order, "order");
        facade.validateGermanyBuyer(billing, store, valid, new LinkedHashMap<>());
        facade.validateGermanCheckoutVat(order, null, valid, new LinkedHashMap<>());
        assertFalse(valid.hasErrors());
        assertEquals("PO-42", billing.getBuyerReference());
        assertNull(billing.getVatNumber());
        assertNull(billing.getLeitwegId());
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
