package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.repositories.order.orderproduct.OrderProductDownloadRepository;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.order.OrderServiceImpl;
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
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import java.math.BigDecimal;
import java.util.Date;
import java.util.concurrent.ThreadLocalRandom;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt in with -DpeppolB2gLive=FR,HR,ES,IS,LV,LU. Add -DpeppolB2gCheckout=true for checkout XML. Use CC=messageId to poll without resending. */
@EnabledIfSystemProperty(named = "peppolB2gLive", matches = ".+")
class PeppolB2gSandboxTest {
    private static final List<Route> ROUTES = List.of(Route.FRANCE_B2G, Route.CROATIA_B2G,
            Route.SPAIN_B2G, Route.ICELAND_B2G, Route.LATVIA_B2G, Route.LUXEMBOURG_B2G);

    @Test
    void transmitsGovernmentInvoices(@TempDir Path temp) throws Exception {
        var mapper = new ObjectMapper();
        var accounts = mapper.readTree(SuccessfulSandboxFields.profilePath().toFile());
        var root = mapper.createObjectNode();
        for (var route : ROUTES) {
            String name = SandboxProfiles.forStore(route.country(), null).account();
            var account = accounts.path(name);
            var profile = root.withObjectProperty(name);
            profile.set("GENERIC", account.path("GENERIC"));
            profile.set(route.country(), account.path(route.country()));
            profile.set("CHECKOUT_TEST_DEFAULTS", accounts.path(VertexFranceSandbox.DEFAULT_PROFILE).path("CHECKOUT_TEST_DEFAULTS"));
        }
        // SuccessfulSandboxFields stages and promotes data only in this temporary profile.
        var file = temp.resolve("test.json");
        mapper.writeValue(file.toFile(), root);
        var sandbox = new VertexFranceSandbox(new VertexEInvoiceDocuments(), IntegrationHttpClient.CLIENT, file);
        var pending = new LinkedHashMap<Route, UUID>();
        var failures = new ArrayList<String>();
        var requests = new LinkedHashMap<Route, String>();
        for (String entry : System.getProperty("peppolB2gLive").split(",")) {
            var parts = entry.split("=", 2);
            var route = ROUTES.stream().filter(r -> r.country().equals(parts[0])).findFirst().orElseThrow();
            requests.put(route, parts.length == 1 ? "" : UUID.fromString(parts[1]).toString());
        }
        for (var route : requests.keySet()) {
            String code = route.country();
            try {
                String existing = requests.get(route);
                var id = existing.isEmpty() ? submit(sandbox, root.path(SandboxProfiles.forStore(code, null).account()), route) : UUID.fromString(existing);
                System.out.printf("B2G-TEST %s %s%n", code, id);
                pending.put(route, id);
            } catch (Exception e) {
                failures.add(code);
                System.out.printf("B2G-TEST %s submit failed %s%n", code, e);
            }
        }
        for (int attempt = 0; attempt < 24 && !pending.isEmpty(); attempt++) {
            if (attempt > 0) Thread.sleep(5000);
            for (var route : List.copyOf(pending.keySet())) {
                var id = pending.get(route);
                var profiles = SandboxProfiles.forStore(route.country(), null);
                var status = sandbox.messageStatus(new SandboxInvoiceReference(route, id, profiles.salesSeller()));
                if (attempt == 0 || status.terminal()) System.out.printf("B2G-TEST %s %s %s%n", route.country(), id, status);
                if (!status.terminal()) continue;
                pending.remove(route);
                if (status != VertexFranceSandbox.MessageStatus.TRANSMITTED) {
                    failures.add(route.country());
                    JsonNode details = ReflectionTestUtils.invokeMethod(sandbox, "messageDetails", id, root.path(profiles.account()));
                    System.out.printf("B2G-TEST %s %.1600s%n", route.country(), details.path("error").path("message").asText());
                }
            }
        }
        assertTrue(failures.isEmpty() && pending.isEmpty(), "Failed " + failures + ", still processing " + pending);
    }

    private static UUID submit(VertexFranceSandbox sandbox, JsonNode account, Route route) throws Exception {
        String code = route.country();
        var settings = account.path(code);
        var country = new Country();
        country.setIsoCode(code);
        var seller = new MerchantStore(1, code + "_TEST", code + " E-invoicing Test Store");
        seller.setCountry(country);
        seller.setStoreaddress("1 Test Street");
        seller.setStorecity(switch (code) {
            case "FR" -> "Paris";
            case "HR" -> "Zagreb";
            case "ES" -> "Madrid";
            case "IS" -> "Reykjavík";
            case "LV" -> "Riga";
            case "LU" -> "Luxembourg";
            default -> throw new IllegalArgumentException(code);
        });
        seller.setStorepostalcode(switch (code) {
            case "FR" -> "75001";
            case "HR" -> "10000";
            case "ES" -> "28001";
            case "IS" -> "101";
            case "LV" -> "LV-1050";
            case "LU" -> "L-1111";
            default -> throw new IllegalArgumentException(code);
        });
        seller.setStorephone("555-0100");
        seller.setStoreEmailAddress("seller@example.test");
        seller.setVatNumber(settings.path("AccountingSupplierPartyVAT").asText());
        var config = new TaxConfiguration();
        config.setPeppolCheckoutSender(settings.path("Sender").asText());
        config.setPeppolCheckoutSellerScheme(settings.path("SenderEndpointIDSchemeID").asText());
        config.setPeppolCheckoutSellerEndpoint(settings.path("SenderEndpointID").asText());
        config.setPeppolCheckoutPayeeIban(account.path("CHECKOUT_TEST_DEFAULTS").path(code).path("PayeeIban").asText());
        if (route == Route.FRANCE_B2G) config.setFranceB2gPayeeBic(account.path("CHECKOUT_TEST_DEFAULTS").path(code).path("PayeeBic").asText());
        if (!Boolean.getBoolean("peppolB2gCheckout")) {
            return sandbox.submitStoreSample(route, seller, config, null, null).receipt().messageId();
        }
        config.setPeppolCheckoutSandbox(true);
        var buyer = new Billing();
        buyer.setCountry(country);
        buyer.setCompany("Synthetic Public Authority");
        buyer.setAddress("2 Test Street");
        buyer.setCity(seller.getStorecity());
        buyer.setPostalCode(seller.getStorepostalcode());
        buyer.setBuyerType(InvoiceBuyerType.PUBLIC_AUTHORITY);
        if (route == Route.SPAIN_B2G) buyer.setVatNumber(settings.path("AccountingCustomerPartyVAT").asText());
        buyer.setPeppolScheme(settings.path("ReceiverEndpointIDSchemeID").asText());
        buyer.setPeppolEndpoint(settings.path(route == Route.FRANCE_B2G ? "ReceiverEndpointIDB2G" : "ReceiverEndpointID").asText());
        buyer.setBuyerReference("TEST-" + UUID.randomUUID().toString().substring(0, 18));

        var currency = new Currency();
        currency.setCurrency(java.util.Currency.getInstance("IS".equals(code) ? "ISK" : "EUR"));
        seller.setCurrency(currency);
        var order = new Order();
        order.setId(ThreadLocalRandom.current().nextLong(100000000, 1000000000));
        order.setMerchant(seller);
        order.setCurrency(currency);
        order.setBilling(buyer);
        order.setDatePurchased(new Date());
        var item = new OrderProduct();
        item.setSku("TEST-BAG");
        item.setProductName("Sample travel bag");
        item.setOneTimeCharge(new BigDecimal("100.00"));
        item.setProductQuantity(1);
        order.getOrderProducts().add(item);
        var language = new Language();
        language.setCode("en");
        var customer = new Customer();
        customer.setBilling(buyer);
        customer.setDefaultLanguage(language);

        var goods = new LineItem();
        goods.product = new Product();
        goods.product.productClass = "Bags";
        goods.product.value = item.getSku();
        goods.extendedPrice = item.getOneTimeCharge();
        goods.quantity = new Quantity();
        goods.quantity.value = 1;
        var vat = new VtxTaxItem();
        vat.calculatedTax = switch (code) {
            case "IS" -> 24;
            case "LU" -> 17;
            case "HR" -> 25;
            case "FR" -> 20;
            default -> 21;
        };
        vat.taxable = goods.extendedPrice.doubleValue();
        vat.nominalRate = vat.calculatedTax / 100.0;
        goods.setTaxes(new ArrayList<>(List.of(vat)));
        var tax = new VtxTaxCalc();
        tax.physicalOriginCountry = code;
        tax.destinationCountry = code;
        tax.data = new VtxTaxCalcResp();
        tax.data.getlineItems().add(goods);
        order.setTotal(goods.extendedPrice.add(BigDecimal.valueOf(vat.calculatedTax)));

        var products = mock(ProductService.class);
        when(products.getByCode(item.getSku(), seller)).thenReturn(new com.salesmanager.core.model.catalog.product.Product());
        var service = new OrderServiceImpl(mock(OrderRepository.class), mock(OrderProductDownloadRepository.class));
        ReflectionTestUtils.setField(service, "productService", products);
        ReflectionTestUtils.setField(service, "franceSandbox", sandbox);
        String stored = ReflectionTestUtils.invokeMethod(service, "createPeppolCheckoutInvoice",
                order, customer, tax, seller, null, null, config, true);
        var reference = SandboxInvoiceReference.parse(stored);
        if (reference == null || reference.route() != route) throw new IllegalStateException("Unexpected checkout route");
        return reference.messageId();
    }
}
