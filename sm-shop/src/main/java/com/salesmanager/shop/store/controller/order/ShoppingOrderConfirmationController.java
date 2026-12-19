package com.salesmanager.shop.store.controller.order;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.product.PricingService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.common.ExternalApiTrace;
import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.order.CheckoutVrblDraft;
import com.salesmanager.core.business.services.order.orderproduct.OrderProductDownloadService;
import com.salesmanager.core.business.services.payments.PaymentService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.shoppingcart.ShoppingCartService;
import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderproduct.OrderProductDownload;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.model.order.ReadableOrderProductDownload;
import com.salesmanager.shop.model.order.v0.ReadableOrder;
import com.salesmanager.shop.populator.order.ReadableOrderProductDownloadPopulator;
import com.salesmanager.shop.store.controller.AbstractController;
import com.salesmanager.shop.store.controller.ControllerConstants;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import com.salesmanager.shop.store.controller.order.facade.OrderFacade;
import com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacade;
import com.salesmanager.shop.utils.LabelUtils;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Controller
@RequestMapping(Constants.SHOP_URI+"/order")
public class ShoppingOrderConfirmationController extends AbstractController {
	
	@Inject
	private ShoppingCartFacade shoppingCartFacade;
	
    @Inject
    private ShoppingCartService shoppingCartService;
	

	
	@Inject
	private PaymentService paymentService;
	
	@Inject
	private ShippingService shippingService;
	

	@Inject
	private OrderService orderService;

	@Inject
	private CustomerService customerService;

	@Inject
	private TaxServiceVtx taxService;

	@Inject
	private VertexEInvoiceDocuments electronicInvoices;

	@Inject
	private VertexFranceSandbox franceSandbox;
	
	@Inject
	private ProductService productService;
	
	@Inject
	private CountryService countryService;
	
	@Inject
	private ZoneService zoneService;
	
	@Inject
	private OrderFacade orderFacade;
	
	@Inject
	private LabelUtils messages;
	
	@Inject
	private PricingService pricingService;

    @Inject
    private  CustomerFacade customerFacade;
	
	@Inject
    private AuthenticationManager customerAuthenticationManager;
	
	@Inject
	private OrderProductDownloadService orderProdctDownloadService;

	/**
	 * Invoked once the payment is complete and order is fulfilled
	 * @param model
	 * @param request
	 * @param response
	 * @param locale
	 * @return
	 * @throws Exception
	 */
	@RequestMapping("/confirmation.html")
	public String displayConfirmation(Model model, HttpServletRequest request, HttpServletResponse response, Locale locale,
			@RequestParam(name = "orderId", required = false) Long requestedOrder) throws Exception {

		Language language = (Language)request.getAttribute("LANGUAGE");
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.MERCHANT_STORE);

		boolean revisit = requestedOrder != null;
		Long orderId = revisit ? requestedOrder : super.getSessionAttribute(Constants.ORDER_ID, request);
		Order order = orderId == null ? null : confirmationOrder(orderId, request, true);
		if (order == null) {
			return "redirect:" + Constants.SHOP_URI;
		}
		model.addAttribute("orderConfirmationRevisit", revisit);
		if (!revisit) {
			if (super.getSessionAttribute(Constants.ORDER_ID_TOKEN, request) != null) {
				model.addAttribute("confirmation", "confirmation");
			}
			super.removeAttribute(Constants.ORDER_ID_TOKEN, request);
		}
		
		
        String[] orderMessageParams = {store.getStorename()};
        String orderMessage = messages.getMessage("label.checkout.text", orderMessageParams, locale);
		model.addAttribute("ordermessage", orderMessage);
		
		response.setHeader("Cache-Control", "no-store");
		var calls = new ArrayList<>(CheckoutApiTraceInterceptor.orderCalls(request, store.getId(), orderId));
		if (order.getEInvoiceRestCall() != null) calls.add(order.getEInvoiceRestCall());
		model.addAttribute("orderCompleteRestCalls", calls);
		OrderInvoiceView.add(model, orderService, order);
		model.addAttribute("orderemail", order.getCustomerEmailAddress());

		model.addAttribute("orderInvoiceUrl", order.getInvoiceUrl());

		ReadableOrder readableOrder = orderFacade.getReadableOrder(orderId, store, language);

		// The order keeps the checkout address even for guests without a customer profile.
		var billing = readableOrder.getBilling();
		if (billing != null && billing.getCountry() != null) {
			Country country = countryService.getCountriesMap(language).get(billing.getCountry());
			if (country != null) billing.setCountry(country.getName());
		}
		if (billing != null && billing.getZone() != null) {
			Zone zone = zoneService.getZones(language).get(billing.getZone());
			if (zone != null) billing.setZone(zone.getName());
		}

		model.addAttribute("order",readableOrder);
		
		//check if any downloads exist for this order
		List<OrderProductDownload> orderProductDownloads = orderProdctDownloadService.getByOrderId(order.getId());
		if(CollectionUtils.isNotEmpty(orderProductDownloads)) {
			ReadableOrderProductDownloadPopulator populator = new ReadableOrderProductDownloadPopulator();
			List<ReadableOrderProductDownload> downloads = new ArrayList<ReadableOrderProductDownload>();
			for(OrderProductDownload download : orderProductDownloads) {
				ReadableOrderProductDownload view = new ReadableOrderProductDownload();
				populator.populate(download, view,  store, language);
				downloads.add(view);
			}
			model.addAttribute("downloads", downloads);
		}
		
		
		/** template **/
		StringBuilder template = new StringBuilder().append(ControllerConstants.Tiles.Checkout.CONFIRMATION_STRING).append(".").append(store.getStoreTemplate());
		return template.toString();

		
	}

	@GetMapping(value = "/{orderId}/einvoice-status.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, Object>> eInvoiceStatus(@PathVariable Long orderId, HttpServletRequest request,
			HttpServletResponse response, Locale locale) {
		response.setHeader("Cache-Control", "no-store");
		Order order = confirmationOrder(orderId, request, false);
		if (order == null) {
			return ResponseEntity.notFound().build();
		}
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.MERCHANT_STORE);
		var sandboxMessage = SandboxInvoiceReference.parse(order.getEInvoiceId());
		UUID documentId = VertexEInvoiceDocuments.documentId(order.getEInvoiceId());
		if (sandboxMessage == null && documentId == null) {
			return ResponseEntity.notFound().build();
		}
		try {
			if (sandboxMessage != null) {
				var stage = sandboxMessage.route().customerRevisit() ? franceSandbox.messageStatus(sandboxMessage)
						: franceSandbox.messageStatus(sandboxMessage.messageId());
				if (sandboxMessage.route().customerRevisit()) {
					orderService.recordSandboxStatus(orderId, store, sandboxMessage, stage);
				} else {
					orderService.recordFranceSandboxStatus(orderId, store, sandboxMessage.messageId(), stage);
				}
				return ResponseEntity.ok(Map.of("state", stage.state(), "label", stage.label(), "terminal", stage.terminal(),
						"restCalls", ExternalApiTrace.snapshot()));
			}
			String state = electronicInvoices.status(taxService.getTaxConfiguration(order.invoiceSeller()), documentId)
					.name().toLowerCase(Locale.ROOT).replace('_', '-');
			String label = messages.getMessage("label.checkout.einvoice.status." + state, locale);
			return ResponseEntity.ok(Map.of("state", state, "label", label, "restCalls", ExternalApiTrace.snapshot()));
		} catch (IOException | ServiceException e) {
			var calls = ExternalApiTrace.snapshot();
			return calls.isEmpty() ? ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build()
					: ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("restCalls", calls));
		}
	}

	@GetMapping(value = "/{orderId}/einvoice-rest-calls.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<List<String>> eInvoiceRestCalls(@PathVariable Long orderId, HttpServletRequest request,
			HttpServletResponse response) {
		response.setHeader("Cache-Control", "no-store");
		Order order = confirmationOrder(orderId, request, true);
		var sandboxMessage = order == null ? null : SandboxInvoiceReference.parse(order.getEInvoiceId());
		if (sandboxMessage == null) {
			return ResponseEntity.notFound().build();
		}
		try {
			String documents = sandboxMessage.route().customerRevisit() ? franceSandbox.documentExchange(sandboxMessage)
					: franceSandbox.documentExchange(sandboxMessage.messageId());
			var calls = new ArrayList<>(ExternalApiTrace.snapshot());
			// The detailed archive card already describes the last HTTP request.
			if (!calls.isEmpty()) calls.removeLast();
			calls.add(documents);
			return ResponseEntity.ok(calls);
		} catch (IOException e) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ExternalApiTrace.snapshot());
		}
	}

	@GetMapping("/{orderId}/vrbl.xml")
	public ResponseEntity<Resource> downloadVrbl(@PathVariable Long orderId, HttpServletRequest request) {
		Order order = confirmationOrder(orderId, request, false);
		if (order == null) return ResponseEntity.notFound().build();
		var file = CheckoutVrblDraft.find(order);
		if (file != null) return vrblAttachment(orderId, new FileSystemResource(file));
		var reference = SandboxInvoiceReference.parse(order.getEInvoiceId());
		if (reference == null || !reference.route().customerRevisit()) return ResponseEntity.notFound().build();
		try {
			byte[] xml = franceSandbox.originalVrbl(reference);
			return xml == null ? ResponseEntity.notFound().build() : vrblAttachment(orderId, new ByteArrayResource(xml));
		} catch (IOException e) {
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore()).build();
		}
	}

	private static ResponseEntity<Resource> vrblAttachment(Long orderId, Resource xml) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_XML)
				.headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
						.filename("order-" + orderId + "-vrbl.xml").build()))
				.body(xml);
	}
	
	private Order confirmationOrder(Long orderId, HttpServletRequest request, boolean requireRevisitableSandbox) {
		Long sessionOrder = super.getSessionAttribute(Constants.ORDER_ID, request);
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.MERCHANT_STORE);
		boolean currentCheckout = orderId.equals(sessionOrder);
		boolean authenticatedCustomer = request.isUserInRole("AUTH_CUSTOMER") && request.getRemoteUser() != null;
		if (store == null || store.getId() == null || (!currentCheckout && !authenticatedCustomer)) {
			return null;
		}
		Order order = orderService.getById(orderId);
		if (order == null || order.getMerchant() == null || !store.getId().equals(order.getMerchant().getId())) {
			return null;
		}
		if (currentCheckout) return order;

		var sandbox = SandboxInvoiceReference.parse(order.getEInvoiceId());
		if (order.getCustomerId() == null || (requireRevisitableSandbox && (sandbox == null || !sandbox.route().customerRevisit()))) return null;
		var customer = customerService.getByNick(request.getRemoteUser(), store.getId());
		return customer != null && order.getCustomerId().equals(customer.getId()) ? order : null;
	}

}
