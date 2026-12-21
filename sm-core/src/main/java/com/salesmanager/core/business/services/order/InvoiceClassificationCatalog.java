package com.salesmanager.core.business.services.order;

import com.salesmanager.core.model.catalog.product.InvoiceProductCode;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.business.modules.integration.shipping.impl.StorePickupShippingQuote;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class InvoiceClassificationCatalog {
    @PersistenceContext
    private EntityManager db;

    public List<InvoiceProductCode> entries() {
        return db.createQuery("select c from InvoiceProductCode c order by c.sku, c.profile",
                InvoiceProductCode.class).getResultList();
    }

    public record Edit(String sku, InvoiceClassificationRule rule, String code, String unit, Long revision) {}

    @Transactional
    public void save(List<Edit> edits) {
        var seen = new HashSet<String>();
        for (var edit : edits) {
            if (edit.sku() == null || edit.sku().isBlank() || edit.sku().length() > 128 || edit.rule() == null)
                throw new IllegalArgumentException("Choose a product and a classification scheme.");
            String id = edit.rule().name() + ":" + edit.sku();
            if (!seen.add(id)) throw new IllegalArgumentException("Duplicate mapping for " + id);
            var current = db.find(InvoiceProductCode.class, id);
            if (!java.util.Objects.equals(edit.revision(), current == null ? null : current.getRevision()))
                throw new IllegalArgumentException("Mapping changed for " + id + ". Reload before saving.");
            if (edit.code().isBlank() && edit.unit().isBlank()) {
                if (current != null) db.remove(current);
                continue;
            }
            var value = edit.rule().validate(edit.code(), edit.unit());
            if (current == null)
                db.persist(new InvoiceProductCode(edit.sku(), edit.rule().name(), value.code(), value.unit()));
            else current.change(value.code(), value.unit());
        }
    }

    public InvoiceLineCodes resolve(MerchantStore storefront, MerchantStore seller, String billingCountry,
                                    InvoiceBuyerType buyer, TaxConfiguration settings, Collection<String> skus,
                                    OrderTotalSummary summary, String shippingModule) {
        if (seller == null || seller.getCountry() == null || billingCountry == null || !billingCountry.equals(seller.getCountry().getIsoCode()))
            return null;
        var rule = InvoiceClassificationRule.forRoute(billingCountry, buyer);
        if (rule == null) return null;
        var options = CheckoutInvoiceOptions.forSeller(billingCountry, settings);
        if (!(buyer == InvoiceBuyerType.PUBLIC_AUTHORITY ? options.government() : options.business())) return null;
        if (skus == null || skus.isEmpty() || skus.stream().anyMatch(sku -> sku == null || sku.isBlank())) {
            throw new IllegalArgumentException("An invoice product is missing its SKU. Review the cart before submitting.");
        }
        var keys = new HashSet<>(skus);
        if (rule != InvoiceClassificationRule.AE && !StorePickupShippingQuote.MODULE_CODE.equals(shippingModule)
                && summary != null && summary.getTotals() != null
                && summary.getTotals().stream().anyMatch(t -> "order.total.shipping".equals(t.getOrderTotalCode())
                && (summary.getGrossShipping() == null ? t.getValue() : summary.getGrossShipping()).signum() != 0)) {
            keys.add("SHIPPING");
        }
        boolean hq = MerchantStore.DEFAULT_STORE.equals(storefront.getCode());
        var approved = hq ? approved(rule, keys) : Map.<String, InvoiceClassificationRule.Value>of();
        return InvoiceLineCodes.resolve(rule, settings, keys, approved, hq);
    }

    Map<String, InvoiceClassificationRule.Value> approved(InvoiceClassificationRule rule, Collection<String> keys) {
        var saved = new HashMap<String, InvoiceClassificationRule.Value>();
        if (!keys.isEmpty()) {
            var rows = db.createQuery("select c from InvoiceProductCode c where c.profile = :profile and c.sku in :skus",
                    InvoiceProductCode.class).setParameter("profile", rule.name()).setParameter("skus", keys).getResultList();
            for (var row : rows) saved.put(row.getSku(), rule.validate(row.getCode(), row.getUnit()));
        }
        return saved;
    }
}
