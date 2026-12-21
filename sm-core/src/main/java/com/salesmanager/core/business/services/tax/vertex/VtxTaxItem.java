package com.salesmanager.core.business.services.tax.vertex;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Pattern;

public class VtxTaxItem {
    private static final Pattern BEVERAGE_TAX = Pattern.compile(
            "(?i)\\b(?:sugar|beverage|sweetened drink)\\s+tax$");
    private static final Pattern RETAIL_DELIVERY_FEE = Pattern.compile(
            "(?:(?:colorado|co|minnesota|mn|general|community access|clean fleet|clean transit|bridge and tunnel|air pollution mitigation) )?retail delivery fees?");
    private static final Pattern MINNESOTA_DELIVERY_FEE = Pattern.compile(
            "(?:(?:minnesota|mn) )?road improvement and food delivery fees?");

    public enum RetailDeliveryFee {
        RETAIL("order.total.retailDeliveryFee"),
        MINNESOTA("order.total.roadImprovementAndFoodDeliveryFee");

        private final String orderTotalCode;

        RetailDeliveryFee(String orderTotalCode) {
            this.orderTotalCode = orderTotalCode;
        }

        public String orderTotalCode() {
            return orderTotalCode;
        }
    }

    public double calculatedTax;
    public CalculationRuleId calculationRuleId;

    public double getEffectiveRate() {
        return effectiveRate;
    }
    public double getNominalRate() {
        return nominalRate;
    }

    public double getTaxAmount() {
        return calculatedTax;
    }

    public String checkoutLabel() {
        String name = imposition.value == null ? "" : imposition.value.strip();
        String location = jurisdiction == null ? ""
                : " in the " + jurisdiction.jurisdictionType + " of " + jurisdiction.value;
        // For per-unit charges Vertex's nominal rate can be the fee divided by the item price.
        boolean perUnit = "QUANTITY".equalsIgnoreCase(taxStructure);
        if ((perUnit || taxStructure == null || taxStructure.isBlank()) && BEVERAGE_TAX.matcher(name).find()) {
            return name.substring(0, name.length() - "Tax".length()) + "Fee" + location;
        }
        if (perUnit) return name + location;
        return name + location + " (" + BigDecimal.valueOf(nominalRate).multiply(BigDecimal.valueOf(100)) + "%)";
    }

    public RetailDeliveryFee chargedRetailDeliveryFee() {
        if (impositionType != null && impositionType.informationOnly) {
            return null;
        }
        boolean minnesota = jurisdiction != null && ("Minnesota".equalsIgnoreCase(jurisdiction.value)
                || "MN".equalsIgnoreCase(jurisdiction.value));
        boolean retailDeliveryFee = false;
        for (String label : new String[]{imposition == null ? null : imposition.value,
                impositionType == null ? null : impositionType.value, summaryInvoiceText}) {
            if (label == null) continue;
            String name = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z]+", " ").strip();
            if (MINNESOTA_DELIVERY_FEE.matcher(name).matches()) {
                return RetailDeliveryFee.MINNESOTA;
            }
            if (RETAIL_DELIVERY_FEE.matcher(name).matches()) {
                retailDeliveryFee = true;
                minnesota |= name.startsWith("minnesota ") || name.startsWith("mn ");
            }
        }
        if (!retailDeliveryFee) return null;
        return minnesota ? RetailDeliveryFee.MINNESOTA : RetailDeliveryFee.RETAIL;
    }

    public void setEffectiveRate(double effectiveRate) {
        this.effectiveRate = effectiveRate;
    }

    public double effectiveRate;
    public double exempt;
    public Imposition imposition;
    public ImpositionType impositionType;
    public InclusionRuleId inclusionRuleId;
    public boolean isService;
    public String rateClassification;
    public Jurisdiction jurisdiction;
    public boolean maxTaxIndicator;
    public double nominalRate;
    public double nonTaxable;
    public boolean notRegisteredIndicator;
    public String situs;
    public String taxCollectedFromParty;
    public String taxResult;
    public String taxStructure;
    public String taxType;
    public String summaryInvoiceText;
    public double taxable;
}
