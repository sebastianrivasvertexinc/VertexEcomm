package com.salesmanager.shop.admin.controller.products;

import com.salesmanager.core.business.services.order.InvoiceClassificationCatalog;
import com.salesmanager.core.business.services.order.InvoiceClassificationCatalog.Edit;
import com.salesmanager.core.business.services.order.InvoiceClassificationRule;
import com.salesmanager.core.business.services.order.InvoiceClassificationRule.Value;
import com.salesmanager.core.business.services.order.InvoiceProductExamples;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;
import org.json.JSONObject;
import org.json.JSONException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.regex.Pattern;

@Controller
@RequestMapping("/admin/products/invoice-classifications")
@PreAuthorize("hasRole('PRODUCTS')")
public class InvoiceClassificationController {
    private final InvoiceClassificationCatalog catalog;
    @PersistenceContext
    private EntityManager db;

    public InvoiceClassificationController(InvoiceClassificationCatalog catalog) {
        this.catalog = catalog;
    }

    private MerchantStore headquarters(HttpServletRequest request) {
        var store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        if (store == null || !MerchantStore.DEFAULT_STORE.equals(store.getCode()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Manage invoice codes from DEFAULT.");
        return store;
    }

    @GetMapping("/edit.html")
    public String edit(HttpServletRequest request, Model model) {
        var menus = (Map<?, ?>) request.getAttribute("MENUMAP");
        if (menus != null) model.addAttribute("currentMenu", menus.get("catalogue"));
        model.addAttribute("activeMenus", Map.of("catalogue", "catalogue", "catalogue-products", "catalogue-products",
                "catalogue-invoice-codes", "catalogue-invoice-codes"));
        return "admin-invoice-classifications";
    }

    public record Profile(String id, String country, String scheme, String scope, boolean required, String pattern) {}
    public record Data(List<String> skus, List<Profile> profiles, List<Edit> saved,
                       Map<String, InvoiceProductExamples.Example> examples) {}

    private List<String> skus(MerchantStore store) {
        var result = new TreeSet<>(db.createQuery(
                "select p.sku from Product p where p.merchantStore.id = :store and p.sku is not null", String.class)
                .setParameter("store", store.getId()).getResultList());
        result.removeIf(String::isBlank);
        result.add("SHIPPING");
        return List.copyOf(result);
    }

    @GetMapping("/data.html")
    @ResponseBody
    @Transactional(readOnly = true)
    public Data data(HttpServletRequest request) {
        var store = headquarters(request);
        var profiles = Arrays.stream(InvoiceClassificationRule.values())
                .map(r -> new Profile(r.name(), r.country, r.scheme, r.scope, r.required, r.pattern)).toList();
        var saved = catalog.entries().stream().map(c -> new Edit(c.getSku(), InvoiceClassificationRule.valueOf(c.getProfile()),
                c.getCode(), c.getUnit(), c.getRevision())).toList();
        return new Data(skus(store), profiles, saved, InvoiceProductExamples.all());
    }

    public record Suggestions(String name, String reason, Map<String, Value> codes) {}
    private static final Pattern DRINK = Pattern.compile("\\b(coca[ -]?cola|pepsi|soft drinks?|carbonated (soft )?(beverages?|drinks?)|sodas?)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEVICE = Pattern.compile("\\b(laptop|smartphone|tablet computer|desktop computer)s?\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern ACCESSORY = Pattern.compile("\\b(bags?|cases?|sleeves?|covers?)\\b", Pattern.CASE_INSENSITIVE);

    private static String savedGtin(Product product) {
        String json = product.getSmartCategorizationRecommendation();
        if (StringUtils.isBlank(json) || product.getSku() == null) return "";
        try {
            var record = new JSONObject(json);
            if (product.getSku().equals(record.optString("sku")) && "GTIN".equalsIgnoreCase(record.optString("identifierType")))
                return record.optString("identifier", "").strip();
        } catch (JSONException ignored) {
            // Older recommendations may be plain text.
        }
        return "";
    }

    static Suggestions suggest(Product product) {
        var names = new StringJoiner(" ");
        var text = new StringJoiner(" ");
        for (var description : product.getDescriptions()) {
            if (description.getName() != null) names.add(description.getName());
            if (description.getDescription() != null) text.add(description.getDescription());
            // Existing confirmed Vertex product categories are stored on the product description.
            if (description.getMetatagDescription() != null) text.add(description.getMetatagDescription());
        }
        String sku = StringUtils.defaultString(product.getSku());
        var example = InvoiceProductExamples.all().get(sku);
        var byGtin = InvoiceProductExamples.byGtin(StringUtils.defaultIfBlank(savedGtin(product), sku));
        if (example != null && byGtin != null && !example.equals(byGtin))
            return new Suggestions(names.toString(), "The GTIN and SKU identify different products. Verify both.", Map.of());
        if (example == null) example = byGtin;
        if (example != null)
            return new Suggestions(names.toString(), example.product() + ". " + example.review(), example.codes());
        String input = names + " " + text;
        var matches = new LinkedHashMap<String, Value>();
        String reason = "No reliable local match. Enter verified codes manually.";
        boolean drink = DRINK.matcher(input).find();
        boolean device = DEVICE.matcher(input).find() && !ACCESSORY.matcher(names.toString()).find();
        if (drink && !device) {
            reason = "Possible retail soft drink. Verify seller role, packaging and procurement contract.";
            for (var rule : InvoiceClassificationRule.values()) {
                if (rule.retailExample() != null) matches.put(rule.name(), rule.retailExample());
            }
        } else if (device && !drink) {
            reason = "Possible computer, smartphone or tablet. Check for accessories before approving.";
            matches.put("MY", new Value("003", "C62"));
        }
        return new Suggestions(names.toString(), reason, matches);
    }

    @GetMapping("/suggest.html")
    @ResponseBody
    @Transactional(readOnly = true)
    public Suggestions suggest(@RequestParam String sku, HttpServletRequest request) {
        var store = headquarters(request);
        var product = db.createQuery("select p from Product p where p.sku = :sku and p.merchantStore.id = :store", Product.class)
                .setParameter("sku", sku).setParameter("store", store.getId()).getResultStream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var local = suggest(product);
        String category = confirmedCategory(sku, product.getSmartCategorizationConfirmation());
        if (category.isEmpty()) return local;
        var peers = new HashSet<String>();
        for (var row : db.createQuery("select p.sku, p.smartCategorizationConfirmation from Product p "
                + "where p.merchantStore.id = :store and p.smartCategorizationConfirmation is not null", Object[].class)
                .setParameter("store", store.getId()).getResultList()) {
            var other = (String) row[0];
            if (!sku.equals(other) && category.equals(confirmedCategory(other, (String) row[1]))) peers.add(other);
        }
        if (peers.isEmpty()) return local;
        return withCategoryMatches(local, peers, catalog.entries());
    }

    private static String confirmedCategory(String sku, String json) {
        if (StringUtils.isBlank(json) || sku == null) return "";
        try {
            var record = new JSONObject(json);
            return sku.equals(record.optString("sku")) ? record.optString("categoryId", "").strip() : "";
        } catch (JSONException ignored) {
            return "";
        }
    }

    static Suggestions withCategoryMatches(Suggestions local, Set<String> peers,
            List<com.salesmanager.core.model.catalog.product.InvoiceProductCode> entries) {
        var candidates = new HashMap<String, Set<Value>>();
        for (var entry : entries) {
            if (peers.contains(entry.getSku()))
                candidates.computeIfAbsent(entry.getProfile(), k -> new HashSet<>()).add(new Value(entry.getCode(), entry.getUnit()));
        }
        if (candidates.isEmpty()) return local;
        var combined = new LinkedHashMap<>(local.codes());
        candidates.forEach((profile, options) -> {
            if (combined.containsKey(profile)) options.add(combined.get(profile));
            if (options.size() == 1) combined.put(profile, options.iterator().next());
            else combined.remove(profile);
        });
        return new Suggestions(local.name(), "Compared approved mappings for the same confirmed Vertex category. "
                + "Conflicting suggestions are omitted. Verify product and unit before approval.", combined);
    }

    @PostMapping(value = "/save.html", headers = "X-Requested-With=XMLHttpRequest", consumes = "application/json")
    @ResponseBody
    @Transactional
    public ResponseEntity<Map<String, String>> save(@RequestBody List<Edit> edits, HttpServletRequest request) {
        var store = headquarters(request);
        if (edits.isEmpty() || edits.size() > 5000) throw new IllegalArgumentException("Submit 1 to 5000 changes.");
        var known = new HashSet<>(skus(store));
        for (var edit : edits) {
            if (edit == null || !known.contains(edit.sku()) || edit.code() == null || edit.unit() == null)
                throw new IllegalArgumentException("Check each SKU against the DEFAULT catalog.");
            if ("SHIPPING".equals(edit.sku()) && edit.rule() == InvoiceClassificationRule.AE)
                throw new IllegalArgumentException("Do not assign a goods HS code to freight.");
        }
        catalog.save(edits);
        return ResponseEntity.ok(Map.of("message", "Saved invoice classifications."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", StringUtils.defaultIfBlank(error.getMessage(), "Check the mapping.")));
    }
}
