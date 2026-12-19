package com.salesmanager.core.business.repositories.order;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long>, OrderRepositoryCustom {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = ?1 and o.merchant.id = ?2")
    Order lockByIdAndStore(Long orderId, Integer merchantId);

    @Query("""
            select h from OrderStatusHistory h
            where h.order.id = ?1 and h.order.merchant.id = ?2
              and h.einvoiceEvent is not null and h.einvoiceEvent <> 'LINKED'
            order by h.id desc
            """)
    List<OrderStatusHistory> findSandboxStatusHistory(Long orderId, Integer merchantId);

    @Query("""
            select o from Order o
            where coalesce(o.invoiceMerchant.id, o.merchant.id) = ?1
              and (o.channel is null or o.channel = com.salesmanager.core.model.order.OrderChannel.ONLINE)
              and (lower(trim(o.eInvoiceId)) not in ('', 'null', 'n/a')
                  or o.eInvoiceRestCall is not null
                  or exists (select h.id from OrderStatusHistory h where h.order = o
                             and h.einvoiceEvent in ('DRAFT_SAVED', 'SUBMISSION_FAILED')))
              and not exists (select h.id from OrderStatusHistory h where h.order = o and h.einvoiceEvent = 'LINKED')
            order by o.id desc
            """)
    List<Order> findCheckoutInvoices(Integer merchantId, Pageable pageable);

    @Query("select o from Order o join fetch o.merchant om "
    		+ "join fetch o.orderProducts op "
    		+ "left join fetch o.delivery od left join fetch od.country left join fetch od.zone "
    		+ "left join fetch o.billing ob left join fetch ob.country left join fetch ob.zone "
    		+ "left join fetch o.orderAttributes oa "
    		+ "join fetch o.orderTotal ot left "
    		+ "join fetch o.orderHistory oh left "
    		+ "join fetch op.downloads opd left "
    		+ "join fetch op.orderAttributes opa "
    		+ "left join fetch op.prices opp where o.id = ?1 and om.id = ?2")
	Order findOne(Long id, Integer merchantId);
    
}
