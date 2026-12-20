package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceProductExamplesTest {
    @Test
    void everyPackagedExampleResolvesAndSurvivesTheOrderSnapshot() {
        var config = new TaxConfiguration();
        config.setCroatiaCheckoutSandbox(true);
        config.setMexicoCheckoutSandbox(true);
        config.setPeppolCheckoutSandbox(true);
        var products = InvoiceProductExamples.all();
        assertEquals(22, products.size());
        assertEquals(196, products.values().stream().mapToInt(p -> p.codes().size()).sum());
        products.forEach((sku, product) -> {
            assertFalse(product.review().isBlank());
            assertEquals("100032213".equals(sku) ? 7 : 9, product.codes().size());
            if (!product.gtin().isEmpty()) assertSame(product, InvoiceProductExamples.byGtin(product.gtin()));
            product.codes().forEach((id, value) -> {
                var rule = InvoiceClassificationRule.valueOf(id);
                var codes = InvoiceLineCodes.resolve(rule, config, List.of(sku), Map.of(), true);
                assertEquals(value, InvoiceLineCodes.read(codes.snapshot(), rule).line(sku));
            });
        });
        assertNull(InvoiceProductExamples.value("100032213", InvoiceClassificationRule.AE));
        assertNull(InvoiceProductExamples.value("100032213", InvoiceClassificationRule.RO_CN));
        assertEquals("XBX", InvoiceProductExamples.value("TESTDJR03", InvoiceClassificationRule.MX).unit());
        assertEquals("42231811", InvoiceProductExamples.value("DS001", InvoiceClassificationRule.DK).code());
        assertEquals("51191900", InvoiceProductExamples.value("DS001", InvoiceClassificationRule.MX).code());
    }

    @Test
    void examplesRequireTheMatchingCheckoutProfileAndYieldToSavedValues() {
        var config = new TaxConfiguration();
        config.setPeppolCheckoutPreview(true);
        var sku = List.of("DFCB");
        var rule = InvoiceClassificationRule.MX;
        assertThrows(IllegalArgumentException.class, () -> InvoiceLineCodes.resolve(rule, config, sku, Map.of(), true));
        config.setMexicoCheckoutPreview(true);
        assertThrows(IllegalArgumentException.class, () -> InvoiceLineCodes.resolve(rule, config, sku, Map.of(), false));
        config.setMexicoCheckoutSat("DFCB=50161813,XBX");
        assertEquals("XBX", InvoiceLineCodes.resolve(rule, config, sku, Map.of(), true).line("DFCB").unit());
        var saved = rule.validate("50161813", "H87");
        assertEquals(saved, InvoiceLineCodes.resolve(rule, config, sku, Map.of("DFCB", saved), true).line("DFCB"));
    }

    @Test
    void gtinMatchingPreservesLeadingZeroesAndRejectsPartNumbersAndBadCheckDigits() {
        var cola = InvoiceProductExamples.all().get("CB100");
        assertSame(cola, InvoiceProductExamples.byGtin("49000028904"));
        assertSame(cola, InvoiceProductExamples.byGtin("00049000028904"));
        assertNull(InvoiceProductExamples.byGtin("049000028905"));
        assertNull(InvoiceProductExamples.byGtin("4515600"));
    }
}
