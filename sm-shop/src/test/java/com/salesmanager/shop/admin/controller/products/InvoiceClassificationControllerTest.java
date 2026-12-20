package com.salesmanager.shop.admin.controller.products;

import com.salesmanager.core.model.catalog.product.InvoiceProductCode;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceClassificationControllerTest {
    @Test
    void peersOnlySupplyConsistentMappingsAndDoNotOverrideContradictoryProductEvidence() {
        var product = new Product();
        var description = new ProductDescription();
        description.setName("Cola");
        description.setMetatagDescription("Soft drinks");
        product.getDescriptions().add(description);
        var local = InvoiceClassificationController.suggest(product);
        assertEquals("022", local.codes().get("MY").code());
        var result = InvoiceClassificationController.withCategoryMatches(local, Set.of("A", "B"), List.of(
                new InvoiceProductCode("A", "MY", "003", "C62"),
                new InvoiceProductCode("A", "DK", "50202306", "C62"),
                new InvoiceProductCode("B", "DK", "50202306", "C62"),
                new InvoiceProductCode("OTHER", "DK", "99999999", "C62"),
                new InvoiceProductCode("A", "RO_CN", "11111111", "C62"),
                new InvoiceProductCode("B", "RO_CN", "22222222", "C62")));
        assertFalse(result.codes().containsKey("MY"));
        assertFalse(result.codes().containsKey("RO_CN"));
        assertEquals("50202306", result.codes().get("DK").code());
        assertEquals("50202306", result.codes().get("MX").code());
    }
}
