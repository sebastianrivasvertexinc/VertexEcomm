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
import static org.junit.jupiter.api.Assertions.assertThrows;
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
    private static final String NEW_CATEGORY = "00000000-0000-4000-8000-000000000006";
    private static final String ALCOHOL = "00000000-0000-4000-8000-000000000007";
    private static final String WINE = "00000000-0000-4000-8000-000000000008";
    private static final String BEER = "00000000-0000-4000-8000-000000000009";
    private static final String OLD_CATEGORY = "00000000-0000-4000-8000-000000000010";
    private static final String STILL_WINE = "00000000-0000-4000-8000-000000000011";
    private static final String RED_WINE = "00000000-0000-4000-8000-000000000012";
    private static final String JOB = "5f5a7f86-6e8d-4c1a-a2c7-9d8b7e6f5a4b";
    private static final String RESULTS = "[{\"Category\":\"Children's supplements\",\"Confidence\":0.98,"
            + "\"qualifying_conditions\":[{\"label\":\"Sold as a dietary supplement\"}]}]";

    private final ObjectMapper json = new ObjectMapper();
    private final List<JsonNode> driverRequests = new ArrayList<>();
    private final List<JsonNode> categorizationRequests = new ArrayList<>();
    private String lastCategoryUrl;
    private MockEnvironment environment;
    private VertexProductCategorization vertex;
    private final List<com.fasterxml.jackson.databind.node.ObjectNode> mappings = new ArrayList<>();
    private int mappingAttempts;
    private int mappingReadbacks;
    private boolean failNextMapping;
    private boolean loseNextDriverCreateResponse;
    private boolean loseNextMappingCreateResponse;
    private boolean delayNextMappingReadback;
    private boolean changeNextMappingReadback;
    private boolean failNextDelete;
    private boolean projectDriver;
    private final List<String> deletedMappings = new ArrayList<>();
    private int startJobCode = 200;
    private String startJobError = "";
    private int jobStatusCode = 200;
    private int taxpayerStatus = 200;
    private String jobStatus = "{\"status\":\"DONE\",\"result\":" + RESULTS + "}";
    private final List<String> tokenRequests = new ArrayList<>();

    @BeforeEach
    public void setUp() throws Exception {
        environment = new MockEnvironment()
                .withProperty("VERTEX_PRODUCT_STORE_CODE", "DEMO")
                .withProperty("VERTEX_SMART_CATEGORIZATION_CLIENT_ID", "smart-test")
                .withProperty("VERTEX_SMART_CATEGORIZATION_CLIENT_SECRET", "test")
                .withProperty("VERTEX_OSERIES_CLIENT_ID", "config-test")
                .withProperty("VERTEX_OSERIES_CLIENT_SECRET", "test")
                .withProperty("VERTEX_OSERIES_CONFIG_URL", "https://config.example.test/tax-config-api/config/v2")
                .withProperty("VERTEX_OSERIES_TAXPAYER_ID", TAXPAYER);
        HttpClient http = mock(HttpClient.class);
        when(http.send(any(HttpRequest.class), any())).thenAnswer(call -> respond(call.getArgument(0)));
        vertex = new VertexProductCategorization(environment, http);
    }

    @Test
    public void readsRecommendationAndOseriesCategoryWithoutPublishing() {
        assertTrue(vertex.supportsStore("demo"));
        assertFalse(vertex.supportsStore("other"));
        JsonNode job = vertex.startRecommendation("DEMO", null, "DS001", "Dextrose Tabs",
                "Sold as a dietary supplement", "");
        assertEquals(JOB, job.path("jobId").asText());
        JsonNode request = categorizationRequests.get(0);
        assertEquals("SKU", request.path("uniqueIdentifierType").asText());
        assertEquals("DS001", request.at("/products/0/productUniqueId").asText());
        assertEquals("Sold as a dietary supplement", request.at("/products/0/productDescription").asText());
        assertFalse(request.has("enableQC"));
        assertFalse(request.at("/products/0").has("identifiers"));
        String completed = jobStatus;
        jobStatus = "{\"status\":\"RUNNING\",\"endTime\":null,\"result\":null}";
        assertEquals("pending", vertex.recommendationStatus("DEMO", null, JOB).path("state").asText());
        jobStatus = completed;
        JsonNode result = vertex.recommendationStatus("DEMO", null, JOB);
        assertEquals("complete", result.path("state").asText());
        assertEquals("Children's supplements", result.path("category").asText());
        assertEquals("0.98", result.path("confidence").asText());
        assertEquals("Sold as a dietary supplement", result.path("qualifyingConditions").get(0).asText());
        JsonNode choices = vertex.findCategories("DEMO", null, result.path("category").asText());
        assertEquals(1, choices.size());
        assertEquals(CATEGORY, choices.get(0).path("id").asText());
        assertEquals("Sold as a dietary supplement", choices.get(0).at("/qualifyingConditions/0").asText());
        assertTrue(driverRequests.isEmpty());
        assertEquals(0, mappingAttempts);
    }

    @Test
    void preservesStructuredReasoningAndMultipleSources() {
        jobStatus = """
                {"status":"COMPLETED","result":[{
                  "Category":"Coffee and tea makers",
                  "Reasoning":[{"category":"coffee_and_tea_makers","reason":"The product is an espresso machine."}],
                  "Sources":["client_uploaded",{"type":"web_search","title":"Manufacturer specifications"}],
                  "Evidence Type":"explicit"
                }]}
                """;
        JsonNode result = vertex.recommendationStatus("DEMO", null, JOB);

        assertEquals("coffee_and_tea_makers", result.at("/reasoning/0/category").asText());
        assertEquals("client_uploaded", result.at("/sources/0").asText());
        assertEquals("Manufacturer specifications", result.at("/sources/1/title").asText());
        assertEquals("explicit", result.path("evidenceType").asText());
    }

    @Test
    void browsesWineAndItsSiblingsUnderTheParentCategoryWithoutPublishing() {
        JsonNode hierarchy = vertex.categoryHierarchy("DEMO", null, WINE, true);
        JsonNode categories = hierarchy.path("categories");
        assertEquals(3, categories.size());
        assertEquals(ALCOHOL, categories.get(0).path("id").asText());
        assertEquals(BEER, categories.get(1).path("id").asText());
        assertEquals(ALCOHOL, categories.get(1).path("parentCategoryId").asText());
        assertEquals(WINE, categories.get(2).path("id").asText());
        assertEquals(ALCOHOL, categories.get(2).path("parentCategoryId").asText());
        assertTrue(categories.get(2).path("qualifyingConditions").isEmpty());
        assertTrue(driverRequests.isEmpty());
        assertEquals(0, mappingAttempts);
    }

    @Test
    void readsGrandchildrenOnLaterPagesAndVerifiesLeafCategories() {
        JsonNode branch = vertex.categoryHierarchy("DEMO", null, WINE, false);
        assertEquals(WINE, branch.path("rootId").asText());
        assertEquals(3, branch.path("categories").size());
        assertEquals(STILL_WINE, branch.at("/categories/1/id").asText());
        assertEquals(WINE, branch.at("/categories/1/parentCategoryId").asText());
        assertEquals(RED_WINE, branch.at("/categories/2/id").asText());
        assertEquals(STILL_WINE, branch.at("/categories/2/parentCategoryId").asText());

        JsonNode leaf = vertex.categoryHierarchy("DEMO", null, RED_WINE, false);
        assertEquals(1, leaf.path("categories").size());
        assertEquals(RED_WINE, leaf.at("/categories/0/id").asText());
    }

    @Test
    public void recommendsWithSavedStoreCredentialsAndKeepsTokensSeparate() throws Exception {
        TaxConfiguration settings = new TaxConfiguration();
        settings.setSmartCategorizationClientId("merchant-test");
        settings.setSmartCategorizationClientSecret("merchant-secret");
        TaxConfiguration restored = json.readValue(settings.toJSONString(), TaxConfiguration.class);
        assertFalse(vertex.hasServerRecommendationCredentials("OTHER"));
        assertEquals(JOB, vertex.startRecommendation("OTHER", restored, "DS001", "Dextrose Tabs", "", "").path("jobId").asText());
        vertex.recommendationStatus("OTHER", restored, JOB);
        vertex.startRecommendation("DEMO", restored, "DS001", "Dextrose Tabs", "", "");
        assertEquals(2, tokenRequests.size());
        assertTrue(tokenRequests.get(0).contains("client_id=merchant-test"));
        assertTrue(tokenRequests.get(1).contains("client_id=smart-test"));
    }

    @Test
    public void pointsAnUnconfiguredStoreToTaxConfiguration() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> vertex.startRecommendation("OTHER", new TaxConfiguration(), "DS001", "Dextrose Tabs", "", ""));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatusCode());
        assertTrue(error.getReason().contains("Tax Configuration"));
        assertTrue(tokenRequests.isEmpty());
    }

    @Test
    public void usesTheConfiguredIdentifierAndCanonicalType() {
        TaxConfiguration settings = new TaxConfiguration();
        settings.setSmartCategorizationIdentifierType("catalog number");
        settings.setSmartCategorizationClientId("merchant-test");
        settings.setSmartCategorizationClientSecret("merchant-secret");
        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> vertex.startRecommendation("OTHER", settings, "DS001", "Dextrose Tabs", "", ""));
        assertTrue(missing.getReason().contains("Catalog Number"));
        assertTrue(categorizationRequests.isEmpty());
        vertex.startRecommendation("OTHER", settings, "DS001", "Dextrose Tabs", "", "Catalog-001");
        JsonNode request = categorizationRequests.get(0);
        assertEquals("Catalog Number", request.path("uniqueIdentifierType").asText());
        assertEquals("Catalog-001", request.at("/products/0/productUniqueId").asText());
        assertEquals("DS001", request.at("/products/0/identifiers/SKU").asText());
    }

    @Test
    public void reportsRejectedSubmissionsAndMissingJobs() {
        startJobCode = 400;
        ResponseStatusException rejected = assertThrows(ResponseStatusException.class,
                () -> vertex.startRecommendation("DEMO", null, "DS001", "Dextrose Tabs", "", ""));
        assertEquals(HttpStatus.BAD_REQUEST, rejected.getStatusCode());
        assertTrue(rejected.getReason().contains("identifier type in Connection settings"));
        jobStatusCode = 404;
        ResponseStatusException missing = assertThrows(ResponseStatusException.class,
                () -> vertex.recommendationStatus("DEMO", null, JOB));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatusCode());
    }

    @Test
    public void reportsTheConnectedAccountsIdentifierTypeWhenVertexRejectsSku() {
        startJobCode = 400;
        startJobError = "{\"message\":\"Invalid unique identifier provided. This client is configured for 'GTIN'.\"}";
        ResponseStatusException rejected = assertThrows(ResponseStatusException.class,
                () -> vertex.startRecommendation("DEMO", null, "DS001", "Dextrose Tabs", "", ""));
        assertEquals(HttpStatus.BAD_REQUEST, rejected.getStatusCode());
        assertTrue(rejected.getReason().contains("Vertex rejected the submitted SKU identifier."));
        assertTrue(rejected.getReason().contains("The connected Smart Categorization account requires GTIN."));
    }

    @Test
    public void usesStoreIdentifierTypeWithServerCredentialsUnlessExplicitlyOverridden() {
        TaxConfiguration storeSettings = new TaxConfiguration();
        storeSettings.setSmartCategorizationIdentifierType("GTIN");
        vertex.startRecommendation("DEMO", storeSettings, "DS001", "Dextrose Tabs", "", "00012345678905");
        JsonNode request = categorizationRequests.get(0);
        assertEquals("GTIN", request.path("uniqueIdentifierType").asText());
        assertEquals("00012345678905", request.at("/products/0/productUniqueId").asText());
        assertEquals("DS001", request.at("/products/0/identifiers/SKU").asText());
        assertTrue(tokenRequests.get(0).contains("client_id=smart-test"));

        environment.setProperty("VERTEX_SMART_CATEGORIZATION_IDENTIFIER_TYPE", "SKU");
        assertEquals("SKU", vertex.recommendationIdentifierType("DEMO", storeSettings));
    }

    @Test
    public void handlesEncodedResultsAndFailedJobs() throws Exception {
        jobStatus = json.createObjectNode().put("status", "DONE").put("result", RESULTS).toString();
        assertEquals("Children's supplements", vertex.recommendationStatus("DEMO", null, JOB).path("category").asText());
        jobStatus = "{\"status\":\"FAILED\",\"result\":null}";
        assertEquals("failed", vertex.recommendationStatus("DEMO", null, JOB).path("state").asText());
    }

    @Test
    public void linksSkuAndClassAndReusesBothAfterMappingFailure() throws Exception {
        failNextMapping = true;
        try {
            publish(true, "Sold as a dietary supplement");
            fail("Expected transient mapping error");
        } catch (ResponseStatusException error) {
            assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        }
        assertEquals(2, driverRequests.size());
        assertEquals("DS001", driverRequests.get(0).path("code").asText());
        assertEquals("PRODUCT", driverRequests.get(0).path("driverType").asText());
        assertEquals("Dextrose Tabs", driverRequests.get(1).path("code").asText());
        assertEquals("PRODUCT_CLASS", driverRequests.get(1).path("driverType").asText());

        assertFalse(publish(true, "Sold as a dietary supplement").path("alreadyMapped").asBoolean());
        assertTrue(publish(true, "Sold as a dietary supplement").path("alreadyMapped").asBoolean());
        assertEquals(2, driverRequests.size());
        assertEquals(2, mappingAttempts);
        JsonNode mapping = mappings.get(0);
        assertEquals(CATEGORY, mapping.path("categoryId").asText());
        assertEquals(TAXPAYER, mapping.at("/mappedEntities/taxpayerId").asText());
        assertEquals(PRODUCT, mapping.at("/mappedEntities/driverIds/0").asText());
        assertEquals(PRODUCT_CLASS, mapping.at("/mappedEntities/driverIds/1").asText());
        assertTrue(mapping.path("note").asText().contains("Sold as a dietary supplement"));
    }

    @Test
    public void recoversSavedDriverAndMappingWhenTheCreateResponsesAreLost() {
        loseNextDriverCreateResponse = true;
        loseNextMappingCreateResponse = true;

        JsonNode recovered = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "");
        JsonNode retry = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "");

        assertEquals(MAPPING, recovered.path("mappingId").asText());
        assertEquals(MAPPING, retry.path("mappingId").asText());
        assertTrue(retry.path("alreadyMapped").asBoolean());
        assertEquals(1, driverRequests.size());
        assertEquals(1, mappingAttempts);
    }

    @Test
    public void verifiesTheMappingByIdBeforeConfirmingIt() {
        delayNextMappingReadback = true;

        JsonNode published = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "");

        assertEquals(MAPPING, published.path("mappingId").asText());
        assertEquals(2, mappingReadbacks);
        assertEquals(1, mappingAttempts);
    }

    @Test
    public void keepsTheCurrentMappingIfTheReplacementCannotBeVerified() {
        vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "");
        changeNextMappingReadback = true;

        var error = assertThrows(ResponseStatusException.class,
                () -> vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", false, ""));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatusCode());
        assertTrue(error.getReason().contains("prior mapping is still in place"));
        assertTrue(deletedMappings.isEmpty());
        assertEquals(CATEGORY, mappings.get(0).path("categoryId").asText());
    }

    @Test
    public void addsTheNameDriverToAnExistingSkuMapping() {
        publish(false, "");
        assertEquals(1, mappings.get(0).at("/mappedEntities/driverIds").size());
        assertEquals("updated", publish(true, "").path("action").asText());
        assertEquals(1, mappings.size());
        assertEquals(2, mappings.get(0).at("/mappedEntities/driverIds").size());
        assertEquals(PRODUCT, mappings.get(0).at("/mappedEntities/driverIds/0").asText());
        assertEquals(PRODUCT_CLASS, mappings.get(0).at("/mappedEntities/driverIds/1").asText());
        assertEquals("Dextrose Tabs", driverRequests.get(1).path("name").asText());
        assertEquals("Dextrose Tabs", driverRequests.get(1).path("code").asText());
        assertEquals("PRODUCT_CLASS", driverRequests.get(1).path("driverType").asText());
        assertEquals(List.of(MAPPING), deletedMappings);
        assertEquals("unchanged", publish(true, "").path("action").asText());
        assertEquals(2, mappingAttempts);
        assertEquals(2, driverRequests.size());
    }

    @Test
    public void addsTheNameDriverAlongsideALegacyDriverOnlyMappingAndRetainsItsDates() {
        publish(false, "");
        var original = mappings.get(0);
        original.put("startDate", "2024-11-21");
        ((com.fasterxml.jackson.databind.node.ObjectNode) original.path("mappedEntities")).remove("taxpayerId");

        JsonNode result = publish(true, "");
        assertEquals("created", result.path("action").asText());
        assertTrue(result.path("keptSkuMapping").asBoolean());
        assertEquals(2, mappings.size());
        assertEquals(MAPPING, mappings.get(0).path("id").asText());
        assertEquals("2024-11-21", mappings.get(0).path("startDate").asText());
        assertFalse(mappings.get(0).has("endDate"));
        assertEquals(1, mappings.get(0).at("/mappedEntities/driverIds").size());
        assertEquals(java.time.LocalDate.now().toString(), mappings.get(1).path("startDate").asText());
        assertEquals(2, mappings.get(1).at("/mappedEntities/driverIds").size());
        mappings.forEach(mapping -> assertFalse(mapping.path("mappedEntities").has("taxpayerId")));
        assertTrue(deletedMappings.isEmpty());
        assertEquals("unchanged", publish(true, "").path("action").asText());
        assertEquals(2, mappingAttempts);
    }

    @Test
    public void retainsTheOlderSkuMappingIfTheCombinedMappingCannotBeCreated() {
        publish(false, "");
        mappings.get(0).put("startDate", "2024-11-21");
        failNextMapping = true;
        ResponseStatusException failure = assertThrows(ResponseStatusException.class, () -> publish(true, ""));
        assertTrue(failure.getReason().contains("The prior mapping is still in place"));
        assertEquals(1, mappings.size());
        assertEquals(MAPPING, mappings.get(0).path("id").asText());
        assertTrue(deletedMappings.isEmpty());
        assertEquals("created", publish(true, "").path("action").asText());
        assertEquals(2, driverRequests.size());
        assertEquals(2, mappings.size());
    }

    @Test
    public void leavesDifferentlyScopedMappingsInPlace() {
        publish(false, "");
        ((com.fasterxml.jackson.databind.node.ObjectNode) mappings.get(0).path("mappedEntities"))
                .put("taxpayerId", NEW_CATEGORY);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> publish(true, ""));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals(1, mappingAttempts);
        assertEquals(1, driverRequests.size());
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    public void listsActiveTaxpayersWhenTheNameSearchOmitsItsEmptyList() {
        JsonNode matches = vertex.findTaxpayers("DEMO", null, "Vertex HQ");
        assertEquals(1, matches.path("taxpayers").size());
        assertEquals("Vertex HQ", matches.at("/taxpayers/0/code").asText());
        assertEquals(TAXPAYER, matches.at("/taxpayers/0/id").asText());
        assertEquals(1, vertex.findTaxpayers("DEMO", null, "").path("taxpayers").size());
    }

    @Test
    public void resolvesOnlyActiveTaxpayersFromTheSavedConnection() {
        var selected = vertex.resolveTaxpayer("DEMO", null, TAXPAYER);
        assertEquals(TAXPAYER, selected.id());
        assertEquals("Vertex HQ", selected.code());
        taxpayerStatus = 400;
        assertThrows(ResponseStatusException.class, () -> vertex.resolveTaxpayer("DEMO", null, TAXPAYER));
        assertThrows(ResponseStatusException.class, () -> vertex.resolveTaxpayer("DEMO", null, "bad-id"));
    }

    @Test
    public void rejectsATaxpayerFromAnotherPartitionBeforeWritingAnyDriversOrMappings() {
        taxpayerStatus = 400;
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> publish(true, ""));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertTrue(error.getReason().contains("unavailable in this O Series partition"));
        assertTrue(driverRequests.isEmpty());
        assertEquals(0, mappingAttempts);
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    public void usesTheStoreOseriesConnectionWithoutAnEnvironmentStoreCodeMatch() throws Exception {
        TaxConfiguration storeSettings = new TaxConfiguration();
        storeSettings.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/tax-config-api/config/v2");
        storeSettings.setOseriesClientId("store-config");
        storeSettings.setOseriesClientSecret("fixture-secret");
        storeSettings.setOseriesTaxpayerId(TAXPAYER);
        TaxConfiguration restored = json.readValue(storeSettings.toJSONString(), TaxConfiguration.class);
        assertEquals(1, vertex.findCategories("OTHER", restored, "Children's supplements").size());
        assertEquals("created", vertex.publish("OTHER", restored, CATEGORY, "DS001", "Dextrose Tabs",
                false, "").path("action").asText());
        assertTrue(tokenRequests.get(0).contains("client_id=store-config"));
        assertEquals(TAXPAYER, mappings.get(0).at("/mappedEntities/taxpayerId").asText());
    }

    @Test
    public void resolvesTheVertexHostAndUsesSavedCalculationCredentialsForTheSameSite() {
        TaxConfiguration storeSettings = calculationConnection();
        assertEquals(1, vertex.findCategories("OTHER", storeSettings, "Children's supplements").size());
        assertTrue(tokenRequests.get(0).contains("client_id=existing-calculation"));
        assertEquals("https://calcconnect.vertexsmb.com/tax-config-api/config/v2/taxability-categories",
                lastCategoryUrl);
    }

    @Test
    public void neverUsesCalculationCredentialsOnAnotherHostOrWithAPartialConfigurationCredential() {
        TaxConfiguration storeSettings = calculationConnection();
        storeSettings.setOseriesConfigUrl("https://other.ondemand.vertexinc.com");
        ResponseStatusException wrongHost = assertThrows(ResponseStatusException.class,
                () -> vertex.findCategories("OTHER", storeSettings, "Children's supplements"));
        assertTrue(wrongHost.getReason().contains("client ID and client secret"));
        assertTrue(tokenRequests.isEmpty());

        storeSettings.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/");
        storeSettings.setOseriesClientId("dedicated-id");
        ResponseStatusException partial = assertThrows(ResponseStatusException.class,
                () -> vertex.findCategories("OTHER", storeSettings, "Children's supplements"));
        assertTrue(partial.getReason().contains("configuration client secret"));
        assertTrue(tokenRequests.isEmpty());
    }

    private TaxConfiguration calculationConnection() {
        TaxConfiguration configuration = new TaxConfiguration();
        configuration.setOseriesConfigUrl("https://calcconnect.vertexsmb.com/");
        configuration.setTaxCalcURL("https://calcconnect.vertexsmb.com/vertex-ws/v2/supplies");
        configuration.setTaxCalcClientId("existing-calculation");
        configuration.setTaxCalcClientSecret("fixture-secret");
        return configuration;
    }

    @Test
    public void preservesEarlierMappingDatesAndResumesAfterFailedRemoval() {
        publish(false, "Original review");
        String originalId = mappings.get(0).path("id").asText();
        mappings.get(0).put("startDate", "2020-01-01");
        failNextDelete = true;
        assertThrows(ResponseStatusException.class, () -> publish(false, "Updated review"));
        assertEquals(3, mappings.size());
        assertTrue(deletedMappings.isEmpty());
        assertEquals("updated", publish(false, "Updated review").path("action").asText());
        assertEquals(List.of(originalId), deletedMappings);
        assertEquals(3, mappingAttempts);
        assertEquals(1, driverRequests.size());
        JsonNode history = mappings.get(0);
        assertEquals("2020-01-01", history.path("startDate").asText());
        assertEquals(java.time.LocalDate.now().minusDays(1).toString(), history.path("endDate").asText());
        assertTrue(history.path("note").asText().contains("Original review"));
        assertTrue(mappings.get(1).path("note").asText().contains("Updated review"));
        assertEquals("unchanged", publish(false, "Updated review").path("action").asText());
    }

    @Test
    public void keepsTheOriginalIfTheReplacementCannotBeCreated() {
        publish(false, "Original review");
        failNextMapping = true;
        assertThrows(ResponseStatusException.class, () -> publish(false, "Updated review"));
        assertTrue(deletedMappings.isEmpty());
        assertEquals(1, mappings.size());
        assertTrue(mappings.get(0).path("note").asText().contains("Original review"));
    }

    @Test
    public void changesTheCategoryForTheExistingSkuDriver() {
        publish(false, "");
        String originalId = mappings.get(0).path("id").asText();
        JsonNode updated = vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", false, "");
        assertEquals("updated", updated.path("action").asText());
        assertEquals(1, driverRequests.size());
        assertEquals(1, mappings.size());
        assertEquals(NEW_CATEGORY, mappings.get(0).path("categoryId").asText());
        assertEquals(PRODUCT, mappings.get(0).at("/mappedEntities/driverIds/0").asText());
        assertEquals(List.of(originalId), deletedMappings);
    }

    @Test
    void checksLiveMappingBeforePublishingAndRequiresNewReviewWhenItChanges() {
        JsonNode empty = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", true, "", "").path("review");
        assertTrue(empty.path("mappings").isEmpty());
        assertEquals("DS001", empty.path("sku").asText());
        assertEquals("Dextrose Tabs", empty.path("productClassCode").asText());
        assertEquals(0, mappingAttempts);
        assertTrue(driverRequests.isEmpty());

        publish(true, "");
        JsonNode existing = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", true, "",
                empty.path("revision").asText()).path("review");
        assertEquals(MAPPING, existing.at("/mappings/0/id").asText());
        assertEquals("Children's supplements", existing.at("/mappings/0/category").asText());
        assertEquals("Dextrose Tabs", existing.at("/mappings/0/drivers/0/name").asText());
        assertEquals("DS001", existing.at("/mappings/0/drivers/0/code").asText());
        assertEquals("Dextrose Tabs", existing.at("/mappings/0/drivers/1/code").asText());
        assertEquals(1, mappingAttempts);

        JsonNode confirmed = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", true, "",
                existing.path("revision").asText());
        assertEquals("unchanged", confirmed.path("action").asText());
        assertEquals(1, mappingAttempts);
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    void keepsReviewedUnscopedSkuAndPublishesOnlyTheNewTaxpayerCombination() {
        publish(true, "");
        var original = mappings.get(0).put("startDate", "2020-01-01");
        var entities = (com.fasterxml.jackson.databind.node.ObjectNode) original.path("mappedEntities");
        entities.remove("taxpayerId");
        entities.putArray("driverIds").add(PRODUCT);
        var before = original.deepCopy();
        var review = vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", true, "", "").path("review");
        assertTrue(vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", true, "", "stale", true)
                .has("review"));
        assertEquals(1, mappingAttempts);
        var saved = vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", true, "",
                review.path("revision").asText(), true);
        assertTrue(saved.path("keptSkuMapping").asBoolean());
        assertEquals(before, mappings.get(0));
        assertTrue(deletedMappings.isEmpty());
        assertEquals(2, mappings.size());
        assertEquals(TAXPAYER, mappings.get(1).at("/mappedEntities/taxpayerId").asText());
        assertEquals(2, mappings.get(1).at("/mappedEntities/driverIds").size());
        assertEquals(NEW_CATEGORY, mappings.get(1).path("categoryId").asText());
        saved.put("sku", "DS001").put("includeProductClass", true).put("productClassCode", "Dextrose Tabs")
                .put("categoryId", NEW_CATEGORY);
        var live = vertex.inspectDrivers("DEMO", null, "DS001", "Dextrose Tabs");
        assertEquals("Verified with fallback", check(saved, live));
        assertEquals("Mapping changed", check(saved.deepCopy().put("keptSkuMapping", false), live));
        var refreshed = vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", true, "",
                "", false, saved);
        assertEquals(saved, refreshed.path("confirmation"));
        assertFalse(refreshed.has("review"));
        assertEquals(2, mappingAttempts);
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    void reloadingOrResubmittingAnExactAssignmentOnlyVerifiesIt() {
        publish(true, "");
        projectDriver = true;
        var saved = json.createObjectNode().put("sku", "DS001").put("categoryId", CATEGORY)
                .put("includeProductClass", true).put("productClassCode", "Dextrose Tabs").put("mappingId", MAPPING);
        for (String revision : List.of("", "stale")) {
            var result = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", true, "",
                    revision, false, saved);
            assertEquals("unchanged", result.path("action").asText());
            assertFalse(result.has("review"));
            assertEquals(2, result.at("/verifiedMapping/drivers").size());
            assertEquals(saved, result.path("confirmation"));
        }
        assertTrue(vertex.publish("DEMO", null, NEW_CATEGORY, "DS001", "Dextrose Tabs", true, "",
                "", false, saved).has("review"));
        assertTrue(vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "",
                "", false, saved).has("review"));
        assertTrue(vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", true, "",
                "", false, saved.deepCopy().put("mappingId", OLD_CATEGORY)).has("review"));
        assertEquals(1, mappingAttempts);
        assertEquals(2, driverRequests.size());
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    void skuOnlyConfirmationStillRequiresReviewForOverlapsOrInactiveDrivers() {
        publish(false, "");
        var saved = json.createObjectNode().put("sku", "DS001").put("categoryId", CATEGORY)
                .put("includeProductClass", false).put("mappingId", MAPPING);
        var result = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "", "", false, saved);
        assertEquals(saved, result.path("confirmation"));
        mappings.add(mappings.get(0).deepCopy().put("id", OLD_CATEGORY).put("categoryId", NEW_CATEGORY));
        var conflict = vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "", "", false, saved);
        assertTrue(conflict.has("review"));
        mappings.remove(1);
        mappings.get(0).put("startDate", "2099-01-01");
        assertTrue(vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", false, "",
                "", false, saved).has("review"));
        assertEquals(1, mappingAttempts);
        assertTrue(deletedMappings.isEmpty());
    }

    @Test
    void inspectsBothDriversWhenFilteredResultsProjectOnlyOneAndDetectsDrift() {
        publish(true, "");
        projectDriver = true;
        var review = vertex.inspectDrivers("DEMO", null, "DS001", "Dextrose Tabs");
        assertEquals(2, review.at("/mappings/0/drivers").size());
        var saved = json.createObjectNode().put("sku", "DS001").put("categoryId", CATEGORY)
                .put("includeProductClass", true).put("productClassCode", "Dextrose Tabs").put("mappingId", MAPPING);
        assertEquals("Verified", check(saved, review));
        assertEquals("Unconfirmed", check(null, review));
        assertEquals("Mapping changed", check(saved.deepCopy().put("mappingId", OLD_CATEGORY), review));
        assertEquals("Mapping changed", check(saved.deepCopy().put("categoryId", OLD_CATEGORY), review));
        var row = (com.fasterxml.jackson.databind.node.ObjectNode) review.at("/mappings/0");
        row.put("taxpayerId", OLD_CATEGORY);
        assertEquals("Missing", check(saved, review));
        row.put("taxpayerId", TAXPAYER);
        row.withArray("drivers").remove(1);
        assertEquals("Missing", check(saved, review));
        assertEquals("Verified", check(saved.deepCopy().put("includeProductClass", false), review));
        row.put("active", false);
        assertEquals("Missing", check(saved, review));
        assertEquals(1, mappingAttempts);
        assertTrue(deletedMappings.isEmpty());
    }

    private String check(JsonNode saved, JsonNode review) {
        return ClassificationDriverController.verify("DS001", "Dextrose Tabs", saved, review).status();
    }

    private JsonNode publish(boolean includeClass, String notes) {
        return vertex.publish("DEMO", null, CATEGORY, "DS001", "Dextrose Tabs", includeClass, notes);
    }

    private HttpResponse<String> respond(HttpRequest request) throws Exception {
        String path = request.uri().getPath();
        boolean post = request.method().equals("POST");
        if (path.endsWith("/token")) {
            tokenRequests.add(body(request));
            return response(200, "{\"access_token\":\"fixture\",\"expires_in\":3600}");
        }
        if (path.endsWith("/categorize/persist")) {
            assertTrue(post);
            categorizationRequests.add(json.readTree(body(request)));
            return response(startJobCode, startJobCode == 200 ? "{\"id\":\"" + JOB + "\"}" : startJobError);
        }
        if (path.endsWith("/categorize/status/" + JOB)) {
            assertEquals("GET", request.method());
            assertEquals("Bearer fixture", request.headers().firstValue("Authorization").orElse(""));
            return response(jobStatusCode, jobStatus);
        }
        var category = json.createObjectNode().put("id", CATEGORY).put("name", "Children's supplements");
        category.putArray("qualifyingConditions").add("Sold as a dietary supplement");
        if (path.endsWith("/taxability-categories")) {
            lastCategoryUrl = request.uri().getScheme() + "://" + request.uri().getHost() + path;
            assertTrue(request.uri().getQuery().contains("eq 'Children''s supplements'"));
            return response(200, "{\"categories\":[" + category + "]}");
        }
        if (path.endsWith("/taxability-categories/" + CATEGORY)) {
            return response(200, category.toString());
        }
        if (path.endsWith("/taxability-categories/" + NEW_CATEGORY)) {
            return response(200, json.createObjectNode().put("id", NEW_CATEGORY).put("name", "Dietary Supplements").toString());
        }
        if (path.endsWith("/taxability-categories/" + WINE)) {
            assertFalse(post);
            return response(200, json.createObjectNode().put("id", WINE).put("name", "Wine")
                    .put("parentCategoryId", ALCOHOL).toString());
        }
        if (path.endsWith("/taxability-categories/" + ALCOHOL + "/hierarchy")) {
            assertFalse(post);
            var hierarchy = json.createObjectNode().put("truncated", false);
            var categories = hierarchy.putArray("categories");
            categories.addObject().put("id", ALCOHOL).put("name", "Alcoholic Beverages");
            categories.addObject().put("id", BEER).put("name", "Beer/Malt Beverages").put("parentCategoryId", ALCOHOL);
            categories.addObject().put("id", OLD_CATEGORY).put("name", "Expired category")
                    .put("parentCategoryId", ALCOHOL).put("endDate", "2020-01-01");
            return response(200, hierarchy.toString());
        }
        if (path.endsWith("/taxability-categories/" + WINE + "/hierarchy")) {
            assertFalse(post);
            String query = request.uri().getQuery();
            assertTrue(query.contains("$top=500"));
            var hierarchy = json.createObjectNode();
            var categories = hierarchy.putArray("categories");
            if (query.contains("$skip=0")) {
                hierarchy.put("truncated", true);
                categories.addObject().put("id", WINE).put("name", "Wine").put("parentCategoryId", ALCOHOL);
                categories.addObject().put("id", STILL_WINE).put("name", "Still Wine").put("parentCategoryId", WINE);
            } else {
                assertTrue(query.contains("$skip=2"));
                hierarchy.put("truncated", false);
                categories.addObject().put("id", RED_WINE).put("name", "Red Wine").put("parentCategoryId", STILL_WINE);
            }
            return response(200, hierarchy.toString());
        }
        if (path.endsWith("/taxability-categories/" + RED_WINE)) {
            return response(200, json.createObjectNode().put("id", RED_WINE).put("name", "Red Wine")
                    .put("parentCategoryId", STILL_WINE).toString());
        }
        if (path.endsWith("/taxability-categories/" + RED_WINE + "/hierarchy")) {
            var hierarchy = json.createObjectNode().put("truncated", false);
            hierarchy.putArray("categories").addObject().put("id", RED_WINE).put("name", "Red Wine")
                    .put("parentCategoryId", STILL_WINE);
            return response(200, hierarchy.toString());
        }
        if (path.endsWith("/taxpayers/" + TAXPAYER)) {
            return response(taxpayerStatus, taxpayerStatus == 200
                    ? json.createObjectNode().put("id", TAXPAYER).put("code", "Vertex HQ")
                        .put("startDate", "2020-01-01").toString()
                    : json.createObjectNode().put("errorMessage", "Invalid uuid for the user partition.").toString());
        }
        if (path.endsWith("/taxpayers")) {
            com.fasterxml.jackson.databind.node.ObjectNode listing = json.createObjectNode();
            String query = request.uri().getQuery();
            if (query != null && query.contains("name eq")) {
                return response(200, listing.put("count", 0).put("truncated", false).toString());
            }
            var taxpayers = listing.putArray("taxpayers");
            taxpayers.addObject().put("id", TAXPAYER).put("code", "Vertex HQ").put("name", "Shopizer Vertex Inc")
                    .put("startDate", "2020-01-01");
            taxpayers.addObject().put("id", NEW_CATEGORY).put("code", "Old store")
                    .put("startDate", "2020-01-01").put("endDate", "2021-01-01");
            return response(200, listing.toString());
        }
        if (path.endsWith("/taxability-drivers/" + PRODUCT_CLASS)) {
            assertEquals("GET", request.method());
            var driver = driverRequests.stream().filter(d -> "PRODUCT_CLASS".equals(d.path("driverType").asText()))
                    .findFirst().orElseThrow();
            return response(200, ((com.fasterxml.jackson.databind.node.ObjectNode) driver.deepCopy())
                    .put("id", PRODUCT_CLASS).toString());
        }
        if (path.endsWith("/taxability-drivers")) {
            if (post) {
                JsonNode body = json.readTree(body(request));
                driverRequests.add(body);
                String id = "PRODUCT".equals(body.path("driverType").asText()) ? PRODUCT : PRODUCT_CLASS;
                if (loseNextDriverCreateResponse) {
                    loseNextDriverCreateResponse = false;
                    return response(503, "{}");
                }
                return response(201, json.createObjectNode().put("id", id).toString());
            }
            String query = request.uri().getQuery();
            JsonNode drivers = json.createArrayNode().addAll(driverRequests.stream()
                    .filter(driver -> query.contains("code eq '" + driver.path("code").asText() + "'"))
                    .map(driver -> json.createObjectNode().put("driverType", driver.path("driverType").asText())
                            .put("code", driver.path("code").asText())
                            .put("name", driver.path("name").asText())
                            .put("owningTaxpayerId", driver.path("owningTaxpayerId").asText())
                            .put("id", "PRODUCT".equals(driver.path("driverType").asText()) ? PRODUCT : PRODUCT_CLASS))
                    .collect(java.util.stream.Collectors.toList()));
            return response(200, drivers.isEmpty() ? "{}"
                    : "{\"drivers\":" + drivers + "}");
        }
        if (path.endsWith("/taxability-mappings")) {
            if (post) {
                mappingAttempts++;
                if (failNextMapping) {
                    failNextMapping = false;
                    return response(503, "{}");
                }
                com.fasterxml.jackson.databind.node.ObjectNode mapping =
                        (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(body(request));
                String id = mappingAttempts == 1 ? MAPPING : java.util.UUID.randomUUID().toString();
                mapping.put("id", id);
                mappings.add(mapping);
                if (loseNextMappingCreateResponse) {
                    loseNextMappingCreateResponse = false;
                    return response(503, "{}");
                }
                return response(201, mapping.toString());
            }
            if (projectDriver) {
                var result = mappings.get(0).deepCopy();
                ((com.fasterxml.jackson.databind.node.ObjectNode) result.path("mappedEntities")).putArray("driverIds")
                        .add(request.uri().getQuery().contains(PRODUCT_CLASS) ? PRODUCT_CLASS : PRODUCT);
                return response(200, json.createObjectNode().set("mappings", json.createArrayNode().add(result)).toString());
            }
            var visible = mappings.stream().filter(mapping ->
                    java.util.stream.StreamSupport.stream(mapping.at("/mappedEntities/driverIds").spliterator(), false)
                            .anyMatch(driver -> request.uri().getQuery().contains(driver.asText()))).toList();
            return response(200, visible.isEmpty() ? json.createObjectNode().put("count", 0).toString()
                    : json.createObjectNode().set("mappings", json.createArrayNode().addAll(visible)).toString());
        }
        if (path.contains("/taxability-mappings/")) {
            String id = path.substring(path.lastIndexOf('/') + 1);
            if (request.method().equals("GET")) {
                mappingReadbacks++;
                if (delayNextMappingReadback) {
                    delayNextMappingReadback = false;
                    return response(404, "{}");
                }
                if (changeNextMappingReadback) {
                    changeNextMappingReadback = false;
                    return mappings.stream().filter(mapping -> id.equals(mapping.path("id").asText())).findFirst()
                            .map(mapping -> response(200, mapping.deepCopy().put("categoryId", OLD_CATEGORY).toString()))
                            .orElseGet(() -> response(404, "{}"));
                }
                return mappings.stream().filter(mapping -> id.equals(mapping.path("id").asText()))
                        .findFirst().map(mapping -> response(200, mapping.toString())).orElseGet(() -> response(404, "{}"));
            }
            assertEquals("DELETE", request.method());
            if (failNextDelete) {
                failNextDelete = false;
                return response(503, "{}");
            }
            mappings.removeIf(mapping -> id.equals(mapping.path("id").asText()));
            deletedMappings.add(id);
            return response(204, "");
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
