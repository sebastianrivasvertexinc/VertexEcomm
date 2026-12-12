package com.salesmanager.core.business.modules.integration.shipping.impl.canadapost;

import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.shipping.PackageDetails;
import com.salesmanager.core.model.shipping.ShippingConfiguration;
import com.salesmanager.core.model.shipping.ShippingOption;
import com.salesmanager.core.model.shipping.ShippingOrigin;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import com.salesmanager.core.modules.integration.IntegrationException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CanadaPostShippingQuoteTest {
    private static final String RATE_NAMESPACE = "http://www.canadapost.ca/ws/ship/rate-v4";
    private static final String CONTENT_TYPE = "application/vnd.cpc.ship.rate-v4+xml";
    private static final String PRICE_QUOTE = """
            <price-quotes xmlns="http://www.canadapost.ca/ws/ship/rate-v4">
              <price-quote>
                <service-code>DOM.EP</service-code>
                <service-name>Expedited Parcel</service-name>
                <price-details>
                  <base>9.59</base>
                  <taxes><gst>0.62</gst></taxes>
                  <due>10.21</due>
                </price-details>
              </price-quote>
            </price-quotes>
            """;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private CanadaPostShippingQuote module;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        respond("/development", 200, PRICE_QUOTE);
        respond("/production", 400, """
                <messages xmlns="http://www.canadapost.ca/ws/messages">
                  <message><code>9111</code><description>No services available</description></message>
                </messages>
                """);
        server.start();
        URI base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        module = new CanadaPostShippingQuote(base.resolve("/production"), base.resolve("/development"));
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void postsDomesticRateRequestsAndCombinesPackageQuotes() throws Exception {
        PackageDetails parcel = new PackageDetails();
        parcel.setShippingWeight(2);
        parcel.setShippingLength(10);
        parcel.setShippingWidth(8);
        parcel.setShippingHeight(6);

        List<ShippingOption> quotes = getQuotes("CA", "j0e 1x0", "DEV", List.of(parcel, parcel));

        assertEquals(1, quotes.size());
        assertEquals("DOM.EP", quotes.getFirst().getOptionCode());
        assertEquals("Expedited Parcel", quotes.getFirst().getOptionName());
        assertEquals(new BigDecimal("19.80"), quotes.getFirst().getOptionPrice());
        assertEquals(2, requests.size());
        for (Request request : requests) {
            assertEquals("/development", request.path());
            assertEquals("POST", request.method());
            assertEquals(CONTENT_TYPE, request.contentType());
            assertEquals(CONTENT_TYPE, request.accept());
            assertEquals("Basic dXNlcjpwYXNz", request.authorization());
            assertEquals("en-CA", request.language());
            assertEquals("mailing-scenario", document(request).getDocumentElement().getLocalName());
            assertEquals("1234567", field(request, "customer-number"));
            assertEquals("K2B8J6", field(request, "origin-postal-code"));
            assertEquals("J0E1X0", field(request, "postal-code"));
            assertEquals("DOM.EP", field(request, "service-code"));
            assertEquals("1", field(request, "weight"));
            assertEquals("26", field(request, "length"));
        }
        assertEquals(2, parcel.getShippingWeight());
        assertEquals(10, parcel.getShippingLength());
    }

    @Test
    void postsUsAddressAndReportsCarrierMessageFromProduction() throws Exception {
        IntegrationException error = assertThrows(IntegrationException.class,
                () -> getQuotes("US", " 90210-1234 ", "PROD", List.of(new PackageDetails())));

        assertEquals(IntegrationException.TRANSACTION_EXCEPTION, error.getErrorCode());
        assertEquals("9111 - No services available", error.getMessageCode());
        Request request = requests.getFirst();
        assertEquals("/production", request.path());
        assertEquals("90210-1234", field(request, "zip-code"));
        assertEquals("USA.EP", field(request, "service-code"));
    }

    private List<ShippingOption> getQuotes(String countryCode, String postalCode, String environment,
            List<PackageDetails> packages) throws IntegrationException {
        Delivery delivery = new Delivery();
        Country country = new Country();
        country.setIsoCode(countryCode);
        delivery.setCountry(country);
        delivery.setPostalCode(postalCode);
        ShippingOrigin origin = new ShippingOrigin();
        origin.setPostalCode("k2b 8j6");
        MerchantStore store = new MerchantStore();
        store.setSeizeunitcode("IN");
        store.setWeightunitcode("LB");
        IntegrationConfiguration configuration = new IntegrationConfiguration();
        configuration.setIntegrationKeys(Map.of("account", "1234567", "username", "user", "password", "pass"));
        configuration.setIntegrationOptions(Map.of("services-domestic", List.of("DOM.EP"),
                "services-usa", List.of("USA.EP")));
        configuration.setEnvironment(environment);
        ShippingConfiguration shipping = new ShippingConfiguration();
        shipping.setTaxOnShipping(false);
        return module.getShippingQuotes(null, packages, BigDecimal.ZERO, delivery, origin, store, configuration,
                null, shipping, Locale.CANADA);
    }

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            try (exchange) {
                var headers = exchange.getRequestHeaders();
                requests.add(new Request(exchange.getRequestURI().getPath(), exchange.getRequestMethod(),
                        headers.getFirst("Authorization"), headers.getFirst("Content-Type"), headers.getFirst("Accept"),
                        headers.getFirst("Accept-Language"), exchange.getRequestBody().readAllBytes()));
                byte[] payload = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", CONTENT_TYPE);
                exchange.sendResponseHeaders(status, payload.length);
                exchange.getResponseBody().write(payload);
            }
        });
    }

    private static org.w3c.dom.Document document(Request request) throws Exception {
        return DocumentBuilderFactory.newDefaultNSInstance().newDocumentBuilder()
                .parse(new ByteArrayInputStream(request.body()));
    }

    private static String field(Request request, String name) throws Exception {
        return document(request).getElementsByTagNameNS(RATE_NAMESPACE, name).item(0).getTextContent();
    }

    private record Request(String path, String method, String authorization, String contentType,
                           String accept, String language, byte[] body) {
    }
}
