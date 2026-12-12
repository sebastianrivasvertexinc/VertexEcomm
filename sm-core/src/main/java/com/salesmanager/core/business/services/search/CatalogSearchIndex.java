package com.salesmanager.core.business.services.search;

import static com.salesmanager.core.business.services.search.ElasticsearchClient.request;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.ResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.model.search.IndexProduct;
import com.salesmanager.core.model.search.SearchEntry;
import com.salesmanager.core.model.search.SearchFacet;
import com.salesmanager.core.model.search.SearchKeywords;
import com.salesmanager.core.model.search.SearchResponse;

public class CatalogSearchIndex {

    private static final Logger LOGGER = LoggerFactory.getLogger(CatalogSearchIndex.class);
    private static final List<String> FACETS = List.of("categories", "manufacturer");
    private static final ContentType NDJSON = ContentType.create("application/x-ndjson", "UTF-8");

    private final ElasticsearchClient client;
    private final ObjectMapper mapper = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Map<String, String> indexDefinitions = new LinkedHashMap<>();

    public CatalogSearchIndex(ElasticsearchClient client) {
        this.client = client;
    }

    public synchronized void initialize() throws IOException {
        if (!indexDefinitions.isEmpty()) {
            return;
        }
        Map<String, String> definitions = new LinkedHashMap<>();
        for (String language : List.of("en", "es", "fr")) {
            String productMapping = language.equals("en") ? "product" : "product_" + language;
            definitions.put("product_" + language, definition(productMapping));
            definitions.put("keyword_" + language, definition("keyword_" + language));
        }
        indexDefinitions.putAll(definitions);
    }

    private String definition(String resourceName) throws IOException {
        ObjectNode body = mapper.createObjectNode();
        body.set("mappings", readResource(resourceName));
        body.set("settings", readResource("settings_" + resourceName));
        return mapper.writeValueAsString(body);
    }

    private JsonNode readResource(String resourceName) throws IOException {
        try (InputStream input = new ClassPathResource("search/" + resourceName + ".json").getInputStream()) {
            return mapper.readTree(input);
        }
    }

    public void index(String collection, IndexProduct product) throws IOException {
        initialize();
        String language = product.getLang();
        ensureIndex(collection, indexDefinitions.getOrDefault("product_" + language, indexDefinitions.get("product_en")));
        client.index(collection, product.getId(), product.toJSONString());

        try {
            String keywords = keywordIndex(collection);
            ensureIndex(keywords, indexDefinitions.getOrDefault("keyword_" + language, indexDefinitions.get("keyword_en")));
            replaceKeywords(keywords, product);
        } catch (IOException e) {
            LOGGER.error("Cannot index keywords for product {} in {}", product.getId(), collection, e);
        }
    }

    private void ensureIndex(String index, String definition) throws IOException {
        if (executeIfPresent(request("HEAD", index)) != null) {
            return;
        }
        Request create = request("PUT", index);
        create.setJsonEntity(definition);
        try {
            client.execute(create);
        } catch (ResponseException e) {
            if (e.getResponse().getStatusLine().getStatusCode() != HttpURLConnection.HTTP_BAD_REQUEST) {
                throw e;
            }
            try (InputStream content = e.getResponse().getEntity().getContent()) {
                if (!"resource_already_exists_exception".equals(mapper.readTree(content).path("error").path("type").asText())) {
                    throw e;
                }
            }
        }
    }

    public void delete(String collection, String id) throws IOException {
        executeIfPresent(request("DELETE", collection, "_doc", id));
        deleteKeywords(keywordIndex(collection), id);
    }

    private void deleteKeywords(String index, String id) throws IOException {
        Request delete = request("POST", index, "_delete_by_query");
        delete.addParameter("refresh", "true");
        delete.setJsonEntity(mapper.writeValueAsString(Map.of("query", Map.of("term", Map.of("_id_", id)))));
        JsonNode result = executeIfPresent(delete);
        if (result != null && (result.path("timed_out").asBoolean() || !result.path("failures").isEmpty())) {
            throw new IOException("Elasticsearch could not delete all keywords from " + index + " for product " + id);
        }
    }

    private void replaceKeywords(String index, IndexProduct product) throws IOException {
        deleteKeywords(index, product.getId());
        Map<String, Set<String>> keywords = new LinkedHashMap<>();
        if (product.getTags() != null) {
            for (String tag : product.getTags()) {
                addKeyword(keywords, tag, tag);
            }
        }
        if (product.getName() != null) {
            for (String word : product.getName().split(" ")) {
                addKeyword(keywords, product.getName(), word);
            }
        }
        if (keywords.isEmpty()) {
            return;
        }
        StringBuilder lines = new StringBuilder();
        int position = 0;
        for (Map.Entry<String, Set<String>> keyword : keywords.entrySet()) {
            lines.append(mapper.writeValueAsString(Map.of("index", Map.of("_id", product.getId() + "-" + position++))))
                    .append('\n');
            lines.append(mapper.writeValueAsString(Map.of(
                    "_id_", product.getId(), "original", keyword.getKey(), "keyword", keyword.getValue())))
                    .append('\n');
        }
        Request bulk = request("POST", index, "_bulk");
        bulk.addParameter("refresh", "true");
        bulk.setEntity(new StringEntity(lines.toString(), NDJSON));
        if (client.execute(bulk).path("errors").asBoolean()) {
            throw new IOException("Elasticsearch could not index all keywords in " + index + " for product " + product.getId());
        }
    }

    private void addKeyword(Map<String, Set<String>> keywords, String original, String word) {
        if (word != null && !word.isBlank()) {
            keywords.computeIfAbsent(original, key -> new LinkedHashSet<>()).add(word.trim().toLowerCase(Locale.ROOT));
        }
    }

    public SearchKeywords autocomplete(String index, String word, int size) throws IOException {
        Set<String> suggestions = new LinkedHashSet<>();
        if (word != null && !word.isBlank() && size > 0) {
            Request request = request("POST", index, "_search");
            request.setJsonEntity(mapper.writeValueAsString(Map.of("suggest", Map.of("keyword-suggest",
                    Map.of("prefix", word.trim(), "completion", Map.of("field", "keyword", "size", size))))));
            JsonNode result = executeIfPresent(request);
            if (result != null) {
                for (JsonNode entry : result.path("suggest").path("keyword-suggest")) {
                    for (JsonNode option : entry.path("options")) {
                        suggestions.add(option.path("_source").path("original").asText(option.path("text").asText()));
                    }
                }
            }
        }
        SearchKeywords response = new SearchKeywords();
        response.setKeywords(new ArrayList<>(suggestions));
        return response;
    }

    public SearchResponse search(String collection, String term, int size, int from) throws IOException {
        ObjectNode body = mapper.createObjectNode();
        ObjectNode match = body.putObject("query").putObject("multi_match");
        match.put("query", term);
        match.put("fuzziness", "AUTO");
        match.putArray("fields").add("name").add("description").add("categories").add("manufacturer").add("tags");
        ObjectNode aggregations = body.putObject("aggs");
        for (String facet : FACETS) {
            aggregations.putObject(facet).putObject("terms").put("field", facet);
        }
        if (size >= 0) {
            body.put("size", size);
            body.put("from", from);
        }

        Request request = request("POST", collection, "_search");
        request.setJsonEntity(mapper.writeValueAsString(body));
        JsonNode result = executeIfPresent(request);
        SearchResponse response = new SearchResponse();
        if (result == null) {
            return response;
        }

        JsonNode hits = result.path("hits");
        response.setTotalCount(hits.path("total").path("value").asLong());
        List<SearchEntry> entries = new ArrayList<>();
        for (JsonNode hit : hits.path("hits")) {
            SearchEntry entry = new SearchEntry();
            entry.setIndexProduct(mapper.treeToValue(hit.path("_source"), IndexProduct.class));
            entries.add(entry);
        }
        if (!entries.isEmpty()) {
            response.setEntries(entries);
            Map<String, List<SearchFacet>> facets = new LinkedHashMap<>();
            for (String field : FACETS) {
                List<SearchFacet> buckets = new ArrayList<>();
                for (JsonNode bucket : result.path("aggregations").path(field).path("buckets")) {
                    String key = bucket.path("key_as_string").asText(bucket.path("key").asText());
                    SearchFacet facet = new SearchFacet();
                    facet.setKey(key);
                    facet.setName(key);
                    facet.setCount(bucket.path("doc_count").asLong());
                    buckets.add(facet);
                }
                facets.put(field, buckets);
            }
            response.setFacets(facets);
        }
        return response;
    }

    private JsonNode executeIfPresent(Request request) throws IOException {
        try {
            return client.execute(request);
        } catch (ResponseException e) {
            if (e.getResponse().getStatusLine().getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
                return null;
            }
            throw e;
        }
    }

    private String keywordIndex(String collection) {
        return "keyword" + collection.substring(collection.indexOf('_'));
    }
}
