package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.UrlEncodedFormEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.message.BasicNameValuePair;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@Service
public class VertexEInvoiceDocuments {
    private static final URI SANDBOX_TOKEN_URL = URI.create("https://tokenguard.vertexcloud.com/cached/oauth/token");
    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient client;
    private final Cache<Credentials, TokenInfo> tokens = CacheBuilder.newBuilder().maximumSize(100)
            .expireAfterAccess(1, TimeUnit.HOURS).build();

    public VertexEInvoiceDocuments() {
        this(IntegrationHttpClient.CLIENT);
    }

    VertexEInvoiceDocuments(HttpClient client) {
        this.client = client;
    }

    public enum Status {
        PENDING, IN_PROGRESS, COMPLETED, PROCESSING_ISSUE, ERROR
    }

    public static UUID documentId(String savedResponse) {
        String value = StringUtils.trimToEmpty(savedResponse);
        try {
            if (value.startsWith("{")) {
                value = JSON.readTree(value).path("documentId").asText();
            }
            UUID id = UUID.fromString(value);
            return id.toString().equalsIgnoreCase(value) ? id : null;
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    public Status status(TaxConfiguration configuration, UUID documentId) throws IOException {
        Credentials credentials = credentials(configuration);
        URI submissionUrl = httpUri(configuration.getTaxEinvURL());
        String documentsUrl = submissionUrl.toString().split("[?#]", 2)[0].replaceFirst("/+$", "");
        HttpGet request = new HttpGet(documentsUrl + "/" + documentId);
        request.setHeader("Accept", "application/json");
        request.setHeader("Authorization", "Bearer " + token(credentials));
        return client.execute(request, response -> {
            int code = response.getCode();
            if (code == 401) {
                tokens.invalidate(credentials);
            }
            if (code != 200 || response.getEntity() == null) {
                throw new IOException("Vertex e-invoice status request returned HTTP " + code);
            }
            JsonNode result = JSON.readTree(EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));
            if (result == null || !documentId.equals(documentId(result.path("documentId").asText()))) {
                throw new IOException("Vertex e-invoice status response returned a different document");
            }
            return switch (result.path("status").asText()) {
                case "Pending" -> Status.PENDING;
                case "InProgress" -> Status.IN_PROGRESS;
                case "Completed" -> Status.COMPLETED;
                case "ProcessingIssue" -> Status.PROCESSING_ISSUE;
                case "Error" -> Status.ERROR;
                default -> throw new IOException("Vertex returned an unknown e-invoice status");
            };
        });
    }

    public String token(TaxConfiguration configuration) throws IOException {
        return token(credentials(configuration));
    }

    String sandboxToken(TaxConfiguration configuration) throws IOException {
        if (configuration != null && (StringUtils.startsWith(configuration.getTaxEinvClientId(), "This value is")
                || StringUtils.startsWith(configuration.getTaxEinvClientSecret(), "This value is"))) {
            throw new IOException("Sandbox-enabled Vertex e-invoice credentials are missing.");
        }
        return token(credentials(configuration, SANDBOX_TOKEN_URL));
    }

    private String token(Credentials credentials) throws IOException {
        TokenInfo cached = tokens.getIfPresent(credentials);
        if (cached != null && !Instant.now().plusSeconds(10).isBefore(cached.getExpirationTime())) {
            tokens.asMap().remove(credentials, cached);
        }
        try {
            return tokens.get(credentials, () -> authenticate(credentials)).getToken();
        } catch (ExecutionException e) {
            throw new IOException("Vertex e-invoice authentication failed", e.getCause());
        }
    }

    private TokenInfo authenticate(Credentials credentials) throws IOException {
        HttpPost request = new HttpPost(credentials.authUrl());
        request.setEntity(new UrlEncodedFormEntity(List.of(
                new BasicNameValuePair("client_id", credentials.clientId()),
                new BasicNameValuePair("client_secret", credentials.secret()),
                new BasicNameValuePair("grant_type", "client_credentials"),
                new BasicNameValuePair("audience", "verx://migration-api")), StandardCharsets.UTF_8));
        return client.execute(request, response -> {
            if (response.getCode() != 200 || response.getEntity() == null) {
                throw new IOException("Vertex e-invoice authentication returned HTTP " + response.getCode());
            }
            JsonNode payload = JSON.readTree(EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8));
            String token = payload == null ? "" : payload.path("access_token").asText();
            if (token.isBlank()) {
                throw new IOException("Vertex e-invoice authentication did not return a token");
            }
            return new TokenInfo(token, Instant.now().plusSeconds(payload.path("expires_in").asInt(0)));
        });
    }

    private Credentials credentials(TaxConfiguration configuration) throws IOException {
        return credentials(configuration, null);
    }

    private Credentials credentials(TaxConfiguration configuration, URI authUrl) throws IOException {
        if (configuration == null || StringUtils.isAnyBlank(configuration.getTaxEinvClientId(),
                configuration.getTaxEinvClientSecret())) {
            throw new IOException("Vertex e-invoice credentials are missing");
        }
        return new Credentials(authUrl == null ? httpUri(configuration.getTaxAuthURL()) : authUrl, configuration.getTaxEinvClientId(),
                configuration.getTaxEinvClientSecret());
    }

    private URI httpUri(String value) throws IOException {
        try {
            URI uri = URI.create(StringUtils.trimToEmpty(value));
            if (uri.getHost() != null && uri.getRawUserInfo() == null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // Report invalid settings without echoing their contents.
        }
        throw new IOException("A Vertex e-invoice endpoint is missing or invalid");
    }

    private record Credentials(URI authUrl, String clientId, String secret) { }
}
