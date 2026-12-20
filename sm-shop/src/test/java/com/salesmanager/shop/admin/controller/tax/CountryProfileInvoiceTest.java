package com.salesmanager.shop.admin.controller.tax;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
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
        seller.setVatNumber("TEST-42");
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
        assertEquals("TEST-SENDER", doc.getElementsByTagNameNS("*", "Sender").item(0).getTextContent());
        assertEquals(currency.getCode(), doc.getElementsByTagNameNS("*", "DocumentCurrencyCode").item(0).getTextContent());
        assertTrue(doc.getElementsByTagNameNS("*", "AccountingSupplierParty").item(0).getTextContent().contains("TEST-42"));
        assertTrue(doc.getElementsByTagNameNS("*", "AccountingCustomerParty").item(0).getTextContent()
                .contains(route.authority() ? "Example public authority" : "Example business"));
        var ref = new SandboxInvoiceReference(route, UUID.randomUUID());
        assertEquals(ref, SandboxInvoiceReference.parse(ref.storedValue()));

        verifyCheckout(service, seller, config, ref);
    }

    private void verifyCheckout(OrderServiceImpl service, MerchantStore seller, TaxConfiguration config,
                                SandboxInvoiceReference ref) throws Exception {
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
        billing.setIsVatValid("true");
        billing.setPeppolScheme(HardcodedValueFetcher.sandboxValue(route.country(), "ReceiverEndpointIDSchemeID"));
        billing.setPeppolEndpoint(HardcodedValueFetcher.sandboxValue(route.country(), "ReceiverEndpointID"));
        var customer = new Customer();
        customer.setBilling(billing);
        var storefront = new MerchantStore(1, "DEFAULT", "Headquarters");
        var usd = new Currency();
        usd.setCurrency(java.util.Currency.getInstance("USD"));
        storefront.setCurrency(usd);
        var order = new Order();
        order.setMerchant(storefront);
        order.setInvoiceMerchant(seller);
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
        order.setId(2001L);
        order.setDatePurchased(new Date());
        order.setCurrency(usd);
        order.setTotal(new BigDecimal("12.00"));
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
        vat.nominalRate = 0.2;
        vat.taxable = 10.0;
        vat.calculatedTax = 2.0;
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
        when(sandbox.submitCountryProfile(eq(route), any(byte[].class), eq(seller.getId()))).thenReturn(receipt);
        ReflectionTestUtils.setField(service, "taxService", taxes);
        ReflectionTestUtils.setField(service, "franceSandbox", sandbox);
        for (int attempt = 0; attempt < 2; attempt++) {
            ReflectionTestUtils.invokeMethod(service, "processElectronicInvoice", order, customer, calc, seller, null, false);
        }
        assertEquals(ref, SandboxInvoiceReference.parse(order.getEInvoiceId()));
        assertEquals("test receipt", order.getEInvoiceRestCall());
        assertSame(usd, order.getCurrency());
        var payload = ArgumentCaptor.forClass(byte[].class);
        verify(sandbox).submitCountryProfile(eq(route), payload.capture(), eq(seller.getId()));
        var doc = DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(payload.getValue()));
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
        if (route.authority()) assertEquals("AUTH-421", doc.getElementsByTagNameNS("*", "BuyerReference").item(0).getTextContent());
    }
}
