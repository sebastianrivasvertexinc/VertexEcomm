package com.salesmanager.shop.admin.controller.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration.AddressSource;
import com.salesmanager.shop.admin.controller.products.VertexProductCategorization;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.utils.OseriesConfigurationUrl;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.util.WebUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.net.URI;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

@Controller
public class TaxConfigurationController {
	private static final String FRANCE_SANDBOX_SESSION = TaxConfigurationController.class.getName()
			+ ".franceSandbox." + VertexFranceSandbox.DEFAULT_PROFILE;
	private static final String EINVOICING_PATH = "/admin/tax/e-invoicing";
	private static final String EINVOICING_VIEW = "admin-e-invoicing";
	private static final List<String> EINVOICING_FIELDS = List.of("taxEinvURL", "taxEinvClientId", "taxEinvClientSecret",
			"germanySandboxB2b.senderId", "germanySandboxB2b.peppolScheme", "germanySandboxB2b.peppolEndpoint",
			"germanySandboxB2g.senderId", "germanySandboxB2g.peppolScheme", "germanySandboxB2g.peppolEndpoint",
			"germanySandboxLeitwegId");
	private static final List<EinvoicingCountryTab> EINVOICING_COUNTRIES = Stream.of(
			new EinvoicingCountryTab("DE", "Germany", "einvoicing-germany"),
			new EinvoicingCountryTab("FR", "France", "einvoicing-france"),
			new EinvoicingCountryTab("BE", "Belgium", "einvoicing-belgium"),
			new EinvoicingCountryTab("HR", "Croatia", "einvoicing-croatia"),
			new EinvoicingCountryTab("SK", "Slovakia", "einvoicing-slovakia"),
			new EinvoicingCountryTab("PL", "Poland", "einvoicing-poland"),
			new EinvoicingCountryTab("US", "United States", "einvoicing-us"))
			.sorted(Comparator.comparing((EinvoicingCountryTab tab) -> !"US".equals(tab.code()))
					.thenComparing(EinvoicingCountryTab::label, String.CASE_INSENSITIVE_ORDER))
			.toList();

	public record EinvoicingCountryTab(String code, String label, String panelId) {
		public String flagCode() {
			return code.toLowerCase(Locale.ROOT);
		}
	}
	private static final List<String> BELGIUM_DRAFT_FIELDS = List.of("belgiumInvoicePreview", "belgiumInvoiceSender",
			"belgiumSellerPeppolScheme", "belgiumSellerPeppolEndpoint", "belgiumPayeeIban");
	private static final List<String> SLOVAKIA_DRAFT_FIELDS = List.of("slovakiaInvoicePreview", "slovakiaInvoiceSender",
			"slovakiaSellerDic", "slovakiaPayeeIban", "slovakiaSandboxBuyerDic");
	private static final List<String> CROATIA_CHECKOUT_FIELDS = List.of("croatiaCheckoutSandbox", "croatiaCheckoutKpd");
	private static final List<String> GERMANY_DRAFT_FIELDS = List.of("germanyInvoicePreview", "germanyInvoiceSender",
			"germanySellerPeppolScheme", "germanySellerPeppolEndpoint", "germanyPayeeIban");
	
	@Inject
	private TaxService taxService = null;

	@Inject
	private MerchantStoreService merchantStoreService;

	@Inject
	private VertexProductCategorization vertex;

	@Inject
	private VertexFranceSandbox franceSandbox;

	@Inject
	private OrderService orderService;

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = EINVOICING_PATH + "/sandbox.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> submitStoreSandbox(@RequestParam Route route,
			@RequestParam(required = false) String senderId, @RequestParam(required = false) String sellerVatId,
			@RequestParam(required = false) String buyerNip, @RequestParam(required = false) String buyerOib,
			@RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		HttpSession session = request.getSession(false);
		if (!isStoreCountry(store, route.country()) || session == null || sandboxSession(request, store, token) == null
				|| request.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open the matching merchant store before sending a sandbox invoice.");
		}
		try {
			var configuration = taxService.getTaxConfiguration(store);
			var sample = switch (route) {
				case POLAND_B2B -> franceSandbox.submitStoreSample(route, store, configuration, senderId, sellerVatId, buyerNip);
				case CROATIA_B2B -> franceSandbox.submitStoreSample(route, store, configuration, senderId, sellerVatId, buyerOib);
				default -> franceSandbox.submitStoreSample(route, store, configuration,
						route == Route.FRANCE_PEPPOL ? senderId : null, sellerVatId);
			};
			var receipt = sample.receipt();
			synchronized (session) {
				if (sandboxSession(request, store, token) != null) {
					session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token,
							receipt.messageId(), null, receipt.restCall(), route, sample.buyerReference(), sample.sender(), sample.slovakEndpoints()));
				}
			}
			Map<String, String> response = new LinkedHashMap<>(Map.of(
					"messageId", receipt.messageId().toString(), "buyerReference", sample.buyerReference(),
					"message", "Synthetic invoice queued in the Vertex sandbox."));
			if (sample.slovakEndpoints() != null) {
				response.put("sellerPeppolEndpoint", sample.slovakEndpoints().seller());
				response.put("buyerPeppolEndpoint", sample.slovakEndpoints().buyer());
			}
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "Sandbox submission could not be confirmed. Check the End2End profile and sandbox access.");
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = EINVOICING_PATH + "/sandbox.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> storeSandboxStatus(@RequestParam Route route,
			@RequestParam UUID messageId, @RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) {
		var store = einvoicingStore(request);
		var sandbox = sandboxSession(request, store, token);
		if (sandbox == null || sandbox.route() != route || !isStoreCountry(store, route.country())
				|| !messageId.equals(sandbox.messageId())) {
			return sandboxResponse(HttpStatus.NOT_FOUND, "Send a sample on this route before checking its status.");
		}
		try {
			var reference = new SandboxInvoiceReference(route, messageId);
			if (route == Route.CROATIA_B2B) {
				var croatia = franceSandbox.croatiaStatus(messageId);
				var status = croatia.messageStatus();
				String message = croatia.errorCode().isEmpty() ? status.label()
						: status.label() + " (Vertex code " + croatia.errorCode() + ").";
				return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
						"messageId", messageId.toString(), "state", status.state(), "message", message,
						"terminal", Boolean.toString(croatia.terminal()), "buyerDelivery", croatia.buyerDelivery(),
						"fiscalisation", croatia.fiscalisation(), "eReporting", croatia.eReporting()));
			}
			var status = franceSandbox.messageStatus(reference);
			if (sandbox.linkedOrderId() != null) {
				orderService.recordSandboxStatus(sandbox.linkedOrderId(), store, reference, status);
			}
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
					"messageId", messageId.toString(), "state", status.state(), "message", status.label(),
					"terminal", Boolean.toString(status.terminal())));
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The Vertex sandbox status is unavailable.");
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = EINVOICING_PATH + "/sandbox/croatia-payment.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> submitCroatiaSandboxPayment(@RequestParam UUID invoiceMessageId,
			@RequestHeader("X-Vertex-Sandbox-Token") String token, HttpServletRequest request) {
		var store = einvoicingStore(request);
		var session = request.getSession(false);
		if (!isStoreCountry(store, "HR") || session == null || request.getHeader("Origin") == null
				|| !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open the Croatian store before reporting a test payment.");
		}
		synchronized (session) {
			var sandbox = sandboxSession(request, store, token);
			if (sandbox == null || sandbox.route() != Route.CROATIA_B2B || !invoiceMessageId.equals(sandbox.messageId())) {
				return sandboxResponse(HttpStatus.FORBIDDEN, "Send a Croatia sandbox invoice from this store before reporting its payment.");
			}
			var payment = croatiaPaymentRun(session, store, invoiceMessageId);
			try {
				if (payment == null) {
					var submission = franceSandbox.submitCroatiaPayment(invoiceMessageId);
					payment = new CroatiaPaymentRun(store.getId(), invoiceMessageId, submission.messageId());
					session.setAttribute(CroatiaPaymentRun.class.getName(), payment);
				}
				return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("paymentMessageId", payment.paymentMessageId().toString()));
			} catch (IllegalArgumentException e) {
				return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
			} catch (IOException e) {
				return sandboxResponse(HttpStatus.BAD_GATEWAY, "Vertex could not confirm payment report submission. Check the test outbox before sending again.");
			}
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = EINVOICING_PATH + "/sandbox/croatia-payment.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> croatiaSandboxPaymentStatus(@RequestParam UUID invoiceMessageId,
			@RequestParam UUID paymentMessageId, @RequestHeader("X-Vertex-Sandbox-Token") String token, HttpServletRequest request) {
		var store = einvoicingStore(request);
		if (sandboxSession(request, store, token) == null) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Reload E-invoicing before checking a payment report.");
		}
		var payment = croatiaPaymentRun(request.getSession(false), store, invoiceMessageId);
		boolean currentRun = payment != null && paymentMessageId.equals(payment.paymentMessageId());
		if (!currentRun && !request.isUserInRole("SUPERADMIN")) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Select the payment report submitted in this store session.");
		}
		try {
			var status = franceSandbox.croatiaPaymentStatus(invoiceMessageId, paymentMessageId, !currentRun);
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
					"transportStatus", status.messageStatus(), "acknowledgement", status.acknowledgement(),
					"reportingId", status.reportingId(), "requestId", status.requestId(), "diagnostic", status.diagnostic(),
					"terminal", Boolean.toString(status.terminal())));
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The Vertex payment report status is unavailable.");
		}
	}

	private CroatiaPaymentRun croatiaPaymentRun(HttpSession session, MerchantStore store, UUID invoiceMessageId) {
		return session != null && session.getAttribute(CroatiaPaymentRun.class.getName()) instanceof CroatiaPaymentRun run
				&& store.getId().equals(run.storeId()) && invoiceMessageId.equals(run.invoiceMessageId()) ? run : null;
	}

	private record CroatiaPaymentRun(Integer storeId, UUID invoiceMessageId, UUID paymentMessageId) implements java.io.Serializable { }

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = "/admin/tax/taxconfiguration/france-sandbox.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> submitFranceSandbox(@RequestParam(required = false) String senderId,
			@RequestHeader("X-Vertex-Sandbox-Token") String token, HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		HttpSession session = request.getSession(false);
		if (session == null || sandboxSession(request, store, token) == null) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Reload E-invoicing before sending a sandbox sample.");
		}
		try {
			var submission = franceSandbox.submitSampleWithReceipt(senderId);
			UUID messageId = submission.messageId();
			synchronized (session) {
				if (sandboxSession(request, store, token) != null) {
					session.setAttribute(FRANCE_SANDBOX_SESSION,
							new SandboxSession(store.getId(), token, messageId, null, submission.restCall()));
				}
			}
			return ResponseEntity.ok().cacheControl(CacheControl.noStore())
					.body(Map.of("messageId", messageId.toString(), "message", "Synthetic invoice queued in the Vertex sandbox."));
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY,
					"Sandbox submission could not be confirmed. Check the Vertex Inc - End2End profile and sandbox access.");
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = "/admin/tax/taxconfiguration/france-sandbox/link-order.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> linkFranceSandboxOrder(@RequestParam Long orderId,
			@RequestParam UUID messageId, @RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		HttpSession session = request.getSession(false);
		if (session == null) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Reload E-invoicing before linking a sandbox invoice.");
		}
		synchronized (session) {
			SandboxSession sandbox = sandboxSession(request, store, token);
			if (sandbox == null || !messageId.equals(sandbox.messageId())) {
				return sandboxResponse(HttpStatus.NOT_FOUND, "Send a sandbox sample from this store before linking it.");
			}
			if ((sandbox.linkedOrderId() != null && !orderId.equals(sandbox.linkedOrderId()))
					|| !orderService.linkFranceSandboxInvoice(orderId, store, messageId, sandbox.restCall())) {
				return sandboxResponse(HttpStatus.CONFLICT, "Choose a domestic French B2B test order in this store without a different electronic invoice.");
			}
			session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token, messageId, orderId,
					sandbox.restCall(), sandbox.route(), sandbox.buyerReference(), sandbox.sender(), sandbox.slovakEndpoints()));
		}
		return sandboxResponse(HttpStatus.OK, "Sandbox invoice linked. Reopen Order Complete to see its live status.");
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = "/admin/tax/taxconfiguration/france-sandbox.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> franceSandboxStatus(@RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		SandboxSession sandbox = sandboxSession(request, store, token);
		if (sandbox == null || sandbox.messageId() == null) {
			return sandboxResponse(HttpStatus.NOT_FOUND, "Send a sandbox sample from this store before checking status.");
		}
		try {
			var status = franceSandbox.messageStatus(sandbox.messageId());
			if (sandbox.linkedOrderId() != null) {
				orderService.recordFranceSandboxStatus(sandbox.linkedOrderId(), store, sandbox.messageId(), status);
			}
			return ResponseEntity.ok().cacheControl(CacheControl.noStore())
					.body(Map.of("messageId", sandbox.messageId().toString(), "message", status.label()));
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The Vertex sandbox status is unavailable.");
		}
	}

	private SandboxSession sandboxSession(HttpServletRequest request, MerchantStore store, String token) {
		HttpSession session = request.getSession(false);
		if (session != null && store != null && store.getId() != null
				&& session.getAttribute(FRANCE_SANDBOX_SESSION) instanceof SandboxSession sandbox
				&& store.getId().equals(sandbox.storeId()) && sandbox.token().equals(token)) {
			return sandbox;
		}
		return null;
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = "/admin/tax/taxconfiguration/germany-sandbox/link-order.html",
			consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> linkGermanSandboxOrder(@RequestBody GermanSandboxLink link,
			HttpServletRequest request) {
		if (request.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open E-invoicing for the German store before linking a sample.");
		}
		if (link.route() == null || !link.route().germany() || link.orderId() == null || link.orderId() <= 0
				|| link.messageId() == null) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "Select a German route and supply the test order and Vertex message IDs.");
		}
		try {
			MerchantStore store = einvoicingStore(request);
			if (!isStoreCountry(store, "DE")) {
				return sandboxResponse(HttpStatus.FORBIDDEN, "Open E-invoicing for the German store before linking a sample.");
			}
			var reference = new SandboxInvoiceReference(link.route(), link.messageId());
			var sandbox = sandboxSession(request, store, request.getHeader("X-Vertex-Sandbox-Token"));
			var sample = sandbox != null && sandbox.route() == link.route() && link.messageId().equals(sandbox.messageId())
					? franceSandbox.verifyGermanSample(reference, sandbox.sender()) : franceSandbox.verifyGermanSample(reference);
			if (!orderService.linkGermanSandboxInvoice(link.orderId(), store, sample)) {
				return sandboxResponse(HttpStatus.CONFLICT, "Choose a domestic German test order in this store with the same buyer type and without a different electronic invoice.");
			}
			return sandboxResponse(HttpStatus.OK, "Sandbox sample linked. Vertex status: " + sample.status().label() + ".");
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "The message does not match the selected synthetic Germany route.");
		} catch (ResponseStatusException e) {
			return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore())
					.body(Map.of("message", "Select a German merchant store you can manage."));
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The sample could not be verified. Check the message ID and wait for its Vertex documents to become available.");
		}
	}

	public record GermanSandboxLink(Long orderId, UUID messageId, Route route) { }

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = "/admin/tax/taxconfiguration/belgium-sandbox/link-order.html",
			consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> linkBelgianSandboxOrder(@RequestBody BelgianSandboxLink link,
			HttpServletRequest request) {
		if (request.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open E-invoicing for the Belgian store before linking a sample.");
		}
		if (link.route() == null || !link.route().belgium() || link.orderId() == null || link.orderId() <= 0
				|| link.messageId() == null) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "Select a Belgian route and supply the test order and Vertex message IDs.");
		}
		try {
			MerchantStore store = einvoicingStore(request);
			if (!isStoreCountry(store, "BE")) {
				return sandboxResponse(HttpStatus.FORBIDDEN, "Open E-invoicing for the Belgian store before linking a sample.");
			}
			var sample = franceSandbox.verifyBelgianSample(new SandboxInvoiceReference(link.route(), link.messageId()));
			if (!orderService.linkBelgianSandboxInvoice(link.orderId(), store, sample)) {
				return sandboxResponse(HttpStatus.CONFLICT, "Choose the domestic Belgian test order with matching buyer details and no other linked invoice.");
			}
			return sandboxResponse(HttpStatus.OK, "Sandbox sample linked. Vertex status: " + sample.status().label() + ".");
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "The message does not match the selected synthetic Belgium route.");
		} catch (ResponseStatusException e) {
			return ResponseEntity.status(e.getStatusCode()).cacheControl(CacheControl.noStore())
					.body(Map.of("message", "Select a Belgian merchant store you can manage."));
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The sample could not be verified. Check the message ID and wait for its Vertex documents to become available.");
		}
	}

	public record BelgianSandboxLink(Long orderId, UUID messageId, Route route) { }

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = "/admin/tax/taxconfiguration/slovakia-sandbox/link-order.html",
			consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> linkSlovakSandboxOrder(@RequestBody SlovakSandboxLink link,
			@RequestHeader("X-Vertex-Sandbox-Token") String token, HttpServletRequest request) throws ServiceException {
		var store = einvoicingStore(request);
		var sandbox = sandboxSession(request, store, token);
		if (!isStoreCountry(store, "SK") || sandbox == null || request.getHeader("Origin") == null
				|| !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open E-invoicing for the Slovak store before linking a sample.");
		}
		if (link.route() != Route.SLOVAKIA_B2B || sandbox.route() != link.route()
				|| link.orderId() == null || link.orderId() <= 0 || link.messageId() == null
				|| !link.messageId().equals(sandbox.messageId())) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "Send a Slovak sandbox sample from this store before linking it to a test order.");
		}
		try {
			var reference = new SandboxInvoiceReference(link.route(), link.messageId());
			var sample = franceSandbox.verifySlovakSample(reference, taxService.getTaxConfiguration(store));
			var session = request.getSession(false);
			synchronized (session) {
				if (!sandbox.equals(sandboxSession(request, store, token))
						|| (sandbox.linkedOrderId() != null && !sandbox.linkedOrderId().equals(link.orderId()))
						|| !orderService.linkSlovakSandboxInvoice(link.orderId(), store, sample)) {
					return sandboxResponse(HttpStatus.CONFLICT, "Choose the domestic Slovak test order with the sandbox buyer DIČ and no other linked invoice.");
				}
				session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token, link.messageId(),
						link.orderId(), sandbox.restCall(), sandbox.route(), sandbox.buyerReference(), sandbox.sender(), sandbox.slovakEndpoints()));
			}
			return sandboxResponse(HttpStatus.OK, "Sandbox sample linked. Vertex status: " + sample.status().label() + ".");
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The sample could not be verified. Wait for its Vertex documents to become available.");
		}
	}

	public record SlovakSandboxLink(Long orderId, UUID messageId, Route route) { }

	private void addSandboxControls(Model model, HttpServletRequest request, MerchantStore store) {
		if (store == null || store.getId() == null) {
			return;
		}
		HttpSession session = request.getSession();
		synchronized (session) {
			SandboxSession sandbox = (SandboxSession) session.getAttribute(FRANCE_SANDBOX_SESSION);
			if (sandbox == null || !store.getId().equals(sandbox.storeId())) {
				sandbox = new SandboxSession(store.getId(), UUID.randomUUID().toString(), null, null, null);
				session.setAttribute(FRANCE_SANDBOX_SESSION, sandbox);
			}
			model.addAttribute("storeSandboxToken", sandbox.token());
			model.addAttribute("storeSandboxMessageId", sandbox.messageId());
			model.addAttribute("storeSandboxRoute", sandbox.route());
			model.addAttribute("storeSandboxBuyerReference", sandbox.buyerReference());
			model.addAttribute("storeSandboxSlovakEndpoints", sandbox.slovakEndpoints());
			model.addAttribute("storeSandboxProfile", VertexFranceSandbox.DEFAULT_PROFILE);
			model.addAttribute("storeSandboxRoutes", Stream.of(Route.values())
					.filter(route -> isStoreCountry(store, route.country())).toList());
			if (sandbox.route() == Route.CROATIA_B2B) {
				model.addAttribute("croatiaSandboxInvoiceId", sandbox.messageId());
				var payment = croatiaPaymentRun(session, store, sandbox.messageId());
				if (payment != null) model.addAttribute("croatiaSandboxPaymentId", payment.paymentMessageId());
			}
		}
	}

	private ResponseEntity<Map<String, String>> sandboxResponse(HttpStatus status, String message) {
		return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(Map.of("message", message));
	}

	private record SandboxSession(Integer storeId, String token, UUID messageId, Long linkedOrderId, String restCall,
								  Route route, String buyerReference, String sender, VertexFranceSandbox.SlovakEndpoints slovakEndpoints) implements java.io.Serializable {
		private SandboxSession(Integer storeId, String token, UUID messageId, Long linkedOrderId, String restCall) {
			this(storeId, token, messageId, linkedOrderId, restCall, Route.FRANCE_PEPPOL, null, null, null);
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = "/admin/tax/taxconfiguration/oseries-taxpayers.html", produces = MediaType.APPLICATION_JSON_VALUE,
			headers = "X-Requested-With=XMLHttpRequest")
	public ResponseEntity<?> findOseriesTaxpayers(@RequestParam(defaultValue = "") String query,
												 HttpServletRequest request) throws Exception {
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		if (store == null) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Select a store before finding taxpayers."));
		}
		query = query.strip();
		if (query.length() > 128) {
			return ResponseEntity.badRequest().body(Map.of("message", "Enter a taxpayer code or name of up to 128 characters."));
		}
		try {
			JsonNode response = vertex.findTaxpayers(store.getCode(), taxService.getTaxConfiguration(store), query);
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
		} catch (ResponseStatusException error) {
			return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
		}
	}
	
	
	@PreAuthorize("hasRole('TAX')")
	@RequestMapping(value={"/admin/tax/taxconfiguration/edit.html"}, method=RequestMethod.GET)
	public String displayTaxConfiguration(Model model, HttpServletRequest request, HttpServletResponse response) throws Exception {
		
		setMenu(model, request, "taxconfiguration");
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		
		TaxConfiguration taxConfiguration = taxService.getTaxConfiguration(store);
		if(taxConfiguration == null) {
			
			taxConfiguration = new TaxConfiguration();
			
		}
		
		model.addAttribute("taxConfiguration", taxConfiguration);
		model.addAttribute("savedAddressRouting", taxConfiguration);
		addRoutingStores(model);
		
		return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
	}
	
	@PreAuthorize("hasRole('TAX')")
	@RequestMapping(value="/admin/tax/taxconfiguration/save.html", method=RequestMethod.POST)
	public synchronized String saveTaxConfiguration(@Valid @ModelAttribute("taxConfiguration") TaxConfiguration taxConfiguration,
			BindingResult result, Model model, HttpServletRequest request, Locale locale, RedirectAttributes redirect) throws Exception {
		
		
		setMenu(model, request, "taxconfiguration");
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		TaxConfiguration previous = taxService.getTaxConfiguration(store);
		model.addAttribute("savedAddressRouting", previous);
		validateAddressRouting(taxConfiguration, addRoutingStores(model), result);
		if (result.hasErrors()) {
			return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
		}

		TaxConfiguration previousEinvoicing = previous == null ? new TaxConfiguration() : previous;
		copyEinvoicingFields(previousEinvoicing, taxConfiguration, true, true, true, true, true);
		taxConfiguration.setGermanySellerVat(previousEinvoicing.getGermanySellerVat());
		if (previous != null) {
			taxConfiguration.setTaxBasisCalculation(previous.getTaxBasisCalculation());
			boolean sameAuthUrl = Objects.equals(previous.getTaxAuthURL(), taxConfiguration.getTaxAuthURL());
			taxConfiguration.setTaxCalcClientSecret(savedSecret(taxConfiguration.getTaxCalcClientSecret(),
					previous.getTaxCalcClientSecret(), sameAuthUrl && Objects.equals(previous.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientId())));
			if (!sameAuthUrl) {
				taxConfiguration.setTaxEinvClientSecret("");
			}
			taxConfiguration.setTaxamoAuthToken(savedSecret(taxConfiguration.getTaxamoAuthToken(),
					previous.getTaxamoAuthToken(), Objects.equals(previous.getTaxamoValidationURL(), taxConfiguration.getTaxamoValidationURL())));
			taxConfiguration.setSmartCategorizationClientSecret(savedSecret(taxConfiguration.getSmartCategorizationClientSecret(),
					previous.getSmartCategorizationClientSecret(), Objects.equals(previous.getSmartCategorizationClientId(),
							taxConfiguration.getSmartCategorizationClientId())));
			taxConfiguration.setOseriesClientSecret(savedSecret(taxConfiguration.getOseriesClientSecret(),
					previous.getOseriesClientSecret(), sameOseriesConnection(previous, taxConfiguration)));
		}
		taxService.saveTaxConfiguration(taxConfiguration, store);
		
		if (request.getParameter("saveAddressMap") != null) {
			redirect.addFlashAttribute("addressMapSaved", true);
			return "redirect:/admin/tax/taxconfiguration/edit.html#tax-address-routing";
		}
		redirect.addFlashAttribute("success", true);
		return "redirect:/admin/tax/taxconfiguration/edit.html";
		
	}

	@InitBinder("einvoicingConfiguration")
	public void bindEinvoicingConfiguration(WebDataBinder binder) {
		binder.setAllowedFields(Stream.of(EINVOICING_FIELDS, GERMANY_DRAFT_FIELDS, BELGIUM_DRAFT_FIELDS,
						SLOVAKIA_DRAFT_FIELDS, CROATIA_CHECKOUT_FIELDS, List.of("franceB2bPreview"))
				.flatMap(List::stream).toArray(String[]::new));
	}

	@InitBinder("taxConfiguration")
	public void bindTaxConfiguration(WebDataBinder binder) {
		binder.setDisallowedFields("taxEinv*", "germany*", "franceB2b*", "belgium*", "slovakia*", "croatia*");
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(EINVOICING_PATH + "/edit.html")
	public String displayEinvoicingConfiguration(Model model, HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		TaxConfiguration configuration = taxService.getTaxConfiguration(store);
		model.addAttribute("einvoicingConfiguration", configuration == null ? new TaxConfiguration() : configuration);
		prepareEinvoicingPage(model, request, store, configuration);
		return EINVOICING_VIEW;
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(EINVOICING_PATH + "/save.html")
	public synchronized String saveEinvoicingConfiguration(
			@Valid @ModelAttribute("einvoicingConfiguration") TaxConfiguration submitted, BindingResult result,
			Model model, HttpServletRequest request, RedirectAttributes redirect) throws Exception {
		MerchantStore store = einvoicingStore(request);
		TaxConfiguration configuration = taxService.getTaxConfiguration(store);
		if (configuration == null) {
			configuration = new TaxConfiguration();
		}
		boolean germanStore = isStoreCountry(store, "DE");
		boolean frenchStore = isStoreCountry(store, "FR");
		boolean belgianStore = isStoreCountry(store, "BE");
		boolean slovakStore = isStoreCountry(store, "SK");
		boolean croatianStore = isStoreCountry(store, "HR");
		if (croatianStore && submitted.isCroatiaCheckoutSandbox()) {
			if (!CroatiaCheckoutInvoice.validOib(store.getVatNumber())) {
				result.reject("tax.croatiaCheckout.seller", "Set the Croatian seller VAT ID in Store Details.");
			}
			try {
				if (CroatiaCheckoutInvoice.classifications(submitted.getCroatiaCheckoutKpd()).isEmpty()) {
					result.rejectValue("croatiaCheckoutKpd", "tax.croatiaCheckout.kpd", "Enter a KPD code for each sandbox checkout SKU.");
				}
			} catch (IllegalArgumentException e) {
				result.rejectValue("croatiaCheckoutKpd", "tax.croatiaCheckout.kpd", e.getMessage());
			}
		}
		if (slovakStore && submitted.isSlovakiaInvoicePreview() && !SlovakiaInvoice.validSeller(submitted, store)) {
			result.reject("tax.slovakiaInvoice.seller", "Complete the Slovak VAT number, store address and contact details, Vertex sender ID, seller DIČ and payee IBAN.");
		}
		if (slovakStore && StringUtils.hasText(submitted.getSlovakiaSandboxBuyerDic())
				&& !SlovakiaInvoice.validDic(submitted.getSlovakiaSandboxBuyerDic())) {
			result.rejectValue("slovakiaSandboxBuyerDic", "tax.slovakiaInvoice.buyerDic", "Enter a valid sandbox buyer DIČ.");
		}
		if (belgianStore && submitted.isBelgiumInvoicePreview() && !BelgiumInvoice.validSeller(submitted, store)) {
			result.reject("tax.belgiumInvoice.seller", "Save the Belgian VAT number and address in Store Details, and enter the Vertex sender, Peppol endpoint and Belgian IBAN.");
		}
		submitted.setGermanySellerVat(configuration.getGermanySellerVat());
		if (germanStore && submitted.isGermanyInvoicePreview() && !GermanyInvoice.validSeller(submitted, store)) {
			result.reject("tax.germanyInvoice.seller", "Enter the seller VAT ID in Store Details and complete the store address, contact details, Vertex sender ID, Peppol endpoint and German IBAN to enable Germany drafts.");
		}
		String activeCountry = requestedEinvoicingCountry(request, store);
		if (result.hasErrors()) {
			String countryWithError = result.getAllErrors().stream().map(error -> {
				String key = error instanceof FieldError field ? field.getField() : error.getCode();
				if (key != null && (key.startsWith("franceB2b") || key.startsWith("tax.franceB2b"))) return "FR";
				if (key != null && (key.startsWith("belgium") || key.startsWith("tax.belgiumInvoice"))) return "BE";
				if (key != null && (key.startsWith("slovakia") || key.startsWith("tax.slovakiaInvoice"))) return "SK";
				if (key != null && (key.startsWith("croatia") || key.startsWith("tax.croatiaCheckout"))) return "HR";
				if (key != null && (key.startsWith("germany") || key.startsWith("tax.germanyInvoice"))) return "DE";
				return null;
			}).filter(Objects::nonNull).findFirst().orElse(activeCountry);
			model.addAttribute("activeEinvoicingCountry", countryWithError);
			prepareEinvoicingPage(model, request, store, configuration);
			return EINVOICING_VIEW;
		}
		submitted.setTaxEinvClientSecret(savedSecret(submitted.getTaxEinvClientSecret(),
				configuration.getTaxEinvClientSecret(), Objects.equals(configuration.getTaxEinvClientId(), submitted.getTaxEinvClientId())));
		copyEinvoicingFields(submitted, configuration, germanStore, frenchStore, belgianStore, slovakStore, croatianStore);
		taxService.saveTaxConfiguration(configuration, store);
		if (StringUtils.hasText(request.getParameter("storeId"))) {
			redirect.addAttribute("storeId", store.getId());
		}
		redirect.addFlashAttribute("success", true);
		redirect.addFlashAttribute("activeEinvoicingCountry", activeCountry);
		return "redirect:" + EINVOICING_PATH + "/edit.html";
	}

	private void prepareEinvoicingPage(Model model, HttpServletRequest request, MerchantStore store,
			TaxConfiguration configuration) throws Exception {
		setMenu(model, request, "e-invoicing");
		if (!model.containsAttribute("activeEinvoicingCountry")) {
			model.addAttribute("activeEinvoicingCountry", requestedEinvoicingCountry(request, store));
		}
		model.addAttribute("vertexAuthConfigured", configuration != null && StringUtils.hasText(configuration.getTaxAuthURL()));
		model.addAttribute("einvoicingStore", store);
		List<MerchantStore> availableStores = List.of(store);
		if (request.isUserInRole("SUPERADMIN")) {
			availableStores = merchantStoreService.list().stream()
					.sorted(Comparator.comparing(MerchantStore::getStorename, String.CASE_INSENSITIVE_ORDER)
							.thenComparing(MerchantStore::getCode)).toList();
			model.addAttribute("einvoicingStores", availableStores);
		}
		Map<String, List<MerchantStore>> countryStores = new LinkedHashMap<>();
		for (EinvoicingCountryTab tab : EINVOICING_COUNTRIES) {
			countryStores.put(tab.code(), availableStores.stream().filter(candidate -> isStoreCountry(candidate, tab.code())).toList());
		}
		model.addAttribute("einvoicingCountryTabs", EINVOICING_COUNTRIES);
		model.addAttribute("einvoicingCountryStores", countryStores);
		model.addAttribute("germanVatStores", isStoreCountry(store, "DE") ? List.of(store) : countryStores.get("DE"));
		model.addAttribute("frenchVatStores", isStoreCountry(store, "FR") ? List.of(store) : countryStores.get("FR"));
		model.addAttribute("belgianVatStores", isStoreCountry(store, "BE") ? List.of(store) : countryStores.get("BE"));
		model.addAttribute("slovakVatStores", isStoreCountry(store, "SK") ? List.of(store) : countryStores.get("SK"));
		if (isStoreCountry(store, "SK") && configuration != null) {
			model.addAttribute("storeSandboxSellerDic", configuration.getSlovakiaSellerDic());
			model.addAttribute("storeSandboxBuyerDic", configuration.getSlovakiaSandboxBuyerDic());
		}
		addSandboxControls(model, request, store);
	}

	private MerchantStore einvoicingStore(HttpServletRequest request) {
		MerchantStore activeStore = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		String selected = request.getParameter("storeId");
		if (activeStore != null && (!StringUtils.hasText(selected) || selected.equals(String.valueOf(activeStore.getId())))) {
			return activeStore;
		}
		if (request.isUserInRole("SUPERADMIN") && StringUtils.hasText(selected)) {
			try {
				MerchantStore store = merchantStoreService.getById(Integer.valueOf(selected));
				if (store != null) {
					return store;
				}
			} catch (NumberFormatException ignored) {
				throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid merchant store.");
			}
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Select a merchant store you can manage.");
	}

	private boolean isStoreCountry(MerchantStore store, String countryCode) {
		return store != null && store.getCountry() != null && countryCode.equalsIgnoreCase(store.getCountry().getIsoCode());
	}

	private String requestedEinvoicingCountry(HttpServletRequest request, MerchantStore store) {
		String tab = Objects.toString(request.getParameter("countryTab"), "");
		if (EINVOICING_COUNTRIES.stream().anyMatch(country -> country.code().equals(tab))) return tab;
		return EINVOICING_COUNTRIES.stream().map(EinvoicingCountryTab::code)
				.filter(country -> isStoreCountry(store, country)).findFirst().orElse("DE");
	}

	private void copyEinvoicingFields(TaxConfiguration source, TaxConfiguration target, boolean includeGermanyDrafts,
			boolean includeFrancePreview, boolean includeBelgiumDrafts, boolean includeSlovakiaDrafts, boolean includeCroatiaCheckout) {
		var input = PropertyAccessorFactory.forBeanPropertyAccess(source);
		var output = PropertyAccessorFactory.forBeanPropertyAccess(target);
		output.setAutoGrowNestedPaths(true);
		EINVOICING_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
		if (includeGermanyDrafts) {
			GERMANY_DRAFT_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
		}
		if (includeBelgiumDrafts) {
			BELGIUM_DRAFT_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
		}
		if (includeSlovakiaDrafts) {
			SLOVAKIA_DRAFT_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
		}
		if (includeCroatiaCheckout) {
			CROATIA_CHECKOUT_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
		}
		if (includeFrancePreview) {
			target.setFranceB2bPreview(source.isFranceB2bPreview());
		}
	}

	private Map<String, String> addRoutingStores(Model model) throws Exception {
		var stores = merchantStoreService.findAllStoreNames().stream()
				.sorted(Comparator.comparing(MerchantStore::getStorename, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(MerchantStore::getCode))
				.toList();
		Map<String, String> options = new LinkedHashMap<>();
		Map<String, Boolean> headquarters = new HashMap<>();
		for (MerchantStore store : merchantStoreService.findHeadquarters()) {
			headquarters.put(store.getCode(), true);
		}
		for (MerchantStore store : stores) {
			String code = store.getCode();
			String label = store.getStorename() + " (" + code + ")";
			options.put(AddressSource.forStore(code), headquarters.containsKey(code) ? label + " · HQ" : label);
		}
		model.addAttribute("routingHeadquarters", headquarters);
		model.addAttribute("routingStoreNodes", stores);
		model.addAttribute("routingStores", options);
		return options;
	}

	private void validateAddressRouting(TaxConfiguration configuration, Map<String, String> stores, BindingResult result) {
		validateSource("administrativeOriginSource", configuration.getAdministrativeOriginSource(), stores, false, result);
		validateSource("physicalOriginSource", configuration.getPhysicalOriginSource(), stores, false, result);
		validateSource("administrativeDestinationSource", configuration.getAdministrativeDestinationSource(), stores, true, result);
		validateSource("destinationSource", configuration.getDestinationSource(), stores, false, result);
		if (configuration.getShippingPreset() == null && (configuration.getAdministrativeOriginSource() != null
				|| configuration.getPhysicalOriginSource() != null
				|| configuration.getAdministrativeDestinationSource() != null
				|| configuration.getDestinationSource() != null)) {
			result.rejectValue("shippingPreset", "tax.routing.presetRequired", "Select a shipping preset to save address overrides.");
		}
	}

	private void validateSource(String field, String source, Map<String, String> stores, boolean optional, BindingResult result) {
		if (source == null || stores.containsKey(source)) {
			return;
		}
		switch (source) {
			case AddressSource.HQ, AddressSource.LOCAL, AddressSource.SHIPPING, AddressSource.BILLING -> { }
			case AddressSource.NONE -> {
				if (!optional) {
					result.rejectValue(field, "tax.routing.addressRequired", "Choose an address for this role.");
				}
			}
			default -> result.rejectValue(field, "tax.routing.unknownSource", "Choose an available address source for this role.");
		}
	}

	private String savedSecret(String submitted, String previous, boolean sameConnection) {
		return !StringUtils.hasText(submitted) && sameConnection ? previous : submitted;
	}

	private boolean sameOseriesConnection(TaxConfiguration previous, TaxConfiguration submitted) {
		URI previousBase = OseriesConfigurationUrl.base(previous.getOseriesConfigUrl());
		return previousBase != null && previousBase.equals(OseriesConfigurationUrl.base(submitted.getOseriesConfigUrl()))
				&& Objects.equals(StringUtils.trimWhitespace(previous.getOseriesClientId()),
						StringUtils.trimWhitespace(submitted.getOseriesClientId()));
	}
	
	
	private void setMenu(Model model, HttpServletRequest request, String section) {

		// display menu
		Map<String, String> activeMenus = new HashMap<String, String>();
		activeMenus.put("tax", "tax");
		activeMenus.put(section, section);
		
		@SuppressWarnings("unchecked")
		Map<String, Menu> menus = (Map<String, Menu>) request
				.getAttribute("MENUMAP");
		
		Menu currentMenu = (Menu) menus.get("tax");
		model.addAttribute("currentMenu", currentMenu);
		model.addAttribute("activeMenus", activeMenus);
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		if (store != null) {
			model.addAttribute("oseriesSellerCode", store.getStorename());
		}
		//

	}

}
