package com.salesmanager.core.business.configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.salesmanager.core.business.modules.integration.shipping.impl.DecisionResponse;
import com.salesmanager.core.business.modules.integration.shipping.impl.ShippingInputParameters;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kie.api.runtime.KieSession;
import org.kie.internal.io.ResourceFactory;

class ShippingDecisionRulesTest {

    @Test
    void compilesBundledShippingDecisionTable() {
        String drl = new DroolsBeanFactory()
                .getDrlFromExcel("/rules/manufacturer-shipping-ordertotal-rules.xls");

        assertTrue(drl.contains("rule "));
        assertTrue(drl.contains("then"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PriceByDistance.drl", "PromoCoupon.drl"})
    void compilesTheOtherCheckoutRules(String rulesFile) {
        KieSession session = new DroolsBeanFactory().getKieSession(ResourceFactory.newClassPathResource(
                "com/salesmanager/drools/rules/" + rulesFile));
        try {
            assertTrue(session.getKieBase().getKiePackages().stream().anyMatch(pkg -> !pkg.getRules().isEmpty()));
        } finally {
            session.dispose();
        }
    }

    @Test
    void selectsCanadaPostForASmallCanadianShipment() {
        KieSession session = new DroolsBeanFactory().getKieSession(ResourceFactory.newClassPathResource(
                "com/salesmanager/drools/rules/ShippingDecision.drl"));
        try {
            ShippingInputParameters shipment = new ShippingInputParameters();
            shipment.setCountry("CA");
            shipment.setWeight(1);
            shipment.setSize(1);
            DecisionResponse decision = new DecisionResponse();
            session.setGlobal("decision", decision);
            session.insert(shipment);
            session.fireAllRules();

            assertEquals("canadapost", decision.getModuleName());
        } finally {
            session.dispose();
        }
    }
}
