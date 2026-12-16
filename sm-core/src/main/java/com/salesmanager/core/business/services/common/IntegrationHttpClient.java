package com.salesmanager.core.business.services.common;

import org.apache.hc.client5.http.classic.HttpClient;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultRedirectStrategy;
import org.apache.hc.client5.http.impl.DefaultSchemePortResolver;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.ProtocolException;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.util.Timeout;

public final class IntegrationHttpClient {

    private static final Timeout TIMEOUT = Timeout.ofSeconds(10);

    public static final HttpClient CLIENT = HttpClients.custom()
            .useSystemProperties()
            .disableCookieManagement()
            .disableAutomaticRetries()
            .addExecInterceptorLast("checkout-external-api-trace", (request, scope, chain) -> {
                int status = 0;
                try {
                    var response = chain.proceed(request, scope);
                    status = response.getCode();
                    return response;
                } finally {
                    ExternalApiTrace.record(request.getMethod(), scope.route.getTargetHost().toURI(),
                            request.getRequestUri(), status);
                }
            })
            .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                    .useSystemProperties()
                    .setDefaultConnectionConfig(ConnectionConfig.custom()
                            .setConnectTimeout(TIMEOUT)
                            .setSocketTimeout(TIMEOUT)
                            .build())
                    .build())
            .setDefaultRequestConfig(RequestConfig.custom()
                    .setConnectionRequestTimeout(TIMEOUT)
                    .build())
            .setRedirectStrategy(new DefaultRedirectStrategy() {
                @Override
                public boolean isRedirectAllowed(HttpHost current, HttpHost target, HttpRequest redirect, HttpContext context) {
                    // Integration credentials can also appear in custom headers, bodies, and query parameters.
                    return current.getSchemeName().equalsIgnoreCase(target.getSchemeName())
                            && current.getHostName().equalsIgnoreCase(target.getHostName())
                            && DefaultSchemePortResolver.INSTANCE.resolve(current)
                            == DefaultSchemePortResolver.INSTANCE.resolve(target);
                }

                @Override
                public boolean isRedirected(HttpRequest request, HttpResponse response, HttpContext context)
                        throws ProtocolException {
                    // Preserve the previous client's handling of redirects that would resend a POST body.
                    if (Method.POST.isSame(request.getMethod())
                            && (response.getCode() == HttpStatus.SC_TEMPORARY_REDIRECT
                            || response.getCode() == HttpStatus.SC_PERMANENT_REDIRECT)) {
                        return false;
                    }
                    return super.isRedirected(request, response, context);
                }
            })
            .build();

    private IntegrationHttpClient() {
    }
}
