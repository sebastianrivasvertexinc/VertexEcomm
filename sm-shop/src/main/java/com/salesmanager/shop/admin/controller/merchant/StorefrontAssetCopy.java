package com.salesmanager.shop.admin.controller.merchant;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.UriUtils;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.model.content.FileContentType;
import com.salesmanager.core.model.content.InputContentFile;

final class StorefrontAssetCopy {

    private static final Logger LOGGER = LoggerFactory.getLogger(StorefrontAssetCopy.class);
    private static final Pattern EXTENSION = Pattern.compile("\\.([A-Za-z0-9]{1,12})$");

    private final ContentService content;
    private final String source;
    private final String target;
    private final String contextPath;
    private final Pattern assetPath;
    private final Pattern storeParameter;
    private final Map<Asset, Optional<String>> copied = new HashMap<>();

    StorefrontAssetCopy(ContentService content, String source, String target, String contextPath) {
        this.content = content;
        this.source = source;
        this.target = target;
        this.contextPath = contextPath;
        String possibleContext = contextPath.isEmpty() ? "" : "(?:" + Pattern.quote(contextPath) + ")?";
        String host = "(?:(?:https?:)?//[^/\\s\"'<>]+)?";
        this.assetPath = Pattern.compile(host + possibleContext + "/static/files/" + Pattern.quote(source)
                + "/(?:(IMAGE|CONTENT|LOGO|PROPERTY)/)?([^\\s\"'<>(),;?#/]+\\.[A-Za-z0-9]{1,12})",
                Pattern.CASE_INSENSITIVE);
        this.storeParameter = Pattern.compile("([?&](?:amp;)?store=)" + Pattern.quote(source) + "(?=$|[&#\"'\\s<>])");
    }

    String rewrite(String markup) throws ServiceException {
        if (markup == null) {
            return null;
        }
        Matcher assets = assetPath.matcher(markup);
        StringBuilder localized = new StringBuilder();
        while (assets.find()) {
            String folder = assets.group(1);
            FileContentType type = folder == null ? FileContentType.STATIC_FILE
                    : "CONTENT".equalsIgnoreCase(folder) ? FileContentType.IMAGE
                    : FileContentType.valueOf(folder.toUpperCase(Locale.ROOT));
            String filename;
            try {
                filename = UriUtils.decode(assets.group(2), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException invalidEncoding) {
                assets.appendReplacement(localized, Matcher.quoteReplacement(assets.group()));
                continue;
            }
            String localName = copy(type, filename);
            String replacement = localName == null ? assets.group()
                    : contextPath + "/static/files/" + UriUtils.encodePathSegment(target, StandardCharsets.UTF_8) + "/"
                    + (folder == null ? "" : type.name() + "/") + localName;
            assets.appendReplacement(localized, Matcher.quoteReplacement(replacement));
        }
        assets.appendTail(localized);
        return storeParameter.matcher(localized).replaceAll(match ->
                Matcher.quoteReplacement(match.group(1) + UriUtils.encodeQueryParam(target, StandardCharsets.UTF_8)));
    }

    String copy(FileContentType type, String filename) throws ServiceException {
        if (filename == null || filename.isBlank()) {
            return null;
        }
        Asset asset = new Asset(type, filename);
        Optional<String> existing = copied.get(asset);
        if (existing != null) {
            return existing.orElse(null);
        }
        Matcher extension = EXTENSION.matcher(filename);
        if (filename.contains("/") || filename.contains("\\") || filename.indexOf('\0') >= 0 || !extension.find()) {
            copied.put(asset, Optional.empty());
            return null;
        }
        var original = content.getContentFile(source, type, filename);
        if (original == null || original.getFile() == null || original.getFile().size() == 0) {
            copied.put(asset, Optional.empty());
            return null;
        }

        byte[] bytes = original.getFile().toByteArray();
        String localName = "hq-" + fingerprint(bytes) + "." + extension.group(1).toLowerCase(Locale.ROOT);
        var destination = content.getContentFile(target, type, localName);
        if (destination == null || destination.getFile() == null || destination.getFile().size() == 0) {
            InputContentFile file = new InputContentFile();
            file.setFileName(localName);
            file.setFileContentType(type);
            file.setMimeType(original.getMimeType());
            file.setFile(new ByteArrayInputStream(bytes));
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try {
                            content.removeFile(target, type, localName);
                        } catch (ServiceException | RuntimeException failure) {
                            LOGGER.warn("Could not remove storefront import asset {} for {}", localName, target, failure);
                        }
                    }
                }
            });
            if (type == FileContentType.LOGO) {
                content.addLogo(target, file);
            } else {
                content.addContentFile(target, file);
            }
        }
        copied.put(asset, Optional.of(localName));
        return localName;
    }

    int missingCount() {
        return (int) copied.values().stream().filter(Optional::isEmpty).count();
    }

    private String fingerprint(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes), 0, 16);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private record Asset(FileContentType type, String name) {}
}
