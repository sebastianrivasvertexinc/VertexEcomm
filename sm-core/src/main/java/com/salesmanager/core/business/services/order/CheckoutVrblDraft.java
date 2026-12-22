package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.order.Order;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class CheckoutVrblDraft {
    private CheckoutVrblDraft() { }

    static void save(Order order, byte[] xml) throws IOException {
        Path file = file(order);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "vrbl-", ".tmp");
        try {
            Files.write(temporary, xml);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static Path find(Order order) {
        if (order.getId() == null || order.getMerchant() == null || order.getMerchant().getId() == null) return null;
        Path file = file(order);
        if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return file;
        var billing = order.getBilling();
        if (billing == null || billing.getCountry() == null || billing.getCountry().getIsoCode() == null) return null;
        String country = billing.getCountry().getIsoCode();
        Path directory = switch (country) {
            case "FR" -> billing.getBuyerType() == com.salesmanager.core.model.common.InvoiceBuyerType.PUBLIC_AUTHORITY
                    ? PeppolCheckoutInvoice.previewDirectory(PeppolCheckoutInvoice.Country.FR) : Path.of("france-b2b-preview");
            case "DE" -> Path.of("germany-invoice-preview");
            case "BE" -> Path.of("belgium-invoice-preview");
            case "SK" -> SlovakiaInvoice.PREVIEW_DIRECTORY;
            default -> {
                var peppolCountry = PeppolCheckoutInvoice.Country.forCode(country);
                yield peppolCountry == null ? null : PeppolCheckoutInvoice.previewDirectory(peppolCountry);
            }
        };
        if (directory == null) return null;
        Path existing = directory.resolve("eInvXMLfile_" + country + "-" + order.invoiceSeller().getCode()
                + "-" + order.getId() + "_" + country + ".xml").normalize();
        return directory.equals(existing.getParent()) && Files.isRegularFile(existing, LinkOption.NOFOLLOW_LINKS) ? existing : null;
    }

    private static Path file(Order order) {
        return Path.of("checkout-vrbl", order.getMerchant().getId().toString(), order.getId() + ".xml");
    }
}
