package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class SuccessfulSandboxFields {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String KEY = "SUCCESSFUL_TEST_FIELDS";
    private static final String STORE_KEY = "SUCCESSFUL_TEST_FIELDS_BY_STORE";

    private SuccessfulSandboxFields() { }

    static Path profilePath() {
        Path local = Path.of("eInvoicing.cfg");
        return Files.notExists(local) ? Path.of("sm-shop", "eInvoicing.cfg") : local;
    }

    public static JsonNode read(String country) {
        return read(country, null);
    }

    public static JsonNode read(String country, Integer storeId) {
        try {
            JsonNode account = JSON.readTree(profilePath().toFile()).path(VertexFranceSandbox.DEFAULT_PROFILE);
            JsonNode savedForStore = storeId == null ? MissingNode.getInstance()
                    : account.path(STORE_KEY).path(storeId.toString()).path(country);
            return savedForStore.isEmpty() ? account.path(KEY).path(country) : savedForStore;
        } catch (IOException e) {
            return MissingNode.getInstance();
        }
    }

    static synchronized void save(Path file, Route route, ObjectNode fields, Integer storeId) throws IOException {
        if (fields.isEmpty()) return;
        Path target = file.toAbsolutePath();
        JsonNode root = JSON.readTree(target.toFile());
        if (!(root.path(VertexFranceSandbox.DEFAULT_PROFILE) instanceof ObjectNode account)) return;
        ObjectNode routes = storeId == null ? account.withObjectProperty(KEY)
                : account.withObjectProperty(STORE_KEY).withObjectProperty(storeId.toString());
        ObjectNode country = routes.withObjectProperty(route.country());
        String key = route.name();
        if (fields.equals(country.get(key)) && key.equals(latestRoute(country))) return;
        country.remove(key);
        country.set(key, fields);

        Path temporary = Files.createTempFile(target.getParent(), ".einvoicing-", ".tmp");
        try {
            JSON.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), root);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static JsonNode latest(JsonNode country) {
        return country.path(latestRoute(country));
    }

    public static String latestRoute(JsonNode country) {
        String last = "";
        for (var field : country.properties()) {
            last = field.getKey();
        }
        return last;
    }
}
