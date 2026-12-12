package com.salesmanager.core.business.services.search;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URISyntaxException;
import java.util.Arrays;

import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.elasticsearch.client.Request;
import org.elasticsearch.client.Response;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestClientBuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class ElasticsearchClient implements AutoCloseable {

    private final RestClient client;
    private final ObjectMapper mapper = new ObjectMapper();

    public ElasticsearchClient(String hosts, int port, String protocol, boolean securityEnabled,
            String user, String password) {
        HttpHost[] nodes = Arrays.stream(hosts.split(","))
                .map(host -> new HttpHost(host.trim(), port, protocol))
                .toArray(HttpHost[]::new);
        RestClientBuilder builder = RestClient.builder(nodes);
        if (securityEnabled) {
            BasicCredentialsProvider credentials = new BasicCredentialsProvider();
            for (HttpHost node : nodes) {
                credentials.setCredentials(new AuthScope(node), new UsernamePasswordCredentials(user, password));
            }
            builder.setHttpClientConfigCallback(http -> http.setDefaultCredentialsProvider(credentials));
        }
        client = builder.build();
    }

    public void index(String index, String id, String json) throws IOException {
        Request request = request("PUT", index, "_doc", id);
        request.setJsonEntity(json);
        JsonNode result = execute(request);
        if (result.path("_shards").path("failed").asInt() > 0) {
            throw new IOException("Elasticsearch reported shard failures while indexing " + index + "/" + id);
        }
    }

    static Request request(String method, String... path) {
        try {
            return new Request(method, new URIBuilder().setPathSegments(path).build().getRawPath());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid Elasticsearch endpoint", e);
        }
    }

    JsonNode execute(Request request) throws IOException {
        Response response = client.performRequest(request);
        if (response.getStatusLine().getStatusCode() == HttpURLConnection.HTTP_NOT_FOUND) {
            return null;
        }
        if (response.getEntity() == null) {
            return mapper.createObjectNode();
        }
        try (InputStream content = response.getEntity().getContent()) {
            return mapper.readTree(content);
        }
    }

    @Override
    public void close() throws IOException {
        client.close();
    }
}
