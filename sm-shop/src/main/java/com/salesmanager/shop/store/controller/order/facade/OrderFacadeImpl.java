package com.salesmanager.shop.store.controller.order.facade;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.inject.Inject;

import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.order.CheckoutInvoiceOptions;
import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.order.GreeceInvoice;
import com.salesmanager.core.business.services.order.PortugalInvoice;
import com.salesmanager.core.business.services.order.RomaniaInvoice;
import com.salesmanager.core.business.services.order.SerbiaInvoice;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.order.DutchCheckoutPayment;
import com.salesmanager.core.business.services.reference.zone.MalaysiaState;
import com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.model.common.InvoiceBuyerType;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.model.order.*;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.Validate;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

import com.salesmanager.core.business.constants.Constants;
import com.salesmanager.core.business.exception.ConversionException;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.product.PricingService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.order.InvoiceClassificationCatalog;
import com.salesmanager.core.business.services.order.InvoiceClassificationRule;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.catalog.product.attribute.ProductAttributeService;
import com.salesmanager.core.business.services.catalog.product.file.DigitalProductService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.payments.TransactionService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.shipping.ShippingQuoteService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.shoppingcart.ShoppingCartService;
import com.salesmanager.core.business.utils.CoreConfiguration;
import com.salesmanager.core.business.utils.CreditCardUtils;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.attributes.OrderAttribute;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.order.orderstatus.OrderStatusHistory;
import com.salesmanager.core.model.order.payment.CreditCard;
import com.salesmanager.core.model.payments.CreditCardPayment;
import com.salesmanager.core.model.payments.CreditCardType;
import com.salesmanager.core.model.payments.Payment;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.payments.Transaction;
import com.salesmanager.core.model.payments.TransactionType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.ShippingProduct;
import com.salesmanager.core.model.shipping.ShippingQuote;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCart;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.ReadableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.model.order.OrderEntity;
import com.salesmanager.shop.model.order.PersistableOrderProduct;
import com.salesmanager.shop.model.order.ReadableOrderProduct;
import com.salesmanager.shop.model.order.ShopOrder;
import com.salesmanager.shop.model.order.history.PersistableOrderStatusHistory;
import com.salesmanager.shop.model.order.history.ReadableOrderStatusHistory;
import com.salesmanager.shop.model.order.total.OrderTotal;
import com.salesmanager.shop.model.order.transaction.ReadableTransaction;
import com.salesmanager.shop.populator.customer.CustomerPopulator;
import com.salesmanager.shop.populator.customer.PersistableCustomerPopulator;
import com.salesmanager.shop.populator.order.OrderProductPopulator;
import com.salesmanager.shop.populator.order.PersistableOrderApiPopulator;
import com.salesmanager.shop.populator.order.ReadableOrderPopulator;
import com.salesmanager.shop.populator.order.ReadableOrderProductPopulator;
import com.salesmanager.shop.populator.order.ShoppingCartItemPopulator;
import com.salesmanager.shop.populator.order.transaction.PersistablePaymentPopulator;
import com.salesmanager.shop.populator.order.transaction.ReadableTransactionPopulator;
import com.salesmanager.shop.store.api.exception.ResourceNotFoundException;
import com.salesmanager.shop.store.api.exception.ServiceRuntimeException;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacade;
import com.salesmanager.shop.utils.DateUtil;
import com.salesmanager.shop.utils.EmailTemplatesUtils;
import com.salesmanager.shop.utils.ImageFilePath;
import com.salesmanager.shop.utils.LabelUtils;
import com.salesmanager.shop.utils.LocaleUtils;

@Service("orderFacade")
public class OrderFacadeImpl implements OrderFacade {

	private static final Logger LOGGER = LoggerFactory.getLogger(OrderFacadeImpl.class);

	@Inject
	private OrderService orderService;
	@Inject
	private ProductService productService;
	@Inject
	private ProductAttributeService productAttributeService;
	@Inject
	private ShoppingCartService shoppingCartService;
	@Inject
	private DigitalProductService digitalProductService;
	@Inject
	private ShippingService shippingService;
	@Inject
	private CustomerFacade customerFacade;
	@Inject
	private PricingService pricingService;
	@Inject
	private ShoppingCartFacade shoppingCartFacade;
	@Inject
	private ShippingQuoteService shippingQuoteService;
	@Inject
	private CoreConfiguration coreConfiguration;
	@Inject
	private PaymentService paymentService;
	@Inject
	private CountryService countryService;
	@Inject
	private ZoneService zoneService;
	@Inject
	private TaxServiceVtx taxService;

	@Inject
	private InvoiceClassificationCatalog invoiceCodes;

	@Autowired
	private PersistableOrderApiPopulator persistableOrderApiPopulator;

	@Autowired
	private ReadableOrderPopulator readableOrderPopulator;

	@Autowired
	private CustomerPopulator customerPopulator;

	@Autowired
	private TransactionService transactionService;

	@Inject
	private EmailTemplatesUtils emailTemplatesUtils;

	@Inject
	private LabelUtils messages;

	@Inject
	@Qualifier("img")
	private ImageFilePath imageUtils;

	@Override
	public ShopOrder initializeOrder(MerchantStore store, Customer customer, ShoppingCart shoppingCart,
			Language language) throws Exception {

		// assert not null shopping cart items

		ShopOrder order = new ShopOrder();

		OrderStatus orderStatus = OrderStatus.ORDERED;
		order.setOrderStatus(orderStatus);

		if (customer == null) {
			customer = this.initEmptyCustomer(store);
		}

		PersistableCustomer persistableCustomer = persistableCustomer(customer, store, language);
		order.setCustomer(persistableCustomer);

		// keep list of shopping cart items for core price calculation
		List<ShoppingCartItem> items = new ArrayList<ShoppingCartItem>(shoppingCart.getLineItems());
		order.setShoppingCartItems(items);

		return order;
	}

	@Override
	public OrderTotalSummary calculateOrderTotal(MerchantStore store, ShopOrder order, Language language)
			throws Exception {

		Customer customer = customerFacade.getCustomerModel(order.getCustomer(), store, language);
		OrderTotalSummary summary = calculateOrderTotal(store, customer, order, language);


		DecimalFormat taxFormat = new DecimalFormat("0.00");
		StringBuilder taxNotes = new StringBuilder();
		List<com.salesmanager.core.model.order.OrderTotal> summaryTotals = new ArrayList<>();
		for (com.salesmanager.core.model.order.OrderTotal total : summary.getTotals()) {
			if (Constants.OT_TAX_MODULE_CODE.equals(total.getTitle())) {
				taxNotes.append(total.getOrderTotalCode()).append(" - ")
						.append(taxFormat.format(total.getValue())).append(System.lineSeparator());
			} else {
				summaryTotals.add(total);
			}
		}
		summary.setTotals(summaryTotals);
		summary.setTaxNotes(taxNotes.toString());

		//Update Object that returns to front page
		PersistableCustomer updateCustomerInfo = order.getCustomer();
		Address add = updateCustomerInfo.getBilling();
		add.setVatNumber(customer.getBilling().getVatNumber());
		add.setIsVatValid(customer.getBilling().getIsVatValid());
		updateCustomerInfo.setBilling(add);
		order.setCustomer(updateCustomerInfo);

		this.setOrderTotals(order, summary);
		return summary;
	}

	@Override
	public OrderTotalSummary calculateOrderTotal(MerchantStore store,
			com.salesmanager.shop.model.order.v0.PersistableOrder order, Language language) throws Exception {

		List<PersistableOrderProduct> orderProducts = order.getOrderProductItems();
		ShoppingCartItemPopulator populator = new ShoppingCartItemPopulator();
		populator.setProductAttributeService(productAttributeService);
		populator.setProductService(productService);
		populator.setShoppingCartService(shoppingCartService);

		List<ShoppingCartItem> items = new ArrayList<ShoppingCartItem>();
		for (PersistableOrderProduct orderProduct : orderProducts) {
			ShoppingCartItem item = populator.populate(orderProduct, new ShoppingCartItem(), store, language);
			items.add(item);
		}

		Customer customer = customer(order.getCustomer(), store, language);

		OrderTotalSummary summary = this.calculateOrderTotal(store, customer, order, language);

		return summary;
	}

	private OrderTotalSummary calculateOrderTotal(MerchantStore store, Customer customer,
			com.salesmanager.shop.model.order.v0.PersistableOrder order, Language language) throws Exception {

		OrderTotalSummary orderTotalSummary = null;

		OrderSummary summary = new OrderSummary();

		if (order instanceof ShopOrder) {
			ShopOrder o = (ShopOrder) order;
			summary.setTaxDateOverride(o.getTaxDateOverride());
			summary.setBusinessCustomer(o.getBusinessCustomer());
			summary.setShipToBillingAddress(o.isShipToBillingAdress());
			summary.setProducts(o.getShoppingCartItems());

			if (o.getShippingSummary() != null) {
				summary.setShippingSummary(o.getShippingSummary());
			}

			if (!StringUtils.isBlank(o.getCartCode())) {

				ShoppingCart shoppingCart = shoppingCartFacade.getShoppingCartModel(o.getCartCode(), store);

				// promo code
				if (!StringUtils.isBlank(shoppingCart.getPromoCode())) {
					Date promoDateAdded = shoppingCart.getPromoAdded();// promo
																		// valid
																		// 1 day
					Instant instant = promoDateAdded.toInstant();
					ZonedDateTime zdt = instant.atZone(ZoneId.systemDefault());
					LocalDate date = zdt.toLocalDate();
					// date added < date + 1 day
					LocalDate tomorrow = LocalDate.now().plusDays(1);
					if (date.isBefore(tomorrow)) {
						summary.setPromoCode(shoppingCart.getPromoCode());
					} else {
						// clear promo
						shoppingCart.setPromoCode(null);
						shoppingCartService.saveOrUpdate(shoppingCart);
					}
				}

			}

			orderTotalSummary = orderService.caculateOrderTotal(summary, customer, store, language);
		} else {
			// need Set of ShoppingCartItem
			// PersistableOrder not implemented
			throw new Exception("calculateOrderTotal not yet implemented for PersistableOrder");
		}

		return orderTotalSummary;

	}

	private PersistableCustomer persistableCustomer(Customer customer, MerchantStore store, Language language)
			throws Exception {

		PersistableCustomerPopulator customerPopulator = new PersistableCustomerPopulator();
		PersistableCustomer persistableCustomer = customerPopulator.populate(customer, new PersistableCustomer(), store,
				language);
		return persistableCustomer;

	}

	private Customer customer(PersistableCustomer customer, MerchantStore store, Language language) throws Exception {

		Customer cust = customerPopulator.populate(customer, new Customer(), store, language);
		return cust;

	}

	private void setOrderTotals(OrderEntity order, OrderTotalSummary summary) {

		List<OrderTotal> totals = new ArrayList<OrderTotal>();
		List<com.salesmanager.core.model.order.OrderTotal> orderTotals = summary.getTotals();
		for (com.salesmanager.core.model.order.OrderTotal t : orderTotals) {
			OrderTotal total = new OrderTotal();
			total.setCode(t.getOrderTotalCode());
			total.setTitle(t.getTitle());
			total.setValue(t.getValue());
			totals.add(total);
		}

		order.setTotals(totals);

	}

	/**
	 * Submitted object must be valided prior to the invocation of this method
	 */
	@Override
	public Order processOrder(ShopOrder order, Customer customer, MerchantStore store, Language language)
			throws ServiceException {

		return processOrderModel(order, customer, null, store, language);

	}

	@Override
	public Order processOrder(ShopOrder order, Customer customer, Transaction transaction, MerchantStore store,
			Language language) throws ServiceException {

		return processOrderModel(order, customer, transaction, store, language);

	}

	/**
	 * Commit an order
	 * @param order
	 * @param customer
	 * @param transaction
	 * @param store
	 * @param language
	 * @return
	 * @throws ServiceException
	 */
	private Order processOrderModel(ShopOrder order, Customer customer, Transaction transaction, MerchantStore store,
			Language language) throws ServiceException {

		try {

			if (order.isShipToBillingAdress()) {// customer shipping is billing
				PersistableCustomer orderCustomer = order.getCustomer();
				Address billing = orderCustomer.getBilling();
				orderCustomer.setDelivery(billing);
			}

			Order modelOrder = new Order();
			modelOrder.setDatePurchased(new Date());
			modelOrder.setBilling(customer.getBilling());
			modelOrder.setDelivery(customer.getDelivery());
			modelOrder.setPaymentModuleCode(order.getPaymentModule());
			modelOrder.setPaymentType(PaymentType.valueOf(order.getPaymentMethodType()));
			ShippingSummary shippingSummary = order.getShippingSummary();
			modelOrder.setShippingModuleCode(shippingSummary == null || StringUtils.isBlank(shippingSummary.getShippingModule())
					? order.getShippingModule() : shippingSummary.getShippingModule());
			modelOrder.setCustomerAgreement(order.isCustomerAgreed());
			modelOrder.setLocale(LocaleUtils.getLocale(store));// set the store
																// locale based
																// on the
																// country for
																// order $
																// formatting

			List<ShoppingCartItem> shoppingCartItems = order.getShoppingCartItems();
			Set<OrderProduct> orderProducts = new LinkedHashSet<OrderProduct>();

			if (!StringUtils.isBlank(order.getComments())) {
				OrderStatusHistory statusHistory = new OrderStatusHistory();
				statusHistory.setStatus(OrderStatus.ORDERED);
				statusHistory.setOrder(modelOrder);
				statusHistory.setDateAdded(new Date());
				statusHistory.setComments(order.getComments());
				modelOrder.getOrderHistory().add(statusHistory);
			}

			OrderProductPopulator orderProductPopulator = new OrderProductPopulator();
			orderProductPopulator.setDigitalProductService(digitalProductService);
			orderProductPopulator.setProductAttributeService(productAttributeService);
			orderProductPopulator.setProductService(productService);
			String shoppingCartCode = null;

			for (ShoppingCartItem item : shoppingCartItems) {

				if(shoppingCartCode == null && item.getShoppingCart()!=null) {
					shoppingCartCode = item.getShoppingCart().getShoppingCartCode();
				}

				OrderProduct orderProduct = new OrderProduct();
				orderProduct = orderProductPopulator.populate(item, orderProduct, store, language);
				orderProduct.setOrder(modelOrder);
				orderProducts.add(orderProduct);
			}

			modelOrder.setOrderProducts(orderProducts);

			OrderTotalSummary summary = order.getOrderTotalSummary();
			List<com.salesmanager.core.model.order.OrderTotal> totals = summary.getTotals();

			// re-order totals
			Collections.sort(totals, new Comparator<com.salesmanager.core.model.order.OrderTotal>() {
				public int compare(com.salesmanager.core.model.order.OrderTotal x,
						com.salesmanager.core.model.order.OrderTotal y) {
					if (x.getSortOrder() == y.getSortOrder())
						return 0;
					return x.getSortOrder() < y.getSortOrder() ? -1 : 1;
				}

			});

			Set<com.salesmanager.core.model.order.OrderTotal> modelTotals = new LinkedHashSet<com.salesmanager.core.model.order.OrderTotal>();
			for (com.salesmanager.core.model.order.OrderTotal total : totals) {
				total.setOrder(modelOrder);
				modelTotals.add(total);
			}

			modelOrder.setOrderTotal(modelTotals);
			modelOrder.setTotal(order.getOrderTotalSummary().getTotal());

			// order misc objects
			modelOrder.setCurrency(store.getCurrency());
			modelOrder.setMerchant(store);

			// customer object
			orderCustomer(customer, modelOrder, language);

			String paymentType = order.getPaymentMethodType();
			Payment payment = new Payment();
			payment.setPaymentType(PaymentType.valueOf(paymentType));
			payment.setAmount(order.getOrderTotalSummary().getTotal());
			payment.setModuleName(order.getPaymentModule());
			payment.setCurrency(modelOrder.getCurrency());

			if (order.getPayment() != null && order.getPayment().get("paymentToken") != null) {// set
																				// token
				String paymentToken = order.getPayment().get("paymentToken");
				Map<String, String> paymentMetaData = new HashMap<String, String>();
				payment.setPaymentMetaData(paymentMetaData);
				paymentMetaData.put("paymentToken", paymentToken);
			}

			if (PaymentType.CREDITCARD.name().equals(paymentType)) {

				payment = new CreditCardPayment();
				((CreditCardPayment) payment).setCardOwner(order.getPayment().get("creditcard_card_holder"));
				((CreditCardPayment) payment)
						.setCredidCardValidationNumber(order.getPayment().get("creditcard_card_cvv"));
				((CreditCardPayment) payment).setCreditCardNumber(order.getPayment().get("creditcard_card_number"));
				((CreditCardPayment) payment)
						.setExpirationMonth(order.getPayment().get("creditcard_card_expirationmonth"));
				((CreditCardPayment) payment)
						.setExpirationYear(order.getPayment().get("creditcard_card_expirationyear"));

				Map<String, String> paymentMetaData = order.getPayment();
				payment.setPaymentMetaData(paymentMetaData);
				payment.setPaymentType(PaymentType.valueOf(paymentType));
				payment.setAmount(order.getOrderTotalSummary().getTotal());
				payment.setModuleName(order.getPaymentModule());
				payment.setCurrency(modelOrder.getCurrency());

				CreditCardType creditCardType = null;
				String cardType = order.getPayment().get("creditcard_card_type");

				// supported credit cards
				if (CreditCardType.AMEX.name().equalsIgnoreCase(cardType)) {
					creditCardType = CreditCardType.AMEX;
				} else if (CreditCardType.VISA.name().equalsIgnoreCase(cardType)) {
					creditCardType = CreditCardType.VISA;
				} else if (CreditCardType.MASTERCARD.name().equalsIgnoreCase(cardType)) {
					creditCardType = CreditCardType.MASTERCARD;
				} else if (CreditCardType.DINERS.name().equalsIgnoreCase(cardType)) {
					creditCardType = CreditCardType.DINERS;
				} else if (CreditCardType.DISCOVERY.name().equalsIgnoreCase(cardType)) {
					creditCardType = CreditCardType.DISCOVERY;
				}

				((CreditCardPayment) payment).setCreditCard(creditCardType);

				if (creditCardType != null) {

					CreditCard cc = new CreditCard();
					cc.setCardType(creditCardType);
					cc.setCcCvv(((CreditCardPayment) payment).getCredidCardValidationNumber());
					cc.setCcOwner(((CreditCardPayment) payment).getCardOwner());
					cc.setCcExpires(((CreditCardPayment) payment).getExpirationMonth() + "-"
							+ ((CreditCardPayment) payment).getExpirationYear());

					// hash credit card number
					if (!StringUtils.isBlank(cc.getCcNumber())) {
						String maskedNumber = CreditCardUtils
								.maskCardNumber(order.getPayment().get("creditcard_card_number"));
						cc.setCcNumber(maskedNumber);
						modelOrder.setCreditCard(cc);
					}

				}

			}

			if (PaymentType.PAYPAL.name().equals(paymentType)) {

				// check for previous transaction
				if (transaction == null) {
					throw new ServiceException("payment.error");
				}

				payment = new com.salesmanager.core.model.payments.PaypalPayment();

				((com.salesmanager.core.model.payments.PaypalPayment) payment)
						.setPayerId(transaction.getTransactionDetails().get("PAYERID"));
				((com.salesmanager.core.model.payments.PaypalPayment) payment)
						.setPaymentToken(transaction.getTransactionDetails().get("TOKEN"));

			}

			modelOrder.setShoppingCartCode(shoppingCartCode);
			modelOrder.setPaymentModuleCode(order.getPaymentModule());
			payment.setModuleName(order.getPaymentModule());

			if (transaction != null) {
				orderService.processOrder(modelOrder, customer, order.getShoppingCartItems(), summary, payment, store);
			} else {
				orderService.processOrder(modelOrder, customer, order.getShoppingCartItems(), summary, payment,
						transaction, store);
			}

			return modelOrder;

		} catch (ServiceException se) {// may be invalid credit card
			throw se;
		} catch (Exception e) {
			throw new ServiceException(e);
		}

	}

	private void orderCustomer(Customer customer, Order order, Language language) throws Exception {

		// populate customer
		order.setBilling(customer.getBilling());
		order.setDelivery(customer.getDelivery());
		order.setCustomerEmailAddress(customer.getEmailAddress());
		order.setCustomerId(customer.getId());
		//set username
		if(! customer.isAnonymous() && !StringUtils.isBlank(customer.getPassword())) {
			customer.setNick(customer.getEmailAddress());
		}

	}

	@Override
	public Customer initEmptyCustomer(MerchantStore store) {

		Customer customer = new Customer();
		Billing billing = new Billing();
		billing.setCountry(store.getCountry());
		billing.setZone(store.getZone());
		billing.setState(store.getStorestateprovince());
		/** empty postal code for initial quote **/
		// billing.setPostalCode(store.getStorepostalcode());
		customer.setBilling(billing);

		Delivery delivery = new Delivery();
		delivery.setCountry(store.getCountry());
		delivery.setZone(store.getZone());
		delivery.setState(store.getStorestateprovince());
		/** empty postal code for initial quote **/
		// delivery.setPostalCode(store.getStorepostalcode());
		customer.setDelivery(delivery);

		return customer;
	}

	@Override
	public void refreshOrder(ShopOrder order, MerchantStore store, Customer customer, ShoppingCart shoppingCart,
			Language language) throws Exception {
		if (customer == null && order.getCustomer() != null) {
			order.getCustomer().setId(0L);// reset customer id
		}

		if (customer != null) {
			PersistableCustomer persistableCustomer = persistableCustomer(customer, store, language);
			order.setCustomer(persistableCustomer);
		}

		List<ShoppingCartItem> items = new ArrayList<ShoppingCartItem>(shoppingCart.getLineItems());
		order.setShoppingCartItems(items);

		return;
	}

	@Override
	public ShippingQuote getShippingQuote(PersistableCustomer persistableCustomer, ShoppingCart cart, ShopOrder order,
			MerchantStore store, Language language) throws Exception {

		// create shipping products
		List<ShippingProduct> shippingProducts = shoppingCartService.createShippingProduct(cart);

		if (CollectionUtils.isEmpty(shippingProducts)) {
			return null;// products are virtual
		}

		Customer customer = customerFacade.getCustomerModel(persistableCustomer, store, language);

		Delivery delivery = new Delivery();

		// adjust shipping and billing
		if (order.isShipToBillingAdress() && !order.isShipToDeliveryAddress()) {

			Billing billing = customer.getBilling();

			String postalCode = billing.getPostalCode();
			postalCode = validatePostalCode(postalCode);

			delivery.setAddress(billing.getAddress());
			delivery.setCompany(billing.getCompany());
			delivery.setCity(billing.getCity());
			delivery.setPostalCode(billing.getPostalCode());
			delivery.setState(billing.getState());
			delivery.setCountry(billing.getCountry());
			delivery.setZone(billing.getZone());

		} else {
			delivery = customer.getDelivery();
		}

		ShippingQuote quote = shippingService.getShippingQuote(cart.getId(), store, delivery, shippingProducts,
				language);

		return quote;

	}

	private String validatePostalCode(String postalCode) {

		String patternString = "__";// this one is set in the template
		if (postalCode.contains(patternString)) {
			postalCode = null;
		}
		return postalCode;
	}

	@Override
	public List<Country> getShipToCountry(MerchantStore store, Language language) throws Exception {

		List<Country> shippingCountriesList = shippingService.getShipToCountryList(store, language);
		return shippingCountriesList;

	}

	/**
	 * ShippingSummary contains the subset of information of a ShippingQuote
	 */
	@Override
	public ShippingSummary getShippingSummary(ShippingQuote quote, MerchantStore store, Language language) {

		ShippingSummary summary = new ShippingSummary();
		if (quote.getSelectedShippingOption() != null) {
			summary.setShippingQuote(true);
			summary.setFreeShipping(quote.isFreeShipping());
			summary.setTaxOnShipping(quote.isApplyTaxOnShipping());
			summary.setHandling(quote.getHandlingFees());
			summary.setShipping(quote.getSelectedShippingOption().getOptionPrice());
			summary.setShippingOption(quote.getSelectedShippingOption().getOptionName());
			summary.setShippingModule(StringUtils.defaultIfBlank(quote.getSelectedShippingOption().getShippingModuleCode(),
					quote.getShippingModuleCode()));
			summary.setShippingOptionCode(quote.getSelectedShippingOption().getOptionCode());

			if (quote.getDeliveryAddress() != null) {
				summary.setDeliveryAddress(quote.getDeliveryAddress());
			}

		}

		return summary;
	}

	@Override
	public void validateOrder(ShopOrder order, BindingResult bindingResult, Map<String, String> messagesResult,
			MerchantStore store, Locale locale) throws ServiceException {

		Validate.notNull(messagesResult, "messagesResult should not be null");

		try {

			// Language language = (Language)request.getAttribute("LANGUAGE");

			validateCheckoutInvoice(order, store, bindingResult, messagesResult);
			// validate order shipping and billing
			if (StringUtils.isBlank(order.getCustomer().getBilling().getFirstName())) {
				FieldError error = new FieldError("customer.billing.firstName", "customer.billing.firstName",
						messages.getMessage("NotEmpty.customer.firstName", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.firstName",
						messages.getMessage("NotEmpty.customer.firstName", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getLastName())) {
				FieldError error = new FieldError("customer.billing.lastName", "customer.billing.lastName",
						messages.getMessage("NotEmpty.customer.lastName", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.lastName",
						messages.getMessage("NotEmpty.customer.lastName", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getEmailAddress())) {
				FieldError error = new FieldError("customer.emailAddress", "customer.emailAddress",
						messages.getMessage("NotEmpty.customer.emailAddress", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.emailAddress",
						messages.getMessage("NotEmpty.customer.emailAddress", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getAddress())) {
				FieldError error = new FieldError("customer.billing.address", "customer.billing.address",
						messages.getMessage("NotEmpty.customer.billing.address", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.address",
						messages.getMessage("NotEmpty.customer.billing.address", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getCity())) {
				FieldError error = new FieldError("customer.billing.city", "customer.billing.city",
						messages.getMessage("NotEmpty.customer.billing.city", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.city",
						messages.getMessage("NotEmpty.customer.billing.city", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getCountry())) {
				FieldError error = new FieldError("customer.billing.country", "customer.billing.country",
						messages.getMessage("NotEmpty.customer.billing.country", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.country",
						messages.getMessage("NotEmpty.customer.billing.country", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getZone())
					&& StringUtils.isBlank(order.getCustomer().getBilling().getStateProvince())) {
				FieldError error = new FieldError("customer.billing.stateProvince", "customer.billing.stateProvince",
						messages.getMessage("NotEmpty.customer.billing.stateProvince", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.stateProvince",
						messages.getMessage("NotEmpty.customer.billing.stateProvince", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getPhone())) {
				FieldError error = new FieldError("customer.billing.phone", "customer.billing.phone",
						messages.getMessage("NotEmpty.customer.billing.phone", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.phone",
						messages.getMessage("NotEmpty.customer.billing.phone", locale));
			}

			if (StringUtils.isBlank(order.getCustomer().getBilling().getPostalCode())) {
				FieldError error = new FieldError("customer.billing.postalCode", "customer.billing.postalCode",
						messages.getMessage("NotEmpty.customer.billing.postalCode", locale));
				bindingResult.addError(error);
				messagesResult.put("customer.billing.postalCode",
						messages.getMessage("NotEmpty.customer.billing.postalCode", locale));
			}

			if (!order.isShipToBillingAdress()) {

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getFirstName())) {
					FieldError error = new FieldError("customer.delivery.firstName", "customer.delivery.firstName",
							messages.getMessage("NotEmpty.customer.shipping.firstName", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.firstName",
							messages.getMessage("NotEmpty.customer.shipping.firstName", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getLastName())) {
					FieldError error = new FieldError("customer.delivery.lastName", "customer.delivery.lastName",
							messages.getMessage("NotEmpty.customer.shipping.lastName", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.lastName",
							messages.getMessage("NotEmpty.customer.shipping.lastName", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getAddress())) {
					FieldError error = new FieldError("customer.delivery.address", "customer.delivery.address",
							messages.getMessage("NotEmpty.customer.shipping.address", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.address",
							messages.getMessage("NotEmpty.customer.shipping.address", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getCity())) {
					FieldError error = new FieldError("customer.delivery.city", "customer.delivery.city",
							messages.getMessage("NotEmpty.customer.shipping.city", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.city",
							messages.getMessage("NotEmpty.customer.shipping.city", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getCountry())) {
					FieldError error = new FieldError("customer.delivery.country", "customer.delivery.country",
							messages.getMessage("NotEmpty.customer.shipping.country", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.country",
							messages.getMessage("NotEmpty.customer.shipping.country", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getZone())
						&& StringUtils.isBlank(order.getCustomer().getDelivery().getStateProvince())) {
					FieldError error = new FieldError("customer.delivery.stateProvince",
							"customer.delivery.stateProvince",
							messages.getMessage("NotEmpty.customer.shipping.stateProvince", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.stateProvince",
							messages.getMessage("NotEmpty.customer.shipping.stateProvince", locale));
				}

				if (StringUtils.isBlank(order.getCustomer().getDelivery().getPostalCode())) {
					FieldError error = new FieldError("customer.delivery.postalCode", "customer.delivery.postalCode",
							messages.getMessage("NotEmpty.customer.shipping.postalCode", locale));
					bindingResult.addError(error);
					messagesResult.put("customer.delivery.postalCode",
							messages.getMessage("NotEmpty.customer.shipping.postalCode", locale));
				}

			}

			if (bindingResult.hasErrors()) {
				return;

			}

			String paymentType = order.getPaymentMethodType();

			// validate payment
			if (paymentType == null) {
				ServiceException serviceException = new ServiceException(ServiceException.EXCEPTION_VALIDATION,
						"payment.required");
				throw serviceException;
			}

			// validate shipping
			if (shippingService.requiresShipping(order.getShoppingCartItems(), store)
					&& order.getSelectedShippingOption() == null) {
				ServiceException serviceException = new ServiceException(ServiceException.EXCEPTION_VALIDATION,
						"shipping.required");
				throw serviceException;
			}

			// pre-validate credit card
			if (PaymentType.CREDITCARD.name().equals(paymentType)
					&& "true".equals(coreConfiguration.getProperty("VALIDATE_CREDIT_CARD"))) {
				String cco = order.getPayment().get("creditcard_card_holder");
				String cvv = order.getPayment().get("creditcard_card_cvv");
				String ccn = order.getPayment().get("creditcard_card_number");
				String ccm = order.getPayment().get("creditcard_card_expirationmonth");
				String ccd = order.getPayment().get("creditcard_card_expirationyear");

				if (StringUtils.isBlank(cco) || StringUtils.isBlank(cvv) || StringUtils.isBlank(ccn)
						|| StringUtils.isBlank(ccm) || StringUtils.isBlank(ccd)) {
					ObjectError error = new ObjectError("creditcard",
							messages.getMessage("messages.error.creditcard", locale));
					bindingResult.addError(error);
					messagesResult.put("creditcard", messages.getMessage("messages.error.creditcard", locale));
					return;
				}

				CreditCardType creditCardType = null;
				String cardType = order.getPayment().get("creditcard_card_type");

				if (cardType.equalsIgnoreCase(CreditCardType.AMEX.name())) {
					creditCardType = CreditCardType.AMEX;
				} else if (cardType.equalsIgnoreCase(CreditCardType.VISA.name())) {
					creditCardType = CreditCardType.VISA;
				} else if (cardType.equalsIgnoreCase(CreditCardType.MASTERCARD.name())) {
					creditCardType = CreditCardType.MASTERCARD;
				} else if (cardType.equalsIgnoreCase(CreditCardType.DINERS.name())) {
					creditCardType = CreditCardType.DINERS;
				} else if (cardType.equalsIgnoreCase(CreditCardType.DISCOVERY.name())) {
					creditCardType = CreditCardType.DISCOVERY;
				}

				if (creditCardType == null) {
					ServiceException serviceException = new ServiceException(ServiceException.EXCEPTION_VALIDATION,
							"cc.type");
					throw serviceException;
				}

			}

		} catch (ServiceException se) {
			LOGGER.error("Error while commiting order", se);
			throw se;
		}

	}

	@Override
	public com.salesmanager.shop.model.order.v0.ReadableOrderList getReadableOrderList(MerchantStore store,
			Customer customer, int start, int maxCount, Language language) throws Exception {

		OrderCriteria criteria = new OrderCriteria();
		criteria.setStartIndex(start);
		criteria.setMaxCount(maxCount);
		criteria.setCustomerId(customer.getId());

		return this.getReadableOrderList(criteria, store, language);

	}

	@Override
	public com.salesmanager.shop.model.order.v0.ReadableOrderList getReadableOrderList(OrderCriteria criteria,
			MerchantStore store) {

		try {
			criteria.setLegacyPagination(false);

			OrderList orderList = orderService.getOrders(criteria, store);

			List<Order> orders = orderList.getOrders();
			com.salesmanager.shop.model.order.v0.ReadableOrderList returnList = new com.salesmanager.shop.model.order.v0.ReadableOrderList();

			if (CollectionUtils.isEmpty(orders)) {
				returnList.setRecordsTotal(0);
				return returnList;
			}

			List<com.salesmanager.shop.model.order.v0.ReadableOrder> readableOrders = new ArrayList<com.salesmanager.shop.model.order.v0.ReadableOrder>();
			for (Order order : orders) {
				com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder = new com.salesmanager.shop.model.order.v0.ReadableOrder();
				readableOrderPopulator.populate(order, readableOrder, null, null);
				readableOrders.add(readableOrder);

			}
			returnList.setOrders(readableOrders);

			returnList.setRecordsTotal(orderList.getTotalCount());
			returnList.setTotalPages(orderList.getTotalPages());
			returnList.setNumber(orderList.getOrders().size());
			returnList.setRecordsFiltered(orderList.getOrders().size());

			return returnList;

		} catch (Exception e) {
			throw new ServiceRuntimeException("Error while getting orders", e);
		}

	}

	@Override
	public ShippingQuote getShippingQuote(Customer customer, ShoppingCart cart,
			com.salesmanager.shop.model.order.v0.PersistableOrder order, MerchantStore store, Language language)
			throws Exception {
		// create shipping products
		List<ShippingProduct> shippingProducts = shoppingCartService.createShippingProduct(cart);

		if (CollectionUtils.isEmpty(shippingProducts)) {
			return null;// products are virtual
		}

		Delivery delivery = new Delivery();

		// adjust shipping and billing
		if (order.isShipToBillingAdress()) {
			Billing billing = customer.getBilling();
			delivery.setAddress(billing.getAddress());
			delivery.setCity(billing.getCity());
			delivery.setCompany(billing.getCompany());
			delivery.setPostalCode(billing.getPostalCode());
			delivery.setState(billing.getState());
			delivery.setCountry(billing.getCountry());
			delivery.setZone(billing.getZone());
		} else {
			delivery = customer.getDelivery();
		}

		ShippingQuote quote = shippingService.getShippingQuote(cart.getId(), store, delivery, shippingProducts,
				language);

		return quote;
	}

	private com.salesmanager.shop.model.order.v0.ReadableOrderList populateOrderList(final OrderList orderList,
			final MerchantStore store, final Language language) {
		List<Order> orders = orderList.getOrders();
		com.salesmanager.shop.model.order.v0.ReadableOrderList returnList = new com.salesmanager.shop.model.order.v0.ReadableOrderList();
		if (CollectionUtils.isEmpty(orders)) {
			LOGGER.info("Order list if empty..Returning empty list");
			returnList.setRecordsTotal(0);
			// returnList.setMessage("No results for store code " + store);
			return returnList;
		}

		// ReadableOrderPopulator orderPopulator = new ReadableOrderPopulator();
		Locale locale = LocaleUtils.getLocale(language);
		readableOrderPopulator.setLocale(locale);

		List<com.salesmanager.shop.model.order.v0.ReadableOrder> readableOrders = new ArrayList<com.salesmanager.shop.model.order.v0.ReadableOrder>();
		for (Order order : orders) {
			com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder = new com.salesmanager.shop.model.order.v0.ReadableOrder();
			try {
				readableOrderPopulator.populate(order, readableOrder, store, language);
				setOrderProductList(order, locale, store, language, readableOrder);
			} catch (ConversionException ex) {
				LOGGER.error("Error while converting order to order data", ex);

			}
			readableOrders.add(readableOrder);

		}

		returnList.setOrders(readableOrders);
		return returnList;

	}

	private void setOrderProductList(final Order order, final Locale locale, final MerchantStore store,
			final Language language, final com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder)
			throws ConversionException {
		List<ReadableOrderProduct> orderProducts = new ArrayList<ReadableOrderProduct>();
		for (OrderProduct p : order.getOrderProducts()) {
			ReadableOrderProductPopulator orderProductPopulator = new ReadableOrderProductPopulator();
			orderProductPopulator.setLocale(locale);
			orderProductPopulator.setProductService(productService);
			orderProductPopulator.setPricingService(pricingService);
			orderProductPopulator.setimageUtils(imageUtils);
			ReadableOrderProduct orderProduct = new ReadableOrderProduct();
			orderProductPopulator.populate(p, orderProduct, store, language);

			// image

			// attributes

			orderProducts.add(orderProduct);
		}

		readableOrder.setProducts(orderProducts);
	}

	private com.salesmanager.shop.model.order.v0.ReadableOrderList getReadableOrderList(OrderCriteria criteria,
			MerchantStore store, Language language) throws Exception {

		OrderList orderList = orderService.listByStore(store, criteria);

		// ReadableOrderPopulator orderPopulator = new ReadableOrderPopulator();
		Locale locale = LocaleUtils.getLocale(language);
		readableOrderPopulator.setLocale(locale);

		List<Order> orders = orderList.getOrders();
		com.salesmanager.shop.model.order.v0.ReadableOrderList returnList = new com.salesmanager.shop.model.order.v0.ReadableOrderList();

		if (CollectionUtils.isEmpty(orders)) {
			returnList.setRecordsTotal(0);
			// returnList.setMessage("No results for store code " + store);
			return null;
		}

		List<com.salesmanager.shop.model.order.v0.ReadableOrder> readableOrders = new ArrayList<com.salesmanager.shop.model.order.v0.ReadableOrder>();
		for (Order order : orders) {
			com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder = new com.salesmanager.shop.model.order.v0.ReadableOrder();
			readableOrderPopulator.populate(order, readableOrder, store, language);
			readableOrders.add(readableOrder);

		}

		returnList.setRecordsTotal(orderList.getTotalCount());
		return this.populateOrderList(orderList, store, language);

	}

	@Override
	public com.salesmanager.shop.model.order.v0.ReadableOrderList getReadableOrderList(MerchantStore store, int start,
			int maxCount, Language language) throws Exception {

		OrderCriteria criteria = new OrderCriteria();
		criteria.setStartIndex(start);
		criteria.setMaxCount(maxCount);

		return getReadableOrderList(criteria, store, language);
	}

	@Override
	public com.salesmanager.shop.model.order.v0.ReadableOrder getReadableOrder(Long orderId, MerchantStore store,
			Language language) {
		Validate.notNull(store, "MerchantStore cannot be null");
		Order modelOrder = orderService.getOrder(orderId, store);
		if (modelOrder == null) {
			throw new ResourceNotFoundException("Order not found with id " + orderId);
		}

		com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder = new com.salesmanager.shop.model.order.v0.ReadableOrder();

		Long customerId = modelOrder.getCustomerId();
		if (customerId != null) {
			ReadableCustomer readableCustomer = customerFacade.getCustomerById(customerId, store, language);
			if (readableCustomer == null) {
				LOGGER.warn("Customer id " + customerId + " not found in order " + orderId);
			} else {
				readableOrder.setCustomer(readableCustomer);
			}
		}

		try {
			readableOrderPopulator.populate(modelOrder, readableOrder, store, language);

			// order products
			List<ReadableOrderProduct> orderProducts = new ArrayList<ReadableOrderProduct>();
			for (OrderProduct p : modelOrder.getOrderProducts()) {
				ReadableOrderProductPopulator orderProductPopulator = new ReadableOrderProductPopulator();
				orderProductPopulator.setProductService(productService);
				orderProductPopulator.setPricingService(pricingService);
				orderProductPopulator.setimageUtils(imageUtils);

				ReadableOrderProduct orderProduct = new ReadableOrderProduct();
				orderProductPopulator.populate(p, orderProduct, store, language);
				orderProducts.add(orderProduct);
			}

			readableOrder.setProducts(orderProducts);
		} catch (Exception e) {
			throw new ServiceRuntimeException("Error while getting order [" + orderId + "]", e);
		}

		return readableOrder;
	}

	@Override
	public ShippingQuote getShippingQuote(Customer customer, ShoppingCart cart, MerchantStore store, Language language)
			throws Exception {

		Validate.notNull(customer, "Customer cannot be null");
		Validate.notNull(cart, "cart cannot be null");

		// create shipping products
		List<ShippingProduct> shippingProducts = shoppingCartService.createShippingProduct(cart);

		if (CollectionUtils.isEmpty(shippingProducts)) {
			return null;// products are virtual
		}

		Delivery delivery = new Delivery();
		Billing billing = new Billing();
		//default value
		billing.setCountry(store.getCountry());


		// adjust shipping and billing
		if (customer.getDelivery() == null || StringUtils.isBlank(customer.getDelivery().getPostalCode())) {
			if(customer.getBilling()!=null) {
				billing = customer.getBilling();
			}
			delivery.setAddress(billing.getAddress());
			delivery.setCity(billing.getCity());
			delivery.setCompany(billing.getCompany());
			delivery.setPostalCode(billing.getPostalCode());
			delivery.setState(billing.getState());
			delivery.setCountry(billing.getCountry());
			delivery.setZone(billing.getZone());
		} else {
			delivery = customer.getDelivery();
		}

		ShippingQuote quote = shippingService.getShippingQuote(cart.getId(), store, delivery, shippingProducts,
				language);
		return quote;
	}

	/**
	 * Process order from api
	 */
	@Override
	public Order processOrder(com.salesmanager.shop.model.order.v1.PersistableOrder order, Customer customer,
			MerchantStore store, Language language, Locale locale) throws ServiceException {

		Validate.notNull(order, "Order cannot be null");
		Validate.notNull(customer, "Customer cannot be null");
		Validate.notNull(store, "MerchantStore cannot be null");
		Validate.notNull(language, "Language cannot be null");
		Validate.notNull(locale, "Locale cannot be null");

		try {


			Order modelOrder = new Order();
			persistableOrderApiPopulator.populate(order, modelOrder, store, language);

			Long shoppingCartId = order.getShoppingCartId();
			ShoppingCart cart = shoppingCartService.getById(shoppingCartId, store);

			if (cart == null) {
				throw new ServiceException("Shopping cart with id " + shoppingCartId + " does not exist");
			}

			Set<ShoppingCartItem> shoppingCartItems = cart.getLineItems();

			List<ShoppingCartItem> items = new ArrayList<ShoppingCartItem>(shoppingCartItems);

			Set<OrderProduct> orderProducts = new LinkedHashSet<OrderProduct>();

			OrderProductPopulator orderProductPopulator = new OrderProductPopulator();
			orderProductPopulator.setDigitalProductService(digitalProductService);
			orderProductPopulator.setProductAttributeService(productAttributeService);
			orderProductPopulator.setProductService(productService);

			for (ShoppingCartItem item : shoppingCartItems) {
				OrderProduct orderProduct = new OrderProduct();
				orderProduct = orderProductPopulator.populate(item, orderProduct, store, language);
				orderProduct.setOrder(modelOrder);
				orderProducts.add(orderProduct);
			}

			modelOrder.setOrderProducts(orderProducts);

			if (order.getAttributes() != null && order.getAttributes().size() > 0) {
				Set<OrderAttribute> attrs = new HashSet<OrderAttribute>();
				for (com.salesmanager.shop.model.order.OrderAttribute attribute : order.getAttributes()) {
					if (PortugalInvoice.isFiscalAttribute(attribute.getKey())) continue;
					OrderAttribute attr = new OrderAttribute();
					attr.setKey(attribute.getKey());
					attr.setValue(attribute.getValue());
					attr.setOrder(modelOrder);
					attrs.add(attr);
				}
				modelOrder.setOrderAttributes(attrs);
			}

			// requires Shipping information (need a quote id calculated)
			ShippingSummary shippingSummary = null;

			// get shipping quote if asked for
			if (order.getShippingQuote() != null && order.getShippingQuote().longValue() > 0) {
				shippingSummary = shippingQuoteService.getShippingSummary(order.getShippingQuote(), store);
				if (shippingSummary != null) {
					modelOrder.setShippingModuleCode(shippingSummary.getShippingModule());
				}
			}

			// requires Order Totals, this needs recalculation and then compare
			// total with the amount sent as part
			// of process order request. If totals does not match, an error
			// should be thrown.

			OrderTotalSummary orderTotalSummary = null;

			OrderSummary orderSummary = new OrderSummary();
			orderSummary.setShippingSummary(shippingSummary);
			List<ShoppingCartItem> itemsSet = new ArrayList<ShoppingCartItem>(cart.getLineItems());
			orderSummary.setProducts(itemsSet);

			orderTotalSummary = orderService.caculateOrderTotal(orderSummary, customer, store, language);

			if (order.getPayment().getAmount() == null) {
				throw new ConversionException("Requires Payment.amount");
			}

			String submitedAmount = order.getPayment().getAmount();

			BigDecimal calculatedAmount = orderTotalSummary.getTotal();
			String strCalculatedTotal = calculatedAmount.toPlainString();

			// compare both prices
			if (!submitedAmount.equals(strCalculatedTotal)) {
				throw new ConversionException("Payment.amount does not match what the system has calculated "
						+ strCalculatedTotal + " (received " + submitedAmount + ") please recalculate the order and submit again");
			}

			modelOrder.setTotal(calculatedAmount);
			List<com.salesmanager.core.model.order.OrderTotal> totals = orderTotalSummary.getTotals();
			Set<com.salesmanager.core.model.order.OrderTotal> set = new HashSet<com.salesmanager.core.model.order.OrderTotal>();

			if (!CollectionUtils.isEmpty(totals)) {
				for (com.salesmanager.core.model.order.OrderTotal total : totals) {
					total.setOrder(modelOrder);
					set.add(total);
				}
			}
			modelOrder.setOrderTotal(set);

			PersistablePaymentPopulator paymentPopulator = new PersistablePaymentPopulator();
			paymentPopulator.setPricingService(pricingService);
			Payment paymentModel = new Payment();
			paymentPopulator.populate(order.getPayment(), paymentModel, store, language);

			modelOrder.setShoppingCartCode(cart.getShoppingCartCode());

			//lookup existing customer
			//if customer exist then do not set authentication for this customer and send an instructions email
			/** **/
			if(!StringUtils.isBlank(customer.getNick()) && !customer.isAnonymous()) {
				if(order.getCustomerId() == null && (customerFacade.checkIfUserExists(customer.getNick(), store))) {
					customer.setAnonymous(true);
					customer.setNick(null);
					//send email instructions
				}
			}


			//order service
			modelOrder = orderService.processOrder(modelOrder, customer, items, orderTotalSummary, paymentModel, store);

			// update cart
			try {
				cart.setOrderId(modelOrder.getId());
				shoppingCartFacade.saveOrUpdateShoppingCart(cart);
			} catch (Exception e) {
				LOGGER.error("Cannot delete cart " + cart.getId(), e);
			}

			//email management
			if ("true".equals(coreConfiguration.getProperty("ORDER_EMAIL_API"))) {
				// send email
				try {

					notify(modelOrder, customer, store, language, locale);


				} catch (Exception e) {
					LOGGER.error("Cannot send order confirmation email", e);
				}
			}

			return modelOrder;

		} catch (Exception e) {

			throw new ServiceException(e);

		}

	}

	@Async
	private void notify(Order order, Customer customer, MerchantStore store, Language language, Locale locale) throws Exception {

		// send order confirmation email to customer
		emailTemplatesUtils.sendOrderEmail(customer.getEmailAddress(), customer, order, locale,
				language, store, coreConfiguration.getProperty("CONTEXT_PATH"));

		if (orderService.hasDownloadFiles(order)) {
			emailTemplatesUtils.sendOrderDownloadEmail(customer, order, store, locale,
					coreConfiguration.getProperty("CONTEXT_PATH"));
		}

		// send customer credentials

		// send order confirmation email to merchant
		emailTemplatesUtils.sendOrderEmail(store.getStoreEmailAddress(), customer, order, locale,
				language, store, coreConfiguration.getProperty("CONTEXT_PATH"));


	}

	@Override
	public com.salesmanager.shop.model.order.v0.ReadableOrderList getCapturableOrderList(MerchantStore store,
			Date startDate, Date endDate, Language language) throws Exception {

		// get all transactions for the given date
		List<Order> orders = orderService.getCapturableOrders(store, startDate, endDate);

		// ReadableOrderPopulator orderPopulator = new ReadableOrderPopulator();
		Locale locale = LocaleUtils.getLocale(language);
		readableOrderPopulator.setLocale(locale);

		com.salesmanager.shop.model.order.v0.ReadableOrderList returnList = new com.salesmanager.shop.model.order.v0.ReadableOrderList();

		if (CollectionUtils.isEmpty(orders)) {
			returnList.setRecordsTotal(0);
			// returnList.setMessage("No results for store code " + store);
			return null;
		}

		List<com.salesmanager.shop.model.order.v0.ReadableOrder> readableOrders = new ArrayList<com.salesmanager.shop.model.order.v0.ReadableOrder>();
		for (Order order : orders) {
			com.salesmanager.shop.model.order.v0.ReadableOrder readableOrder = new com.salesmanager.shop.model.order.v0.ReadableOrder();
			readableOrderPopulator.populate(order, readableOrder, store, language);
			readableOrders.add(readableOrder);

		}

		returnList.setRecordsTotal(orders.size());
		returnList.setOrders(readableOrders);

		return returnList;
	}

	@Override
	public ReadableTransaction captureOrder(MerchantStore store, Order order, Customer customer, Language language)
			throws Exception {
		Transaction transactionModel = paymentService.processCapturePayment(order, customer, store);

		ReadableTransaction transaction = new ReadableTransaction();
		ReadableTransactionPopulator trxPopulator = new ReadableTransactionPopulator();
		trxPopulator.setOrderService(orderService);
		trxPopulator.setPricingService(pricingService);

		trxPopulator.populate(transactionModel, transaction, store, language);

		return transaction;

	}

	@Override
	public List<ReadableOrderStatusHistory> getReadableOrderHistory(Long orderId, MerchantStore store,
			Language language) {

		Order order = orderService.getOrder(orderId, store);
		if (order == null) {
			throw new ResourceNotFoundException(
					"Order id [" + orderId + "] not found for merchand [" + store.getId() + "]");
		}

		Set<OrderStatusHistory> historyList = order.getOrderHistory();
		List<ReadableOrderStatusHistory> returnList = historyList.stream()
				.filter(history -> history.getEinvoiceEvent() == null).map(this::mapToReadbleOrderStatusHistory)
				.collect(Collectors.toList());
		return returnList;
	}

	ReadableOrderStatusHistory mapToReadbleOrderStatusHistory(OrderStatusHistory source) {
		ReadableOrderStatusHistory readable = new ReadableOrderStatusHistory();
		readable.setComments(source.getComments());
		readable.setDate(DateUtil.formatLongDate(source.getDateAdded()));
		readable.setId(source.getId());
		readable.setOrderId(source.getOrder().getId());
		readable.setOrderStatus(source.getStatus().name());

		return readable;
	}

	@Override
	public void createOrderStatus(PersistableOrderStatusHistory status, Long id, MerchantStore store) {
		Validate.notNull(status, "OrderStatusHistory must not be null");
		Validate.notNull(id, "Order id must not be null");
		Validate.notNull(store, "MerchantStore must not be null");

		// retrieve original order
		Order order = orderService.getOrder(id, store);
		if (order == null) {
			throw new ResourceNotFoundException(
					"Order with id [" + id + "] does not exist for merchant [" + store.getCode() + "]");
		}

		try {
			OrderStatusHistory history = new OrderStatusHistory();
			history.setComments(status.getComments());
			history.setDateAdded(DateUtil.getDate(status.getDate()));
			history.setOrder(order);
			history.setStatus(status.getStatus());

			orderService.addOrderStatusHistory(order, history);

		} catch (Exception e) {
			throw new ServiceRuntimeException("An error occured while converting orderstatushistory", e);
		}

	}

	@Override
	public void updateOrderCustomre(Long orderId, PersistableCustomer customer, MerchantStore store) {
		// TODO Auto-generated method stub

		try {

		//get order by order id
		Order modelOrder = orderService.getOrder(orderId, store);

		if(modelOrder == null) {
			throw new ResourceNotFoundException("Order id [" + orderId + "] not found for store [" + store.getCode() + "]");
		}

		//set customer information
		modelOrder.setCustomerEmailAddress(customer.getEmailAddress());
		modelOrder.setBilling(this.convertBilling(customer.getBilling()));
		modelOrder.setDelivery(this.convertDelivery(customer.getDelivery()));

		orderService.saveOrUpdate(modelOrder);

		} catch(Exception e) {
			throw new ServiceRuntimeException("An error occured while updating order customer", e);
		}

	}

	void validateMalaysiaStates(ShopOrder order, MerchantStore seller, BindingResult result, Map<String, String> messages) {
		var billing = order.getCustomer().getBilling();
		if (!"MY".equals(billing.getCountry()) || billing.getBuyerType() == null
				|| seller.getCountry() == null || !"MY".equals(seller.getCountry().getIsoCode())) return;
		if (MalaysiaState.resolve(seller.getZone(), seller.getStorestateprovince(), seller.getStorecity()) == null) {
			String message = "The Malaysian invoice seller needs a valid state or federal territory in Store Details.";
			result.reject("checkout.malaysia.sellerState", message);
			messages.put("sellerState", message);
		}
		validateMalaysiaAddress(billing, "customer.billing.stateProvince", result, messages);
		if (!order.isShipToBillingAdress()) {
			validateMalaysiaAddress(order.getCustomer().getDelivery(), "customer.delivery.stateProvince", result, messages);
		}
	}

	private static void validateMalaysiaAddress(Address address, String field, BindingResult result, Map<String, String> messages) {
		if (address == null || !"MY".equals(address.getCountry())) return;
		String zone = StringUtils.trimToNull(address.getZone());
		var selected = MalaysiaState.find(zone == null ? address.getStateProvince() : zone);
		if (selected != null && (zone == null || selected.zoneCode().equals(zone))) return;
		String message = "Select a Malaysian state or federal territory.";
		result.rejectValue(field, "checkout.malaysia.state", message);
		messages.put(field, message);
	}

	void validateCheckoutInvoice(ShopOrder order, MerchantStore storefront, BindingResult result, Map<String, String> messages)
			throws ServiceException {
		var seller = taxService.checkoutInvoiceSeller(storefront);
		var buyer = order.getCustomer().getBilling();
		validateGermanyBuyer(buyer, seller, result, messages);
		validateMalaysiaStates(order, seller, result, messages);
		if (result.hasErrors() || buyer.getBuyerType() == null) return;

		String country = buyer.getCountry();
		if ("RS".equals(country)) {
			var config = taxService.getTaxConfiguration(seller);
			try {
				CountryProfileInvoice.validateSeller(Route.SERBIA_B2B, seller, config);
				if (!SerbiaInvoice.validRegistration(config.getEinvoicingSandboxInputs().get(SerbiaInvoice.SELLER_REGISTRATION))) {
					throw new IllegalArgumentException("Set the Serbian seller's eight-digit company registration number.");
				}
			} catch (IllegalArgumentException ex) {
				result.reject("checkout.serbia.seller", ex.getMessage());
				messages.put("invoiceSeller", ex.getMessage());
			}
			return;
		}
		if ("RO".equals(country)) {
			var config = taxService.getTaxConfiguration(seller);
			var route = CountryProfileInvoice.route(country, buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY);
			try {
				CountryProfileInvoice.validateSeller(route, seller, config);
			} catch (IllegalArgumentException ex) {
				result.reject("checkout.romania.seller", ex.getMessage());
				messages.put("invoiceSeller", ex.getMessage());
			}
			return;
		}
		if ("IT".equals(country)) {
			var config = taxService.getTaxConfiguration(seller);
			var route = CountryProfileInvoice.route(country, buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY);
			try {
				CountryProfileInvoice.validateSeller(route, seller, config);
			} catch (IllegalArgumentException ex) {
				result.reject("checkout.italy.seller", ex.getMessage());
				messages.put("invoiceSeller", ex.getMessage());
			}
			try {
				CountryProfileInvoice.italyPaymentMeans(PaymentType.fromString(order.getPaymentMethodType()));
			} catch (IllegalArgumentException ex) {
				result.reject("checkout.italy.payment", ex.getMessage());
				messages.put("invoicePayment", ex.getMessage());
			}
			return;
		}
		if ("NL".equals(country) && buyer.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY) {
			try {
				DutchCheckoutPayment.resolve(PaymentType.fromString(order.getPaymentMethodType()),
						taxService.getTaxConfiguration(seller));
			} catch (IllegalArgumentException ex) {
				result.reject("checkout.netherlands.payment", ex.getMessage());
				messages.put("invoicePayment", ex.getMessage());
			}
			return;
		}
		if ("HR".equals(country) && buyer.getBuyerType() == InvoiceBuyerType.BUSINESS) {
			String registered = HardcodedValueFetcher.sandboxValue(country, "AccountingCustomerPartyVAT");
			if (!CroatiaCheckoutInvoice.sameOib(buyer.getVatNumber(), registered)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Use the Croatia buyer registered in the End2End sandbox profile.");
			}
			if (!CroatiaCheckoutInvoice.validOib(seller.getVatNumber())
					|| CroatiaCheckoutInvoice.sameOib(seller.getVatNumber(), buyer.getVatNumber())) {
				String message = "The Croatian invoice seller needs a valid OIB different from the buyer's.";
				result.reject("checkout.croatia.seller", message);
				messages.put("invoiceSeller", message);
			}
		} else if ("MX".equals(country)) {
			var config = taxService.getTaxConfiguration(seller);
			if (!MexicoCheckoutInvoice.matchesTestParties(seller, buyer.getVatNumber(), buyer.getCompany(),
					buyer.getPostalCode(), field -> HardcodedValueFetcher.sandboxValue(country,
                            MexicoCheckoutInvoice.fiscalField(buyer.getBuyerType(), field), config))) {
				rejectGermanyBuyerField(result, messages, "mexicoCfdiRfc", "Check the Mexico TEST receiver, fiscal registrations, buyer name, fiscal postal codes and seller time zone.");
			}
			if (!PaymentType.MONEYORDER.name().equals(order.getPaymentMethodType())) {
				String message = "Select money order for Mexico CFDI sandbox checkout.";
				result.reject("checkout.mexico.payment", message);
				messages.put("invoicePayment", message);
			}
		}
		if (InvoiceClassificationRule.forRoute(country, buyer.getBuyerType()) == null) return;
		try {
			if (order.getShoppingCartItems() == null || order.getShoppingCartItems().isEmpty()
					|| order.getShoppingCartItems().stream().anyMatch(item -> item == null || item.getProduct() == null)) {
				throw new IllegalArgumentException("Reload your cart to verify invoice product classifications.");
			}
			var skus = order.getShoppingCartItems().stream().map(item -> item.getProduct().getSku()).toList();
			var shipping = order.getShippingSummary();
			var selected = invoiceCodes.resolve(storefront, seller, country, buyer.getBuyerType(),
					taxService.getTaxConfiguration(seller), skus, order.getOrderTotalSummary(),
					StringUtils.defaultIfBlank(shipping == null ? null : shipping.getShippingModule(), order.getShippingModule()));
			if (selected == null) throw new IllegalArgumentException("The invoice route changed. Review your order summary.");
		} catch (IllegalArgumentException ex) {
			result.reject("checkout.invoice.classification", ex.getMessage());
			messages.put("invoiceClassification", ex.getMessage());
		}
	}

	void validateGermanyBuyer(Address billing, MerchantStore store, BindingResult result, Map<String, String> messages)
			throws ServiceException {
		boolean belgium = "BE".equals(billing.getCountry());
		boolean germany = "DE".equals(billing.getCountry());
		boolean slovakia = "SK".equals(billing.getCountry());
		var peppolCountry = PeppolCheckoutInvoice.Country.forCode(billing.getCountry());
		boolean japan = peppolCountry == PeppolCheckoutInvoice.Country.JP;
		boolean spain = peppolCountry == PeppolCheckoutInvoice.Country.ES;
		boolean uae = peppolCountry == PeppolCheckoutInvoice.Country.AE;
		boolean domestic = store.getCountry() != null && billing.getCountry() != null
				&& billing.getCountry().equals(store.getCountry().getIsoCode());
		boolean authority = billing.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY;
		boolean profile = CountryProfileInvoice.supports(billing.getCountry());
		// Use the same seller and route eligibility as the order summary, including non-Peppol formats.
		var options = CheckoutInvoiceOptions.forSeller(billing.getCountry(),
				domestic ? taxService.getTaxConfiguration(store) : null);
		if (authority && !options.government()) {
			rejectGermanyBuyerField(result, messages, "buyerType",
					"Government invoicing is unavailable for this seller and billing country. Review your order summary.");
			return;
		}
		if (!options.enabled()) {
			billing.setBuyerType(null);
			billing.setCompanyRegistrationNumber(null);
			return;
		}
		if (slovakia) {
			validateSlovakiaBuyer(billing, authority, result, messages);
			return;
		}

		if (!options.business() && !authority) {
			billing.setBuyerType(null);
			billing.setBuyerReference(null);
			billing.setCompanyRegistrationNumber(null);
			billing.setLeitwegId(null);
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(null);
			return;
		}
		boolean hasCompany = StringUtils.isNotBlank(billing.getCompany());
		boolean mexico = "MX".equals(billing.getCountry());
		String vat = StringUtils.trimToNull(mexico ? billing.getMexicoCfdiRfc() : billing.getVatNumber());
		boolean hasVat = vat != null && !"n/a".equalsIgnoreCase(vat);
		billing.setVatNumber(hasVat ? vat : null);
		billing.setBuyerReference(authority && !germany || belgium && hasCompany && hasVat
				? StringUtils.trimToNull(billing.getBuyerReference()) : null);
		if (!authority || belgium || peppolCountry != null) {
			billing.setLeitwegId(null);
		}
		if (!authority) {
			billing.setBuyerType(hasCompany && (hasVat || japan || uae) ? InvoiceBuyerType.BUSINESS : null);
		}
		if (!authority && !hasCompany && !hasVat) {
			billing.setCompanyRegistrationNumber(null);
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(null);
			return;
		}
		if (!hasCompany) {
			rejectGermanyBuyerField(result, messages, "company", "Enter the business or public authority name.");
		}
		if (mexico || (!authority && PeppolCheckoutInvoice.hasSeparateBusinessRoute(billing.getCountry()))) {
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(null);
			if (mexico) {
				billing.setBuyerReference(null);
				if (!hasVat || !MexicoCheckoutInvoice.validRfc(vat)) {
					rejectGermanyBuyerField(result, messages, "mexicoCfdiRfc", "Enter the registered Mexican TEST buyer RFC.");
				}
			} else if ("HR".equals(billing.getCountry())) {
				if (!hasVat || !CroatiaCheckoutInvoice.validOib(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the Croatian buyer's valid 11-digit OIB.");
				}
			} else if ("FR".equals(billing.getCountry()) && !PeppolCheckoutInvoice.validVat("FR", vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a French VAT number with the FR prefix and nine-digit SIREN.");
			} else if (!hasVat) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the VAT number for the business.");
			}
			return;
		}
		if (profile && "RO".equals(billing.getCountry())) {
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(null);
			if (authority || hasCompany || hasVat) {
				if (!RomaniaInvoice.validBuyerTaxId(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the buyer's RO VAT ID or unprefixed fiscal code.");
				} else {
					billing.setVatNumber(RomaniaInvoice.taxId(vat));
				}
				try {
					RomaniaInvoice.validateAddress(billing.getAddress(), billing.getCity(), billing.getPostalCode(),
							billing.getZone(), StringUtils.defaultIfBlank(billing.getStateProvince(), billing.getBilstateOther()));
				} catch (IllegalArgumentException ex) {
					rejectGermanyBuyerField(result, messages, "address", ex.getMessage());
				}
				if (authority && billing.getBuyerReference() == null) {
					rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the buyer reference supplied by the public authority.");
				}
			}
			return;
		}
		if (profile && "RS".equals(billing.getCountry())) {
			if (!SerbiaInvoice.validVat(vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the Serbian VAT ID as RS followed by the nine-digit PIB.");
			} else {
				billing.setPeppolScheme(SerbiaInvoice.ENDPOINT_SCHEME);
				billing.setPeppolEndpoint(vat.trim().substring(2));
			}
			billing.setCompanyRegistrationNumber(StringUtils.trimToNull(billing.getCompanyRegistrationNumber()));
			if (!SerbiaInvoice.validRegistration(billing.getCompanyRegistrationNumber())) {
				rejectGermanyBuyerField(result, messages, "companyRegistrationNumber", "Enter the eight-digit Serbian company registration number.");
			}
			if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity(), billing.getPostalCode())) {
				rejectGermanyBuyerField(result, messages, "address", "Enter the Serbian billing street, city and postal code.");
			}
			return;
		}
		if (profile && "IT".equals(billing.getCountry())) {
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(CountryProfileInvoice.italyIdentifier(billing.getPeppolEndpoint()));
			if (!CountryProfileInvoice.italyVat(vat) && !CountryProfileInvoice.italyFiscalCode(vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the Italian VAT ID with its IT prefix, or a fiscal code.");
			}
			if (!CountryProfileInvoice.italySdi(authority, billing.getPeppolEndpoint())) {
				rejectGermanyBuyerField(result, messages, "peppolEndpoint", authority
						? "Enter the six-character SdI office code." : "Enter the seven-character SdI recipient code (0000000 if there is no accredited channel).");
			}
			if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity())
					|| !StringUtils.trimToEmpty(billing.getPostalCode()).matches("[0-9]{5}")) {
				rejectGermanyBuyerField(result, messages, "address", "Enter the Italian billing street, city and five-digit postal code.");
			}
			return;
		}
		boolean swedishAuthority = authority && "SE".equals(billing.getCountry());
		if (!japan && !uae && (!authority || (profile && !swedishAuthority)) && !hasVat) {
			rejectGermanyBuyerField(result, messages, "vatNumber",
					profile ? "Enter the buyer’s tax ID." : "Enter the VAT number for the business.");
		}
		if (profile) {
			if (swedishAuthority) {
				if (hasVat && !CountryProfileInvoice.swedishVat(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a Swedish VAT ID (SE followed by 12 digits).");
				}
				if (!CountryProfileInvoice.validEndpoint("SE", billing.getPeppolScheme(), billing.getPeppolEndpoint())) {
					rejectGermanyBuyerField(result, messages, "peppolEndpoint", "Enter 0007 with a ten-digit organisation number or 0088 with a thirteen-digit GLN.");
				}
				if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity(), billing.getPostalCode())) {
					rejectGermanyBuyerField(result, messages, "address", "Enter the authority street, city and postal code.");
				}
			} else if ("PT".equals(billing.getCountry())) {
				billing.setPeppolScheme(null);
				billing.setPeppolEndpoint(null);
				if (hasVat && !PortugalInvoice.validVat(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a valid Portuguese VAT ID beginning with PT.");
				}
				if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity())
						|| !PortugalInvoice.validPostalCode(billing.getPostalCode())) {
					rejectGermanyBuyerField(result, messages, "address", "Enter the authority street, city and postal code (1234-567).");
				}
			} else if ("GR".equals(billing.getCountry())) {
				if (hasVat && !GreeceInvoice.validVat(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a valid Greek VAT ID beginning with EL.");
				}
				if (!CountryProfileInvoice.validEndpoint("GR", billing.getPeppolScheme(), billing.getPeppolEndpoint())) {
					rejectGermanyBuyerField(result, messages, "peppolEndpoint", "Enter the authority's 9933 endpoint as a nine-digit Greek TIN without EL.");
				}
				if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity(), billing.getPostalCode())) {
					rejectGermanyBuyerField(result, messages, "address", "Enter the authority street, city and postal code.");
				}
			} else if ("NL".equals(billing.getCountry())) {
				if (hasVat && !CountryProfileInvoice.dutchVat(vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a Dutch VAT number such as NL123456789B01.");
				} else if (hasVat) {
					try {
						CountryProfileInvoice.validateDutchBuyer(billing.getPeppolScheme(), billing.getPeppolEndpoint(), vat);
					} catch (IllegalArgumentException e) {
						rejectGermanyBuyerField(result, messages, "peppolEndpoint", e.getMessage());
					}
				}
			} else if (!CountryProfileInvoice.hasEndpoints(billing.getCountry())) {
				billing.setPeppolScheme(null);
				billing.setPeppolEndpoint(null);
			} else if (!CountryProfileInvoice.validEndpoint(billing.getCountry(), billing.getPeppolScheme(), billing.getPeppolEndpoint())) {
				rejectGermanyBuyerField(result, messages, "peppolEndpoint", "Enter the four-digit scheme and the registered buyer endpoint.");
			}
			if (authority && billing.getBuyerReference() == null) {
				rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the buyer reference supplied by the public authority.");
			}
			return;
		}
		if (spain && authority) {
			billing.setPeppolScheme(null);
			billing.setPeppolEndpoint(null);
			if (!hasVat || !PeppolCheckoutInvoice.validVat("ES", vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the Spanish authority tax ID starting with ES for FacturaE.");
			}
			if (billing.getBuyerReference() == null) {
				rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the buyer reference supplied by the public authority.");
			}
			return;
		}
		boolean validEndpoint = switch (billing.getCountry()) {
			case "BE" -> BelgiumInvoice.validEndpoint(billing.getPeppolScheme(), billing.getPeppolEndpoint());
			case "DE" -> GermanyInvoice.validEndpoint(billing.getPeppolScheme(), billing.getPeppolEndpoint());
			case "DK" -> PeppolCheckoutInvoice.validDenmarkEndpoint(authority ? Route.DENMARK_B2G : Route.DENMARK_B2B,
					billing.getPeppolScheme(), billing.getPeppolEndpoint());
			default -> PeppolCheckoutInvoice.validBuyerEndpoint(peppolCountry, billing.getPeppolScheme(), billing.getPeppolEndpoint());
		};
		if ((authority || hasCompany && (hasVat || japan || uae)) && !validEndpoint) {
			String message = switch (billing.getCountry()) {
				case "AU" -> "Enter scheme 0151 and the authority’s registered 11-digit ABN endpoint.";
				case "BE" -> "Enter the registered Belgian Peppol endpoint using enterprise number (0208), VAT number (9925), or GLN (0088).";
				case "FR" -> "Enter scheme 0225 and the authority address in SIREN_SIRET format.";
				case "AE" -> "Enter scheme 0235 and the buyer's 10-digit Peppol endpoint.";
				case "JP" -> "Enter the registered corporate number (0188) or qualified invoice registration (0221).";
				case "IS" -> "Enter scheme 0196 and the 10-digit Icelandic legal registration number for the buyer.";
				case "NO" -> "Enter scheme 0192 and the buyer's 9-digit organization number.";
				case "DK" -> authority ? "Enter a registered Danish CVR (0184), GLN (0088) or DIGSTORG (0198) endpoint."
						: "Enter a registered Danish CVR (0184) or GLN (0088) endpoint.";
				default -> "Enter a four-digit Peppol scheme and the buyer endpoint ID.";
			};
			rejectGermanyBuyerField(result, messages, "peppolEndpoint", message);
		}
		if (belgium) {
			if (authority && billing.getBuyerReference() == null) {
				rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the buyer reference supplied by the public authority.");
			}
			if (hasVat && !BelgiumInvoice.validVat(vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter a Belgian VAT number with valid check digits.");
			}
			return;
		}
		if (peppolCountry != null) {
			if (japan) {
				if (hasVat && !PeppolCheckoutInvoice.validVat("JP", vat)) {
					rejectGermanyBuyerField(result, messages, "vatNumber", "Enter T followed by 13 digits for the Japanese qualified invoice registration.");
				}
				if (StringUtils.isAnyBlank(billing.getAddress(), billing.getCity(), billing.getPostalCode())) {
					rejectGermanyBuyerField(result, messages, "address", "Enter the Japanese billing street, city and postal code.");
				}
			}
			if (peppolCountry == PeppolCheckoutInvoice.Country.AU && hasVat && !PeppolCheckoutInvoice.validVat("AU", vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter the authority’s legal ABN, including its check digits.");
			}
			if (peppolCountry == PeppolCheckoutInvoice.Country.IS && hasVat && !PeppolCheckoutInvoice.validVat("IS", vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter IS followed by five or six digits.");
			}
			if (peppolCountry == PeppolCheckoutInvoice.Country.DK && hasVat && !PeppolCheckoutInvoice.validVat("DK", vat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Enter DK followed by eight digits.");
			}
			if (authority && "FR".equals(billing.getCountry()) && StringUtils.length(billing.getBuyerReference()) > 50) {
				rejectGermanyBuyerField(result, messages, "buyerReference", "Enter a purchase order of at most 50 characters.");
			}
			if (authority && billing.getBuyerReference() == null) {
				rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the buyer reference supplied by the public authority.");
			}
			if ((uae && validEndpoint && !PeppolCheckoutInvoice.validUaeBuyerTax(billing.getPeppolEndpoint(), vat))
					|| (hasVat && spain && !PeppolCheckoutInvoice.validVat("ES", vat))) {
				rejectGermanyBuyerField(result, messages, "vatNumber",
						uae ? "Enter a 15-digit TRN starting with 1 and ending with 03. A TRN is required for endpoints that do not start with 1." : "Enter the Spanish VAT number starting with ES.");
			}
			return;
		}
		if (authority && !GermanyInvoice.validLeitwegId(billing.getLeitwegId())) {
			rejectGermanyBuyerField(result, messages, "leitwegId", "Enter the Leitweg-ID supplied by the public authority, including its check digits.");
		} else if (authority) {
			billing.setLeitwegId(billing.getLeitwegId().trim().toUpperCase(Locale.ROOT));
		}
	}

	@Override
	public void validateGermanCheckoutVat(ShopOrder order, Boolean verifiedVat, BindingResult result, Map<String, String> messages) {
		Address billing = order.getCustomer().getBilling();
		var delivery = order.getCustomer().getDelivery();
		if (billing.getBuyerType() == InvoiceBuyerType.PUBLIC_AUTHORITY && order.isShipToDeliveryAddress()
				&& delivery != null && StringUtils.isNotBlank(delivery.getCountry())
				&& !delivery.getCountry().equals(billing.getCountry())) {
			rejectGermanyBuyerField(result, messages, "buyerType",
					"Government invoicing requires delivery in the seller's country.");
		}
		if (billing.getBuyerType() == InvoiceBuyerType.BUSINESS) {
			if (List.of("AE", "JP", "MX", "MY", "SA", "RS").contains(billing.getCountry())) {
				billing.setIsVatValid(null);
				return;
			}
			if ("SK".equals(billing.getCountry()) && StringUtils.isBlank(billing.getVatNumber())) {
				billing.setIsVatValid(null);
				return;
			}
			billing.setIsVatValid(verifiedVat == null ? null : verifiedVat.toString());
			if (!Boolean.TRUE.equals(verifiedVat)) {
				rejectGermanyBuyerField(result, messages, "vatNumber", "Verify the VAT number before completing a business purchase.");
			}
		}
	}

	private void validateSlovakiaBuyer(Address billing, boolean authority, BindingResult result, Map<String, String> messages) {
		String vat = StringUtils.deleteWhitespace(StringUtils.trimToEmpty(billing.getVatNumber())).toUpperCase(Locale.ROOT);
		String dic = StringUtils.deleteWhitespace(StringUtils.trimToEmpty(billing.getPeppolEndpoint()));
		boolean hasVat = !vat.isEmpty() && !"N/A".equals(vat);
		boolean organization = authority || StringUtils.isNotBlank(billing.getCompany()) || hasVat || !dic.isEmpty();
		billing.setBuyerType(authority ? InvoiceBuyerType.PUBLIC_AUTHORITY : organization ? InvoiceBuyerType.BUSINESS : null);
		billing.setVatNumber(hasVat ? vat : null);
		billing.setPeppolScheme(organization ? SlovakiaInvoice.DIC_SCHEME : null);
		billing.setPeppolEndpoint(organization ? dic : null);
		billing.setLeitwegId(null);
		billing.setBuyerReference(authority ? StringUtils.trimToNull(billing.getBuyerReference()) : null);
		if (authority && billing.getBuyerReference() == null) {
			rejectGermanyBuyerField(result, messages, "buyerReference", "Enter the public authority buyer reference.");
		}
		if (organization && StringUtils.isBlank(billing.getCompany())) {
			rejectGermanyBuyerField(result, messages, "company", authority ? "Enter the public authority name." : "Enter the business name.");
		}
		if (organization && !SlovakiaInvoice.validDic(dic)) {
			rejectGermanyBuyerField(result, messages, "peppolEndpoint", "Enter a valid 10-digit Slovak tax identification number (DIČ).");
		}
		if (hasVat && !SlovakiaInvoice.validVat(vat)) {
			rejectGermanyBuyerField(result, messages, "vatNumber", "Enter SK followed by the 10-digit Slovak VAT number (IČ DPH).");
		}
	}

	private void rejectGermanyBuyerField(BindingResult result, Map<String, String> messages, String name, String message) {
		String path = "customer.billing." + name;
		result.rejectValue(path, "checkout.germany." + name, message);
		messages.put(path, message);
	}

	private Billing convertBilling(Address source) throws ServiceException {
		Billing target = new Billing();
        target.setCity(source.getCity());
        target.setCompany(source.getCompany());
        target.setFirstName(source.getFirstName());
        target.setLastName(source.getLastName());
        target.setPostalCode(source.getPostalCode());
        target.setTelephone(source.getPhone());
        target.setAddress(source.getAddress());
		target.setVatNumber(source.getVatNumber());
		target.setBuyerType(source.getBuyerType());
		target.setPeppolScheme(source.getPeppolScheme());
		target.setPeppolEndpoint(source.getPeppolEndpoint());
		target.setLeitwegId(source.getLeitwegId());
		target.setBuyerReference(source.getBuyerReference());
		target.setCompanyRegistrationNumber("RS".equals(source.getCountry()) ? source.getCompanyRegistrationNumber() : null);
		target.setIsVatValid(source.getIsVatValid());
        if(source.getCountry()!=null) {
        	target.setCountry(countryService.getByCode(source.getCountry()));
        }

        if(source.getZone()!=null) {
            target.setZone(zoneService.getByCode(source.getZone()));
        }
        target.setState("RO".equals(source.getCountry())
                ? StringUtils.firstNonBlank(source.getStateProvince(), source.getBilstateOther(), source.getZone())
                : source.getBilstateOther());

        return target;
	}

	private Delivery convertDelivery(Address source) throws ServiceException {
		Delivery target = new Delivery();
        target.setCity(source.getCity());
        target.setCompany(source.getCompany());
        target.setFirstName(source.getFirstName());
        target.setLastName(source.getLastName());
        target.setPostalCode(source.getPostalCode());
        target.setTelephone(source.getPhone());
        target.setAddress(source.getAddress());
        if(source.getCountry()!=null) {
        	target.setCountry(countryService.getByCode(source.getCountry()));
        }

        if(source.getZone()!=null) {
            target.setZone(zoneService.getByCode(source.getZone()));
        }
        target.setState(source.getBilstateOther());

        return target;
	}

	@Override
	public TransactionType nextTransaction(Long orderId, MerchantStore store) {

		try {

			Order modelOrder = orderService.getOrder(orderId, store);

			if(modelOrder == null) {
				throw new ResourceNotFoundException("Order id [" + orderId + "] not found for store [" + store.getCode() + "]");
			}

			Transaction last = transactionService.lastTransaction(modelOrder, store);

			if(last.getTransactionType().name().equals(TransactionType.AUTHORIZE.name())) {
				return TransactionType.CAPTURE;
			} else if(last.getTransactionType().name().equals(TransactionType.AUTHORIZECAPTURE.name())) {
				return TransactionType.REFUND;
			} else if(last.getTransactionType().name().equals(TransactionType.CAPTURE.name())) {
				return TransactionType.REFUND;
			} else if(last.getTransactionType().name().equals(TransactionType.REFUND.name())) {
				return TransactionType.OK;
			} else {
				return TransactionType.OK;
			}


		} catch(Exception e) {
			throw new ServiceRuntimeException("Error while getting last transaction for order [" + orderId + "]",e);
		}


	}

	@Override
	public List<ReadableTransaction> listTransactions(Long orderId, MerchantStore store) {
		Validate.notNull(orderId, "orderId must not be null");
		Validate.notNull(store, "MerchantStore must not be null");
		List<ReadableTransaction> trx = new ArrayList<ReadableTransaction>();
		try {
			Order modelOrder = orderService.getOrder(orderId, store);

			if(modelOrder == null) {
				throw new ResourceNotFoundException("Order id [" + orderId + "] not found for store [" + store.getCode() + "]");
			}

			List<Transaction> transactions = transactionService.listTransactions(modelOrder);

			ReadableTransaction transaction = null;
			ReadableTransactionPopulator trxPopulator = null;

			for(Transaction tr : transactions) {
				transaction = new ReadableTransaction();
				trxPopulator = new ReadableTransactionPopulator();

				trxPopulator.setOrderService(orderService);
				trxPopulator.setPricingService(pricingService);

				trxPopulator.populate(tr, transaction, store, store.getDefaultLanguage());
				trx.add(transaction);
			}

			return trx;

		} catch(Exception e) {
			LOGGER.error("Error while getting transactions for order [" + orderId + "] and store code [" + store.getCode() + "]");
			throw new ServiceRuntimeException("Error while getting transactions for order [" + orderId + "] and store code [" + store.getCode() + "]");
		}

	}

	@Override
	public void updateOrderStatus(Order order, OrderStatus newStatus, MerchantStore store) {

		// make sure we are changing to different that current status
		if (order.getStatus().equals(newStatus)) {
			return; // we have the same status, lets just return
		}
		OrderStatus oldStatus = order.getStatus();
		order.setStatus(newStatus);
		OrderStatusHistory history = new OrderStatusHistory();

		history.setComments( messages.getMessage("email.order.status.changed", new String[] {oldStatus.name(),
				newStatus.name()}, LocaleUtils.getLocale(store)));
		history.setCustomerNotified(0);
		history.setStatus(newStatus);
		history.setDateAdded(new Date() );

		try {
			orderService.addOrderStatusHistory(order, history);
		} catch (ServiceException e) {
			e.printStackTrace();
		}

	}
}
