package com.salesmanager.core.business.services.common;

import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExternalApiTraceTest {
    @Test
    void recordsAnActualHttpResponseWithoutCapturingCredentialsOrPayloads() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(402, -1);
            exchange.close();
        });
        server.start();
        ExternalApiTrace.begin();
        try {
            var request = new HttpPost("http://127.0.0.1:" + server.getAddress().getPort()
                    + "/api/v1/transactions/private-id?api_key=secret-query");
            request.setHeader("Authorization", "Bearer secret-header");
            request.setEntity(new StringEntity("secret-body"));
            int status = IntegrationHttpClient.CLIENT.execute(request, response -> response.getCode());
            assertEquals(402, status);
            String call = ExternalApiTrace.snapshot().getFirst();
            assertTrue(call.contains("/api/v1/transactions/[REDACTED] - HTTP 402"));
            assertFalse(call.contains("private-id"));
            assertFalse(call.contains("secret-"));
        } finally {
            ExternalApiTrace.end();
            server.stop(0);
        }
        assertTrue(ExternalApiTrace.snapshot().isEmpty());
    }
}
