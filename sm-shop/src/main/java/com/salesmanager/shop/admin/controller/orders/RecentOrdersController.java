package com.salesmanager.shop.admin.controller.orders;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.shop.constants.Constants;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RecentOrdersController {
    @PersistenceContext
    private EntityManager db;

    public record Row(Long id, String customer, @JsonFormat(pattern = "yyyy-MM-dd") Date date,
                      BigDecimal total, String currency, OrderStatus status, String paymentModule) {}

    @PostMapping("/admin/orders/recent.html")
    @PreAuthorize("hasRole('ORDER') and hasAnyRole('ADMIN', 'SUPERADMIN', 'ADMIN_ORDER')")
    @Transactional(readOnly = true)
    public List<Row> recent(@RequestAttribute(Constants.ADMIN_STORE) MerchantStore store,
                            @RequestParam(defaultValue = "") String search,
                            @RequestParam(defaultValue = "") String payment,
                            @RequestParam(required = false) OrderStatus status) {
        // Only fetch the summary fields. DEFAULT owns the order even when another store issues its invoice.
        return db.createQuery("""
                select o.id, trim(concat(coalesce(o.billing.firstName, ''), ' ', coalesce(o.billing.lastName, ''))),
                       o.datePurchased, o.total, c.code, o.status, o.paymentModuleCode
                from Order o left join o.currency c
                where o.merchant.id = :store
                  and (:search = '' or str(o.id) = :search
                       or locate(lower(:search), lower(concat(coalesce(o.billing.firstName, ''), ' ',
                                                              coalesce(o.billing.lastName, '')))) > 0)
                  and (:payment = '' or locate(lower(:payment), lower(o.paymentModuleCode)) > 0)
                  and (:status is null or o.status = :status)
                order by o.id desc
                """, Row.class)
                .setParameter("store", store.getId())
                .setParameter("search", search.strip().replaceFirst("^#(?=\\d+$)", ""))
                .setParameter("payment", payment.strip())
                .setParameter("status", status)
                .setMaxResults(10)
                .getResultList();
    }
}
