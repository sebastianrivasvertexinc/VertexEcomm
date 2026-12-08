package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class VertexProductCategorizationTest {
    private static final String TAXPAYER = "00000000-0000-4000-8000-000000000001";
    private static final String CATEGORY = "00000000-0000-4000-8000-000000000002";
    private static final String PRODUCT = "00000000-0000-4000-8000-000000000003";
    private static final String PRODUCT_CLASS = "00000000-0000-4000-8000-000000000004";
    private static final String MAPPING = "00000000-0000-4000-8000-000000000005";

    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> driverRequests = new ArrayList<>();
    private VertexProductCategorization vertex;
    private String savedMapping;
    private int mappingAttempts;
    private boolean failNextMapping;
    private final List<String> tokenRequests = new ArrayList<>();

    @BeforeEach
    public void setUp() throws Exception {
        MockEnvironment settings = new MockEnvironment()
                .withProperty("VERTEX_PRODUCT_STORE_CODE", "DEMO")
                .withProperty("VERTEX_SMART_CATEGORIZATION_CLIENT_ID", "smart-test")
                .withProperty("VERTEX_SMART_CATEGORIZATION_CLIENT_SECRET", "test")
                .withProperty("VERTEX_OSERIES_CLIENT_ID", "config-test")
                .withProperty("VERTEX_OSERIES_CLIENT_SECRET", "test")
                .withProperty("VERTEX_OSERIES_CONFIG_URL", "https://config.example.test/tax-config-api/config/v2")
                .withProperty("VERTEX_OSERIES_TAXPAYER_ID", TAXPAYER);
        HttpClient http = mock(HttpClient.class);
        when(http.send(any(HttpRequest.class), any())).thenAnswer(call -> respond(call.getArgument(0)));
        vertex = new VertexProductCategorization(settings, http);
    }

    @Test
    public void readsRecommendationAndOseriesCategoryWithoutPublishing() {
        assertTrue(vertex.supportsStore("demo"));
        assertFalse(vertex.supportsStore("other"));
        JsonNode result = vertex.classify("DEMO", null, "DS001", "Dextrose Tabs", "Sold as a dietary supplement");
        assertEquals("Children's supplements", result.path("category").asText());
        assertEquals("Sold as a dietary supplement", result.path("qualifyingConditions").get(0).asText());
        JsonNode choices = vertex.findCategories(result.path("category").asText());
        assertEquals(1, choices.size());
        assertEquals(CATEGORY, choices.get(0).path("id").asText());
        assertTrue(driverRequests.isEmpty());
        assertEquals(0, mappingAttempts);
    }

    @Test
    public void recommendsWithSavedStoreCredentialsAndKeepsTokensSeparate() throws Exception {
        TaxConfiguration settings = new TaxConfiguration();
        settings.setSmartCategorizationClientId("merchant-test");
        settings.setSmartCategorizationClientSecret("merchant-secret");
        TaxConfiguration restored = json.readValue(settings.toJSONString(), TaxConfiguration.class);
        assertFalse(vertex.hasServerRecommendationCredentials("OTHER"));
        assertEquals("Children's supplements", vertex.classify("OTHER", restored, "DS001", "Dextrose Tabs", "").path("category").asText());
        vertex.classify("OTHER", restored, "DS001", "Dextrose Tabs", "");
        vertex.classify("DEMO", restored, "DS001", "Dextrose Tabs", "");
        assertEquals(2, tokenRequests.size());
        assertTrue(tokenRequests.get(0).contains("client_id=merchant-test"));
        assertTrue(tokenRequests.get(1).contains("client_id=smart-test"));
    }

    @Test
    public void pointsAnUnconfiguredStoreToTaxConfiguration() {
        ResponseStatusException error = org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
                () -> vertex.classify("OTHER", new TaxConfiguration(), "DS001", "Dextrose Tabs", ""));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertTrue(error.getReason().contains("Tax Configuration"));
        assertTrue(tokenRequests.isEmpty());
    }

    @Test
    public void linksSkuAndClassAndReusesBothAfterMappingFailure() throws Exception {
        failNextMapping = true;
        try {
            vertex.publish(CATEGORY, "DS001", "Dextrose Tabs", true, "Sold as a dietary supplement");
            fail("Expected transient mapping error");
        } catch (ResponseStatusException error) {
            assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        }
        assertEquals(2, driverRequests.size());
        assertEquals("DS001", driverRequests.get(0).path("code").asText());
        assertEquals("PRODUCT", driverRequests.get(0).path("driverType").asText());
        assertEquals("Dextrose Tabs", driverRequests.get(1).path("code").asText());
        assertEquals("PRODUCT_CLASS", driverRequests.get(1).path("driverType").asText());

        assertFalse(vertex.publish(CATEGORY, "DS001", "Dextrose Tabs", true,
                "Sold as a dietary supplement").path("alreadyMapped").asBoolean());
        assertTrue(vertex.publish(CATEGORY, "DS001", "Dextrose Tabs", true,
                "Sold as a dietary supplement").path("alreadyMapped").asBoolean());
        assertEquals(2, driverRequests.size());
        assertEquals(2, mappingAttempts);
        JsonNode mapping = json.readTree(savedMapping);
        assertEquals(CATEGORY, mapping.path("categoryId").asText());
        assertEquals(TAXPAYER, mapping.at("/mappedEntities/taxpayerId").asText());
        assertEquals(PRODUCT, mapping.at("/mappedEntities/driverIds/0").asText());
        assertEquals(PRODUCT_CLASS, mapping.at("/mappedEntities/driverIds/1").asText());
        assertTrue(mapping.path("note").asText().contains("Sold as a dietary supplement"));
    }

    @Test
    public void refusesToAddAnOverlappingMapping() throws Exception {
        vertex.publish(CATEGORY, "DS001", "Dextrose Tabs", false, "");
        assertEquals(1, json.readTree(savedMapping).at("/mappedEntities/driverIds").size());
        try {
            vertex.publish(CATEGORY, "DS001", "Dextrose Tabs", true, "");
            fail("Expected existing mapping conflict");
        } catch (ResponseStatusException error) {
            assertEquals(HttpStatus.CONFLICT, error.getStatus());
        }
        assertEquals(1, mappingAttempts);
        assertEquals(1, driverRequests.size());
    }

    private HttpResponse<String> respond(HttpRequest request) throws Exception {
        String path = request.uri().getPath();
        boolean post = request.method().equals("POST");
        if (path.endsWith("/token")) {
            tokenRequests.add(body(request));
            return response(200, "{\"access_token\":\"fixture\",\"expires_in\":3600}");
        }
        if (path.endsWith("/categorize/sync")) {
            JsonNode body = json.readTree(body(request));
            assertTrue(body.path("enableQC").asBoolean());
            assertEquals("SKU", body.path("uniqueIdentifierType").asText());
            assertEquals("DS001", body.at("/products/0/productUniqueId").asText());
            return response(200, "[{\"Category\":\"Children's supplements\",\"confidence\":\"High\","
                    + "\"qualifying_conditions\":[{\"label\":\"Sold as a dietary supplement\"}]}]");
        }
        String category = json.createObjectNode().put("id", CATEGORY).put("name", "Children's supplements").toString();
        if (path.endsWith("/taxability-categories")) {
            assertTrue(request.uri().getQuery().contains("eq 'Children''s supplements'"));
            return response(200, "{\"categories\":[" + category + "]}");
        }
        if (path.endsWith("/taxability-categories/" + CATEGORY)) {
            return response(200, category);
        }
        if (path.endsWith("/taxability-drivers")) {
            if (post) {
                JsonNode body = json.readTree(body(request));
                driverRequests.add(body);
                String id = "PRODUCT".equals(body.path("driverType").asText()) ? PRODUCT : PRODUCT_CLASS;
                return response(201, json.createObjectNode().put("id", id).toString());
            }
            String query = request.uri().getQuery();
            JsonNode drivers = json.createArrayNode().addAll(driverRequests.stream()
                    .filter(driver -> query.contains("code eq '" + driver.path("code").asText() + "'"))
                    .map(driver -> json.createObjectNode().put("driverType", driver.path("driverType").asText())
                            .put("id", "PRODUCT".equals(driver.path("driverType").asText()) ? PRODUCT : PRODUCT_CLASS))
                    .collect(java.util.stream.Collectors.toList()));
            return response(200, "{\"drivers\":" + drivers + "}");
        }
        if (path.endsWith("/taxability-mappings")) {
            if (post) {
                mappingAttempts++;
                if (failNextMapping) {
                    failNextMapping = false;
                    return response(503, "{}");
                }
                savedMapping = ((com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(body(request)))
                        .put("id", MAPPING).toString();
                return response(201, savedMapping);
            }
            return response(200, "{\"mappings\":[" + (savedMapping == null ? "" : savedMapping) + "]}");
        }
        throw new AssertionError("Unexpected request " + request.uri());
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    private String body(HttpRequest request) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompletableFuture<String> result = new CompletableFuture<>();
        request.bodyPublisher().get().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer buffer) {
                byte[] part = new byte[buffer.remaining()];
                buffer.get(part);
                bytes.writeBytes(part);
            }
            public void onError(Throwable error) { result.completeExceptionally(error); }
            public void onComplete() { result.complete(bytes.toString(StandardCharsets.UTF_8)); }
        });
        return result.get(5, java.util.concurrent.TimeUnit.SECONDS);
    }
}
