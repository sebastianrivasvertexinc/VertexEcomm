package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.Date;

@Service
public class ProductCategorizationRecord {
    private final ObjectMapper json = new ObjectMapper();

    @PersistenceContext
    private EntityManager entities;

    ObjectNode read(Product product) {
        ObjectNode result = json.createObjectNode();
        JsonNode recommendation = parse(product.getSmartCategorizationRecommendation());
        JsonNode confirmation = parse(product.getSmartCategorizationConfirmation());
        if (recommendation != null) {
            result.set("recommendation", recommendation);
        }
        if (confirmation != null) {
            result.set("confirmation", confirmation);
        }
        return result;
    }

    @Transactional
    public void remember(long productId, Integer storeId, JsonNode recommendation) {
        Product product = entities.find(Product.class, productId, LockModeType.PESSIMISTIC_WRITE);
        if (product != null && storeId.equals(product.getMerchantStore().getId())) {
            attachRecommendation(product, recommendation);
        }
    }

    void attachRecommendation(Product product, JsonNode recommendation) {
        if (recommendation == null || !recommendation.path("sku").asText().equals(product.getSku())
                || product.getDescriptions().stream().noneMatch(description ->
                        recommendation.path("title").asText().equals(description.getName()))) {
            return;
        }
        JsonNode previous = parse(product.getSmartCategorizationRecommendation());
        if (previous == null || previous.path("requestedAt").asLong() <= recommendation.path("requestedAt").asLong()) {
            product.setSmartCategorizationRecommendation(recommendation.toString());
        }
    }

    @Transactional
    public ObjectNode confirm(long productId, Integer storeId, String sku, String categoryId,
                              JsonNode publication, String conditions, String productClassCode) {
        Product product = entities.find(Product.class, productId, LockModeType.PESSIMISTIC_WRITE);
        if (product == null || !storeId.equals(product.getMerchantStore().getId()) || !sku.equals(product.getSku())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "O Series saved the mapping, but the Shopizer product changed before its category could be saved.");
        }
        String category = publication.path("category").asText();
        Instant confirmedAt = Instant.now();
        product.getDescriptions().forEach(description -> updateCategory(description, category, confirmedAt));
        ObjectNode confirmation = json.createObjectNode().put("sku", sku).put("categoryId", categoryId)
                .put("category", category).put("mappingId", publication.path("mappingId").asText())
                .put("qualifyingConditions", conditions).put("includeProductClass", !productClassCode.isEmpty())
                .put("productClassCode", productClassCode)
                .put("keptSkuMapping", publication.path("keptSkuMapping").asBoolean())
                .put("confirmedAt", confirmedAt.toString());
        product.setSmartCategorizationConfirmation(confirmation.toString());
        return confirmation;
    }

    private void updateCategory(ProductDescription description, String category, Instant confirmedAt) {
        if (category.equals(description.getMetatagDescription())) {
            return;
        }
        if (description.getName() != null && !description.getName().isEmpty()) {
            description.setMetatagDescription(category);
            return;
        }
        // Imported translations can have a blank title. Save the tax category without revalidating that title.
        entities.createQuery("""
                        update ProductDescription d
                        set d.metatagDescription = :category,
                            d.auditSection.dateCreated = coalesce(d.auditSection.dateCreated, :updatedAt),
                            d.auditSection.dateModified = :updatedAt
                        where d.id = :id
                        """)
                .setParameter("category", category)
                .setParameter("updatedAt", Date.from(confirmedAt))
                .setParameter("id", description.getId())
                .executeUpdate();
        entities.refresh(description);
    }

    private JsonNode parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return json.readTree(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("The saved Smart Categorization details could not be read.", e);
        }
    }
}
