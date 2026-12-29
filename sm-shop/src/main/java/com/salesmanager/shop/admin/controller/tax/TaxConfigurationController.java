package com.salesmanager.shop.admin.controller.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.order.BelgiumInvoice;
import com.salesmanager.core.business.services.order.SlovakiaInvoice;
import com.salesmanager.core.business.services.order.PeppolCheckoutInvoice;
import com.salesmanager.core.business.services.order.CountryProfileInvoice;
import com.salesmanager.core.business.services.order.SerbiaInvoice;
import com.salesmanager.core.business.services.order.DutchSandboxOptions;
import com.salesmanager.core.business.services.order.DutchCheckoutPayment;
import com.salesmanager.core.business.services.tax.MexicoCheckoutInvoice;
import com.salesmanager.core.business.services.tax.CroatiaCheckoutInvoice;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.tax.VertexEInvoiceDocuments;
import com.salesmanager.core.business.services.tax.VertexFranceSandbox;
import com.salesmanager.core.business.services.tax.SandboxProfiles;
import com.salesmanager.core.business.services.tax.SuccessfulSandboxFields;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference;
import com.salesmanager.core.business.services.tax.SandboxInvoiceReference.Route;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration.AddressSource;
import com.salesmanager.shop.admin.controller.products.VertexProductCategorization;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.store.controller.order.OrderInvoiceView;
import com.salesmanager.shop.utils.OseriesConfigurationUrl;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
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
	private static final List<String> SHARED_EINVOICING_FIELDS = List.of("taxEinvURL", "taxEinvClientId", "taxEinvClientSecret");
	private static final List<String> EINVOICING_FIELDS = List.of(
			"germanySandboxB2b.senderId", "germanySandboxB2b.peppolScheme", "germanySandboxB2b.peppolEndpoint",
			"germanySandboxB2g.senderId", "germanySandboxB2g.peppolScheme", "germanySandboxB2g.peppolEndpoint",
			"germanySandboxLeitwegId");
	private static final List<EinvoicingCountryTab> EINVOICING_COUNTRIES = Stream.of(
			new EinvoicingCountryTab("AU", "Australia", "einvoicing-australia"),
			new EinvoicingCountryTab("DE", "Germany", "einvoicing-germany"),
			new EinvoicingCountryTab("FR", "France", "einvoicing-france"),
			new EinvoicingCountryTab("BE", "Belgium", "einvoicing-belgium"),
			new EinvoicingCountryTab("HR", "Croatia", "einvoicing-croatia"),
			new EinvoicingCountryTab("SK", "Slovakia", "einvoicing-slovakia"),
			new EinvoicingCountryTab("PL", "Poland", "einvoicing-poland"),
			new EinvoicingCountryTab("SI", "Slovenia", "einvoicing-slovenia"),
			new EinvoicingCountryTab("ES", "Spain", "einvoicing-spain"),
			new EinvoicingCountryTab("IE", "Ireland", "einvoicing-ireland"),
			new EinvoicingCountryTab("DK", "Denmark", "einvoicing-denmark"),
			new EinvoicingCountryTab("EE", "Estonia", "einvoicing-estonia"),
			new EinvoicingCountryTab("FI", "Finland", "einvoicing-finland"),
			new EinvoicingCountryTab("LT", "Lithuania", "einvoicing-lithuania"),
			new EinvoicingCountryTab("MX", "Mexico", "einvoicing-mexico"),
			new EinvoicingCountryTab("NO", "Norway", "einvoicing-norway"),
			new EinvoicingCountryTab("AE", "United Arab Emirates", "einvoicing-uae"),
			new EinvoicingCountryTab("GB", "United Kingdom", "einvoicing-united-kingdom"),
			new EinvoicingCountryTab("GR", "Greece", "einvoicing-greece", true),
			new EinvoicingCountryTab("IS", "Iceland", "einvoicing-iceland"),
			new EinvoicingCountryTab("LV", "Latvia", "einvoicing-latvia"),
			new EinvoicingCountryTab("LU", "Luxembourg", "einvoicing-luxembourg"),
			new EinvoicingCountryTab("IT", "Italy", "einvoicing-italy", true),
			new EinvoicingCountryTab("JP", "Japan", "einvoicing-japan", false),
			new EinvoicingCountryTab("MY", "Malaysia", "einvoicing-malaysia", true),
			new EinvoicingCountryTab("NL", "Netherlands", "einvoicing-netherlands", true),
			new EinvoicingCountryTab("PT", "Portugal", "einvoicing-portugal", true),
			new EinvoicingCountryTab("RO", "Romania", "einvoicing-romania", true),
			new EinvoicingCountryTab("SA", "Saudi Arabia", "einvoicing-saudi-arabia", true),
			new EinvoicingCountryTab("RS", "Serbia", "einvoicing-serbia", true),
			new EinvoicingCountryTab("SE", "Sweden", "einvoicing-sweden", true),
			new EinvoicingCountryTab("US", "United States", "einvoicing-us"))
			.sorted(Comparator.comparing((EinvoicingCountryTab tab) -> !"US".equals(tab.code()))
					.thenComparing(EinvoicingCountryTab::label, String.CASE_INSENSITIVE_ORDER))
			.toList();

	public record EinvoicingCountryTab(String code, String label, String panelId, boolean countryProfile) {
		public EinvoicingCountryTab(String code, String label, String panelId) {
			this(code, label, panelId, false);
		}

		public boolean peppolCheckout() {
			return PeppolCheckoutInvoice.supports(code) && !PeppolCheckoutInvoice.hasSeparateBusinessRoute(code);
		}

		public boolean peppolSandbox() {
			var country = PeppolCheckoutInvoice.Country.forCode(code);
			return country != null && country.canSubmit();
		}

		public String flagCode() {
			return code.toLowerCase(Locale.ROOT);
		}
	}
	private static final List<String> BELGIUM_DRAFT_FIELDS = List.of("belgiumInvoicePreview", "belgiumInvoiceSender",
			"belgiumSellerPeppolScheme", "belgiumSellerPeppolEndpoint", "belgiumPayeeIban");
	private static final List<String> SLOVAKIA_DRAFT_FIELDS = List.of("slovakiaInvoicePreview", "slovakiaInvoiceSender",
			"slovakiaSellerDic", "slovakiaPayeeIban", "slovakiaSandboxBuyerDic");
	private static final List<String> PEPPOL_CHECKOUT_FIELDS = List.of("peppolCheckoutPreview", "peppolCheckoutSandbox", "peppolCheckoutSender",
			"peppolCheckoutSellerScheme", "peppolCheckoutSellerEndpoint", "peppolCheckoutPayeeIban",
			"uaeSellerTradeLicense", "uaeSellerLicensingAuthority");
	private static final List<String> MEXICO_CHECKOUT_FIELDS = List.of("mexicoCheckoutSandbox", "mexicoCheckoutPreview", "mexicoCheckoutSat");
	private static final List<String> CROATIA_CHECKOUT_FIELDS = List.of("croatiaCheckoutSandbox", "croatiaCheckoutPreview", "croatiaCheckoutKpd");
	private static final List<String> GERMANY_DRAFT_FIELDS = List.of("germanyInvoicePreview", "germanyInvoiceSender",
			"germanySellerPeppolScheme", "germanySellerPeppolEndpoint", "germanyPayeeIban");
	private static final String SANDBOX_ROUTE_INPUT = "einvoicing-sandbox-route";
	private static final String SANDBOX_SELLER_INPUT = "einvoicing-sandbox-seller-vat";
	private static final String SANDBOX_SENDER_INPUT = "einvoicing-sandbox-sender";
	private static final String SANDBOX_BUYER_OIB_INPUT = "einvoicing-sandbox-buyer-oib";
	private static final String SANDBOX_BUYER_NIP_INPUT = "einvoicing-sandbox-buyer-nip";
	private static final String SANDBOX_MESSAGE_INPUT = "einvoicing-sandbox-message-id";
	private static final String SANDBOX_ORDER_INPUT = "einvoicing-sandbox-order-id";
	private static final String PAYMENT_INVOICE_INPUT = "croatia-payment-invoice-id";
	private static final String PAYMENT_REPORT_INPUT = "croatia-payment-report-id";
	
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

	@Inject
	private VertexEInvoiceDocuments electronicInvoices;

	public record CheckoutTransmission(Long orderId, String recipient, String route, String state, String label,
			boolean terminal, boolean sandbox, boolean statusUnavailable) { }

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = EINVOICING_PATH + "/checkout-transmission.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<CheckoutTransmission> checkoutTransmission(HttpServletRequest request) {
		MerchantStore store = einvoicingStore(request);
		var order = orderService.findLatestCheckoutInvoice(store);
		if (order == null) {
			return checkoutStatus(new CheckoutTransmission(null, null, null, "not-recorded",
					"No checkout invoice recorded", true, false, false));
		}
		Long orderId = order.getId();
		String recipient = order.getBilling() == null ? null : order.getBilling().getCompany();
		var reference = SandboxInvoiceReference.parse(order.getEInvoiceId());
		if (reference != null) {
			var state = OrderInvoiceView.lastSandboxStatus(orderService, order);
			boolean unavailable = false;
			if (state == null || !state.terminal()) {
				try {
					state = franceSandbox.messageStatus(reference);
				} catch (IOException e) {
					unavailable = true;
				}
			}
			return checkoutStatus(new CheckoutTransmission(orderId, recipient, reference.route().label(),
					state == null ? "checking" : state.state(), state == null ? "Submitted" : state.label(),
					state != null && state.terminal(), true, unavailable));
		}
		UUID documentId = VertexEInvoiceDocuments.documentId(order.getEInvoiceId());
		if (documentId != null) {
			try {
				var status = electronicInvoices.status(taxService.getTaxConfiguration(store), documentId);
				String label = switch (status) {
					case PENDING -> "Pending";
					case IN_PROGRESS -> "In progress";
					case COMPLETED -> "Completed";
					case PROCESSING_ISSUE -> "Processing issue";
					case ERROR -> "Delivery issue";
				};
				return checkoutStatus(new CheckoutTransmission(orderId, recipient, null,
						status.name().toLowerCase(Locale.ROOT).replace('_', '-'), label,
						status == VertexEInvoiceDocuments.Status.COMPLETED, false, false));
			} catch (IOException | ServiceException e) {
				return checkoutStatus(new CheckoutTransmission(orderId, recipient, null, "checking", "Submitted", false, false, true));
			}
		}
		String state = OrderInvoiceView.recordedSubmissionState(orderService, order);
		String label = switch (state) {
			case "draft-saved" -> "Local draft saved";
			case "submission-error" -> "Submission unavailable";
			default -> "No transmission recorded";
		};
		return checkoutStatus(new CheckoutTransmission(orderId, recipient, null, state, label, true, false, false));
	}

	private ResponseEntity<CheckoutTransmission> checkoutStatus(CheckoutTransmission status) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(status);
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = EINVOICING_PATH + "/sandbox.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> submitStoreSandbox(@RequestParam Route route,
			@RequestParam(required = false) String senderId, @RequestParam(required = false) String sellerVatId,
			@RequestParam(required = false) String buyerNip, @RequestParam(required = false) String buyerOib,
			@RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) throws Exception {
		MerchantStore store = einvoicingStore(request);
		HttpSession session = request.getSession(false);
		if (route.historicalOnly() || !isStoreCountry(store, route.country()) || session == null || sandboxSession(request, store, token) == null
				|| request.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open the matching merchant store before sending a sandbox invoice.");
		}
		if (route == Route.PORTUGAL_B2G) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "Download the Portuguese example XML with synthetic fiscal data.");
		}
		if (route == Route.SERBIA_B2B) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, "Download the Serbian example XML with synthetic registration data.");
		}
		try {
			var configuration = sandboxInputConfiguration(route, taxService.getTaxConfiguration(store), request);
			var sample = route.countryProfile() ? franceSandbox.submitProfileExample(route,
					orderService.renderCountryProfileExample(store, configuration, route), store.getId(), configuration) : switch (route) {
				case POLAND_B2B -> franceSandbox.submitStoreSample(route, store, configuration, senderId, sellerVatId, buyerNip);
				case CROATIA_B2B -> franceSandbox.submitStoreSample(route, store, configuration, senderId, sellerVatId, buyerOib);
				default -> franceSandbox.submitStoreSample(route, store, configuration,
						route == Route.FRANCE_PEPPOL ? senderId : null, sellerVatId);
			};
			var receipt = sample.receipt();
			synchronized (session) {
				if (sandboxSession(request, store, token) != null) {
					session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token,
							receipt.messageId(), null, receipt.restCall(), route, sample.buyerReference(), sample.sender(), sample.slovakEndpoints(), receipt.salesAccount()));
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
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "Sandbox submission could not be confirmed. Check the selected profile and sandbox access.");
		}
	}

	private TaxConfiguration sandboxInputConfiguration(Route route, TaxConfiguration saved, HttpServletRequest request) {
		var fields = switch (route.country()) {
			case "DE" -> Stream.concat(GERMANY_DRAFT_FIELDS.stream(), EINVOICING_FIELDS.stream()
					.filter(field -> field.startsWith("germanySandbox"))).toList();
			case "BE" -> BELGIUM_DRAFT_FIELDS;
			case "SK" -> SLOVAKIA_DRAFT_FIELDS;
			default -> route.countryProfile() || route.peppolCheckout() || route.profileReceiverRequired()
					? PEPPOL_CHECKOUT_FIELDS : List.<String>of();
		};
		var inputs = fields.stream().filter(field -> request.getParameter(field) != null).toList();
		boolean dutchSample = route == Route.NETHERLANDS_B2G;
		if (inputs.isEmpty() && request.getParameter(SandboxProfiles.SELLER) == null
				&& request.getParameter(SandboxProfiles.BUYER) == null && !(dutchSample && DutchSandboxOptions.FIELDS.keySet().stream()
				.anyMatch(key -> request.getParameter(key) != null))) return saved;
		var configuration = new TaxConfiguration();
		var options = savedSandboxInputs(route.country(), saved, false);
		options.put("country", route.country());
		for (var key : List.of(SandboxProfiles.SELLER, SandboxProfiles.BUYER)) {
			if (request.getParameter(key) != null) options.put(key, request.getParameter(key).strip());
		}
		validateProfiles(route.country(), options);
		if (route.country().equals("FR")) {
			String bic = request.getParameter("franceB2gPayeeBic");
			configuration.setFranceB2gPayeeBic(bic == null && saved != null ? saved.getFranceB2gPayeeBic() : bic);
			if (saved != null) {
				configuration.setFranceB2bLatePaymentNote(saved.getFranceB2bLatePaymentNote());
				configuration.setFranceB2bRecoveryFeeNote(saved.getFranceB2bRecoveryFeeNote());
				configuration.setFranceB2bDiscountNote(saved.getFranceB2bDiscountNote());
			}
		}
		if (dutchSample) {
			for (String key : DutchSandboxOptions.FIELDS.keySet()) {
				String value = request.getParameter(key);
				if (value != null) options.put(key, value.strip());
			}
			DutchSandboxOptions.from(options);
		}
		configuration.setEinvoicingSandboxInputs(options);
		var output = PropertyAccessorFactory.forBeanPropertyAccess(configuration);
		var stored = saved == null ? null : PropertyAccessorFactory.forBeanPropertyAccess(saved);
		for (String field : fields) {
			if (output.getPropertyType(field) != String.class) continue;
			String value = request.getParameter(field);
			if (value != null && value.length() > 100) {
				throw new IllegalArgumentException("An invoice input exceeds its maximum length.");
			}
			output.setPropertyValue(field, value != null ? value.strip() : stored == null ? "" : stored.getPropertyValue(field));
		}
		return configuration;
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(EINVOICING_PATH + "/sandbox-vrbl.xml")
	public ResponseEntity<?> downloadSandboxVrbl(@RequestParam Route route,
			@RequestParam(required = false) String senderId, @RequestParam(required = false) String sellerVatId,
			@RequestParam(required = false) String buyerNip, @RequestParam(required = false) String buyerOib,
			@RequestHeader("X-Vertex-Sandbox-Token") String token, HttpServletRequest request) throws ServiceException {
		MerchantStore store = einvoicingStore(request);
		if (route.historicalOnly() || !isStoreCountry(store, route.country()) || sandboxSession(request, store, token) == null
				|| request.getHeader("Origin") == null || !WebUtils.isSameOrigin(new ServletServerHttpRequest(request))) {
			return sandboxResponse(HttpStatus.FORBIDDEN, "Open the matching merchant store to download a VRBL example.");
		}
		try {
			var configuration = sandboxInputConfiguration(route, taxService.getTaxConfiguration(store), request);
			String buyer = route == Route.POLAND_B2B ? buyerNip : route == Route.CROATIA_B2B ? buyerOib : null;
			byte[] xml = route.countryProfile() ? orderService.renderCountryProfileExample(store, configuration, route)
					: franceSandbox.renderStoreSample(route, store, configuration,
					route == Route.FRANCE_PEPPOL || route == Route.POLAND_B2B || route == Route.CROATIA_B2B ? senderId : null,
					sellerVatId, buyer);
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_XML)
					.headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
							.filename(route.name().toLowerCase(Locale.ROOT).replace('_', '-') + "-vrbl-example.xml").build()))
					.body(xml);
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.SERVICE_UNAVAILABLE, "The VRBL example is unavailable. Check the selected TEST profile.");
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
			var reference = sandbox.reference();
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
	@GetMapping(EINVOICING_PATH + "/sandbox-documents.html")
	public ResponseEntity<?> storeSandboxDocuments(@RequestParam Route route, @RequestParam UUID messageId,
			@RequestParam(defaultValue = "false") boolean download, @RequestHeader("X-Vertex-Sandbox-Token") String token,
			HttpServletRequest request) {
		var store = einvoicingStore(request);
		var sandbox = sandboxSession(request, store, token);
		if (sandbox == null || sandbox.route() != route || !isStoreCountry(store, route.country())
				|| !messageId.equals(sandbox.messageId())) {
			return sandboxResponse(HttpStatus.NOT_FOUND, "Send a sample on this route before opening its documents.");
		}
		try {
			var documents = franceSandbox.sandboxDocuments(sandbox.reference());
			if (documents == null) {
				return sandboxResponse(HttpStatus.ACCEPTED, "Vertex has not returned the message documents yet.");
			}
			if (download) {
				return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("application/zip"))
						.headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
								.filename(route.name().toLowerCase(Locale.ROOT).replace('_', '-') + "-" + messageId + ".zip").build()))
						.body(documents.zip());
			}
			Map<String, String> result = new LinkedHashMap<>();
			result.put("message", "Vertex returned the message documents. Review the authority evidence in the archive or the ecosio TEST Monitor.");
			if (documents.mexicoFiscalFolio() != null) result.put("fiscalFolio", documents.mexicoFiscalFolio().toString());
			return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY, "The Vertex message documents are unavailable.");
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
							new SandboxSession(store.getId(), token, messageId, null, submission.restCall(), Route.FRANCE_PEPPOL, null, null, null, submission.salesAccount()));
				}
			}
			return ResponseEntity.ok().cacheControl(CacheControl.noStore())
					.body(Map.of("messageId", messageId.toString(), "message", "Synthetic invoice queued in the Vertex sandbox."));
		} catch (IllegalArgumentException e) {
			return sandboxResponse(HttpStatus.BAD_REQUEST, e.getMessage());
		} catch (IOException e) {
			return sandboxResponse(HttpStatus.BAD_GATEWAY,
					"Sandbox submission could not be confirmed. Check the Vertex - Sales profile and sandbox access.");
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
					|| !orderService.linkFranceSandboxInvoice(orderId, store, sandbox.reference(), sandbox.restCall())) {
				return sandboxResponse(HttpStatus.CONFLICT, "Choose a domestic French B2B test order in this store without a different electronic invoice.");
			}
			session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token, messageId, orderId,
					sandbox.restCall(), sandbox.route(), sandbox.buyerReference(), sandbox.sender(), sandbox.slovakEndpoints(), sandbox.salesAccount()));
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
			var status = franceSandbox.messageStatus(sandbox.reference());
			if (sandbox.linkedOrderId() != null) {
				orderService.recordSandboxStatus(sandbox.linkedOrderId(), store, sandbox.reference(), status);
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
					? franceSandbox.verifyGermanSample(sandbox.reference(), sandbox.sender()) : franceSandbox.verifyGermanSample(reference);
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
			var reference = new SandboxInvoiceReference(link.route(), link.messageId());
			var sandbox = sandboxSession(request, store, request.getHeader("X-Vertex-Sandbox-Token"));
			var sample = sandbox != null && sandbox.route() == link.route() && link.messageId().equals(sandbox.messageId())
					? franceSandbox.verifyBelgianSample(sandbox.reference(), sandbox.sender()) : franceSandbox.verifyBelgianSample(reference);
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
			var reference = sandbox.reference();
			var endpoints = sandbox.slovakEndpoints();
			var sample = endpoints == null
					? franceSandbox.verifySlovakSample(reference, taxService.getTaxConfiguration(store))
					: franceSandbox.verifySlovakSample(reference, sandbox.sender(), endpoints.buyer().substring("0245:".length()));
			var session = request.getSession(false);
			synchronized (session) {
				if (!sandbox.equals(sandboxSession(request, store, token))
						|| (sandbox.linkedOrderId() != null && !sandbox.linkedOrderId().equals(link.orderId()))
						|| !orderService.linkSlovakSandboxInvoice(link.orderId(), store, sample)) {
					return sandboxResponse(HttpStatus.CONFLICT, "Choose the domestic Slovak test order with the sandbox buyer DIČ and no other linked invoice.");
				}
				session.setAttribute(FRANCE_SANDBOX_SESSION, new SandboxSession(store.getId(), token, link.messageId(),
						link.orderId(), sandbox.restCall(), sandbox.route(), sandbox.buyerReference(), sandbox.sender(), sandbox.slovakEndpoints(), sandbox.salesAccount()));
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
		var routes = syntheticRoutes(store.getCountry() == null ? null : store.getCountry().getIsoCode());
		model.addAttribute("storeSandboxRoutes", routes);
		model.addAttribute("storeSandboxUsesRegisteredSeller", routes.stream().allMatch(Route::usesRegisteredSeller));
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
								  Route route, String buyerReference, String sender, VertexFranceSandbox.SlovakEndpoints slovakEndpoints,
								  boolean salesAccount) implements java.io.Serializable {
		private SandboxInvoiceReference reference() {
			return new SandboxInvoiceReference(route, messageId, salesAccount);
		}
		private SandboxSession(Integer storeId, String token, UUID messageId, Long linkedOrderId, String restCall) {
			this(storeId, token, messageId, linkedOrderId, restCall, Route.FRANCE_PEPPOL, null, null, null, false);
		}
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = "/admin/tax/taxconfiguration/oseries-taxpayers.html", produces = MediaType.APPLICATION_JSON_VALUE,
			headers = "X-Requested-With=XMLHttpRequest")
	public ResponseEntity<?> findOseriesTaxpayers(@RequestParam(defaultValue = "") String query,
												 HttpServletRequest request) throws Exception {
		MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		if (store == null || (!MerchantStore.DEFAULT_STORE.equals(store.getCode()) && !request.isUserInRole("SUPERADMIN"))) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "Only routing administrators can search taxpayers."));
		}
		store = routingHeadquarters(store);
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
		boolean isDefaultStore = MerchantStore.DEFAULT_STORE.equals(store.getCode());
		model.addAttribute("sharedTaxConnectionsEditable", isDefaultStore);
		boolean routingEditable = isDefaultStore || request.isUserInRole("SUPERADMIN");
		model.addAttribute("routingEditable", routingEditable);
		if (routingEditable) {
			model.addAttribute("oseriesSellerCode", routingHeadquarters(store).getStorename());
			addRoutingStores(model);
		}
		
		return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
	}
	
	@PreAuthorize("hasRole('TAX')")
	@RequestMapping(value="/admin/tax/taxconfiguration/save.html", method=RequestMethod.POST)
	public synchronized String saveTaxConfiguration(@Valid @ModelAttribute("taxConfiguration") TaxConfiguration taxConfiguration,
			BindingResult result, Model model, HttpServletRequest request, Locale locale, RedirectAttributes redirect) throws Exception {
		
		
		setMenu(model, request, "taxconfiguration");
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		TaxConfiguration previous = taxService.getTaxConfiguration(store);
		boolean sharedConnectionsEditable = MerchantStore.DEFAULT_STORE.equals(store.getCode());
		model.addAttribute("sharedTaxConnectionsEditable", sharedConnectionsEditable);
		model.addAttribute("savedAddressRouting", previous);
		boolean routingEditable = sharedConnectionsEditable || request.isUserInRole("SUPERADMIN");
		model.addAttribute("routingEditable", routingEditable);
		boolean saveRouting = request.getParameter("saveAddressMap") != null;
		if (saveRouting && !routingEditable) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only HQ administrators can edit address routing.");
		}
		if (routingEditable) {
			model.addAttribute("oseriesSellerCode", routingHeadquarters(store).getStorename());
			var stores = addRoutingStores(model);
			if (saveRouting) {
				validateAddressRouting(taxConfiguration, stores, result);
			}
		}
		if (!saveRouting) {
			taxConfiguration.copyAddressRoutingFrom(previous);
		}
		if (result.hasErrors()) {
			return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
		}

		if (saveRouting) {
			MerchantStore headquarters = routingHeadquarters(store);
			TaxConfiguration shared = sharedConnectionsEditable ? previous : taxService.getTaxConfiguration(headquarters);
			if (shared == null) {
				shared = new TaxConfiguration();
			}
			String id = taxConfiguration.getOseriesTaxpayerId();
			if (StringUtils.hasText(id)) {
				try {
					var taxpayer = vertex.resolveTaxpayer(headquarters.getCode(), shared, id);
					taxConfiguration.setOseriesTaxpayerId(taxpayer.id());
					taxConfiguration.setOseriesTaxpayerCode(taxpayer.code());
					taxConfiguration.setOseriesTaxpayerName(taxpayer.name());
				} catch (ResponseStatusException error) {
					result.rejectValue("oseriesTaxpayerId", "tax.routing.taxpayer", error.getReason());
					return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
				}
			} else {
				taxConfiguration.setOseriesTaxpayerId(shared.getOseriesTaxpayerId());
				taxConfiguration.setOseriesTaxpayerCode(shared.getOseriesTaxpayerCode());
				taxConfiguration.setOseriesTaxpayerName(shared.getOseriesTaxpayerName());
			}
			shared.copyAddressRoutingFrom(taxConfiguration);
			taxService.saveTaxConfiguration(shared, headquarters);
			redirect.addFlashAttribute("addressMapSaved", true);
			return "redirect:/admin/tax/taxconfiguration/edit.html#tax-address-routing";
		}

		TaxConfiguration previousEinvoicing = previous == null ? new TaxConfiguration() : previous;
		copyEinvoicingFields(previousEinvoicing, taxConfiguration, true, true, true, true, true);
		copyPeppolCheckoutFields(previousEinvoicing, taxConfiguration);
		taxConfiguration.setGermanySellerVat(previousEinvoicing.getGermanySellerVat());
		taxConfiguration.setMexicoCheckoutSandbox(previousEinvoicing.isMexicoCheckoutSandbox());
		taxConfiguration.setMexicoCheckoutPreview(previousEinvoicing.isMexicoCheckoutPreview());
		taxConfiguration.setMexicoCheckoutSat(previousEinvoicing.getMexicoCheckoutSat());
		taxConfiguration.setEinvoicingSandboxInputs(previousEinvoicing.getEinvoicingSandboxInputs());
		if (previous != null) {
			taxConfiguration.setTaxBasisCalculation(previous.getTaxBasisCalculation());
			if (sharedConnectionsEditable) {
				taxConfiguration.setTaxEinvURL(previous.getTaxEinvURL());
				taxConfiguration.setTaxEinvClientId(previous.getTaxEinvClientId());
				taxConfiguration.setTaxEinvClientSecret(previous.getTaxEinvClientSecret());
				boolean sameAuthUrl = Objects.equals(previous.getTaxAuthURL(), taxConfiguration.getTaxAuthURL());
				taxConfiguration.setTaxCalcClientSecret(savedSecret(taxConfiguration.getTaxCalcClientSecret(),
						previous.getTaxCalcClientSecret(), sameAuthUrl && Objects.equals(previous.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientId())));
				if (!sameAuthUrl) {
					taxConfiguration.setTaxEinvClientSecret("");
				}
				taxConfiguration.setTaxamoAuthToken(savedSecret(taxConfiguration.getTaxamoAuthToken(),
						previous.getTaxamoAuthToken(), Objects.equals(previous.getTaxamoValidationURL(), taxConfiguration.getTaxamoValidationURL())));
			}
			taxConfiguration.setSmartCategorizationClientSecret(savedSecret(taxConfiguration.getSmartCategorizationClientSecret(),
					previous.getSmartCategorizationClientSecret(), Objects.equals(previous.getSmartCategorizationClientId(),
							taxConfiguration.getSmartCategorizationClientId())));
			taxConfiguration.setOseriesClientSecret(savedSecret(taxConfiguration.getOseriesClientSecret(),
					previous.getOseriesClientSecret(), sameOseriesConnection(previous, taxConfiguration)));
		}
		taxService.saveTaxConfiguration(taxConfiguration, store);
		
		redirect.addFlashAttribute("success", true);
		return "redirect:/admin/tax/taxconfiguration/edit.html";
		
	}

	@InitBinder("einvoicingConfiguration")
	public void bindEinvoicingConfiguration(WebDataBinder binder) {
		binder.setAllowedFields(Stream.of(SHARED_EINVOICING_FIELDS, EINVOICING_FIELDS, GERMANY_DRAFT_FIELDS, BELGIUM_DRAFT_FIELDS,
						SLOVAKIA_DRAFT_FIELDS, CROATIA_CHECKOUT_FIELDS, PEPPOL_CHECKOUT_FIELDS, MEXICO_CHECKOUT_FIELDS, List.of("franceB2bPreview", "franceB2gPayeeBic",
                                "franceB2bLatePaymentNote", "franceB2bRecoveryFeeNote", "franceB2bDiscountNote"))
				.flatMap(List::stream).toArray(String[]::new));
	}

	@InitBinder("taxConfiguration")
	public void bindTaxConfiguration(WebDataBinder binder) {
		binder.setDisallowedFields("taxEinv*", "einvoicingSandboxInputs*", "germany*", "franceB2b*", "franceB2g*", "belgium*", "slovakia*", "croatia*", "peppolCheckout*", "mexicoCheckout*");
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

	@InitBinder("estoniaVrblSettings")
	public void bindEstoniaVrblSettings(WebDataBinder binder) {
		binder.setAllowedFields(PEPPOL_CHECKOUT_FIELDS.toArray(String[]::new));
	}

	@PreAuthorize("hasRole('TAX')")
	@PostMapping(value = EINVOICING_PATH + "/estonia/vrbl-guide.zip", produces = "application/zip")
	public ResponseEntity<byte[]> downloadEstoniaVrblGuide(
			@Valid @ModelAttribute("estoniaVrblSettings") TaxConfiguration settings, BindingResult result,
			HttpServletRequest request) throws IOException {
		MerchantStore store;
		try {
			store = einvoicingStore(request);
		} catch (ResponseStatusException e) {
			return ResponseEntity.status(e.getStatusCode()).build();
		}
		if (result.hasErrors() || !isStoreCountry(store, "EE")) {
			return ResponseEntity.badRequest().build();
		}
		byte[] xml = orderService.renderEstoniaVrblExample(store, settings);
		return ResponseEntity.ok()
				.cacheControl(CacheControl.noStore())
				.contentType(MediaType.parseMediaType("application/zip"))
				.headers(headers -> headers.setContentDisposition(ContentDisposition.attachment()
						.filename("estonia-vrbl-guide.zip").build()))
				.body(EstoniaVrblDownload.create(store, settings, xml));
	}

	public record EinvoicingStoreChoice(Integer id, String name, String code, String country) {
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = EINVOICING_PATH + "/stores.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<List<EinvoicingStoreChoice>> listEinvoicingStores(HttpServletRequest request) {
		if (!request.isUserInRole("SUPERADMIN")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		var stores = sortedEinvoicingStores().stream()
				.map(store -> new EinvoicingStoreChoice(store.getId(), store.getStorename(), store.getCode(),
						store.getCountry() == null ? null : store.getCountry().getIsoCode()))
				.toList();
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(stores);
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
		String storeCountry = store.getCountry() == null ? null : store.getCountry().getIsoCode();
		var sandboxInputs = submittedSandboxInputs(storeCountry, configuration, request, result);
		submitted.setEinvoicingSandboxInputs(sandboxInputs);
		if ("RS".equals(storeCountry) && (submitted.isPeppolCheckoutPreview() || submitted.isPeppolCheckoutSandbox())
				&& !SerbiaInvoice.validRegistration(sandboxInputs.get(SerbiaInvoice.SELLER_REGISTRATION))) {
			result.rejectValue("peppolCheckoutPreview", "tax.rs.registration", "Enter the seller company registration number.");
		}
		var peppolCountry = PeppolCheckoutInvoice.Country.forCode(storeCountry);
		boolean peppolCheckoutStore = peppolCountry != null;
		boolean profileStore = CountryProfileInvoice.supports(storeCountry);
		if (profileStore) {
			sandboxInputs.put("country", storeCountry);
			if ("NL".equals(storeCountry) && StringUtils.hasText(submitted.getPeppolCheckoutPayeeIban())) {
				String iban = StringUtils.trimAllWhitespace(submitted.getPeppolCheckoutPayeeIban()).toUpperCase(Locale.ROOT);
				if (DutchCheckoutPayment.validAccount(iban)) submitted.setPeppolCheckoutPayeeIban(iban);
				else result.rejectValue("peppolCheckoutPayeeIban", "tax.nl.iban", "Enter a valid payee IBAN or leave it blank.");
			}
			if (submitted.isPeppolCheckoutPreview() || submitted.isPeppolCheckoutSandbox()) {
				try {
					CountryProfileInvoice.validateSeller(syntheticRoutes(storeCountry).getFirst(), store, submitted);
				} catch (IllegalArgumentException e) {
					result.rejectValue("peppolCheckoutPreview", "tax.countryProfile.seller", e.getMessage());
				}
			}
		}
		boolean specializedCheckoutStore = germanStore || frenchStore || belgianStore || slovakStore;
		if (peppolCheckoutStore && !peppolCountry.canSubmit()) {
			submitted.setPeppolCheckoutSandbox(false);
		}
		if (PeppolCheckoutInvoice.enabled(storeCountry, submitted)
				&& !PeppolCheckoutInvoice.validSeller(submitted, store)) {
			result.rejectValue("peppolCheckoutPreview", "tax.peppolCheckout.seller",
					frenchStore ? "Complete the French seller address, VAT, contact, Vertex sender, registered 0225 seller address, IBAN and BIC."
							: "AU".equals(storeCountry)
							? "Set the seller ABN, store address and contact details, Vertex sender ID and 0151 seller Peppol endpoint."
							: "JP".equals(storeCountry)
							? "Set the Japanese seller qualified invoice registration, address, contact details and registered 0188 or 0221 endpoint."
							: "AE".equals(storeCountry)
							? "Set the UAE seller TRN, emirate, address, contact details, Vertex sender, registered 0235 endpoint, IBAN and trade licence with its issuing authority."
							: "IS".equals(storeCountry)
							? "Set the Icelandic seller VAT number, address and contact details, 0196 kennitala endpoint and Icelandic IBAN."
							: "Set the store VAT number, address and contact details, Vertex sender ID, seller Peppol endpoint and domestic IBAN.");
		}
		if (croatianStore && (submitted.isCroatiaCheckoutSandbox() || submitted.isCroatiaCheckoutPreview())) {
			if (!CroatiaCheckoutInvoice.validOib(store.getVatNumber())) {
				result.reject("tax.croatiaCheckout.seller", "Set the Croatian seller VAT ID in Store Details.");
			}
			try {
				// Optional legacy fallbacks. DEFAULT resolves coverage against the actual cart.
				CroatiaCheckoutInvoice.classifications(submitted.getCroatiaCheckoutKpd());
			} catch (IllegalArgumentException e) {
				result.rejectValue("croatiaCheckoutKpd", "tax.croatiaCheckout.kpd", e.getMessage());
			}
		}
		if ("MX".equals(storeCountry)) {
			try {
				MexicoCheckoutInvoice.classifications(submitted.getMexicoCheckoutSat());
			} catch (IllegalArgumentException e) {
				result.rejectValue("mexicoCheckoutSat", "tax.mexicoCheckout.sat", e.getMessage());
			}
			if ((submitted.isMexicoCheckoutSandbox() || submitted.isMexicoCheckoutPreview()) && !MexicoCheckoutInvoice.validRfc(store.getVatNumber())) {
				result.rejectValue("mexicoCheckoutSat", "tax.mexicoCheckout.rfc", "Save the registered Mexican TEST seller RFC in Store Details.");
			}
		}
		if (slovakStore && (submitted.isSlovakiaInvoicePreview() || submitted.isPeppolCheckoutSandbox())
				&& !SlovakiaInvoice.validSeller(submitted, store)) {
			result.reject("tax.slovakiaInvoice.seller", "Complete the Slovak VAT number, store address and contact details, Vertex sender ID, seller DIČ and payee IBAN.");
		}
		if (slovakStore && StringUtils.hasText(submitted.getSlovakiaSandboxBuyerDic())
				&& !SlovakiaInvoice.validDic(submitted.getSlovakiaSandboxBuyerDic())) {
			result.rejectValue("slovakiaSandboxBuyerDic", "tax.slovakiaInvoice.buyerDic", "Enter a valid sandbox buyer DIČ.");
		}
		if (belgianStore && (submitted.isBelgiumInvoicePreview() || submitted.isPeppolCheckoutSandbox())
				&& !BelgiumInvoice.validSeller(submitted, store)) {
			result.reject("tax.belgiumInvoice.seller", "Save the Belgian VAT number and address in Store Details, and enter the registered Peppol endpoint and Belgian IBAN.");
		}
		submitted.setGermanySellerVat(configuration.getGermanySellerVat());
		if (germanStore && (submitted.isGermanyInvoicePreview() || submitted.isPeppolCheckoutSandbox())
				&& !GermanyInvoice.validSeller(submitted, store)) {
			result.reject("tax.germanyInvoice.seller", "Enter the seller VAT ID in Store Details and complete the store address, contact details, Vertex sender ID, Peppol endpoint and German IBAN to enable Germany drafts.");
		}
		if (submitted.isPeppolCheckoutSandbox() && storeCountry != null) {
			Route route = switch (storeCountry) {
				case "FR" -> Route.FRANCE_CHECKOUT;
				case "DE" -> Route.GERMANY_B2B;
				case "BE" -> Route.BELGIUM_B2B;
				case "SK" -> Route.SLOVAKIA_B2B;
				case "IE" -> Route.IRELAND_B2G;
				case "IS" -> Route.ICELAND_B2G;
				case "AE" -> Route.UAE_B2B;
				default -> null;
			};
			if (route != null) {
				try {
					franceSandbox.checkoutReceiver(route, submitted);
					if (route == Route.UAE_B2B) franceSandbox.checkoutReceiver(Route.UAE_B2G, submitted);
				} catch (IllegalArgumentException | IOException e) {
					result.rejectValue("peppolCheckoutSandbox", "tax.peppolCheckout.profile", e.getMessage());
				}
			}
		}
		String activeCountry = requestedEinvoicingCountry(request, store);
		if (result.hasErrors()) {
			String countryWithError = result.getAllErrors().stream().map(error -> {
				String key = error instanceof FieldError field ? field.getField() : error.getCode();
				if (key != null && (key.startsWith("franceB2b") || key.startsWith("tax.franceB2b"))) return "FR";
				if (key != null && (key.startsWith("belgium") || key.startsWith("tax.belgiumInvoice"))) return "BE";
				if (key != null && (key.startsWith("slovakia") || key.startsWith("tax.slovakiaInvoice"))) return "SK";
				if (key != null && key.startsWith("peppolCheckout") && (profileStore || peppolCheckoutStore || specializedCheckoutStore)) return storeCountry;
				if (key != null && key.startsWith("mexicoCheckout")) return "MX";
				if (key != null && (key.startsWith("croatia") || key.startsWith("tax.croatiaCheckout"))) return "HR";
				if (key != null && (key.startsWith("germany") || key.startsWith("tax.germanyInvoice"))) return "DE";
				return null;
			}).filter(Objects::nonNull).findFirst().orElse(activeCountry);
			if (croatianStore && result.hasFieldErrors("peppolCheckout*")) {
				sandboxInputs.put(SANDBOX_ROUTE_INPUT, Route.CROATIA_B2G.name());
			} else if (croatianStore && result.hasFieldErrors("croatia*")) {
				sandboxInputs.put(SANDBOX_ROUTE_INPUT, Route.CROATIA_B2B.name());
			}
			model.addAttribute("activeEinvoicingCountry", countryWithError);
			model.addAttribute("sandboxFormInputs", sandboxInputs);
			prepareEinvoicingPage(model, request, store, configuration);
			return EINVOICING_VIEW;
		}
		if (MerchantStore.DEFAULT_STORE.equals(store.getCode())) {
			saveSharedEinvoicingConnection(configuration, submitted, request);
		}
		copyEinvoicingFields(submitted, configuration, germanStore, frenchStore, belgianStore, slovakStore, croatianStore);
		configuration.setEinvoicingSandboxInputs(sandboxInputs);
		if ("MX".equals(storeCountry)) {
			configuration.setMexicoCheckoutSandbox(submitted.isMexicoCheckoutSandbox());
			configuration.setMexicoCheckoutPreview(submitted.isMexicoCheckoutPreview());
			configuration.setMexicoCheckoutSat(submitted.getMexicoCheckoutSat());
		}
		if (peppolCheckoutStore || profileStore) {
			copyPeppolCheckoutFields(submitted, configuration);
		} else if (specializedCheckoutStore) {
			configuration.setPeppolCheckoutSandbox(submitted.isPeppolCheckoutSandbox());
		}
		taxService.saveTaxConfiguration(configuration, store);
		if (StringUtils.hasText(request.getParameter("storeId"))) {
			redirect.addAttribute("storeId", store.getId());
		}
		redirect.addFlashAttribute("success", true);
		redirect.addFlashAttribute("activeEinvoicingCountry", activeCountry);
		return "redirect:" + EINVOICING_PATH + "/edit.html";
	}

	private void saveSharedEinvoicingConnection(TaxConfiguration saved, TaxConfiguration submitted, HttpServletRequest request) {
		String url = request.getParameter("taxEinvURL") == null ? saved.getTaxEinvURL() : submitted.getTaxEinvURL();
		String clientId = request.getParameter("taxEinvClientId") == null ? saved.getTaxEinvClientId() : submitted.getTaxEinvClientId();
		String secret = request.getParameter("taxEinvClientSecret") == null ? "" : submitted.getTaxEinvClientSecret();
		boolean sameConnection = Objects.equals(saved.getTaxEinvURL(), url) && Objects.equals(saved.getTaxEinvClientId(), clientId);
		saved.setTaxEinvClientSecret(savedSecret(secret, saved.getTaxEinvClientSecret(), sameConnection));
		saved.setTaxEinvURL(url);
		saved.setTaxEinvClientId(clientId);
	}

	private void prepareEinvoicingPage(Model model, HttpServletRequest request, MerchantStore store,
			TaxConfiguration configuration) throws Exception {
		setMenu(model, request, "e-invoicing");
		if (!model.containsAttribute("activeEinvoicingCountry")) {
			model.addAttribute("activeEinvoicingCountry", requestedEinvoicingCountry(request, store));
		}
		model.addAttribute("vertexAuthConfigured", configuration != null && StringUtils.hasText(configuration.getTaxAuthURL()));
		boolean sharedConnectionEditable = MerchantStore.DEFAULT_STORE.equals(store.getCode());
		model.addAttribute("sharedEinvoicingConnectionEditable", sharedConnectionEditable);
		model.addAttribute("einvoicingStore", store);
		List<MerchantStore> availableStores = List.of(store);
		if (request.isUserInRole("SUPERADMIN")) {
			availableStores = sortedEinvoicingStores();
			model.addAttribute("einvoicingStores", availableStores);
		}
		Map<String, List<MerchantStore>> countryStores = new LinkedHashMap<>();
		for (EinvoicingCountryTab tab : EINVOICING_COUNTRIES) {
			countryStores.put(tab.code(), availableStores.stream().filter(candidate -> isStoreCountry(candidate, tab.code())).toList());
		}
		model.addAttribute("einvoicingCountryTabs", EINVOICING_COUNTRIES);
		model.addAttribute("einvoicingCountryStores", countryStores);
		boolean profileStore = EINVOICING_COUNTRIES.stream().anyMatch(tab ->
				tab.countryProfile() && isStoreCountry(store, tab.code()));
		model.addAttribute("einvoicingProfileStore", profileStore);
		if (profileStore) {
			String code = store.getCountry().getIsoCode().toUpperCase(Locale.ROOT);
			model.addAttribute("invoiceProfileSender", "PT".equals(code) || "RO".equals(code) || "RS".equals(code) || "GR".equals(code) || "IT".equals(code)
					? CountryProfileInvoice.italyIdentifier(store.getVatNumber())
					: HardcodedValueFetcher.sandboxValue(code, "Sender"));
			model.addAttribute("invoiceProfileReceiver", HardcodedValueFetcher.sandboxValue(code, "Receiver"));
			model.addAttribute("invoiceProfileEndpoints", CountryProfileInvoice.hasEndpoints(code));
		}
		model.addAttribute("germanVatStores", isStoreCountry(store, "DE") ? List.of(store) : countryStores.get("DE"));
		model.addAttribute("frenchVatStores", isStoreCountry(store, "FR") ? List.of(store) : countryStores.get("FR"));
		model.addAttribute("belgianVatStores", isStoreCountry(store, "BE") ? List.of(store) : countryStores.get("BE"));
		model.addAttribute("slovakVatStores", isStoreCountry(store, "SK") ? List.of(store) : countryStores.get("SK"));
		addSandboxControls(model, request, store);
		if (store.getCountry() != null) {
			String country = store.getCountry().getIsoCode();
			var storedInputs = savedSandboxInputs(country, configuration, request.isUserInRole("SUPERADMIN"));
			if (!model.containsAttribute("sandboxFormInputs")) model.addAttribute("sandboxFormInputs", storedInputs);
			var profiles = SandboxProfiles.forStore(country, configuration);
			model.addAttribute("storeSandboxProfile", profiles.account());
			model.addAttribute("sandboxSalesAvailable", HardcodedValueFetcher.hasSalesProfile(country));
			var successful = SuccessfulSandboxFields.read(country, store.getId(), profiles);
			if ("HR".equals(country)) {
				model.addAttribute("croatiaPeppolSellerVat", successful.path(Route.CROATIA_B2G.name())
						.path("SellerTaxId").asText(HardcodedValueFetcher.sandboxValue(country, "AccountingSupplierPartyVAT")));
			}
			var fillValues = einvoicingTestFields(country, successful, com.fasterxml.jackson.databind.node.MissingNode.getInstance(), configuration);
			model.addAttribute("checkoutSandboxVerification", HardcodedValueFetcher.sandboxValue(country, "VerificationNote"));
			addSavedInvoiceFields(fillValues, country, configuration);
			if (sharedConnectionEditable && configuration != null) {
				putSavedInvoiceValue(fillValues, "taxEinvURL", configuration.getTaxEinvURL());
				putSavedInvoiceValue(fillValues, "taxEinvClientId", configuration.getTaxEinvClientId());
			}
			storedInputs.forEach((field, value) -> {
				if (StringUtils.hasText(value)) fillValues.put(field, value);
			});
			model.addAttribute("einvoicingTestFields", fillValues);
		}
	}

	private Map<String, Integer> sandboxInputLimits(String country, boolean superadmin) {
		Map<String, Integer> fields = new LinkedHashMap<>();
		var routes = syntheticRoutes(country);
		if (routes.isEmpty()) return fields;
		fields.put(SANDBOX_ROUTE_INPUT, 40);
		fields.put(SandboxProfiles.SELLER, 7);
		fields.put(SandboxProfiles.BUYER, 7);
		if ("NL".equals(country)) fields.putAll(DutchSandboxOptions.FIELDS);
		if ("RS".equals(country)) fields.put(SerbiaInvoice.SELLER_REGISTRATION, 8);
		if (!routes.stream().allMatch(Route::usesRegisteredSeller)) fields.put(SANDBOX_SELLER_INPUT, 32);
		if ("FR".equals(country) || "PL".equals(country) || "HR".equals(country)) fields.put(SANDBOX_SENDER_INPUT, 100);
		if ("HR".equals(country)) {
			fields.put(SANDBOX_BUYER_OIB_INPUT, 24);
			if (superadmin) {
				fields.put(PAYMENT_INVOICE_INPUT, 36);
				fields.put(PAYMENT_REPORT_INPUT, 36);
			}
		}
		if ("PL".equals(country)) fields.put(SANDBOX_BUYER_NIP_INPUT, 20);
		if ("DE".equals(country) || "BE".equals(country) || "FR".equals(country) || "SK".equals(country)) {
			fields.put(SANDBOX_MESSAGE_INPUT, 36);
			fields.put(SANDBOX_ORDER_INPUT, 19);
		}
		return fields;
	}

	private Map<String, String> savedSandboxInputs(String country, TaxConfiguration configuration, boolean superadmin) {
		Map<String, String> inputs = new LinkedHashMap<>();
		if (configuration == null || country == null) return inputs;
		var saved = configuration.getEinvoicingSandboxInputs();
		if (!country.equals(saved.get("country"))) return inputs;
		for (String field : sandboxInputLimits(country, superadmin).keySet()) {
			if (saved.containsKey(field)) inputs.put(field, saved.get(field));
		}
		return inputs;
	}

	private Map<String, String> submittedSandboxInputs(String country, TaxConfiguration configuration,
			HttpServletRequest request, BindingResult result) {
		var inputs = savedSandboxInputs(country, configuration, true);
		if (country == null) return inputs;
		for (var field : sandboxInputLimits(country, request.isUserInRole("SUPERADMIN")).entrySet()) {
			String input = request.getParameter(field.getKey());
			if (input == null) continue;
			String value = input.strip();
			if (value.length() > field.getValue()) {
				result.reject("tax.einvoicing.sandbox.length", "A sandbox input exceeds its maximum length.");
			} else if (SANDBOX_ROUTE_INPUT.equals(field.getKey()) && !value.isEmpty()
					&& syntheticRoutes(country).stream().noneMatch(route -> route.name().equals(value))) {
				result.reject("tax.einvoicing.sandbox.route", "Select a sandbox route for this store’s country.");
			} else {
				inputs.put(field.getKey(), value);
			}
		}
		if ("NL".equals(country)) {
			try {
				DutchSandboxOptions.from(inputs);
			} catch (IllegalArgumentException e) {
				result.reject("tax.einvoicing.dutch.example", e.getMessage());
			}
		}
		if (!inputs.isEmpty()) {
			inputs.put("country", country);
			try {
				validateProfiles(country, inputs);
			} catch (IllegalArgumentException e) {
				result.reject("tax.einvoicing.profiles", e.getMessage());
			}
		}
		return inputs;
	}

	private static void validateProfiles(String country, Map<String, String> inputs) {
		var profiles = SandboxProfiles.from(country, inputs);
		if ((profiles.salesSeller() || !profiles.salesBuyer()) && !HardcodedValueFetcher.hasSalesProfile(country)) {
			throw new IllegalArgumentException("No Vertex - Sales TEST configuration for " + country + ".");
		}
	}

	private List<MerchantStore> sortedEinvoicingStores() {
		return merchantStoreService.list().stream()
				.sorted(Comparator.comparing(MerchantStore::getStorename, String.CASE_INSENSITIVE_ORDER)
						.thenComparing(MerchantStore::getCode)).toList();
	}

	@PreAuthorize("hasRole('TAX')")
	@GetMapping(value = EINVOICING_PATH + "/test-fields.html", produces = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<Map<String, String>> confirmedTestFields(@RequestParam Route route, HttpServletRequest request) {
		var store = einvoicingStore(request);
		if (route.historicalOnly() || !isStoreCountry(store, route.country()) || route == Route.FRANCE_CHECKOUT) {
			return ResponseEntity.badRequest().build();
		}
		var selected = new TaxConfiguration();
		var inputs = new LinkedHashMap<String, String>();
		inputs.put("country", route.country());
		for (var key : List.of(SandboxProfiles.SELLER, SandboxProfiles.BUYER)) {
			if (request.getParameter(key) != null) inputs.put(key, request.getParameter(key));
		}
		boolean explicit = inputs.size() > 1;
		if (explicit) {
			try {
				validateProfiles(route.country(), inputs);
			} catch (IllegalArgumentException e) {
				return ResponseEntity.badRequest().build();
			}
			selected.setEinvoicingSandboxInputs(inputs);
		}
		var saved = explicit ? SuccessfulSandboxFields.read(route.country(), store.getId(), SandboxProfiles.from(route.country(), inputs))
				: SuccessfulSandboxFields.read(route.country(), store.getId());
		var confirmed = saved.path(route.name());
		if (route == Route.FRANCE_PEPPOL && confirmed.isMissingNode()) {
			confirmed = saved.path(Route.FRANCE_CHECKOUT.name());
		}
		Map<String, String> fields = !explicit && confirmed.isEmpty() ? Map.of() : einvoicingTestFields(route.country(), saved, confirmed, selected);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(fields);
	}

	private Map<String, String> einvoicingTestFields(String country, JsonNode successfulRoutes, JsonNode latest, TaxConfiguration config) {
		Map<String, String> fields = new LinkedHashMap<>();
		if (country == null) return fields;
		String sender = einvoicingTestValue(latest, country, "Sender", config);
		String sellerScheme = einvoicingTestValue(latest, country, "SenderEndpointIDSchemeID", config);
		String sellerEndpoint = einvoicingTestValue(latest, country, "SenderEndpointID", config);
		String buyerScheme = einvoicingTestValue(latest, country, "ReceiverEndpointIDSchemeID", config);
		String buyerEndpoint = einvoicingTestValue(latest, country, "ReceiverEndpointID", config);
		String buyerVat = latest.path("BuyerTaxId").asText(einvoicingTestValue(latest, country, "AccountingCustomerPartyVAT", config));
		String iban = einvoicingTestValue(latest, country, "PayeeIban", config);
		if (!StringUtils.hasText(iban)) iban = HardcodedValueFetcher.checkoutTestValue(country, "PayeeIban");
		var peppolCountry = PeppolCheckoutInvoice.Country.forCode(country);
		if (CountryProfileInvoice.supports(country)) {
			fields.put("peppolCheckoutSender", sender);
			if (CountryProfileInvoice.hasEndpoints(country)) {
				if ("NL".equals(country) && !CountryProfileInvoice.dutchRegistration(sellerScheme, sellerEndpoint)) {
					sellerScheme = HardcodedValueFetcher.sandboxValue(country, "SenderEndpointIDSchemeID");
					sellerEndpoint = HardcodedValueFetcher.sandboxValue(country, "SenderEndpointID");
				}
				fields.put("peppolCheckoutSellerScheme", sellerScheme);
				fields.put("peppolCheckoutSellerEndpoint", sellerEndpoint);
			}
		}
		if (peppolCountry != null) {
			fields.put("peppolCheckoutSender", sender);
			if (PeppolCheckoutInvoice.validSellerEndpoint(peppolCountry, sellerScheme, sellerEndpoint)) {
				fields.put("peppolCheckoutSellerScheme", sellerScheme);
				fields.put("peppolCheckoutSellerEndpoint", sellerEndpoint);
			}
			fields.put("peppolCheckoutPayeeIban", iban);
			if ("FR".equals(country) && StringUtils.hasText(iban) && iban.equals(HardcodedValueFetcher.checkoutTestValue(country, "PayeeIban"))) {
				fields.put("franceB2gPayeeBic", HardcodedValueFetcher.checkoutTestValue(country, "PayeeBic"));
			}
		}
		switch (country) {
			case "DE" -> {
				fields.put("germanyInvoiceSender", sender);
				fields.put("germanySellerPeppolScheme", sellerScheme);
				fields.put("germanySellerPeppolEndpoint", sellerEndpoint);
				fields.put("germanyPayeeIban", iban);
				addGermanTestRecipient(fields, successfulRoutes.path(Route.GERMANY_B2B.name()), "germanySandboxB2b", config);
				addGermanTestRecipient(fields, successfulRoutes.path(Route.GERMANY_B2G.name()), "germanySandboxB2g", config);
				String reference = einvoicingTestValue(successfulRoutes.path(Route.GERMANY_B2G.name()), country, "BuyerReference", config);
				if (GermanyInvoice.validLeitwegId(reference)) fields.put("germanySandboxLeitwegId", reference);
			}
			case "BE" -> {
				fields.put("belgium-invoice-sender", sender);
				fields.put("belgium-seller-scheme", sellerScheme);
				fields.put("belgium-seller-endpoint", sellerEndpoint);
				fields.put("belgium-seller-iban", iban);
			}
			case "SK" -> {
				fields.put("slovakia-invoice-sender", sender);
				fields.put("slovakia-payee-iban", iban);
				if (SlovakiaInvoice.validDic(sellerEndpoint)) fields.put("slovakia-seller-dic", sellerEndpoint);
				if (SlovakiaInvoice.DIC_SCHEME.equals(buyerScheme) && SlovakiaInvoice.validDic(buyerEndpoint)) {
					fields.put("slovakia-sandbox-buyer-dic", buyerEndpoint);
				}
			}
			case "FR", "HR", "PL" -> fields.put("einvoicing-sandbox-sender", sender);
			default -> { }
		}
		if (("HR".equals(country) || "MX".equals(country)) && latest.has("Classifications")) {
			var codes = new java.util.StringJoiner("\n");
			latest.path("Classifications").properties().forEach(item -> codes.add(item.getKey() + "=" + item.getValue().asText()));
			fields.put("HR".equals(country) ? "croatia-checkout-kpd" : "mexico-checkout-sat", codes.toString());
		}
		if ("HR".equals(country) && CroatiaCheckoutInvoice.validOib(buyerVat)) {
			fields.put("einvoicing-sandbox-buyer-oib", buyerVat.replaceFirst("^HR", ""));
		}
		if ("PL".equals(country) && buyerVat.matches("(?:PL)?[0-9]{10}")) {
			fields.put("einvoicing-sandbox-buyer-nip", buyerVat.replaceFirst("^PL", ""));
		}
		fields.values().removeIf(value -> !StringUtils.hasText(value));
		var routes = syntheticRoutes(country);
		if (!routes.isEmpty()) {
			String latestRoute = SuccessfulSandboxFields.latestRoute(successfulRoutes);
			fields.put("einvoicing-sandbox-route", routes.stream().map(Route::name)
					.filter(latestRoute::equals).findFirst().orElse(routes.getFirst().name()));
			if (!routes.stream().allMatch(Route::usesRegisteredSeller)) {
				String sellerVat = Objects.toString(latest.path("SellerTaxId").asText(einvoicingTestValue(latest, country, "AccountingSupplierPartyVAT", config)), "");
				if ("SK".equals(country) && !sellerVat.replaceFirst("^SK", "").equals(sellerEndpoint)) sellerVat = "";
				fields.put("einvoicing-sandbox-seller-vat", sellerVat);
			}
		}
		return fields;
	}

	private void addSavedInvoiceFields(Map<String, String> values, String country, TaxConfiguration saved) {
		if (saved == null || country == null) return;
		var properties = PropertyAccessorFactory.forBeanPropertyAccess(saved);
		Map<String, String> fields = switch (country) {
			case "DE" -> Map.ofEntries(Map.entry("germanyInvoiceSender", "germanyInvoiceSender"),
					Map.entry("germanySellerPeppolScheme", "germanySellerPeppolScheme"), Map.entry("germanySellerPeppolEndpoint", "germanySellerPeppolEndpoint"),
					Map.entry("germanyPayeeIban", "germanyPayeeIban"), Map.entry("germanySandboxLeitwegId", "germanySandboxLeitwegId"),
					Map.entry("germanySandboxB2bSender", "germanySandboxB2b.senderId"), Map.entry("germanySandboxB2bScheme", "germanySandboxB2b.peppolScheme"),
					Map.entry("germanySandboxB2bEndpoint", "germanySandboxB2b.peppolEndpoint"), Map.entry("germanySandboxB2gSender", "germanySandboxB2g.senderId"),
					Map.entry("germanySandboxB2gScheme", "germanySandboxB2g.peppolScheme"), Map.entry("germanySandboxB2gEndpoint", "germanySandboxB2g.peppolEndpoint"));
			case "BE" -> Map.of("belgium-invoice-sender", "belgiumInvoiceSender", "belgium-seller-scheme", "belgiumSellerPeppolScheme",
					"belgium-seller-endpoint", "belgiumSellerPeppolEndpoint", "belgium-seller-iban", "belgiumPayeeIban");
			case "SK" -> Map.of("slovakia-invoice-sender", "slovakiaInvoiceSender", "slovakia-payee-iban", "slovakiaPayeeIban",
					"slovakia-seller-dic", "slovakiaSellerDic", "slovakia-sandbox-buyer-dic", "slovakiaSandboxBuyerDic");
			case "HR" -> Map.of("croatia-checkout-kpd", "croatiaCheckoutKpd",
					"peppolCheckoutSender", "peppolCheckoutSender", "peppolCheckoutSellerScheme", "peppolCheckoutSellerScheme",
					"peppolCheckoutSellerEndpoint", "peppolCheckoutSellerEndpoint", "peppolCheckoutPayeeIban", "peppolCheckoutPayeeIban");
			// Dutch endpoint pairs come from the confirmed route or TEST profile. The form
			// still displays the merchant's saved inputs until they choose to clear them.
			case "NL" -> Map.of("peppolCheckoutSender", "peppolCheckoutSender", "peppolCheckoutPayeeIban", "peppolCheckoutPayeeIban");
			case "MX" -> Map.of("mexico-checkout-sat", "mexicoCheckoutSat");
			default -> PeppolCheckoutInvoice.supports(country) || CountryProfileInvoice.supports(country) ? Map.of("peppolCheckoutSender", "peppolCheckoutSender",
					"peppolCheckoutSellerScheme", "peppolCheckoutSellerScheme", "peppolCheckoutSellerEndpoint", "peppolCheckoutSellerEndpoint",
					"peppolCheckoutPayeeIban", "peppolCheckoutPayeeIban") : Map.of();
		};
		fields.forEach((id, property) -> putSavedInvoiceValue(values, id, (String) properties.getPropertyValue(property)));
		if ("AE".equals(country)) {
			putSavedInvoiceValue(values, "uaeSellerTradeLicense", saved.getUaeSellerTradeLicense());
			putSavedInvoiceValue(values, "uaeSellerLicensingAuthority", saved.getUaeSellerLicensingAuthority());
		}
		if ("FR".equals(country)) {
			putSavedInvoiceValue(values, "franceB2bLatePaymentNote", saved.getFranceB2bLatePaymentNote());
			putSavedInvoiceValue(values, "franceB2bRecoveryFeeNote", saved.getFranceB2bRecoveryFeeNote());
			putSavedInvoiceValue(values, "franceB2bDiscountNote", saved.getFranceB2bDiscountNote());
			putSavedInvoiceValue(values, "franceB2gPayeeBic", saved.getFranceB2gPayeeBic());
		}
	}

	private static void putSavedInvoiceValue(Map<String, String> values, String field, String value) {
		if (StringUtils.hasText(value)) values.put(field, value);
	}

	private List<Route> syntheticRoutes(String country) {
		return Stream.of(Route.values()).filter(route -> !route.historicalOnly() && route != Route.FRANCE_CHECKOUT && route.country().equalsIgnoreCase(country)).toList();
	}

	private static String einvoicingTestValue(JsonNode successfulFields, String country, String key, TaxConfiguration config) {
		String fallback = config == null || config.getEinvoicingSandboxInputs().isEmpty()
				? HardcodedValueFetcher.sandboxValue(country, key) : HardcodedValueFetcher.sandboxValue(country, key, config);
		return successfulFields.path(key).asText(fallback);
	}

	private static void addGermanTestRecipient(Map<String, String> fields, JsonNode successfulFields, String prefix, TaxConfiguration config) {
		fields.put(prefix + "Sender", einvoicingTestValue(successfulFields, "DE", "Sender", config));
		fields.put(prefix + "Scheme", einvoicingTestValue(successfulFields, "DE", "ReceiverEndpointIDSchemeID", config));
		fields.put(prefix + "Endpoint", einvoicingTestValue(successfulFields, "DE", "ReceiverEndpointID", config));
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
			target.setFranceB2gPayeeBic(source.getFranceB2gPayeeBic());
			target.setFranceB2bLatePaymentNote(source.getFranceB2bLatePaymentNote());
			target.setFranceB2bRecoveryFeeNote(source.getFranceB2bRecoveryFeeNote());
			target.setFranceB2bDiscountNote(source.getFranceB2bDiscountNote());
		}
	}

	private void copyPeppolCheckoutFields(TaxConfiguration source, TaxConfiguration target) {
		var input = PropertyAccessorFactory.forBeanPropertyAccess(source);
		var output = PropertyAccessorFactory.forBeanPropertyAccess(target);
		PEPPOL_CHECKOUT_FIELDS.forEach(field -> output.setPropertyValue(field, input.getPropertyValue(field)));
	}

	private MerchantStore routingHeadquarters(MerchantStore store) throws Exception {
		if (MerchantStore.DEFAULT_STORE.equals(store.getCode())) return store;
		var headquarters = merchantStoreService.getByCode(MerchantStore.DEFAULT_STORE);
		if (headquarters == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Default headquarters store is unavailable.");
		}
		return headquarters;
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
			if (store.isBusinessAddress()) label += " · Business";
			options.put(AddressSource.forStore(code), headquarters.containsKey(code) ? label + " · HQ" : label);
		}
		model.addAttribute("routingHeadquarters", headquarters);
		model.addAttribute("routingStoreNodes", stores);
		model.addAttribute("routingStores", options);
		return options;
	}

	private void validateAddressRouting(TaxConfiguration configuration, Map<String, String> stores, BindingResult result) {
		validateSource("administrativeOriginSource", configuration.getAdministrativeOriginSource(), stores, true, result);
		validateSource("physicalOriginSource", configuration.getPhysicalOriginSource(), stores, true, result);
		validateSource("administrativeDestinationSource", configuration.getAdministrativeDestinationSource(), stores, true, result);
		validateSource("destinationSource", configuration.getDestinationSource(), stores, false, result);

	}

	private void validateSource(String field, String source, Map<String, String> stores, boolean optional, BindingResult result) {
		if (source == null || stores.containsKey(source)) {
			return;
		}
		switch (source) {
			case AddressSource.SELLER, AddressSource.LOCAL, AddressSource.SHIPPING, AddressSource.BILLING -> { }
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
		model.addAttribute("activeTaxSection", section);
		//

	}

}
