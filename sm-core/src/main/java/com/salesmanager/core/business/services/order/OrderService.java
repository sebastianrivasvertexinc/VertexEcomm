package com.salesmanager.core.business.services.order;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.common.generic.SalesManagerEntityService;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.MessageStatus;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.GermanSample;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.BelgianSample;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox.SlovakSample;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.vertex.LineItem;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderCriteria;
import com.salesmanager.core.model.order.OrderList;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.payments.Transaction;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;



public interface OrderService extends SalesManagerEntityService<Long, Order> {

    void addOrderStatusHistory(Order order, OrderStatusHistory history)
                    throws ServiceException;

    /**
     * Can be used to calculates the final prices of all items contained in checkout page
     * @param orderSummary
     * @param customer
     * @param store
     * @param language
     * @return
     * @throws ServiceException
     */
    OrderTotalSummary caculateOrderTotal(OrderSummary orderSummary,
                                         Customer customer, MerchantStore store, Language language)
                                                         throws ServiceException;

    /**
     * Can be used to calculates the final prices of all items contained in a ShoppingCart
     * @param orderSummary
     * @param store
     * @param language
     * @return
     * @throws ServiceException
     */
    OrderTotalSummary caculateOrderTotal(OrderSummary orderSummary,
                                         MerchantStore store, Language language) throws ServiceException;


    /**
     * Can be used to calculates the final prices of all items contained in checkout page
     * @param shoppingCart
     * @param customer
     * @param store
     * @param language
     * @return  @return {@link OrderTotalSummary}
     * @throws ServiceException
     */
    OrderTotalSummary calculateShoppingCartTotal(final ShoppingCart shoppingCart,final Customer customer, final MerchantStore store, final Language language) throws ServiceException;

    /**
     * Can be used to calculates the final prices of all items contained in a ShoppingCart
     * @param shoppingCart
     * @param store
     * @param language
     * @return {@link OrderTotalSummary}
     * @throws ServiceException
     */
    OrderTotalSummary calculateShoppingCartTotal(final ShoppingCart shoppingCart,final MerchantStore store, final Language language) throws ServiceException;

    byte[] renderCountryProfileExample(MerchantStore store, com.salesmanager.core.model.tax.TaxConfiguration settings,
            com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route route);

    byte[] renderEstoniaVrblExample(MerchantStore store, com.salesmanager.core.model.tax.TaxConfiguration settings);

    ByteArrayOutputStream generateInvoice(MerchantStore store, Order order,
                                          Language language) throws ServiceException;

    Order getOrder(Long id, MerchantStore store);

    boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, UUID messageId);

    boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, UUID messageId, String restCall);
    boolean linkFranceSandboxInvoice(Long orderId, MerchantStore store, SandboxInvoiceReference reference, String restCall);

    void recordFranceSandboxStatus(Long orderId, MerchantStore store, UUID messageId, MessageStatus status);

    boolean linkGermanSandboxInvoice(Long orderId, MerchantStore store, GermanSample sample);

    boolean linkBelgianSandboxInvoice(Long orderId, MerchantStore store, BelgianSample sample);

    boolean linkSlovakSandboxInvoice(Long orderId, MerchantStore store, SlovakSample sample);

    void recordSandboxStatus(Long orderId, MerchantStore store, SandboxInvoiceReference reference, MessageStatus status);

    List<OrderStatusHistory> getSandboxStatusHistory(Long orderId, MerchantStore store);

    Order findLatestCheckoutInvoice(MerchantStore store);

    
    /**
     * For finding orders. Mainly used in the administration tool
     * @param store
     * @param criteria
     * @return
     */
    OrderList listByStore(MerchantStore store, OrderCriteria criteria);


    /**
	 * get all orders. Mainly used in the administration tool
	 * @param criteria
	 * @return
	 */
	OrderList getOrders(OrderCriteria criteria, MerchantStore store);

    void saveOrUpdate(Order order) throws ServiceException;

	Order processOrder(Order order, Customer customer,
			List<ShoppingCartItem> items, OrderTotalSummary summary,
			Payment payment, MerchantStore store) throws ServiceException;

	Order processOrder(Order order, Customer customer,
			List<ShoppingCartItem> items, OrderTotalSummary summary,
			Payment payment, Transaction transaction, MerchantStore store)
			throws ServiceException;



	
	/**
	 * Determines if an Order has download files
	 * @param order
	 * @return
	 * @throws ServiceException
	 */
	boolean hasDownloadFiles(Order order) throws ServiceException;
	
	/**
	 * List all orders that have been pre-authorized but not captured
	 * @param store
	 * @param startDate
	 * @param endDate
	 * @return
	 * @throws ServiceException
	 */
	List<Order> getCapturableOrders(MerchantStore store, Date startDate, Date endDate) throws ServiceException;




	String createInvoice(Order order, Customer customer,  ArrayList<LineItem>  items, MerchantStore store);
}
