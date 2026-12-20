package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.utils.OseriesConfigurationUrl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class VertexProductCategorization {
    private static final String SMART_PREFIX = "VERTEX_SMART_CATEGORIZATION_";
    private static final String SMART_API_URL = "https://smartcategorization.vertexcloud.com/public-api";
    private static final String SMART_SERVICE = "Smart Categorization";
    private static final List<String> IDENTIFIER_TYPES =
            List.of("GTIN", "SKU", "NDC", "UDI-DI", "HIBC", "MPN", "Catalog Number", "UNSPSC", "HSN");
    private static final Pattern CONFIGURED_IDENTIFIER =
            Pattern.compile("(?i)\\bclient is configured for ['\"]([^'\"]+)['\"]");
    private static final String TOKEN_URL = "https://tokenguard.vertexcloud.com/cached/oauth/token";
    private static final String DRIVERS = "/taxability-drivers";
    private static final String CATEGORIES = "/taxability-categories";
    private static final String MAPPINGS = "/taxability-mappings";
    private static final String TAXPAYERS = "/taxpayers";
    private static final int CATEGORY_PAGE_SIZE = 500;

    private final Environment settings;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http;
    private final OAuth smartCategorization = new OAuth();
    private final OAuth taxConfiguration = new OAuth();

    @Autowired
    public VertexProductCategorization(Environment settings) {
        this(settings, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build());
    }

    VertexProductCategorization(Environment settings, HttpClient http) {
        this.settings = settings;
        this.http = http;
    }

    boolean supportsStore(String storeCode) {
        return storeCode != null && storeCode.equalsIgnoreCase(settings.getProperty("VERTEX_PRODUCT_STORE_CODE", ""));
    }

    boolean hasServerRecommendationCredentials(String storeCode) {
        return supportsStore(storeCode) && !settings.getProperty(SMART_PREFIX + "CLIENT_ID", "").isBlank()
                && !settings.getProperty(SMART_PREFIX + "CLIENT_SECRET", "").isBlank();
    }

    boolean hasServerIdentifierType(String storeCode) {
        return hasServerRecommendationCredentials(storeCode)
                && !blank(settings.getProperty(SMART_PREFIX + "IDENTIFIER_TYPE"));
    }

    String recommendationIdentifierType(String storeCode, TaxConfiguration storeSettings) {
        String configuredType = hasServerIdentifierType(storeCode)
                ? settings.getProperty(SMART_PREFIX + "IDENTIFIER_TYPE")
                : storeSettings == null ? null : storeSettings.getSmartCategorizationIdentifierType();
        return blank(configuredType) ? "SKU" : IDENTIFIER_TYPES.stream()
                .filter(value -> value.equalsIgnoreCase(configuredType.strip())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Set the Smart Categorization identifier type to a supported value in Connection settings."));
    }

    ObjectNode startRecommendation(String storeCode, TaxConfiguration storeSettings, String sku, String title,
                                   String description, String productIdentifier) {
        ObjectNode body = recommendationInput(storeCode, storeSettings, sku, title, description, productIdentifier);
        String jobId = smartRequest(storeCode, storeSettings, "/categorize/persist", body).path("id").asText();
        if (!isUuid(jobId)) {
            throw upstream("Vertex did not return a valid Smart Categorization job ID.");
        }
        return json.createObjectNode().put("jobId", jobId);
    }

    private ObjectNode recommendationInput(String storeCode, TaxConfiguration storeSettings, String sku, String title,
                                           String description, String productIdentifier) {
        String type = recommendationIdentifierType(storeCode, storeSettings);
        boolean usesSku = "SKU".equals(type);
        String identifier = usesSku ? sku : productIdentifier;
        if (identifier.isBlank() || identifier.length() > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a " + type + " of up to 20 characters "
                            + (usesSku ? "in the product SKU field." : "in the Smart Categorization identifier field."));
        }
        ObjectNode body = json.createObjectNode().put("uniqueIdentifierType", type);
        ObjectNode product = body.putArray("products").addObject()
                .put("productUniqueId", identifier).put("productTitle", title);
        if (!description.isEmpty()) {
            product.put("productDescription", description);
        }
        if (!usesSku && !sku.isEmpty() && sku.length() <= 20) {
            product.putObject("identifiers").put("SKU", sku);
        }
        return body;
    }

    ObjectNode recommendationStatus(String storeCode, TaxConfiguration storeSettings, String jobId) {
        JsonNode response = smartRequest(storeCode, storeSettings, "/categorize/status/" + jobId, null);
        String status = response.path("status").asText("").toUpperCase(Locale.ROOT);
        switch (status) {
            case "ERROR":
            case "FAILED":
            case "CANCELED":
            case "CANCELLED":
            case "EXPIRED":
                return json.createObjectNode().put("state", "failed")
                        .put("message", "Vertex ended the categorization job without a recommendation. You can start a new one.");
            case "DONE":
            case "COMPLETED":
            case "SUCCEEDED":
                return recommendationResult(response.path("result"));
            default:
                return response.hasNonNull("endTime") ? recommendationResult(response.path("result"))
                        : json.createObjectNode().put("state", "pending");
        }
    }

    private ObjectNode recommendationResult(JsonNode items) {
        if (items.isTextual() && items.asText().stripLeading().startsWith("[")) {
            try {
                items = json.readTree(items.asText());
            } catch (IOException e) {
                throw upstream("Vertex returned unusable categorization results. Check the job status again.");
            }
        }
        if (!items.isArray() || items.size() != 1 || !items.get(0).isObject()) {
            return json.createObjectNode().put("state", "failed")
                    .put("message", "Vertex finished the job without a usable product result. Review the job in Smart Categorization.");
        }
        JsonNode item = items.get(0);
        String category = firstText(item, "Category", "category");
        ObjectNode result = json.createObjectNode().put("state", "complete").put("category", category)
                .put("confidence", firstText(item, "confidence", "Confidence"))
                .put("categoryId", firstText(item, "category_id", "categoryId"))
                .put("reasoning", "");
        copyRecommendationDetail(item, result, "reasoning", "Reasoning", "reasoning");
        copyRecommendationDetail(item, result, "sources", "Sources", "sources", "Source", "source");
        copyRecommendationDetail(item, result, "sourceType", "Source Type", "sourceType", "source_type");
        copyRecommendationDetail(item, result, "evidence", "Evidence", "evidence");
        copyRecommendationDetail(item, result, "evidenceType", "Evidence Type", "evidenceType", "evidence_type");
        if (item.path("used_existing_mapping").isBoolean()) {
            result.put("usedExistingMapping", item.path("used_existing_mapping").asBoolean());
        }
        result.set("qualifyingConditions", qualifyingConditions(item));
        return result;
    }

    private static void copyRecommendationDetail(JsonNode item, ObjectNode result, String field, String... keys) {
        for (String key : keys) {
            JsonNode detail = item.path(key);
            if ((detail.isTextual() && !detail.asText().isBlank()) || (detail.isContainerNode() && !detail.isEmpty())) {
                result.set(field, detail);
                return;
            }
        }
    }

    private ArrayNode qualifyingConditions(JsonNode item) {
        Set<String> conditions = new LinkedHashSet<>();
        for (String key : new String[] {"qualifying_conditions", "qualifyingConditions", "Qualifying Conditions"}) {
            JsonNode values = item.path(key);
            if (values.isArray()) {
                values.forEach(value -> addCondition(conditions, value));
            } else if (values.isTextual() || values.isObject()) {
                addCondition(conditions, values);
            }
        }
        ArrayNode labels = json.createArrayNode();
        conditions.forEach(labels::add);
        return labels;
    }

    private JsonNode smartRequest(String storeCode, TaxConfiguration storeSettings, String path, ObjectNode body) {
        boolean serverCredentials = hasServerRecommendationCredentials(storeCode);
        if (!serverCredentials && (storeSettings == null || blank(storeSettings.getSmartCategorizationClientId())
                || blank(storeSettings.getSmartCategorizationClientSecret()))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Add the Smart Categorization client ID and secret in Tax Configuration for this store.");
        }
        String token = serverCredentials ? smartCategorization.token(SMART_PREFIX, "verx://migration-api")
                : smartCategorization.token(storeSettings.getSmartCategorizationClientId().strip(),
                    storeSettings.getSmartCategorizationClientSecret().strip(), TOKEN_URL, "verx://migration-api", "");
        String base = serverCredentials ? settings.getProperty(SMART_PREFIX + "API_URL", SMART_API_URL) : SMART_API_URL;
        return request(uri(trimSlash(base) + path), token, body, SMART_SERVICE);
    }

    ArrayNode findCategories(String storeCode, TaxConfiguration storeSettings, String query) {
        OseriesConnection connection = configConnection(storeCode, storeSettings, false);
        ArrayNode choices = json.createArrayNode();
        Set<String> seen = new HashSet<>();
        for (String field : new String[] {"name", "code"}) {
            for (JsonNode category : list(CATEGORIES, eq(field, query), "categories", connection)) {
                String id = identifier(category);
                if (active(category, LocalDate.now().toString()) && seen.add(id)) {
                    choices.add(categoryChoice(category, id));
                }
            }
        }
        return choices;
    }

    ObjectNode categoryHierarchy(String storeCode, TaxConfiguration storeSettings, String categoryId, boolean includeParent) {
        OseriesConnection connection = configConnection(storeCode, storeSettings, false);
        String today = LocalDate.now().toString();
        JsonNode category = config(CATEGORIES + "/" + categoryId, null, null, connection);
        if (!categoryId.equalsIgnoreCase(identifier(category)) || !active(category, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected taxability category is no longer active.");
        }

        String parentId = category.path("parentCategoryId").asText();
        String rootId = includeParent && isUuid(parentId) ? parentId : categoryId;
        ObjectNode hierarchy = json.createObjectNode().put("rootId", rootId).put("parentCategoryId", parentId);
        ArrayNode choices = hierarchy.putArray("categories");
        Set<String> seen = new HashSet<>();
        int skip = 0;
        boolean truncated;
        do {
            String path = CATEGORIES + "/" + rootId + "/hierarchy?%24top=" + CATEGORY_PAGE_SIZE + "&%24skip=" + skip;
            JsonNode response = config(path, null, null, connection);
            JsonNode items = configurationItems(response, "categories");
            int previousSize = seen.size();
            for (JsonNode entry : items) {
                String id = identifier(entry);
                boolean newEntry = seen.add(id.toLowerCase(Locale.ROOT));
                if (newEntry && active(entry, today)) {
                    choices.add(categoryChoice(entry, id));
                }
            }
            truncated = response.path("truncated").asBoolean();
            if (truncated && seen.size() == previousSize) {
                throw upstream("O Series did not return the rest of this category branch. Try checking for updates again.");
            }
            skip += items.size();
        } while (truncated);
        if (seen.add(categoryId.toLowerCase(Locale.ROOT))) {
            choices.add(categoryChoice(category, identifier(category)));
        }
        return hierarchy;
    }

    private ObjectNode categoryChoice(JsonNode category, String id) {
        return json.createObjectNode().put("id", id).put("name", category.path("name").asText())
                .put("code", category.path("code").asText())
                .put("parentCategoryId", category.path("parentCategoryId").asText(""))
                .put("description", category.path("description").asText(""))
                .set("qualifyingConditions", qualifyingConditions(category));
    }

    public record Taxpayer(String id, String code, String name) {}

    public Taxpayer resolveTaxpayer(String storeCode, TaxConfiguration settings, String id) {
        String requested = validTaxpayer(id);
        OseriesConnection connection = configConnection(storeCode, settings, false);
        JsonNode details = validateTaxpayer(new OseriesConnection(connection.base, connection.token, requested),
                LocalDate.now().toString());
        String code = details.path("code").asText("").strip();
        if (code.isEmpty() || code.length() > 255) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Select a taxpayer with a valid company code.");
        }
        return new Taxpayer(identifier(details), code, details.path("name").asText(""));
    }

    public ObjectNode findTaxpayers(String storeCode, TaxConfiguration storeSettings, String query) {
        OseriesConnection connection = configConnection(storeCode, storeSettings, false);
        ArrayNode taxpayers = json.createArrayNode();
        String today = LocalDate.now().toString();
        Set<String> seen = new HashSet<>();
        boolean truncated = false;
        for (String field : query.isEmpty() ? List.of("") : List.of("code", "name")) {
            JsonNode response = field.isEmpty() ? config(TAXPAYERS + "?%24top=50", null, null, connection)
                    : config(TAXPAYERS, null, eq(field, query), connection);
            JsonNode items = configurationItems(response, "taxpayers");
            truncated |= response.path("truncated").asBoolean();
            for (JsonNode item : items) {
                String id = identifier(item);
                if (active(item, today) && seen.add(id)) {
                    taxpayers.addObject().put("id", id).put("code", item.path("code").asText())
                            .put("name", item.path("name").asText());
                }
            }
        }
        return json.createObjectNode().put("truncated", truncated).set("taxpayers", taxpayers);
    }

    synchronized ObjectNode publish(String storeCode, TaxConfiguration storeSettings, String categoryId, String sku,
                                    String name, boolean includeProductClass, String qualifyingConditions) {
        return publish(storeCode, storeSettings, categoryId, sku, name, includeProductClass, qualifyingConditions, null);
    }

    synchronized ObjectNode publish(String storeCode, TaxConfiguration storeSettings, String categoryId, String sku,
                                    String name, boolean includeProductClass, String qualifyingConditions, String reviewed) {
        return publish(storeCode, storeSettings, categoryId, sku, name, includeProductClass, qualifyingConditions,
                reviewed, false);
    }

    synchronized ObjectNode publish(String storeCode, TaxConfiguration storeSettings, String categoryId, String sku,
                                    String name, boolean includeProductClass, String qualifyingConditions,
                                    String reviewed, boolean keepSkuMapping) {
        return publish(storeCode, storeSettings, categoryId, sku, name, includeProductClass, qualifyingConditions,
                reviewed, keepSkuMapping, null);
    }

    synchronized ObjectNode publish(String storeCode, TaxConfiguration storeSettings, String categoryId, String sku,
                                    String name, boolean includeProductClass, String qualifyingConditions,
                                    String reviewed, boolean keepSkuMapping, JsonNode savedConfirmation) {
        if (keepSkuMapping && (!includeProductClass || reviewed == null || reviewed.isBlank())) throw mappingConflict();
        OseriesConnection connection = configConnection(storeCode, storeSettings, true);
        String taxpayer = connection.taxpayer;
        String today = LocalDate.now().toString();
        JsonNode taxpayerDetails = validateTaxpayer(connection, today);
        JsonNode category = config(CATEGORIES + "/" + categoryId, null, null, connection);
        if (!categoryId.equalsIgnoreCase(identifier(category)) || !active(category, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected taxability category is no longer active.");
        }
        String categoryName = category.path("name").asText("");
        if (categoryName.isBlank() || categoryName.length() > 255) {
            throw upstream("O Series returned a category name that cannot be saved in Shopizer.");
        }

        ObjectNode productDriver = driver(sku, name, "PRODUCT", taxpayer, today);
        ObjectNode classDriver = includeProductClass ? driver(name, name, "PRODUCT_CLASS", taxpayer, today) : null;
        MappingReview review = null;
        if (reviewed != null) {
            review = reviewMappings(storeCode, category, productDriver, classDriver, today, connection, taxpayerDetails);
            // A product save reloads Smart Categorization. A matching live assignment
            // needs neither a publish revision nor a new local confirmation timestamp.
            JsonNode verified = verifiedAssignment(savedConfirmation, review.details());
            if (verified != null) {
                var unchanged = confirmation(category, identifier(verified), "unchanged");
                unchanged.set("confirmation", savedConfirmation);
                unchanged.set("verifiedMapping", verified);
                return unchanged;
            }
            if (!reviewed.equals(review.details().path("revision").asText())) {
                return json.createObjectNode().set("review", review.details());
            }
        }
        String productId = existingDriver(productDriver, today, connection);
        String classId = classDriver == null ? null : existingDriver(classDriver, today, connection);
        if (review != null && ((productId != null && !review.byDriver().containsKey(productId))
                || (classId != null && !review.byDriver().containsKey(classId)))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "O Series drivers changed. Check the mappings again.");
        }
        String note = qualifyingConditions.isEmpty() ? "" : "Reviewed qualifying conditions: " + qualifyingConditions;
        JsonNode reviewedMappings = review == null ? null
                : review.byDriver().getOrDefault(productId == null ? "" : productId, json.createArrayNode());
        if (keepSkuMapping) {
            // Explicit opt-in only. Preserve an older, unscoped SKU assignment and
            // add a taxpayer-specific combination without changing its history.
            if (productId == null || classId == null || review == null) throw mappingConflict();
            JsonNode rows = review.details().path("mappings");
            JsonNode fallback = null;
            JsonNode combined = null;
            for (JsonNode row : rows) {
                if (!row.path("active").asBoolean() || !row.path("endDate").asText().isEmpty()) throw mappingConflict();
                Set<String> ids = new HashSet<>();
                for (JsonNode driver : row.path("drivers")) {
                    if (!driver.path("active").asBoolean()) throw mappingConflict();
                    ids.add(driver.path("id").asText());
                }
                if (ids.equals(Set.of(productId)) && row.path("taxpayerId").asText().isBlank()
                        && !row.path("startDate").asText().isBlank() && row.path("startDate").asText().compareTo(today) < 0
                        && fallback == null) {
                    fallback = row;
                } else if (ids.equals(Set.of(productId, classId)) && taxpayer.equalsIgnoreCase(row.path("taxpayerId").asText())
                        && categoryId.equalsIgnoreCase(row.path("categoryId").asText()) && combined == null) {
                    combined = row;
                } else throw mappingConflict();
            }
            if (fallback == null) throw mappingConflict();
            if (combined != null)
                return confirmation(category, identifier(combined), "unchanged").put("keptSkuMapping", true);
        } else if (productId == null) {
            productId = createDriver(productDriver, today, connection);
        }
        ObjectNode result = keepSkuMapping ? null : reconcileMapping(category, taxpayer, productId, classId,
                classDriver, today, note, connection, reviewedMappings);
        if (result != null) {
            return result;
        }
        if (classDriver != null && classId == null) {
            classId = createDriver(classDriver, today, connection);
        }
        ObjectNode mapping = json.createObjectNode().put("categoryId", categoryId).put("startDate", today);
        if (!note.isEmpty()) {
            mapping.put("note", note);
        }
        ArrayNode driverIds = mapping.putObject("mappedEntities").put("taxpayerId", taxpayer).putArray("driverIds");
        driverIds.add(productId);
        if (classId != null) {
            driverIds.add(classId);
        }
        MappingWrite saved = saveMapping(mapping, productId, connection);
        var publication = confirmation(category, saved.id(), saved.existing() ? "unchanged" : "created");
        if (keepSkuMapping) publication.put("keptSkuMapping", true);
        return publication;
    }

    private record MappingReview(ObjectNode details, Map<String, JsonNode> byDriver) { }

    static JsonNode verifiedAssignment(JsonNode saved, JsonNode review) {
        boolean withClass = review.hasNonNull("productClassCode");
        if (saved == null || saved.path("mappingId").asText("").isBlank()
                || !review.path("sku").equals(saved.path("sku"))
                || !review.path("categoryId").equals(saved.path("categoryId"))
                || withClass != saved.path("includeProductClass").asBoolean()
                || withClass && !review.path("productClassCode").equals(saved.path("productClassCode"))) return null;

        JsonNode verified = null;
        Set<String> seen = new HashSet<>();
        for (JsonNode row : review.path("mappings")) {
            String scope = row.path("taxpayerId").asText("");
            if (!row.path("active").asBoolean()
                    || !scope.isEmpty() && !scope.equalsIgnoreCase(review.path("taxpayerId").asText())) return null;
            boolean sku = false, productClass = false;
            for (JsonNode driver : row.path("drivers")) {
                if (!driver.path("active").asBoolean()) return null;
                String type = driver.path("type").asText();
                String code = driver.path("code").asText();
                if (!sku && "PRODUCT".equals(type) && code.equalsIgnoreCase(review.path("sku").asText())) sku = true;
                else if (withClass && !productClass && "PRODUCT_CLASS".equals(type)
                        && code.equalsIgnoreCase(review.path("productClassCode").asText())) productClass = true;
                else return null;
            }
            boolean sameCategory = row.path("categoryId").equals(saved.path("categoryId"));
            if (sku && productClass == withClass) {
                if (verified != null || !sameCategory || !row.path("id").equals(saved.path("mappingId"))) return null;
                verified = row;
            } else {
                // A combined mapping can coexist with older single-driver fallbacks.
                if (!withClass || !(sku || productClass) || !seen.add(sku ? "PRODUCT" : "PRODUCT_CLASS")) return null;
                if (!sameCategory && !(sku && scope.isEmpty() && saved.path("keptSkuMapping").asBoolean())) return null;
            }
        }
        return verified;
    }

    ObjectNode inspectDrivers(String storeCode, TaxConfiguration settings, String sku, String name) {
        var connection = configConnection(storeCode, settings, true);
        String today = LocalDate.now().toString();
        var taxpayer = validateTaxpayer(connection, today);
        return reviewMappings(storeCode, null, driver(sku, name, "PRODUCT", connection.taxpayer, today),
                name.isBlank() ? null : driver(name, name, "PRODUCT_CLASS", connection.taxpayer, today),
                today, connection, taxpayer).details();
    }

    private MappingReview reviewMappings(String storeCode, JsonNode category, ObjectNode product, ObjectNode productClass,
                                         String today, OseriesConnection connection, JsonNode taxpayer) {
        var drivers = new TreeMap<String, JsonNode>();
        var byDriver = new TreeMap<String, JsonNode>();
        var mappings = new TreeMap<String, JsonNode>();
        var desiredDrivers = json.createArrayNode().add(product);
        if (productClass != null) desiredDrivers.add(productClass);
        for (JsonNode desired : desiredDrivers) {
            for (JsonNode driver : list(DRIVERS, driverFilter(desired), "drivers", connection)) {
                if (!desired.path("driverType").equals(driver.path("driverType")) || expired(driver, today)) continue;
                if (!desired.path("code").asText().equalsIgnoreCase(driver.path("code").asText())
                        || !connection.taxpayer.equalsIgnoreCase(driver.path("owningTaxpayerId").asText())) {
                    throw upstream("O Series returned a driver with a different code or owner.");
                }
                String driverId = identifier(driver);
                drivers.put(driverId, driver);
                var matches = json.createArrayNode();
                for (JsonNode mapping : list(MAPPINGS, eq("driverId", driverId), "mappings", connection)) {
                    boolean containsDriver = false;
                    for (JsonNode id : mapping.path("mappedEntities").path("driverIds")) {
                        containsDriver |= driverId.equalsIgnoreCase(id.asText());
                    }
                    if (!containsDriver) {
                        throw upstream("O Series returned a mapping for a different driver.");
                    }
                    // Filtered lists can project just the queried driver. Read the complete
                    // assignment once so review and publication agree on its scope.
                    if (expired(mapping, today)) {
                        matches.add(mapping);
                        continue;
                    }
                    var full = mappings.computeIfAbsent(identifier(mapping),
                            id -> configurationItem(MAPPINGS, id, connection));
                    if (!full.path("categoryId").equals(mapping.path("categoryId"))
                            || !java.util.stream.StreamSupport.stream(full.at("/mappedEntities/driverIds").spliterator(), false)
                                    .anyMatch(id -> driverId.equalsIgnoreCase(id.asText()))) {
                        throw mappingConflict();
                    }
                    matches.add(full);
                }
                byDriver.put(driverId, matches);
            }
        }
        var details = json.createObjectNode().put("taxpayerId", connection.taxpayer)
                .put("taxpayerName", taxpayer.path("name").asText()).put("taxpayerCode", taxpayer.path("code").asText())
                .put("startDate", today).put("sku", product.path("code").asText())
                .put("driverName", product.path("name").asText());
        if (productClass != null) details.put("productClassCode", productClass.path("code").asText());
        var categories = new TreeMap<String, JsonNode>();
        if (category != null) {
            details.put("categoryId", identifier(category)).put("category", category.path("name").asText());
            categories.put(identifier(category), category);
        }
        var rows = details.putArray("mappings");
        var bodies = json.createArrayNode();
        mappings.forEach((mappingId, mapping) -> {
            var body = mappingBody(mapping).put("id", mappingId);
            bodies.add(body);
            String categoryId = mapping.path("categoryId").asText();
            var mappedCategory = categories.computeIfAbsent(categoryId,
                    id -> configurationItem(CATEGORIES, id, connection));
            var row = rows.addObject().put("id", mappingId).put("categoryId", categoryId)
                    .put("category", mappedCategory.path("name").asText())
                    .put("active", active(mapping, today) && active(mappedCategory, today))
                    .put("startDate", mapping.path("startDate").asText(""))
                    .put("endDate", mapping.path("endDate").asText(""))
                    .put("taxpayerId", mapping.path("mappedEntities").path("taxpayerId").asText(""));
            var actualDrivers = row.putArray("drivers");
            body.path("mappedEntities").path("driverIds").forEach(value -> {
                String id = value.asText();
                var driver = drivers.computeIfAbsent(id, key -> configurationItem(DRIVERS, key, connection));
                actualDrivers.addObject().put("id", id).put("name", driver.path("name").asText())
                        .put("code", driver.path("code").asText()).put("type", driver.path("driverType").asText())
                        .put("active", active(driver, today)
                                && connection.taxpayer.equalsIgnoreCase(driver.path("owningTaxpayerId").asText()));
            });
        });
        String revision = UUID.nameUUIDFromBytes(json.createArrayNode().add(storeCode).add(connection.base)
                .add(details).add(bodies).toString().getBytes(StandardCharsets.UTF_8)).toString();
        details.put("revision", revision);
        return new MappingReview(details, byDriver);
    }

    private JsonNode configurationItem(String path, String id, OseriesConnection connection) {
        if (!isUuid(id)) throw upstream("O Series returned an invalid configuration identifier.");
        JsonNode item = config(path + "/" + id, null, null, connection);
        if (!id.equalsIgnoreCase(identifier(item))) throw upstream("O Series returned a different configuration item.");
        return item;
    }

    private ObjectNode reconcileMapping(JsonNode category, String taxpayer, String productId, String classId,
                                        ObjectNode classDriver, String today, String note, OseriesConnection connection,
                                        JsonNode reviewedMappings) {
        String categoryId = identifier(category);
        Set<String> skuOnly = Set.of(productId);
        Set<String> expected = classId == null ? skuOnly : Set.of(productId, classId);
        JsonNode mappings = reviewedMappings == null
                ? list(MAPPINGS, eq("driverId", productId), "mappings", connection) : reviewedMappings;
        JsonNode matching = null;
        JsonNode superseded = null;
        JsonNode skuFallback = null;
        String mappingTaxpayer = null;
        for (JsonNode mapping : mappings) {
            if (expired(mapping, today)) {
                continue;
            }
            JsonNode entities = mapping.path("mappedEntities");
            String scopedTaxpayer = entities.path("taxpayerId").asText("");
            Set<String> actual = new HashSet<>();
            entities.path("driverIds").forEach(id -> actual.add(id.asText()));
            boolean sameDrivers = (classDriver == null || classId != null) && expected.equals(actual);
            boolean addNameDriver = classDriver != null && skuOnly.equals(actual);
            if ((!sameDrivers && !addNameDriver) || (!scopedTaxpayer.isEmpty() && !taxpayer.equalsIgnoreCase(scopedTaxpayer))
                    || (mappingTaxpayer != null && !mappingTaxpayer.equalsIgnoreCase(scopedTaxpayer))
                    || !active(mapping, today) || !mapping.hasNonNull("startDate")) {
                throw mappingConflict();
            }
            mappingTaxpayer = scopedTaxpayer;
            boolean sameCategory = categoryId.equalsIgnoreCase(mapping.path("categoryId").asText());
            if (addNameDriver && sameCategory && mapping.path("startDate").asText().compareTo(today) < 0) {
                if (skuFallback != null) {
                    throw mappingConflict();
                }
                skuFallback = mapping;
                continue;
            }
            boolean matches = sameDrivers && sameCategory
                    && (note.isEmpty() || note.equals(mapping.path("note").asText("")));
            if (matches && matching == null) {
                matching = mapping;
            } else if (!matches && superseded == null) {
                superseded = mapping;
            } else {
                throw mappingConflict();
            }
        }
        if (skuFallback != null && superseded == null) {
            if (matching != null) {
                return confirmation(category, identifier(matching), "unchanged").put("keptSkuMapping", true);
            }
            String fallbackId = identifier(skuFallback);
            ObjectNode addition = mappingBody(skuFallback).put("startDate", today);
            if (classId == null) {
                classId = createDriver(classDriver, today, connection);
            }
            writeDriverCombination(addition, productId, classId);
            if (!note.isEmpty()) {
                addition.put("note", note);
            }
            String addedId = createReplacement(addition, productId, fallbackId, connection,
                    "O Series could not add the SKU and Product Class mapping. If O Series rejects both scopes, "
                            + "end-date the existing SKU mapping in O Series before retrying.");
            return confirmation(category, addedId, "created").put("keptSkuMapping", true);
        }
        if (superseded == null) {
            return matching == null ? null : confirmation(category, identifier(matching), "unchanged");
        }

        String supersededId = identifier(superseded);
        ObjectNode old = mappingBody(superseded);
        ObjectNode replacement = old.deepCopy().put("categoryId", categoryId).put("startDate", today);
        if (classDriver != null) {
            if (classId == null) {
                classId = createDriver(classDriver, today, connection);
            }
            writeDriverCombination(replacement, productId, classId);
        }
        if (!note.isEmpty()) {
            replacement.put("note", note);
        }
        if (matching != null && !replacement.equals(mappingBody(matching))) {
            throw mappingConflict();
        }
        // Keep past effective dates available before removing the original mapping.
        if (old.path("startDate").asText().compareTo(today) < 0) {
            ObjectNode history = old.deepCopy().put("endDate", LocalDate.parse(today).minusDays(1).toString());
            boolean historyExists = false;
            for (JsonNode mapping : mappings) {
                if (history.equals(mappingBody(mapping))) {
                    historyExists = !supersededId.equalsIgnoreCase(identifier(mapping));
                    break;
                }
            }
            if (!historyExists) {
                createReplacement(history, productId, supersededId, connection,
                        "O Series could not preserve the previous mapping dates. End-date the existing mapping "
                                + "in O Series before the new mapping takes effect, then retry.");
            }
        }
        String replacementId = matching == null
                ? createReplacement(replacement, productId, supersededId, connection, "O Series could not confirm the replacement mapping.")
                : identifier(matching);
        JsonNode latest = config(MAPPINGS + "/" + supersededId, null, null, connection);
        if (!supersededId.equalsIgnoreCase(identifier(latest)) || !old.equals(mappingBody(latest))) {
            throw mappingConflict();
        }
        try {
            send(HttpRequest.newBuilder(uri(connection.base + MAPPINGS + "/" + supersededId))
                    .header("Authorization", "Bearer " + connection.token).DELETE(), "O Series");
        } catch (ResponseStatusException failure) {
            throw new ResponseStatusException(failure.getStatusCode(),
                    "O Series could not confirm removal of the superseded mapping. Retry the same selection or review the SKU in O Series.",
                    failure);
        }
        return confirmation(category, replacementId, "updated");
    }

    private void writeDriverCombination(ObjectNode mapping, String productId, String classId) {
        ArrayNode driverIds = ((ObjectNode) mapping.get("mappedEntities")).putArray("driverIds");
        new TreeSet<>(Set.of(productId, classId)).forEach(driverIds::add);
    }

    private String createReplacement(ObjectNode body, String productId, String supersededId,
                                     OseriesConnection connection, String message) {
        try {
            String createdId = saveMapping(body, productId, connection).id();
            if (supersededId.equalsIgnoreCase(createdId)) {
                throw mappingConflict();
            }
            return createdId;
        } catch (ResponseStatusException failure) {
            throw new ResponseStatusException(failure.getStatusCode(),
                    message + " The prior mapping is still in place. Retry or review the SKU in O Series.", failure);
        }
    }

    private record MappingWrite(String id, boolean existing) { }

    private MappingWrite saveMapping(ObjectNode body, String productId, OseriesConnection connection) {
        ObjectNode expected = mappingBody(body);
        String existing = matchingMapping(expected, productId, connection);
        if (existing != null) {
            return new MappingWrite(existing, true);
        }
        String created;
        try {
            created = identifier(config(MAPPINGS, body, null, connection));
        } catch (ResponseStatusException failure) {
            if (mayHaveBeenSaved(failure)) {
                String recovered = awaitConfiguration(() -> matchingMapping(expected, productId, connection));
                if (recovered != null) {
                    return new MappingWrite(recovered, true);
                }
            }
            throw failure;
        }
        JsonNode verified = awaitConfiguration(() -> {
            try {
                return config(MAPPINGS + "/" + created, null, null, connection);
            } catch (ResponseStatusException failure) {
                if (failure.getStatusCode() == HttpStatus.NOT_FOUND) {
                    return null;
                }
                throw failure;
            }
        });
        if (verified == null) {
            throw upstream("O Series accepted the mapping, but it could not yet be verified. Retry this selection.");
        }
        if (!created.equalsIgnoreCase(identifier(verified)) || !expected.equals(mappingBody(verified))) {
            throw upstream("O Series returned a mapping that does not match the requested assignment.");
        }
        return new MappingWrite(created, false);
    }

    private String matchingMapping(ObjectNode expected, String productId, OseriesConnection connection) {
        String match = null;
        for (JsonNode mapping : list(MAPPINGS, eq("driverId", productId), "mappings", connection)) {
            if (expected.equals(mappingBody(mapping))) {
                if (match != null) {
                    throw mappingConflict();
                }
                match = identifier(mapping);
            }
        }
        return match;
    }

    private ObjectNode mappingBody(JsonNode mapping) {
        ObjectNode body = json.createObjectNode();
        for (String field : new String[] {"categoryId", "startDate", "endDate", "note"}) {
            String value = mapping.path(field).asText("");
            if (!value.isEmpty()) {
                body.put(field, value);
            }
        }
        JsonNode entities = mapping.path("mappedEntities");
        ObjectNode scope = body.putObject("mappedEntities");
        String taxpayer = entities.path("taxpayerId").asText("");
        if (!taxpayer.isEmpty()) {
            scope.put("taxpayerId", taxpayer);
        }
        ArrayNode drivers = scope.putArray("driverIds");
        Set<String> ids = new TreeSet<>();
        entities.path("driverIds").forEach(id -> ids.add(id.asText()));
        ids.forEach(drivers::add);
        return body;
    }

    private static ResponseStatusException mappingConflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "This SKU has scheduled, overlapping, or differently scoped mappings. Review them in O Series before publishing.");
    }

    private static String driverFilter(JsonNode driver) {
        return eq("code", driver.path("code").asText()) + " and "
                + eq("owningTaxpayerId", driver.path("owningTaxpayerId").asText());
    }

    private String existingDriver(ObjectNode driver, String today, OseriesConnection connection) {
        String existing = null;
        for (JsonNode candidate : list(DRIVERS, driverFilter(driver), "drivers", connection)) {
            if (!driver.path("driverType").equals(candidate.path("driverType")) || expired(candidate, today)) {
                continue;
            }
            if (!driver.path("code").asText().equalsIgnoreCase(candidate.path("code").asText())
                    || !driver.path("owningTaxpayerId").asText().equalsIgnoreCase(candidate.path("owningTaxpayerId").asText())) {
                throw upstream("O Series returned a driver with a different code or owner.");
            }
            if (existing != null || !active(candidate, today) || !candidate.path("endDate").asText("").isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This driver has a scheduled or time-limited configuration in O Series. Review its dates before publishing.");
            }
            existing = identifier(candidate);
        }
        return existing;
    }

    private String createDriver(ObjectNode driver, String today, OseriesConnection connection) {
        try {
            return identifier(config(DRIVERS, driver, null, connection));
        } catch (ResponseStatusException failure) {
            if (mayHaveBeenSaved(failure)) {
                String recovered = awaitConfiguration(() -> existingDriver(driver, today, connection));
                if (recovered != null) {
                    return recovered;
                }
            }
            throw failure;
        }
    }

    private static boolean mayHaveBeenSaved(ResponseStatusException failure) {
        return failure.getStatusCode() == HttpStatus.BAD_GATEWAY || failure.getStatusCode() == HttpStatus.CONFLICT;
    }

    private static <T> T awaitConfiguration(Supplier<T> lookup) {
        T result = lookup.get();
        for (int attempt = 1; result == null && attempt <= 2; attempt++) {
            try {
                Thread.sleep(200L * attempt);
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                throw upstream("O Series configuration verification was interrupted. Retry this selection.");
            }
            result = lookup.get();
        }
        return result;
    }

    private ObjectNode driver(String code, String name, String type, String taxpayer, String today) {
        int nameLength = Math.min(60, name.codePointCount(0, name.length()));
        return json.createObjectNode().put("code", code).put("name", name.substring(0, name.offsetByCodePoints(0, nameLength)))
                .put("driverType", type)
                .put("owningTaxpayerId", taxpayer).put("startDate", today);
    }

    private ObjectNode confirmation(JsonNode category, String mappingId, String action) {
        return json.createObjectNode().put("category", category.path("name").asText())
                .put("mappingId", mappingId).put("action", action).put("alreadyMapped", "unchanged".equals(action));
    }

    private JsonNode list(String path, String filter, String field, OseriesConnection connection) {
        JsonNode response = config(path, null, filter, connection);
        if (response.path("truncated").asBoolean()) {
            throw upstream("O Series returned an incomplete " + field + " list.");
        }
        return configurationItems(response, field);
    }

    private JsonNode configurationItems(JsonNode response, String field) {
        JsonNode items = response.isArray() ? response : response.path(field);
        if (items.isMissingNode() && response.has("id")) {
            items = json.createArrayNode().add(response);
        } else if (items.isMissingNode() && response.isObject()
                && (response.isEmpty() || response.path("count").asInt(-1) == 0)) {
            // O Series returns an empty object for some filtered lookups with no matches.
            items = json.createArrayNode();
        }
        if (!items.isArray()) {
            throw upstream("O Series returned an unexpected " + field + " list.");
        }
        return items;
    }

    private JsonNode config(String path, ObjectNode body, String filter, OseriesConnection connection) {
        String url = connection.base + path;
        if (filter != null) {
            url = UriComponentsBuilder.fromUri(uri(url)).queryParam("$top", 500)
                    .queryParam("$filter", "{filter}").encode().buildAndExpand(filter).toUriString();
        }
        return request(uri(url), connection.token, body, "O Series");
    }

    private OseriesConnection configConnection(String storeCode, TaxConfiguration storeSettings, boolean publishing) {
        if (storeSettings != null && (!blank(storeSettings.getOseriesConfigUrl())
                || !blank(storeSettings.getOseriesClientId()) || !blank(storeSettings.getOseriesClientSecret()))) {
            URI configUri = OseriesConfigurationUrl.base(storeSettings.getOseriesConfigUrl());
            if (configUri == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Enter the Vertex-hosted HTTPS API address in O Series connection settings. The site address or "
                                + OseriesConfigurationUrl.PATH + " URL works.");
            }
            String clientId = storeSettings.getOseriesClientId();
            String secret = storeSettings.getOseriesClientSecret();
            if (blank(clientId) && blank(secret)
                    && OseriesConfigurationUrl.matchesCalculationHost(configUri, storeSettings.getTaxCalcURL())
                    && savedCalculationCredential(storeSettings.getTaxCalcClientId())
                    && savedCalculationCredential(storeSettings.getTaxCalcClientSecret())) {
                clientId = storeSettings.getTaxCalcClientId();
                secret = storeSettings.getTaxCalcClientSecret();
            }
            if (blank(clientId) || blank(secret)) {
                String missing = blank(clientId) && blank(secret) ? "client ID and client secret"
                        : blank(clientId) ? "client ID" : "client secret";
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Enter the configuration " + missing + " in O Series connection settings.");
            }
            String taxpayer = publishing ? validTaxpayer(storeSettings.getOseriesTaxpayerId()) : "";
            String host = configUri.getHost();
            boolean onDemand = host.endsWith(".ondemand.vertexinc.com");
            String tokenUrl = onDemand ? "https://" + host + "/oseries-auth/oauth/token" : TOKEN_URL;
            String token = taxConfiguration.token(clientId.strip(), secret.strip(), tokenUrl,
                    onDemand ? "" : "verx://migration-api", "");
            return new OseriesConnection(configUri.toString(), token, taxpayer);
        }
        if (!supportsStore(storeCode)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Add this store's connection under O Series Tax Configuration before finding or publishing a category.");
        }
        String base = trimSlash(required("VERTEX_OSERIES_CONFIG_URL"));
        uri(base);
        String taxpayer = publishing ? validTaxpayer(storeSettings != null && !blank(storeSettings.getOseriesTaxpayerId())
                ? storeSettings.getOseriesTaxpayerId() : settings.getProperty("VERTEX_OSERIES_TAXPAYER_ID")) : "";
        return new OseriesConnection(base, taxConfiguration.token("VERTEX_OSERIES_", "verx://migration-api"), taxpayer);
    }

    private static boolean savedCalculationCredential(String value) {
        return !blank(value) && !value.startsWith("This value is the Calc Vertex O Series");
    }

    private String validTaxpayer(String taxpayer) {
        if (blank(taxpayer) || !isUuid(taxpayer.strip())) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Use Find taxpayers in Address Routing to select an active taxpayer before publishing.");
        }
        return taxpayer.strip();
    }

    private JsonNode validateTaxpayer(OseriesConnection connection, String today) {
        JsonNode taxpayer;
        try {
            taxpayer = config(TAXPAYERS + "/" + connection.taxpayer, null, null, connection);
        } catch (ResponseStatusException failure) {
            if (failure.getStatusCode() == HttpStatus.NOT_FOUND || failure.getStatusCode() == HttpStatus.BAD_REQUEST) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The saved taxpayer is unavailable in this O Series partition. Open Address Routing, "
                                + "use Find taxpayers, and save a taxpayer from the list.", failure);
            }
            throw failure;
        }
        if (!connection.taxpayer.equalsIgnoreCase(identifier(taxpayer)) || !active(taxpayer, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The saved taxpayer is inactive. Open Address Routing and select an active taxpayer.");
        }
        return taxpayer;
    }

    private static class OseriesConnection {
        final String base;
        final String token;
        final String taxpayer;

        OseriesConnection(String base, String token, String taxpayer) {
            this.base = base;
            this.token = token;
            this.taxpayer = taxpayer;
        }
    }

    private JsonNode request(URI uri, String token, ObjectNode body, String service) {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token);
        if (body != null) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        }
        return send(request, service, body);
    }

    private JsonNode send(HttpRequest.Builder request, String service) {
        return send(request, service, null);
    }

    private JsonNode send(HttpRequest.Builder request, String service, ObjectNode submission) {
        try {
            HttpRequest outgoing = request.header("Accept", "application/json").timeout(Duration.ofSeconds(45)).build();
            HttpResponse<String> response = http.send(outgoing, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 204) {
                return json.createObjectNode();
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                if (SMART_SERVICE.equals(service)) {
                    throw smartError(response, submission == null ? "" : submission.path("uniqueIdentifierType").asText());
                }
                if ("O Series".equals(service) && (response.statusCode() == 401 || response.statusCode() == 403)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "O Series denied the configuration request. Check the client credentials and their Tax Configuration permissions.");
                }
                if ("O Series".equals(service) && (response.statusCode() == 400 || response.statusCode() == 404
                        || response.statusCode() == 409)) {
                    String path = outgoing.uri().getPath();
                    String item = path.contains(TAXPAYERS) ? "taxpayer" : path.contains(DRIVERS) ? "taxability driver"
                            : path.contains(MAPPINGS) ? "taxability mapping" : "taxability category";
                    String action = "GET".equals(outgoing.method()) ? "lookup" : "request";
                    throw new ResponseStatusException(HttpStatus.valueOf(response.statusCode()),
                            "O Series rejected the " + item + " " + action + " (HTTP " + response.statusCode() + ").");
                }
                throw upstream(service + " returned HTTP " + response.statusCode() + ".");
            }
            JsonNode body = json.readTree(response.body());
            if (body == null || body.isNull()) {
                throw upstream(service + " returned an empty response.");
            }
            return body;
        } catch (IOException e) {
            throw upstream(service + " did not return a usable response. Try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw upstream(service + " request was interrupted. Try again.");
        }
    }

    private ResponseStatusException smartError(HttpResponse<String> response, String submittedType) {
        switch (response.statusCode()) {
            case 400:
            case 422:
                return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        rejectedRecommendation(response.body(), submittedType));
            case 401:
            case 403:
                return new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Vertex denied access to Smart Categorization. Check the credentials and account permissions in Connection settings.");
            case 404:
                return new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Vertex could not find the Smart Categorization job. It may have expired.");
            case 413:
                return new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                        "The Smart Categorization request is too large. Shorten the product description and try again.");
            case 429:
                return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "Vertex is limiting status requests. Try again in a minute.");
            default:
                return upstream("Vertex Smart Categorization returned HTTP " + response.statusCode() + ". Try again.");
        }
    }

    private String rejectedRecommendation(String body, String submittedType) {
        String detail = body;
        try {
            JsonNode problem = json.readTree(body);
            if (problem != null && problem.isObject()) {
                detail = firstText(problem, "detail", "message", "error", "title") + " " + problem.path("errors");
            }
        } catch (IOException ignored) {
            // Match known terms in plain-text errors as well.
        }
        Matcher configuredIdentifier = CONFIGURED_IDENTIFIER.matcher(detail);
        if (!submittedType.isEmpty() && configuredIdentifier.find()) {
            String configuredType = configuredIdentifier.group(1);
            for (String type : IDENTIFIER_TYPES) {
                if (type.equalsIgnoreCase(configuredType) && !type.equals(submittedType)) {
                    return "Vertex rejected the submitted " + submittedType
                            + " identifier. The connected Smart Categorization account requires " + type
                            + ". To use " + submittedType + ", connect a Vertex account configured for "
                            + submittedType + ".";
                }
            }
        }
        detail = detail.toLowerCase(Locale.ROOT);
        if (detail.contains("productuniqueid") || detail.contains("duplicate")) {
            return "Vertex rejected the product identifier. Check that it is valid and unique for the configured identifier type.";
        }
        if (detail.contains("producttitle")) {
            return "Vertex rejected the product name. Check that it is present and uses up to 128 characters.";
        }
        return "Vertex rejected the request. Check that the identifier type in Connection settings matches "
                + "your Vertex account, and review the product identifier and name.";
    }

    private String required(String key) {
        String value = settings.getProperty(key, "").strip();
        if (value.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configure " + key + " to use this action.");
        }
        return value;
    }

    private static URI uri(String url) {
        try {
            URI uri = URI.create(url);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // Report invalid configuration without leaking the URL.
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configure a valid HTTPS URL for Vertex.");
    }

    private static String trimSlash(String value) {
        return value.replaceFirst("/+$", "");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String eq(String field, String value) {
        return field + " eq '" + value.replace("'", "''") + "'";
    }

    private static boolean active(JsonNode item, String today) {
        return item.path("startDate").asText("").compareTo(today) <= 0 && !expired(item, today);
    }

    private static boolean expired(JsonNode item, String today) {
        String end = item.path("endDate").asText("");
        return !end.isEmpty() && end.compareTo(today) < 0;
    }

    private static String identifier(JsonNode item) {
        String id = item.path("id").asText();
        if (!isUuid(id)) {
            throw upstream("O Series returned an invalid identifier.");
        }
        return id;
    }

    static boolean isUuid(String value) {
        try {
            return UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String firstText(JsonNode item, String... keys) {
        for (String key : keys) {
            String text = item.path(key).asText("").strip();
            if (!text.isEmpty()) {
                return text;
            }
        }
        return "";
    }

    private static void addCondition(Set<String> conditions, JsonNode value) {
        String label = value.isTextual() ? value.asText().strip() : firstText(value, "label", "name", "description", "condition");
        if (!label.isEmpty()) {
            conditions.add(label);
        }
    }

    private static ResponseStatusException upstream(String reason) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, reason);
    }

    private class OAuth {
        private String value;
        private List<String> credentials = List.of();
        private Instant expires = Instant.EPOCH;

        synchronized String token(String prefix, String defaultAudience) {
            return token(required(prefix + "CLIENT_ID"), required(prefix + "CLIENT_SECRET"),
                    settings.getProperty(prefix + "TOKEN_URL", TOKEN_URL),
                    settings.getProperty(prefix + "AUDIENCE", defaultAudience), settings.getProperty(prefix + "SCOPE", ""));
        }

        synchronized String token(String clientId, String clientSecret, String tokenUrl, String audience, String scope) {
            List<String> currentCredentials = List.of(clientId, clientSecret, tokenUrl, audience, scope);
            if (credentials.equals(currentCredentials) && expires.isAfter(Instant.now())) {
                return value;
            }
            String form = "grant_type=client_credentials&client_id=" + encode(clientId) + "&client_secret=" + encode(clientSecret);
            if (!audience.isBlank()) {
                form += "&audience=" + encode(audience);
            }
            if (!scope.isBlank()) {
                form += "&scope=" + encode(scope);
            }
            JsonNode response = send(HttpRequest.newBuilder(uri(tokenUrl))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)), "Vertex authentication");
            String accessToken = response.path("access_token").asText();
            if (accessToken.isBlank()) {
                throw upstream("Vertex authentication did not return an access token.");
            }
            value = accessToken;
            credentials = currentCredentials;
            expires = Instant.now().plusSeconds(Math.max(0, response.path("expires_in").asLong() - 60));
            return value;
        }

        private String encode(String text) {
            return URLEncoder.encode(text, StandardCharsets.UTF_8);
        }
    }
}
