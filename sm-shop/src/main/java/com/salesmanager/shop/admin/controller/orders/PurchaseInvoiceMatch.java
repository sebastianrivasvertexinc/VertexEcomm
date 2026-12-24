package com.salesmanager.shop.admin.controller.orders;

import com.salesmanager.core.business.services.tax.InvoiceRestCall;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalType;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.w3c.dom.Element;

final class PurchaseInvoiceMatch {
    private static final String INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    private static final String AGGREGATE = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    private static final String BASIC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";
    private static final Set<String> DELIVERY_NAMES = Set.of("shipping", "freight", "delivery", "shipping charge");

    record Check(String field, String order, String invoice, boolean matched) {}
    record Match(String invoiceNumber, String currency, List<Check> checks) {
        boolean matched() { return checks.stream().allMatch(Check::matched); }
    }

    private record Line(BigDecimal quantity, BigDecimal net) {
        Line add(Line other) { return new Line(quantity.add(other.quantity), net.add(other.net)); }
    }

    static Match compare(Order order, byte[] xml) throws IOException {
        Element document = InvoiceRestCall.parse(xml);
        String number = basic(document, "ID");
        if (!INVOICE.equals(document.getNamespaceURI()) || !"Invoice".equals(document.getLocalName())
                || number.isBlank() || number.length() > 200) {
            throw new IOException("Use a UBL Invoice XML with an invoice number.");
        }
        String currency = basic(document, "DocumentCurrencyCode");
        var orderCurrency = order.getCurrency();
        String expectedCurrency = orderCurrency == null ? "" : Objects.toString(orderCurrency.getCode(), "");
        int scale = orderCurrency == null || orderCurrency.getCurrency() == null ? 2
                : Math.max(0, orderCurrency.getCurrency().getDefaultFractionDigits());
        String orderId = order.getId().toString();
        String reference = basic(aggregate(document, "OrderReference"), "ID");
        if (reference.isBlank()) reference = basic(document, "BuyerReference");

        List<Check> checks = new ArrayList<>();
        check(checks, "Order reference", orderId, reference);
        check(checks, "Currency", expectedCurrency, currency);
        partyVat(checks, document, "AccountingSupplierParty", "Supplier VAT", order.invoiceSeller().getVatNumber());
        partyVat(checks, document, "AccountingCustomerParty", "Buyer VAT",
                order.getBilling() == null ? null : order.getBilling().getVatNumber());
        BigDecimal total = order.getTotal();
        BigDecimal tax = orderAmount(order, OrderTotalType.TAX);
        BigDecimal billedTax = amounts(children(document, AGGREGATE, "TaxTotal"), "TaxAmount", currency);
        Element totals = aggregate(document, "LegalMonetaryTotal");
        amountCheck(checks, "Net total", total == null ? null : total.subtract(tax), amount(totals, "TaxExclusiveAmount", currency), scale);
        amountCheck(checks, "Tax total", tax, billedTax, scale);
        amountCheck(checks, "Amount payable", total, amount(totals, "PayableAmount", currency), scale);

        var ordered = new TreeMap<String, Line>();
        for (var product : order.getOrderProducts()) {
            if (product.getSku() == null || product.getSku().isBlank() || product.getOneTimeCharge() == null) {
                checks.add(new Check("Order line", "Missing SKU or price", "", false));
                continue;
            }
            BigDecimal quantity = BigDecimal.valueOf(product.getProductQuantity());
            ordered.merge(product.getSku().strip(), new Line(quantity, product.getOneTimeCharge().multiply(quantity)), Line::add);
        }
        var billed = new TreeMap<String, Line>();
        BigDecimal delivery = BigDecimal.ZERO;
        for (Element line : children(document, AGGREGATE, "InvoiceLine")) {
            Element item = aggregate(line, "Item");
            String sku = basic(aggregate(item, "SellersItemIdentification"), "ID");
            BigDecimal quantity = decimal(basic(line, "InvoicedQuantity"));
            BigDecimal net = amount(line, "LineExtensionAmount", currency);
            if (quantity == null || quantity.signum() <= 0 || net == null) {
                checks.add(new Check("Invoice line", sku, "Missing quantity or net amount", false));
            } else if (!ordered.containsKey(sku) && ("SHIPPING".equalsIgnoreCase(sku)
                    || (sku.isBlank() && DELIVERY_NAMES.contains(basic(item, "Name").toLowerCase(Locale.ROOT))))) {
                delivery = delivery.add(net);
            } else if (sku.isBlank()) {
                checks.add(new Check("Invoice line", "Seller SKU required", basic(item, "Name"), false));
            } else {
                billed.merge(sku, new Line(quantity, net), Line::add);
            }
        }
        BigDecimal shipping = orderAmount(order, OrderTotalType.SHIPPING);
        // Some UBL suppliers put freight in a document-level charge rather than a line.
        for (Element charge : children(document, AGGREGATE, "AllowanceCharge")) {
            if ("true".equals(basic(charge, "ChargeIndicator"))
                    && DELIVERY_NAMES.contains(basic(charge, "AllowanceChargeReason").toLowerCase(Locale.ROOT))) {
                BigDecimal value = amount(charge, "Amount", currency);
                if (value == null) checks.add(new Check("Freight charge", "Amount required", "", false));
                else delivery = delivery.add(value);
            }
        }
        if (shipping.signum() != 0 || delivery.signum() != 0) amountCheck(checks, "Delivery net", shipping, delivery, scale);
        var skus = new TreeSet<>(ordered.keySet());
        skus.addAll(billed.keySet());
        if (ordered.isEmpty()) checks.add(new Check("Items", "No comparable order lines", "", false));
        for (String sku : skus) {
            Line expected = ordered.get(sku);
            Line actual = billed.get(sku);
            boolean same = expected != null && actual != null && expected.quantity().compareTo(actual.quantity()) == 0
                    && expected.net().setScale(scale, RoundingMode.HALF_UP).compareTo(actual.net()) == 0;
            checks.add(new Check(sku + " · quantity / net", lineText(expected), lineText(actual), same));
        }
        return new Match(number, currency, List.copyOf(checks));
    }

    private static String lineText(Line line) {
        return line == null ? "" : format(line.quantity()) + " / " + format(line.net());
    }

    private static BigDecimal orderAmount(Order order, OrderTotalType type) {
        return order.getOrderTotal().stream().filter(row -> row.getOrderTotalType() == type)
                .map(OrderTotal::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static void partyVat(List<Check> checks, Element document, String name, String label, String expected) {
        if (expected == null || expected.isBlank()) return;
        Element party = aggregate(aggregate(document, name), "Party");
        String actual = basic(aggregate(party, "PartyTaxScheme"), "CompanyID");
        check(checks, label, expected.replaceAll("\\s+", "").toUpperCase(Locale.ROOT), actual.replaceAll("\\s+", "").toUpperCase(Locale.ROOT));
    }

    private static void check(List<Check> checks, String field, String expected, String actual) {
        checks.add(new Check(field, expected, actual, !expected.isBlank() && expected.equals(actual)));
    }

    private static void amountCheck(List<Check> checks, String field, BigDecimal expected, BigDecimal actual, int scale) {
        checks.add(new Check(field, format(expected), format(actual), expected != null && actual != null
                && expected.setScale(scale, RoundingMode.HALF_UP).compareTo(actual) == 0));
    }

    private static String format(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private static BigDecimal amounts(List<Element> parents, String localName, String currency) {
        BigDecimal sum = null;
        for (Element parent : parents) {
            Element value = child(parent, BASIC, localName);
            if (value == null || !currency.equals(value.getAttribute("currencyID"))) continue;
            BigDecimal number = decimal(value.getTextContent().strip());
            if (number == null) return null;
            sum = sum == null ? number : sum.add(number);
        }
        return sum;
    }

    private static BigDecimal amount(Element parent, String name, String currency) {
        Element value = child(parent, BASIC, name);
        return value == null || !currency.equals(value.getAttribute("currencyID")) ? null : decimal(value.getTextContent().strip());
    }

    private static BigDecimal decimal(String text) {
        return text.matches("-?[0-9]{1,20}(\\.[0-9]{1,10})?") ? new BigDecimal(text) : null;
    }

    private static String basic(Element parent, String name) {
        Element value = child(parent, BASIC, name);
        return value == null ? "" : value.getTextContent().strip();
    }

    private static Element aggregate(Element parent, String name) { return child(parent, AGGREGATE, name); }

    private static Element child(Element parent, String namespace, String name) {
        return children(parent, namespace, name).stream().findFirst().orElse(null);
    }

    private static List<Element> children(Element parent, String namespace, String name) {
        List<Element> children = new ArrayList<>();
        if (parent != null) {
            for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element element && namespace.equals(element.getNamespaceURI())
                        && name.equals(element.getLocalName())) children.add(element);
            }
        }
        return children;
    }
}
