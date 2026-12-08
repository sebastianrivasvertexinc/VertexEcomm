package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.constants.Constants;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping(value = "/admin/products/smart-categorization", produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('PRODUCTS')")
public class ProductCategorizationController {
    private final ProductService products;
    private final VertexProductCategorization vertex;
    private final TaxService taxService;

    public ProductCategorizationController(ProductService products, VertexProductCategorization vertex, TaxService taxService) {
        this.products = products;
        this.vertex = vertex;
        this.taxService = taxService;
    }

    @PostMapping(value = "/recommend.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode recommend(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        MerchantStore store = store(request);
        TaxConfiguration settings = vertex.hasServerRecommendationCredentials(store.getCode())
                ? null : taxService.getTaxConfiguration(store);
        return vertex.classify(store.getCode(), settings, required(input, "sku", "SKU", 40), required(input, "title", "product name", 128),
                input.path("description").asText("").strip());
    }

    @PostMapping(value = "/categories.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode categories(@RequestBody JsonNode input, HttpServletRequest request) {
        oSeriesStore(request);
        return vertex.findCategories(required(input, "query", "category name or code", 256));
    }

    @PostMapping(value = "/publish.html", consumes = MediaType.APPLICATION_JSON_VALUE,
            headers = "X-Requested-With=XMLHttpRequest")
    public JsonNode publish(@RequestBody JsonNode input, HttpServletRequest request) throws Exception {
        MerchantStore store = oSeriesStore(request);
        long productId = input.path("productId").asLong();
        Product product = productId > 0 ? products.getById(productId) : null;
        if (product == null || !store.getId().equals(product.getMerchantStore().getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Save the product before publishing to O Series.");
        }
        String sku = required(input, "sku", "SKU", 40);
        String title = required(input, "title", "product name", 128);
        if (!sku.equals(product.getSku()) || product.getDescriptions().stream().noneMatch(d -> title.equals(d.getName()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Save the current SKU and product name before publishing to O Series.");
        }
        String categoryId = required(input, "categoryId", "taxability category", 36);
        if (!VertexProductCategorization.isUuid(categoryId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid O Series taxability category.");
        }
        boolean includeProductClass = input.path("includeProductClass").asBoolean();
        if (includeProductClass && title.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The product class code can have at most 40 characters.");
        }
        String conditions = input.path("qualifyingConditions").asText("").strip();
        if (conditions.length() > 960) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Keep the qualifying condition notes under 960 characters.");
        }
        return vertex.publish(categoryId, sku, title, includeProductClass, conditions);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> vertexError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatus()).body(Map.of("message", error.getReason()));
    }

    private MerchantStore store(HttpServletRequest request) {
        MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Select a store to use Smart Categorization.");
        }
        return store;
    }

    private MerchantStore oSeriesStore(HttpServletRequest request) {
        MerchantStore store = store(request);
        if (!vertex.supportsStore(store.getCode())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The O Series connection is not configured for this store. Set VERTEX_PRODUCT_STORE_CODE and the O Series connection settings on the server.");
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
