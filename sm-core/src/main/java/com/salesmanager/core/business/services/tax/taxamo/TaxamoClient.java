package com.salesmanager.core.business.services.tax.taxamo;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class TaxamoClient {
    private static final String TRANSACTIONS = "/transactions";
    private static final int INVOICE_LOOKUP_ATTEMPTS = 3;
    public static final String CALCULATE_TAX = "/tax/calculate";
    public static final String REDACTED_VAT_VALIDATION = "/tax/vat_numbers/[REDACTED]/validate";

    private static final Gson GSON = new Gson();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> VAT_PREFIXES = Set.of(
            "AT", "BE", "BG", "CH", "CY", "CZ", "DE", "DK", "EE", "EL", "ES", "FI", "FR", "GB", "GR",
            "HR", "HU", "IE", "IS", "IT", "LT", "LU", "LV", "MT", "NL", "NO", "PL", "PT", "RO", "SE",
            "SI", "SK", "XI");
    private static final int MAX_PDF_BYTES = 10 * 1024 * 1024;
    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private final String baseUrl;
    private final String privateToken;

    public TaxamoClient(TaxConfiguration configuration) throws Failure {
        if (configuration == null || StringUtils.isAnyBlank(configuration.getTaxamoValidationURL(),
                configuration.getTaxamoAuthToken())) {
            throw new Failure(0, "Taxamo API URL or private token is missing");
        }
        baseUrl = configuration.getTaxamoValidationURL().trim().replaceFirst("/+$", "");
        privateToken = configuration.getTaxamoAuthToken().trim();
        if (!isHttpUrl(baseUrl)) {
            throw new Failure(0, "Taxamo API URL must be an HTTP(S) base URL without credentials");
        }
        URI uri = URI.create(baseUrl);
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new Failure(0, "Taxamo API URL must not include a query or fragment");
        }
    }

    private static boolean isHttpUrl(String url) {
        if (StringUtils.isBlank(url)) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null && uri.getRawUserInfo() == null
                    && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public Exchange post(String path, TransactionRequest transaction) throws Failure {
        TaxamoRequest payload = new TaxamoRequest();
        payload.setPrivate_token(privateToken);
        payload.setTransaction(transaction);
        HttpPost request = new HttpPost(baseUrl + path);
        request.setEntity(new StringEntity(GSON.toJson(payload), ContentType.APPLICATION_JSON));
        return execute(request);
    }

    public String createInvoice(TransactionRequest request) throws Failure {
        String orderReference = request.getCustom_id();
        if (StringUtils.isBlank(orderReference)) {
            throw new Failure(0, "Taxamo invoice requests require an order reference");
        }
        try {
            Exchange response = post(TRANSACTIONS, request);
            TransactionResponse transaction = response.read(TaxamoResponse.class).getTransaction();
            if (transaction == null) {
                throw new Failure(response.status(), "Taxamo returned no transaction");
            }
            String invoiceUrl = StringUtils.trimToNull(transaction.getInvoice_image_url());
            if (invoiceUrl != null && !isHttpUrl(invoiceUrl)) {
                throw new Failure(response.status(), "Taxamo returned an invalid invoice URL");
            }
            return invoiceUrl;
        } catch (Failure creationFailure) {
            int status = creationFailure.status();
            // A completed write can outlive its HTTP response. Recovery only reads the existing transaction.
            if (!isTransient(status) && !(status >= 200 && status < 300)) {
                throw creationFailure;
            }
            try {
                String recoveredUrl = findConfirmedInvoice(orderReference);
                if (recoveredUrl != null) {
                    return recoveredUrl;
                }
            } catch (Failure lookupFailure) {
                throw new Failure(status, creationFailure.getMessage() + ". Invoice recovery failed: "
                        + lookupFailure.getMessage(), creationFailure);
            }
            throw new Failure(status, creationFailure.getMessage()
                    + ". Invoice recovery found no confirmed invoice with a download URL", creationFailure);
        }
    }

    private String findConfirmedInvoice(String orderReference) throws Failure {
        String path = TRANSACTIONS + "?key_or_custom_id="
                + URLEncoder.encode(orderReference, StandardCharsets.UTF_8) + "&limit=2";
        String transactionKey = null;
        for (int attempt = 1; attempt <= INVOICE_LOOKUP_ATTEMPTS; attempt++) {
            try {
                if (transactionKey == null) {
                    Exchange response = get(path);
                    List<TransactionResponse> transactions = response.read(TransactionMatches.class).transactions();
                    if (transactions == null) {
                        throw new Failure(response.status(), "Taxamo returned no transaction list");
                    }
                    List<TransactionResponse> matches = transactions.stream()
                            .filter(transaction -> transaction != null && orderReference.equals(transaction.getCustom_id()))
                            .toList();
                    if (!matches.isEmpty() && transactions.size() != 1) {
                        throw new Failure(response.status(), "Taxamo lookup did not return a unique order match");
                    }
                    if (matches.size() == 1) {
                        TransactionResponse match = matches.getFirst();
                        transactionKey = match.getKey();
                        if (transactionKey == null || !transactionKey.matches("[A-Za-z0-9_-]+")) {
                            throw new Failure(response.status(), "Taxamo lookup returned an invalid transaction key");
                        }
                        String url = confirmedInvoiceUrl(match);
                        if (url != null) {
                            return url;
                        }
                    }
                }
                if (transactionKey != null) {
                    Exchange response = get(TRANSACTIONS + "/" + transactionKey + "/full");
                    TransactionResponse transaction = response.read(TaxamoResponse.class).getTransaction();
                    if (transaction == null || !transactionKey.equals(transaction.getKey())
                            || (transaction.getCustom_id() != null && !orderReference.equals(transaction.getCustom_id()))) {
                        throw new Failure(response.status(), "Taxamo returned different transaction details");
                    }
                    String url = confirmedInvoiceUrl(transaction);
                    if (url != null) {
                        return url;
                    }
                }
            } catch (Failure e) {
                if (attempt == INVOICE_LOOKUP_ATTEMPTS || (!isTransient(e.status()) && e.status() != 404)) {
                    throw e;
                }
            }
            if (attempt < INVOICE_LOOKUP_ATTEMPTS) {
                try {
                    TimeUnit.MILLISECONDS.sleep(250L * attempt);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new Failure(0, "Taxamo invoice lookup was interrupted");
                }
            }
        }
        return null;
    }

    private static String confirmedInvoiceUrl(TransactionResponse transaction) {
        String url = StringUtils.trimToNull(transaction.getInvoice_image_url());
        return "C".equals(transaction.getStatus()) && isHttpUrl(url) ? url : null;
    }

    private static boolean isTransient(int status) {
        return status == 0 || status == 408 || status >= 500;
    }

    private record TransactionMatches(List<TransactionResponse> transactions) { }

    public Exchange validateVatNumber(String number, String country) throws Failure {
        String encodedNumber = URLEncoder.encode(number, StandardCharsets.UTF_8).replace("+", "%20");
        String encodedCountry = URLEncoder.encode(country, StandardCharsets.UTF_8);
        HttpGet request = new HttpGet(baseUrl + "/tax/vat_numbers/" + encodedNumber + "/validate?country_code=" + encodedCountry);
        request.setHeader("Private-Token", privateToken);
        return execute(request, true);
    }

    public static String vatCountry(String number, String fallback) {
        String compact = number.replaceAll("[\\s.-]", "").toUpperCase(Locale.ROOT);
        if (compact.length() < 3 || !VAT_PREFIXES.contains(compact.substring(0, 2))) {
            return fallback;
        }
        return switch (compact.substring(0, 2)) {
            case "EL" -> "GR";
            case "XI" -> "GB";
            default -> compact.substring(0, 2);
        };
    }

    public VatValidation reviewVatNumber(String number, String country) throws Failure {
        Exchange exchange = validateVatNumber(number, vatCountry(number, country));
        JsonNode details;
        try {
            details = JSON.readTree(exchange.body().replace(privateToken, "[REDACTED]"));
        } catch (IOException e) {
            details = null;
        }
        JsonNode verdict = details == null ? null : details.get("buyer_tax_number_valid");
        Boolean valid = exchange.status() >= 200 && exchange.status() < 300
                && verdict != null && verdict.isBoolean() ? verdict.booleanValue() : null;
        String validatedNumber = null;
        if (Boolean.TRUE.equals(valid)) {
            JsonNode returned = details.path("buyer_tax_number");
            String normalized = returned.isTextual()
                    ? returned.textValue().strip().replaceAll("[\\s.-]", "").toUpperCase(Locale.ROOT) : "";
            validatedNumber = normalized.matches("[A-Z0-9]{3,40}") ? normalized : number;
            if (vatCountry(number, null) != null && vatCountry(validatedNumber, null) == null) {
                validatedNumber = number;
            }
        }
        return new VatValidation(valid, validatedNumber, exchange.status(), details);
    }

    public record VatValidation(Boolean valid, String number, int status, JsonNode details) { }

    private Exchange get(String path) throws Failure {
        HttpGet request = new HttpGet(baseUrl + path);
        request.setHeader("Private-Token", privateToken);
        return execute(request);
    }

    public static InvoicePdf downloadInvoicePdf(String invoiceUrl) throws Failure {
        if (!isHttpUrl(invoiceUrl)) {
            throw new Failure(0, "Taxamo did not supply an invoice URL for the e-invoice attachment");
        }
        URI invoiceUri = URI.create(invoiceUrl);
        try {
            return downloadInvoicePdf(invoiceUri);
        } catch (Failure e) {
            String transactionPath = "/api/v1/transactions/";
            String path = invoiceUri.getRawPath();
            boolean legacyInvoicePage = "invoice.taxamo.com".equalsIgnoreCase(invoiceUri.getHost())
                    && path.matches(transactionPath + "[A-Za-z0-9_-]+/invoice");
            boolean pageResponse = e.status() == 200 || (e.status() >= 300 && e.status() < 400);
            if (legacyInvoicePage && pageResponse) {
                URI companion = URI.create("https://invoicestaxamo.s3.amazonaws.com/"
                        + path.substring(transactionPath.length()) + ".pdf");
                return downloadInvoicePdf(companion);
            }
            throw e;
        }
    }

    private static InvoicePdf downloadInvoicePdf(URI pdfUri) throws Failure {
        for (int attempt = 1; ; attempt++) {
            HttpGet request = new HttpGet(pdfUri);
            request.setHeader("Accept", "application/pdf");
            try {
                byte[] bytes = IntegrationHttpClient.CLIENT.execute(request, response -> {
                    int status = response.getCode();
                    if (status != 200 || response.getEntity() == null) {
                        throw new Failure(status, "Taxamo invoice PDF returned HTTP " + status);
                    }
                    byte[] content = response.getEntity().getContent().readNBytes(MAX_PDF_BYTES + 1);
                    if (content.length > MAX_PDF_BYTES || content.length < PDF_SIGNATURE.length
                            || !Arrays.equals(content, 0, PDF_SIGNATURE.length, PDF_SIGNATURE, 0, PDF_SIGNATURE.length)) {
                        throw new Failure(status, "Taxamo returned an invalid or oversized invoice PDF");
                    }
                    return content;
                });
                return new InvoicePdf(pdfUri.toString(), bytes);
            } catch (Failure e) {
                if (attempt == 3 || (e.status() != 202 && e.status() != 404)) {
                    throw e;
                }
            } catch (IOException e) {
                throw new Failure(0, "Taxamo invoice PDF could not be downloaded");
            }
            try {
                TimeUnit.MILLISECONDS.sleep(500L * attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new Failure(0, "Taxamo invoice PDF download was interrupted");
            }
        }
    }

    public record InvoicePdf(String url, byte[] bytes) { }

    private Exchange execute(HttpUriRequestBase request) throws Failure {
        return execute(request, false);
    }

    private Exchange execute(HttpUriRequestBase request, boolean includeErrorResponse) throws Failure {
        request.setHeader("Accept", ContentType.APPLICATION_JSON.getMimeType());
        try {
            return IntegrationHttpClient.CLIENT.execute(request, response -> {
                int status = response.getCode();
                if (!includeErrorResponse && (status < 200 || status >= 300)) {
                    throw new Failure(status, "Taxamo returned HTTP " + status);
                }
                String body = response.getEntity() == null ? ""
                        : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
                return new Exchange(status, body);
            });
        } catch (Failure e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            // Transport errors can include the request URL, which may contain a VAT number.
            throw new Failure(0, "Taxamo response unavailable");
        }
    }

    public record Exchange(int status, String body) {
        public <T> T read(Class<T> type) throws Failure {
            try {
                T result = GSON.fromJson(body, type);
                if (result != null) {
                    return result;
                }
            } catch (JsonParseException e) {
                // Provider responses may include customer or credential data.
            }
            throw new Failure(status, "Taxamo returned an invalid response");
        }
    }

    public static final class Failure extends IOException {
        private final int status;

        private Failure(int status, String message) {
            this(status, message, null);
        }

        private Failure(int status, String message, Throwable cause) {
            super(message, cause);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
