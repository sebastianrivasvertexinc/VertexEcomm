package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class InvoiceLineCodesTest {
    @ParameterizedTest
    @CsvSource({
        "HR,BUSINESS,VRBL:HR:KPD,47.25.20,C62", "MX,BUSINESS,VRBL:MX:ProductService,50202306,H87",
        "MY,BUSINESS,VRBL:MY:CLASS,022,C62", "MY,PUBLIC_AUTHORITY,VRBL:MY:CLASS,022,C62",
        "AE,BUSINESS,HS,220210,C62", "AE,PUBLIC_AUTHORITY,HS,220210,C62",
        "RO,PUBLIC_AUTHORITY,STI,15982000-5,C62", "PT,PUBLIC_AUTHORITY,STI,15982000-5,C62",
        "GR,PUBLIC_AUTHORITY,STI,15982000-5,C62"
    })
    void cb100PhysicalOriginExamples(String country, InvoiceBuyerType buyer, String scheme, String code, String unit) {
        var rule = InvoiceClassificationRule.forRoute(country, buyer);
        var config = new TaxConfiguration();
        config.setCroatiaCheckoutSandbox("HR".equals(country));
        config.setMexicoCheckoutSandbox("MX".equals(country));
        config.setPeppolCheckoutSandbox(!"HR".equals(country) && !"MX".equals(country));
        var resolved = InvoiceLineCodes.resolve(rule, config, List.of("CB100"), Map.of(), true);
        var restored = InvoiceLineCodes.read(resolved.snapshot(), rule);
        assertEquals(scheme, restored.rule().listId);
        assertEquals(code, restored.line("CB100").code());
        assertEquals(unit, restored.line("CB100").unit());
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceLineCodes.resolve(rule, config, List.of("CB100", "OTHER"), Map.of(), true));
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceLineCodes.resolve(rule, config, List.of("CB100"), Map.of(), false));
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceLineCodes.resolve(rule, new TaxConfiguration(), List.of("CB100"), Map.of(), true));
    }

    @Test
    void shippingIsIndependentAndAnEarlierOrderKeepsItsOriginalOverride() {
        var config = new TaxConfiguration();
        config.setMexicoCheckoutPreview(true);
        config.setMexicoCheckoutSat("CB100=99999999,H87\nSHIPPING=78102200,E48");
        var rule = InvoiceClassificationRule.MX;
        var values = InvoiceLineCodes.resolve(rule, config, List.of("CB100", "SHIPPING"),
                Map.of("CB100", rule.validate("50202306", "H87")), true);
        var snapshot = values.snapshot();
        config.setMexicoCheckoutSat("");
        assertEquals("50202306", InvoiceLineCodes.read(snapshot, rule).line("CB100").code());
        assertEquals("E48", InvoiceLineCodes.read(snapshot, rule).line("SHIPPING").unit());
        assertThrows(IllegalArgumentException.class, () -> InvoiceLineCodes.read(snapshot, InvoiceClassificationRule.MY));
        assertThrows(IllegalArgumentException.class,
                () -> InvoiceLineCodes.resolve(rule, config, List.of("CB100", "SHIPPING"), Map.of(), true));
    }

    @Test
    void governmentCodesNeverLeakToBusinessOrUnrelatedRoutes() {
        assertNull(InvoiceClassificationRule.forRoute("PT", InvoiceBuyerType.BUSINESS));
        assertNull(InvoiceClassificationRule.forRoute("GR", InvoiceBuyerType.BUSINESS));
        assertNull(InvoiceClassificationRule.forRoute("MY", null));
        assertNull(InvoiceClassificationRule.forRoute("FR", InvoiceBuyerType.BUSINESS));
        var business = InvoiceClassificationRule.forRoute("RO", InvoiceBuyerType.BUSINESS);
        assertEquals(InvoiceClassificationRule.RO_CN, business);
        assertNull(InvoiceLineCodes.resolve(business, new TaxConfiguration(), List.of("CB100"), Map.of(), true).line("CB100"));
    }
}
