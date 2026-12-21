package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductCategorizationRecordTest {
    private static final String JOB_ID = "5f5a7f86-6e8d-4c1a-a2c7-9d8b7e6f5a4b";
    private static final String CATEGORY_ID = "00000000-0000-4000-8000-000000000002";
    private final ObjectMapper json = new ObjectMapper();
    private final MerchantStore store = new MerchantStore();
    private final Product product = new Product();
    private final ProductCategorizationRecord records = new ProductCategorizationRecord();
    private final VertexProductCategorization vertex = mock(VertexProductCategorization.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private ProductCategorizationController controller;

    @BeforeEach
    void setup() throws Exception {
        store.setId(3);
        store.setCode("DEMO");
        product.setId(12L);
        product.setMerchantStore(store);
        product.setSku("DS001");
        product.setDescriptions(Set.of(description("Dextrose Tabs"), description("Comprimés de dextrose")));
        request.setAttribute(Constants.ADMIN_STORE, store);
        EntityManager entities = mock(EntityManager.class);
        when(entities.find(Product.class, 12L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(product);
        ReflectionTestUtils.setField(records, "entities", entities);
        ProductService products = mock(ProductService.class);
        when(products.getById(12L)).thenReturn(product);
        controller = new ProductCategorizationController(products, vertex, mock(TaxService.class), records);
        when(vertex.recommendationIdentifierType("DEMO", null)).thenReturn("GTIN");
        when(vertex.startRecommendation("DEMO", null, "DS001", "Dextrose Tabs", "", "0012345678905"))
                .thenReturn(json.createObjectNode().put("jobId", JOB_ID));
        ObjectNode recommendation = json.createObjectNode().put("state", "complete").put("category", "Suggested category")
                .put("confidence", "0.96").put("reasoning", "Vertex reasoning");
        recommendation.putArray("qualifyingConditions").add("Condition");
        when(vertex.recommendationStatus("DEMO", null, JOB_ID)).thenReturn(recommendation);
    }

    @Test
    void restoresThePendingJobAndSavesTheResultAndConfirmedCategorySeparately() throws Exception {
        controller.recommend(input(12), request);
        assertEquals(JOB_ID, controller.saved(12, request).getBody().at("/pendingJob/id").asText());
        controller.recommendationStatus(json.createObjectNode().put("jobId", JOB_ID), request);
        JsonNode saved = controller.saved(12, request).getBody();
        assertFalse(saved.has("pendingJob"));
        assertEquals("0.96", saved.at("/recommendation/confidence").asText());
        assertEquals("Vertex reasoning", saved.at("/recommendation/reasoning").asText());
        assertEquals("Condition", saved.at("/recommendation/qualifyingConditions/0").asText());
        product.getDescriptions().forEach(description -> assertEquals("Previous category", description.getMetatagDescription()));

        var selection = input(12).put("categoryId", CATEGORY_ID).put("includeProductClass", true);
        var review = json.createObjectNode();
        review.putObject("review").put("revision", "fixture-review").putArray("mappings");
        when(vertex.publish("DEMO", null, CATEGORY_ID, "DS001", "Dextrose Tabs", true, "", "", false, null))
                .thenReturn(review);
        assertEquals("fixture-review", controller.reviewMapping(selection, request).at("/review/revision").asText());
        assertFalse(controller.saved(12, request).getBody().has("confirmation"));
        product.getDescriptions().forEach(description -> assertEquals("Previous category", description.getMetatagDescription()));

        when(vertex.publish("DEMO", null, CATEGORY_ID, "DS001", "Dextrose Tabs", true, "", "fixture-review", false, null))
                .thenReturn(json.createObjectNode().put("category", "Confirmed category").put("mappingId", "fixture-mapping"));
        JsonNode result = controller.publish(selection.put("reviewed", "fixture-review"), request);
        assertEquals("Confirmed category", result.at("/confirmation/category").asText());
        assertEquals("Dextrose Tabs", result.at("/confirmation/productClassCode").asText());
        product.getDescriptions().forEach(description -> assertEquals("Confirmed category", description.getMetatagDescription()));
        saved = controller.saved(12, request).getBody();
        assertEquals("Suggested category", saved.at("/recommendation/category").asText());
        assertEquals("fixture-mapping", saved.at("/confirmation/mappingId").asText());

        var original = product.getSmartCategorizationConfirmation();
        var confirmation = saved.path("confirmation");
        var verified = json.createObjectNode().put("action", "unchanged");
        verified.set("confirmation", confirmation);
        when(vertex.publish("DEMO", null, CATEGORY_ID, "DS001", "Dextrose Tabs", true, "", "", false, confirmation))
                .thenReturn(verified);
        assertEquals(verified, controller.reviewMapping(selection, request));
        assertEquals(original, product.getSmartCategorizationConfirmation());
    }

    @Test
    void attachesADraftRecommendationOnlyAfterSavingItsProduct() throws Exception {
        controller.recommend(input(0), request);
        request.setParameter("smartCategorizationJobId", JOB_ID);
        assertNull(ProductCategorizationController.completedRecommendation(request, store, null));
        ProductCategorizationController.linkDraftRecommendation(request, store, product, records);
        assertEquals(JOB_ID, controller.saved(12, request).getBody().at("/pendingJob/id").asText());
        controller.recommendationStatus(json.createObjectNode().put("jobId", JOB_ID), request);
        assertEquals("GTIN", records.read(product).at("/recommendation/identifierType").asText());
    }

    private ObjectNode input(long productId) {
        return json.createObjectNode().put("productId", productId).put("sku", "DS001")
                .put("title", "Dextrose Tabs").put("identifier", "0012345678905");
    }

    private static ProductDescription description(String title) {
        ProductDescription description = new ProductDescription();
        description.setName(title);
        description.setMetatagDescription("Previous category");
        return description;
    }
}
