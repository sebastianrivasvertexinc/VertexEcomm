package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.model.tax.TaxConfiguration;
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
import java.util.Set;
import java.util.UUID;

@Service
public class VertexProductCategorization {
    private static final String SMART_PREFIX = "VERTEX_SMART_CATEGORIZATION_";
    private static final String SMART_API_URL = "https://smartcategorization.vertexcloud.com/public-api";
    private static final String TOKEN_URL = "https://tokenguard.vertexcloud.com/cached/oauth/token";
    private static final String DRIVERS = "/taxability-drivers";
    private static final String CATEGORIES = "/taxability-categories";
    private static final String MAPPINGS = "/taxability-mappings";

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

    ObjectNode classify(String storeCode, TaxConfiguration storeSettings, String sku, String title, String description) {
        String identifier = "SKU";
        String token;
        boolean serverCredentials = hasServerRecommendationCredentials(storeCode);
        if (serverCredentials) {
            token = smartCategorization.token(SMART_PREFIX, "verx://migration-api");
            identifier = settings.getProperty(SMART_PREFIX + "IDENTIFIER_TYPE", identifier);
        } else {
            if (storeSettings == null || blank(storeSettings.getSmartCategorizationClientId())
                    || blank(storeSettings.getSmartCategorizationClientSecret())) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Add the Smart Categorization client ID and secret in Tax Configuration for this store.");
            }
            token = smartCategorization.token(storeSettings.getSmartCategorizationClientId().strip(),
                    storeSettings.getSmartCategorizationClientSecret().strip(), TOKEN_URL, "verx://migration-api", "");
            if (!blank(storeSettings.getSmartCategorizationIdentifierType())) {
                identifier = storeSettings.getSmartCategorizationIdentifierType().strip();
            }
        }
        ObjectNode body = json.createObjectNode()
                .put("uniqueIdentifierType", identifier.toUpperCase(Locale.ROOT))
                .put("enableQC", true);
        body.putArray("products").addObject().put("productUniqueId", sku)
                .put("productTitle", title).put("productDescription", description);
        String base = serverCredentials ? settings.getProperty(SMART_PREFIX + "API_URL", SMART_API_URL) : SMART_API_URL;
        JsonNode response = request(uri(trimSlash(base) + "/categorize/sync"), token, body, "Smart Categorization");
        if (!response.isArray() || response.size() != 1 || !response.get(0).isObject()) {
            throw upstream("Smart Categorization returned an unexpected classification response.");
        }
        JsonNode item = response.get(0);
        String category = firstText(item, "Category", "category");
        Set<String> conditions = new LinkedHashSet<>();
        // Vertex's public example omits condition details. Preserve them when the tenant returns them.
        for (String key : new String[] {"qualifying_conditions", "qualifyingConditions", "Qualifying Conditions"}) {
            JsonNode values = item.get(key);
            if (values != null && values.isArray()) {
                values.forEach(value -> addCondition(conditions, value));
            } else if (values != null) {
                addCondition(conditions, values);
            }
        }
        ObjectNode result = json.createObjectNode().put("category", category)
                .put("confidence", firstText(item, "confidence", "Confidence"));
        ArrayNode labels = result.putArray("qualifyingConditions");
        conditions.forEach(labels::add);
        return result;
    }

    ArrayNode findCategories(String query) {
        String token = configToken();
        ArrayNode choices = json.createArrayNode();
        Set<String> seen = new HashSet<>();
        for (String field : new String[] {"name", "code"}) {
            for (JsonNode category : list(CATEGORIES, eq(field, query), "categories", token)) {
                String id = identifier(category);
                if (active(category, LocalDate.now().toString()) && seen.add(id)) {
                    choices.addObject().put("id", id).put("name", category.path("name").asText())
                            .put("code", category.path("code").asText())
                            .put("description", category.path("description").asText(""));
                }
            }
        }
        return choices;
    }

    synchronized ObjectNode publish(String categoryId, String sku, String name, boolean includeProductClass,
                                    String qualifyingConditions) {
        String taxpayer = required("VERTEX_OSERIES_TAXPAYER_ID");
        if (!isUuid(taxpayer)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Configure a valid O Series taxpayer ID.");
        }
        String token = configToken();
        String today = LocalDate.now().toString();
        JsonNode category = config(CATEGORIES + "/" + categoryId, null, null, token);
        if (!categoryId.equalsIgnoreCase(identifier(category)) || !active(category, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The selected taxability category is no longer active.");
        }

        ObjectNode productDriver = driver(sku, name, "PRODUCT", taxpayer, today);
        ObjectNode classDriver = includeProductClass ? driver(name, name, "PRODUCT_CLASS", taxpayer, today) : null;
        String productId = existingDriver(productDriver, today, token);
        String classId = classDriver == null ? null : existingDriver(classDriver, today, token);
        if (productId != null) {
            boolean allDriversExist = classDriver == null || classId != null;
            String mappingId = existingMapping(categoryId, taxpayer, productId, classId, allDriversExist, today, token);
            if (mappingId != null) {
                return confirmation(category, mappingId, true);
            }
        }
        if (productId == null) {
            productId = identifier(config(DRIVERS, productDriver, null, token));
        }
        if (classDriver != null && classId == null) {
            classId = identifier(config(DRIVERS, classDriver, null, token));
        }
        ObjectNode mapping = json.createObjectNode().put("categoryId", categoryId).put("startDate", today);
        if (!qualifyingConditions.isEmpty()) {
            mapping.put("note", "Reviewed qualifying conditions: " + qualifyingConditions);
        }
        ArrayNode driverIds = mapping.putObject("mappedEntities").put("taxpayerId", taxpayer).putArray("driverIds");
        driverIds.add(productId);
        if (classId != null) {
            driverIds.add(classId);
        }
        String mappingId = identifier(config(MAPPINGS, mapping, null, token));
        return confirmation(category, mappingId, false);
    }

    private String existingMapping(String categoryId, String taxpayer, String productId, String classId,
                                   boolean allDriversExist, String today, String token) {
        Set<String> expected = classId == null ? Set.of(productId) : Set.of(productId, classId);
        String existing = null;
        for (JsonNode mapping : list(MAPPINGS, eq("driverId", productId), "mappings", token)) {
            if (expired(mapping, today)) {
                continue;
            }
            JsonNode entities = mapping.path("mappedEntities");
            Set<String> actual = new HashSet<>();
            entities.path("driverIds").forEach(id -> actual.add(id.asText()));
            if (allDriversExist && taxpayer.equalsIgnoreCase(entities.path("taxpayerId").asText()) && expected.equals(actual)
                    && categoryId.equalsIgnoreCase(mapping.path("categoryId").asText()) && active(mapping, today)) {
                existing = identifier(mapping);
            } else {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This SKU already has a different or scheduled O Series mapping. Review it in O Series before making changes.");
            }
        }
        return existing;
    }

    private String existingDriver(ObjectNode driver, String today, String token) {
        String filter = eq("code", driver.path("code").asText()) + " and "
                + eq("owningTaxpayerId", driver.path("owningTaxpayerId").asText());
        String existing = null;
        for (JsonNode candidate : list(DRIVERS, filter, "drivers", token)) {
            if (!driver.path("driverType").equals(candidate.path("driverType")) || expired(candidate, today)) {
                continue;
            }
            if (existing != null || !active(candidate, today) || !candidate.path("endDate").asText("").isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "This driver has a scheduled or time-limited configuration in O Series. Review its dates before publishing.");
            }
            existing = identifier(candidate);
        }
        return existing;
    }

    private ObjectNode driver(String code, String name, String type, String taxpayer, String today) {
        int nameLength = Math.min(60, name.codePointCount(0, name.length()));
        return json.createObjectNode().put("code", code).put("name", name.substring(0, name.offsetByCodePoints(0, nameLength)))
                .put("driverType", type)
                .put("owningTaxpayerId", taxpayer).put("startDate", today);
    }

    private ObjectNode confirmation(JsonNode category, String mappingId, boolean alreadyMapped) {
        return json.createObjectNode().put("category", category.path("name").asText())
                .put("mappingId", mappingId).put("alreadyMapped", alreadyMapped);
    }

    private JsonNode list(String path, String filter, String field, String token) {
        JsonNode response = config(path, null, filter, token);
        JsonNode items = response.isArray() ? response : response.path(field);
        if (items.isMissingNode() && response.has("id")) {
            items = json.createArrayNode().add(response);
        }
        if (!items.isArray() || response.path("truncated").asBoolean()) {
            throw upstream("O Series returned an incomplete or unexpected " + field + " list.");
        }
        return items;
    }

    private JsonNode config(String path, ObjectNode body, String filter, String token) {
        String url = trimSlash(required("VERTEX_OSERIES_CONFIG_URL")) + path;
        if (filter != null) {
            url = UriComponentsBuilder.fromUri(uri(url)).queryParam("$top", 500)
                    .queryParam("$filter", "{filter}").encode().buildAndExpand(filter).toUriString();
        }
        return request(uri(url), token, body, "O Series");
    }

    private String configToken() {
        required("VERTEX_OSERIES_CONFIG_URL");
        return taxConfiguration.token("VERTEX_OSERIES_", "verx://migration-api");
    }

    private JsonNode request(URI uri, String token, ObjectNode body, String service) {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token);
        if (body != null) {
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
        }
        return send(request, service);
    }

    private JsonNode send(HttpRequest.Builder request, String service) {
        try {
            HttpResponse<String> response = http.send(request.header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(45)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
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
