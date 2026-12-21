package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping(value = "/admin/products/smart-categorization", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('PRODUCTS')")
public class ProductCategorizationController {
    private static final String RECOMMENDATION_JOBS = ProductCategorizationController.class.getName() + ".jobs";
    private static final int MAX_SESSION_JOBS = 20;
    private final ProductService products;
    private final VertexProductCategorization vertex;
    private final TaxService taxService;
    private final ProductCategorizationRecord records;

    public ProductCategorizationController(ProductService products, VertexProductCategorization vertex,
                                           TaxService taxService,
                                           ProductCategorizationRecord records) {
        this.products = products;
        this.vertex = vertex;
        this.taxService = taxService;
        this.records = records;
    }

    @GetMapping(value = "/saved.html", headers = "X-Requested-With=XMLHttpRequest")
    @Transactional(readOnly = true)
    public ResponseEntity<JsonNode> saved(@RequestParam long productId,
                                          HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        Product product = product(productId, store);
        ObjectNode result = records.read(product);
        result.put("hasSavedAttributes", !product.getAttributes().isEmpty());
        recommendationJobs(request.getSession(false)).entrySet().stream()
                .filter(entry -> {
                    RecommendationJob job = entry.getValue();
                    return job.productId == productId && job.completed == null && job.store.equals(store.getCode())
                            && job.matches(product);
                })
                .max(Comparator.comparingLong(entry -> entry.getValue().requestedAt))
                .ifPresent(entry -> {
                    RecommendationJob job = entry.getValue();
                    result.putObject("pendingJob").put("id", entry.getKey()).put("identifierType", job.type)
                            .put("identifier", job.identifier);
                });
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
    }

    @GetMapping(value = "/identifier.html", headers = "X-Requested-With=XMLHttpRequest")
    public ResponseEntity<Map<String, Object>> identifier(HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("type", vertex.recommendationIdentifierType(store.getCode(), recommendationSettings(store)),
                        "serverManaged", vertex.hasServerIdentifierType(store.getCode())));
    }

    @PostMapping(value = "/recommend.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public ResponseEntity<JsonNode> recommend(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        long productId = input.path("productId").asLong();
        if (productId > 0) {
            product(productId, store);
        }
        TaxConfiguration settings = recommendationSettings(store);
        String sku = input.path("sku").asText("").strip();
        String title = required(input, "title", "product name", 128);
        String description = input.path("description").asText("").strip();
        String identifier = input.path("identifier").asText("").strip();
        String type = vertex.recommendationIdentifierType(store.getCode(), settings);
        RecommendationJob tracking = new RecommendationJob(store.getCode(), productId, sku, title, description, type,
                "SKU".equals(type) ? sku : identifier, Instant.now().toEpochMilli());
        JsonNode job = vertex.startRecommendation(store.getCode(), settings, sku, title,
                description, identifier);
        HttpSession session = request.getSession();
        synchronized (WebUtils.getSessionMutex(session)) {
            Map<String, RecommendationJob> jobs = new LinkedHashMap<>(recommendationJobs(session));
            jobs.put(job.path("jobId").asText(), tracking);
            if (jobs.size() > MAX_SESSION_JOBS) {
                jobs.remove(jobs.keySet().iterator().next());
            }
            session.setAttribute(RECOMMENDATION_JOBS, jobs);
        }
        return ResponseEntity.accepted().body(job);
    }

    @PostMapping(value = "/status.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode recommendationStatus(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        String jobId = required(input, "jobId", "categorization job ID", 36);
        HttpSession session = request.getSession(false);
        RecommendationJob tracking = recommendationJobs(session).get(jobId);
        if (!VertexProductCategorization.isUuid(jobId) || tracking == null || !store.getCode().equals(tracking.store)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "This categorization job is no longer available in this session. Start a new recommendation.");
        }
        if (tracking.completed != null) {
            return tracking.completed;
        }
        TaxConfiguration settings = vertex.hasServerRecommendationCredentials(store.getCode())
                ? null : taxService.getTaxConfiguration(store);
        ObjectNode result = vertex.recommendationStatus(store.getCode(), settings, jobId);
        if ("complete".equals(result.path("state").asText())) {
            result.put("jobId", jobId).put("sku", tracking.sku).put("title", tracking.title)
                    .put("description", tracking.description)
                    .put("identifierType", tracking.type).put("identifier", tracking.identifier)
                    .put("requestedAt", tracking.requestedAt).put("completedAt", Instant.now().toString());
            synchronized (tracking) {
                if (tracking.productId > 0) {
                    records.remember(tracking.productId, store.getId(), result);
                }
                tracking.completed = result;
            }
        } else if ("failed".equals(result.path("state").asText())) {
            tracking.completed = result;
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, RecommendationJob> recommendationJobs(HttpSession session) {
        Object jobs = session == null ? null : session.getAttribute(RECOMMENDATION_JOBS);
        return jobs == null ? Map.of() : (Map<String, RecommendationJob>) jobs;
    }

    static JsonNode completedRecommendation(HttpServletRequest request, MerchantStore store, Long productId) {
        RecommendationJob tracking = submittedJob(request, store, productId);
        ObjectNode result = tracking == null ? null : tracking.completed;
        return result != null && "complete".equals(result.path("state").asText()) ? result : null;
    }

    static void linkDraftRecommendation(HttpServletRequest request, MerchantStore store, Product product,
                                        ProductCategorizationRecord records) {
        RecommendationJob tracking = submittedJob(request, store, null);
        if (tracking == null || !tracking.matches(product)) {
            return;
        }
        synchronized (tracking) {
            if (tracking.productId == 0) {
                tracking.productId = product.getId();
                JsonNode completed = tracking.completed;
                if (completed != null && "complete".equals(completed.path("state").asText())
                        && !completed.toString().equals(product.getSmartCategorizationRecommendation())) {
                    records.remember(product.getId(), store.getId(), completed);
                }
            }
        }
    }

    private static RecommendationJob submittedJob(HttpServletRequest request, MerchantStore store, Long productId) {
        String jobId = request.getParameter("smartCategorizationJobId");
        if (jobId == null || !VertexProductCategorization.isUuid(jobId)) {
            return null;
        }
        RecommendationJob tracking = recommendationJobs(request.getSession(false)).get(jobId);
        if (tracking == null || !store.getCode().equals(tracking.store)
                || tracking.productId != (productId == null ? 0 : productId)) {
            return null;
        }
        return tracking;
    }

    private TaxConfiguration recommendationSettings(MerchantStore store) throws Exception {
        return vertex.hasServerIdentifierType(store.getCode()) ? null : taxService.getTaxConfiguration(store);
    }

    @PostMapping(value = "/categories.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode categories(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        return vertex.findCategories(store.getCode(), taxService.getTaxConfiguration(store),
                required(input, "query", "category name or code", 256));
    }

    @GetMapping(value = "/category-hierarchy.html", headers = "X-Requested-With=XMLHttpRequest")
    public ResponseEntity<JsonNode> categoryHierarchy(@RequestParam String categoryId,
                                                       @RequestParam(defaultValue = "true") boolean includeParent,
                                                       HttpServletRequest request) throws Exception {
        validateCategoryId(categoryId);
        MerchantStore store = store(request);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                vertex.categoryHierarchy(store.getCode(), taxService.getTaxConfiguration(store), categoryId, includeParent));
    }

    @PostMapping(value = "/publish.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode publish(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        return processMapping(input, request, input.path("reviewed").asText(""));
    }

    @PostMapping(value = "/mapping-review.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode reviewMapping(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        return processMapping(input, request, "");
    }

    private JsonNode processMapping(JsonNode input, HttpServletRequest request, String reviewed) throws Exception {
        MerchantStore store = store(request);
        Product product = product(input.path("productId").asLong(), store);
        String sku = required(input, "sku", "SKU", 40);
        String title = required(input, "title", "product name", 128);
        if (!sku.equals(product.getSku()) || product.getDescriptions().stream().noneMatch(d -> title.equals(d.getName()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Save the current SKU and product name before publishing to O Series.");
        }
        String categoryId = required(input, "categoryId", "taxability category", 36);
        validateCategoryId(categoryId);
        boolean includeProductClass = input.path("includeProductClass").asBoolean();
        if (includeProductClass && title.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The product class code can have at most 40 characters.");
        }
        TaxConfiguration settings = taxService.getTaxConfiguration(store);
        boolean keepSku = input.path("keepSkuMapping").asBoolean(false) && !reviewed.isBlank();
        ObjectNode publication = vertex.publish(store.getCode(), settings, categoryId, sku, title, includeProductClass,
                "", reviewed, keepSku, records.read(product).get("confirmation"));
        if (publication.has("review") || publication.has("confirmation")) return publication;
        try {
            publication.set("confirmation", records.confirm(product.getId(), store.getId(), sku, categoryId,
                    publication, "", includeProductClass ? title : ""));
        } catch (DataAccessException | TransactionException failure) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "O Series saved the mapping. Shopizer could not save the Vertex Tax Category. Retry this selection.", failure);
        }
        return publication;
    }

    private static void validateCategoryId(String categoryId) {
        if (!VertexProductCategorization.isUuid(categoryId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid O Series taxability category.");
        }
    }

    private Product product(long id, MerchantStore store) throws Exception {
        Product product = id > 0 ? products.getById(id) : null;
        if (product == null || !store.getId().equals(product.getMerchantStore().getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Save the product before publishing to O Series.");
        }
        return product;
    }

    private static class RecommendationJob implements Serializable {
        private static final long serialVersionUID = 1L;

        final String store;
        volatile long productId;
        final String sku;
        final String title;
        final String description;
        final String type;
        final String identifier;
        final long requestedAt;
        volatile ObjectNode completed;

        RecommendationJob(String store, long productId, String sku, String title, String description, String type,
                          String identifier, long requestedAt) {
            this.store = store;
            this.productId = productId;
            this.sku = sku;
            this.title = title;
            this.description = description;
            this.type = type;
            this.identifier = identifier;
            this.requestedAt = requestedAt;
        }

        boolean matches(Product product) {
            return sku.equals(product.getSku()) && product.getDescriptions().stream()
                    .anyMatch(description -> title.equals(description.getName()));
        }
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> vertexError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    private MerchantStore store(HttpServletRequest request) {
        MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Select a store to use Smart Categorization.");
        }
        return store;
    }

    private static String required(JsonNode input, String key, String label, int limit) {
        String value = input.path(key).asText("").strip();
        if (value.isEmpty() || value.length() > limit) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a " + label + " with up to " + limit + " characters.");
        }
        return value;
    }
}
