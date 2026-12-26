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
import java.util.UUID;

public final class SuccessfulSandboxFields {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String KEY = "SUCCESSFUL_TEST_FIELDS";
    private static final String STORE_KEY = "SUCCESSFUL_TEST_FIELDS_BY_STORE";
    private static final String PENDING = "PENDING_TEST_FIELDS";

    private SuccessfulSandboxFields() { }

    static Path profilePath() {
        Path local = Path.of("eInvoicing.cfg");
        return Files.notExists(local) ? Path.of("sm-shop", "eInvoicing.cfg") : local;
    }

    public static JsonNode read(String country) {
        return read(country, null);
    }

    public static JsonNode read(String country, Integer storeId) {
        return read(country, storeId, SandboxProfiles.forStore(country, null));
    }

    public static JsonNode read(String country, Integer storeId, SandboxProfiles profiles) {
        if (profiles.salesSeller() == profiles.salesBuyer()) return MissingNode.getInstance();
        try {
            JsonNode account = JSON.readTree(profilePath().toFile()).path(profiles.account());
            JsonNode savedForStore = storeId == null ? MissingNode.getInstance()
                    : account.path(STORE_KEY).path(storeId.toString()).path(country);
            var defaults = account.path(KEY).path(country);
            if (savedForStore.isEmpty()) return defaults;
            var routes = JSON.createObjectNode();
            defaults.properties().forEach(entry -> {
                if (!savedForStore.has(entry.getKey())) routes.set(entry.getKey(), entry.getValue());
            });
            return routes.setAll((ObjectNode) savedForStore);
        } catch (IOException e) {
            return MissingNode.getInstance();
        }
    }

    // An HTTP receipt only identifies the request. Keep it separate until Vertex confirms delivery.
    static synchronized void stage(Path file, UUID id, Route route, ObjectNode fields, Integer storeId) throws IOException {
        stage(file, id, route, fields, storeId, VertexFranceSandbox.DEFAULT_PROFILE);
    }

    static synchronized void stage(Path file, UUID id, Route route, ObjectNode fields, Integer storeId, String profile) throws IOException {
        if (fields.isEmpty()) return;
        Path target = file.toAbsolutePath();
        JsonNode root = JSON.readTree(target.toFile());
        if (!(root.path(profile) instanceof ObjectNode account)) return;
        var pending = account.withObjectProperty(PENDING);
        // Bound abandoned requests when the browser closes before its first status poll.
        while (pending.size() >= 256) pending.remove(pending.properties().iterator().next().getKey());
        var entry = pending.putObject(id.toString()).put("route", route.name());
        if (storeId != null) entry.put("storeId", storeId);
        entry.set("fields", fields);
        write(target, root);
    }

    static synchronized void finish(Path file, SandboxInvoiceReference reference,
                                   VertexFranceSandbox.MessageStatus status) throws IOException {
        if (!status.terminal()) return;
        Path target = file.toAbsolutePath();
        JsonNode root = JSON.readTree(target.toFile());
        if (!(root.path(reference.profileName()) instanceof ObjectNode account)
                || !(account.path(PENDING) instanceof ObjectNode pending)) return;
        String id = reference.messageId().toString();
        var entry = pending.path(id);
        var route = reference.route();
        if (!route.name().equals(entry.path("route").asText())) return;
        if (status == VertexFranceSandbox.MessageStatus.TRANSMITTED) {
            ObjectNode routes = entry.has("storeId") ? account.withObjectProperty(STORE_KEY)
                    .withObjectProperty(entry.path("storeId").asText()) : account.withObjectProperty(KEY);
            var country = routes.withObjectProperty(route.country());
            var fields = (ObjectNode) entry.required("fields");
            var previous = country.path(route.name());
            previous.path("Classifications").properties().forEach(item ->
                    fields.withObjectProperty("Classifications").putIfAbsent(item.getKey(), item.getValue()));
            for (String key : java.util.List.of("BuyerReference", "BuyerTaxId", "PayeeIban")) {
                if (previous.hasNonNull(key)) fields.putIfAbsent(key, previous.get(key));
            }
            country.remove(route.name());
            country.set(route.name(), fields);
        }
        pending.remove(id);
        if (pending.isEmpty()) account.remove(PENDING);
        write(target, root);
    }

    private static void write(Path target, JsonNode root) throws IOException {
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
