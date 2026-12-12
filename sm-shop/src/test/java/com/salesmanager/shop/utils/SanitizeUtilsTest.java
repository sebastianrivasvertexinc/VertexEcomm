package com.salesmanager.shop.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SanitizeUtilsTest {

    @Test
    void defaultPolicyKeepsFormattingAndRemovesImages() {
        String cleaned = SanitizeUtils.getSafeString("<b>Store pickup</b><img src=\"/static/pickup.png\" />");

        assertTrue(cleaned.contains("<b>Store pickup</b>"));
        assertFalse(cleaned.contains("<img"));
    }

    @Test
    void adminPolicyKeepsImagesAndRemovesUnsupportedAttributes() {
        String cleaned = SanitizeUtils.getSafeAdminContent(
                "<img src=\"/static/pickup.png\" alt=\"Store pickup\" data-example=\"pickup\" />");

        assertTrue(cleaned.contains("<img"));
        assertTrue(cleaned.contains("src=\"/static/pickup.png\""));
        assertTrue(cleaned.contains("alt=\"Store pickup\""));
        assertFalse(cleaned.contains("data-example"));
    }
}
