package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(value = "/admin/products/invoice-classifications", produces = "application/json",
        headers = "X-Requested-With=XMLHttpRequest")
@PreAuthorize("hasRole('PRODUCTS')")
public class ClassificationDriverController {
    private final EntityManager db;
    private final VertexProductCategorization vertex;
    private final ProductCategorizationRecord records;
    private final TaxServiceVtx tax;

    public ClassificationDriverController(EntityManager db, VertexProductCategorization vertex,
                                          ProductCategorizationRecord records, TaxServiceVtx tax) {
        this.db = db;
        this.vertex = vertex;
        this.records = records;
        this.tax = tax;
    }

    record Item(Product product, String name, BigDecimal price, JsonNode saved) {}
    record Check(String status, String message) {}
    record Rule(String jurisdiction, String result, double tax, String rule) {}
    record Quote(String sku, String productClass, BigDecimal price, float tax, float total, List<Rule> rules) {}
    record Selection(String sku, boolean skuOnly) {}

    private MerchantStore headquarters(HttpServletRequest request) {
        var store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        if (store == null || !MerchantStore.DEFAULT_STORE.equals(store.getCode()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Select DEFAULT to check Vertex HQ.");
        return store;
    }

    private Item item(MerchantStore store, String sku) {
        if ("SHIPPING".equals(sku)) return new Item(null, sku, new BigDecimal("12.00"), null);
        var product = db.createQuery("select p from Product p where p.sku = :sku and p.merchantStore.id = :store", Product.class)
                .setParameter("sku", sku).setParameter("store", store.getId()).getResultStream().findFirst()
                .filter(p -> p.getSku().equals(sku))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown DEFAULT product."));
        var name = product.getDescriptions().stream()
                .filter(d -> d.getLanguage().getCode().equals(store.getDefaultLanguage().getCode()))
                .map(d -> d.getName()).findFirst().orElse("");
        var price = product.getAvailabilities().stream()
                .filter(a -> com.salesmanager.core.business.constants.Constants.ALL_REGIONS.equals(a.getRegion()))
                .flatMap(a -> a.getPrices().stream()).filter(p -> p.isDefaultPrice())
                .map(p -> p.getProductPriceAmount()).findFirst().orElse(null);
        return new Item(product, name, price, records.read(product).get("confirmation"));
    }

    @GetMapping("/drivers.html")
    @Transactional(readOnly = true)
    public Check drivers(@RequestParam String sku, HttpServletRequest request) throws Exception {
        var store = headquarters(request);
        var item = item(store, sku);
        var settings = tax.getTaxConfiguration(store);
        var review = vertex.inspectDrivers(store.getCode(), settings, sku, item.name());
        if (!settings.taxpayerCompany(store.getStorename()).equalsIgnoreCase(review.path("taxpayerCode").asText()))
            return new Check("Mapping changed", "The configured taxpayer code differs from the checkout seller.");
        return verify(sku, item.name(), item.saved(), review);
    }

    static Check verify(String sku, String name, JsonNode saved, JsonNode review) {
        boolean confirmed = saved != null && !saved.path("categoryId").asText("").isBlank();
        boolean needsClass = confirmed && saved.path("includeProductClass").asBoolean();
        if (confirmed && (!sku.equals(saved.path("sku").asText())
                || needsClass && !name.equals(saved.path("productClassCode").asText())))
            return new Check("Mapping changed", "The saved SKU or product class differs from the DEFAULT catalog.");
        boolean product = false, productClass = false, exact = false;
        String fallback = null;
        for (JsonNode mapping : review.path("mappings")) {
            if (!mapping.path("active").asBoolean()) continue;
            String scope = mapping.path("taxpayerId").asText("");
            if (!scope.isBlank() && !scope.equalsIgnoreCase(review.path("taxpayerId").asText())) continue;
            boolean hasSku = false, hasClass = false, other = false;
            for (JsonNode driver : mapping.path("drivers")) {
                String code = driver.path("code").asText();
                String type = driver.path("type").asText();
                if (!driver.path("active").asBoolean()) other = true;
                else if ("PRODUCT".equals(type) && sku.equalsIgnoreCase(code)) hasSku = true;
                else if ("PRODUCT_CLASS".equals(type) && name.equalsIgnoreCase(code)) hasClass = true;
                else other = true;
            }
            if (other || !(hasSku || hasClass)) continue;
            if (confirmed && !saved.path("categoryId").asText().equalsIgnoreCase(mapping.path("categoryId").asText())) {
                if (hasSku && !hasClass && needsClass && saved.path("keptSkuMapping").asBoolean()
                        && fallback == null && scope.isBlank()) {
                    fallback = mapping.path("category").asText();
                    continue;
                }
                return new Check("Mapping changed", "Active category " + mapping.path("category").asText()
                        + " differs from " + saved.path("category").asText() + ".");
            }
            product |= hasSku;
            productClass |= hasClass;
            if (confirmed && hasSku && (!needsClass || hasClass)
                    && saved.path("mappingId").asText("").equalsIgnoreCase(mapping.path("id").asText())) exact = true;
        }
        if (!product && !productClass) return new Check("Missing", "No matching active HQ mapping for this item.");
        if (!confirmed) return new Check("Unconfirmed", "Active " + (product ? "SKU" : "class")
                + (product && productClass ? " and class" : "") + " mapping found without a local confirmation.");
        if (!product || needsClass && !productClass)
            return new Check("Missing", "No active " + (product ? "product class" : "SKU") + " mapping for this item.");
        if (!exact) return new Check("Mapping changed", "The active assignment differs from the saved mapping ID or driver combination.");
        if (fallback != null)
            return new Check("Verified with fallback", "SKU and class · " + saved.path("category").asText()
                    + ". SKU alone · " + fallback + ".");
        return new Check("Verified", saved.path("category").asText() + " · SKU" + (needsClass ? " and class " + name : ""));
    }

    @PostMapping(value = "/test-calculation.html", consumes = "application/json")
    @Transactional(readOnly = true)
    public Quote calculate(@RequestBody Selection selection, HttpServletRequest request) throws Exception {
        var store = headquarters(request);
        var item = item(store, selection.sku());
        if (item.price() == null || item.price().signum() <= 0 || !"USD".equals(store.getCurrency().getCode()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A positive DEFAULT price in USD is required.");
        var settings = tax.getTaxConfiguration(store);
        try {
            String productClass = selection.skuOnly() || item.name().isBlank() ? null : item.name();
            var quote = tax.quotePhiladelphiaProduct(settings, settings.taxpayerCompany(store.getStorename()), item.product(), productClass, item.price());
            if (quote == null || quote.data == null || quote.data.getlineItems() == null
                    || quote.data.getlineItems().size() != 1)
                throw new IOException("Incomplete quotation");
            var line = quote.data.getlineItems().get(0);
            if (line.taxes == null || line.taxes.isEmpty()) throw new IOException("Missing tax breakdown");
            var rules = line.taxes.stream().map(t -> new Rule(t.jurisdiction == null ? "" : t.jurisdiction.value,
                    t.taxResult, t.calculatedTax, t.calculationRuleId == null ? "" : t.calculationRuleId.value)).toList();
            return new Quote(selection.sku(), productClass, item.price(), quote.data.getTotalTax(), quote.data.getTotal(), rules);
        } catch (IOException | RuntimeException failure) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to get a complete quotation from Vertex.", failure);
        }
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> error(ResponseStatusException failure) {
        return ResponseEntity.status(failure.getStatusCode()).body(Map.of("message", failure.getReason()));
    }
}
