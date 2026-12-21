package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.gson.Gson;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.modules.integration.shipping.impl.StorePickupShippingQuote;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.tax.taxamo.*;
import com.salesmanager.core.business.services.tax.vertex.*;
import com.salesmanager.core.model.catalog.product.Product.TaxMeasurementUnit;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.UrlEncodedFormEntity;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicNameValuePair;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.inject.Inject;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

@Service("taxServiceVtx")
public class  TaxServiceVtxImpl
		implements TaxServiceVtx {
	
	private final static String DEFAULT_TAX_CLASS = "DEFAULT";
	private static final String SHIPPING_PRODUCT_CLASS = "SHIPPING";
	private static final BigDecimal KILOGRAMS_PER_POUND = new BigDecimal("0.45359237");

	private final ObjectMapper mapper = new ObjectMapper();
	private final Gson gson = new Gson();
	private final ThreadLocal<List<String>> restCalls = ThreadLocal.withInitial(ArrayList::new);

	@Inject
	private TaxConfigurationService configurations;

	@Inject
	private MerchantStoreService merchantStoreService;
	
	@Inject
	private TaxRateService taxRateService;
	
	@Inject
	private TaxClassService taxClassService;

	@Inject
	private ProductService productService;
	
	@Override
	public TaxConfiguration getTaxConfiguration(MerchantStore store) throws ServiceException {
		return configurations.get(store);
	}

	@Override
	public MerchantStore checkoutInvoiceSeller(MerchantStore store) throws ServiceException {
		return OseriesAddressRouting.checkoutSeller(getTaxConfiguration(store), store, merchantStoreService);
	}

	@Override
	public void saveTaxConfiguration(TaxConfiguration settings, MerchantStore store) throws ServiceException {
		configurations.save(settings, store);
	}

	@Override
	public VtxTaxCalc calculateTax(OrderSummary orderSummary, Customer customer, MerchantStore store, Language language) throws ServiceException {
		restCalls.get().clear();


		if (customer == null || customer.getBilling() == null) {
			return null;
		}
		customer.getBilling().setIsVatValid(null);
		if (customer.getBilling().getCountry() == null) {
			return null;
		}

		//set all the config information
		TaxConfiguration taxConfiguration = getTaxConfiguration(store);
		if(taxConfiguration == null) {
		throw new ServiceException("error getting taxConfig in Vertex Tax Calculation");
		}



		//List<TaxItem> taxLines = new ArrayList<TaxItem>();
		List<ShoppingCartItem> items = orderSummary.getProducts();
		if(items==null) {
			return null;
		}

		boolean validVAT = validateBillingVat(customer.getBilling(), taxConfiguration);
		ShippingSummary shippingSummary = orderSummary.getShippingSummary();
		boolean storePickup = shippingSummary != null
				&& (StorePickupShippingQuote.MODULE_CODE.equals(shippingSummary.getShippingModule())
				|| StorePickupShippingQuote.MODULE_CODE.equals(shippingSummary.getShippingOptionCode()));

//vtx begin

		VtxTaxCalc vtxEngineCalculation=new VtxTaxCalc();
		VtxTaxCalcReq calcRequest=new VtxTaxCalcReq();
		String 	accessToken = "";
		try {
			accessToken = getAuthentication(taxConfiguration.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientSecret(), taxConfiguration.getTaxAuthURL());
			calcRequest.setDocumentDate(taxDocumentDate(orderSummary.getTaxDateOverride()));
			calcRequest.setSaleMessageType("QUOTATION");
			calcRequest.setTransactionType("SALE");
			Seller seller = new Seller();

			calcRequest.setSeller(seller);

			Delivery quotedDelivery = shippingSummary == null ? null : shippingSummary.getDeliveryAddress();
			Delivery shipTo = quotedDelivery != null && quotedDelivery.getCountry() != null
					? quotedDelivery : customer.getDelivery();
			// The form can still contain a previous shipping company after switching back to billing.
			Delivery buyerDelivery = storePickup || orderSummary.isShipToBillingAddress() ? null : shipTo;
			var cust = vertexBuyer(customer, customer.getBilling(), validVAT, buyerDelivery);
			var resolution = OseriesAddressRouting.apply(taxConfiguration, store, merchantStoreService,
					customer.getBilling(), shipTo, storePickup, orderSummary.getBusinessCustomer(), seller, cust);
			applyCroatianRegistration(seller, resolution.invoiceSeller(), cust.destination);

			calcRequest.setCustomer(cust);

			ArrayList<LineItem> itemsVtx=new ArrayList<LineItem>();

			for (ShoppingCartItem it :orderSummary.getProducts())
			{
				LineItem itVtx=new LineItem();
				itVtx.extendedPrice=it.getSubTotal();
				itVtx.unitPrice=it.getItemPrice();
				itVtx.quantity=new Quantity();
				itVtx.quantity.value=it.getQuantity();
				setProductMeasurement(itVtx, it.getProduct());

				itVtx.product=new Product();

				// to Resolve issue of Hibernate / DB2 data not being sorted with languages, test store language then apply
				// correct language product in Object

				for(ProductDescription desc : it.getProduct().getDescriptions())
				{
					if(Objects.equals(language.getCode(), desc.getLanguage().getCode()))
					{
						itVtx.product.productClass=desc.getName();
					}
				}

				if (it.getProduct().getSku()!=null)
					itVtx.product.value= it.getProduct().getSku();

				//replacing this code as it can flip the language

			itemsVtx.add(itVtx);

			}

			if (!storePickup) {
				BigDecimal shippingAmount = BigDecimal.ZERO;
				if (shippingSummary != null && shippingSummary.getShipping() != null
						&& shippingSummary.getShipping().signum() > 0) {
					shippingAmount = shippingSummary.getShipping();
					if (shippingSummary.getHandling() != null && shippingSummary.getHandling().signum() > 0) {
						shippingAmount = shippingAmount.add(shippingSummary.getHandling());
					}
				}
				LineItem shippingLine = new LineItem();
				shippingLine.extendedPrice = shippingAmount;
				shippingLine.unitPrice = shippingAmount;
				shippingLine.quantity = new Quantity();
				shippingLine.quantity.value = 1;
				shippingLine.product = new Product();
				shippingLine.product.value = SHIPPING_PRODUCT_CLASS;
				shippingLine.product.productClass = SHIPPING_PRODUCT_CLASS;
				itemsVtx.add(shippingLine);
			}

			calcRequest.setLineItems(itemsVtx);

			vtxEngineCalculation=doCalculation(calcRequest, accessToken, taxConfiguration.getTaxCalcURL());
			if (vtxEngineCalculation != null && vtxEngineCalculation.data != null
					&& vtxEngineCalculation.data.getlineItems() != null) {
				vtxEngineCalculation.taxRouting = resolution.routing().withTaxResult(
						cust.customerCode.isBusinessIndicator, situs(vtxEngineCalculation));
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}

//vtx end
		if (vtxEngineCalculation==null || vtxEngineCalculation.data==null || vtxEngineCalculation.data.getlineItems()==null || vtxEngineCalculation.data.getlineItems().isEmpty()){
			return null;
		}
		//List<TaxItem> taxItems = new ArrayList<TaxItem>();
		//put items in a map by tax class id
		//int itenCont=0;
		return vtxEngineCalculation;


	}
	private static com.salesmanager.core.business.services.tax.vertex.Customer vertexBuyer(
			Customer customer, Billing billing, boolean validVAT, Delivery buyerDelivery) {
		var buyer = new com.salesmanager.core.business.services.tax.vertex.Customer();
		buyer.customerCode = new CustomerCode();
		buyer.customerCode.value = customer.getEmailAddress();
		String country = billing.getCountry().getIsoCode();
		// Business status does not grant an exemption or create a VAT registration.
		buyer.customerCode.isBusinessIndicator = validVAT || StringUtils.isNotBlank(billing.getCompany())
				|| (buyerDelivery != null && StringUtils.isNotBlank(buyerDelivery.getCompany()));
		buyer.taxRegistrations = new ArrayList<>();
		if (validVAT) {
			var registration = new TaxRegistration();
			registration.setTaxRegistrationNumber(billing.getVatNumber());
			registration.setIsoCountryCode(country);
			buyer.taxRegistrations.add(registration);
		}
		return buyer;
	}

	private static List<String> situs(VtxTaxCalc result) {
		if (result.data == null || result.data.getlineItems() == null) return List.of();
		return result.data.getlineItems().stream()
				.filter(Objects::nonNull)
				.flatMap(line -> CollectionUtils.emptyIfNull(line.getTaxes()).stream())
				.filter(Objects::nonNull).map(tax -> StringUtils.trimToNull(tax.situs))
				.filter(Objects::nonNull).distinct().sorted().toList();
	}

	private static void applyCroatianRegistration(Seller seller, MerchantStore origin, Destination destination) {
		if (seller.physicalOrigin == null || origin == null || origin.getCountry() == null || !"HR".equals(origin.getCountry().getIsoCode())
				|| !"HR".equals(seller.physicalOrigin.country) || !"HR".equals(destination.country)) {
			return;
		}
		// Only a saved VAT registration identifies the seller for tax calculation. An OIB alone is insufficient.
		String vat = StringUtils.deleteWhitespace(StringUtils.defaultString(origin.getVatNumber())).toUpperCase(Locale.ROOT);
		if (!vat.startsWith("HR") || !CroatiaCheckoutInvoice.validOib(vat)) return;

		TaxRegistration registration = new TaxRegistration();
		registration.setIsoCountryCode("HR");
		registration.setTaxRegistrationNumber(vat);
		registration.setHasPhysicalPresenceIndicator(true);
		seller.taxRegistrations = new ArrayList<>(List.of(registration));
	}

	public VtxTaxCalc commitTax(Order order, Customer customer, MerchantStore store, OrderTotalSummary summary)throws ServiceException {
		Billing billing = order.getBilling() != null ? order.getBilling() : customer == null ? null : customer.getBilling();
		if (customer == null || billing == null || billing.getCountry() == null) {
			return null;
		}
		billing.setIsVatValid(null);

		//set all the config information
		TaxConfiguration taxConfiguration = getTaxConfiguration(store);
		if(taxConfiguration == null) {
			throw new ServiceException("error getting taxConfig in Vertex Tax Calculation");
		}



		Set<OrderProduct> items = order.getOrderProducts();
		if(items==null) {
			return null;
		}

		boolean storePickup = StorePickupShippingQuote.MODULE_CODE.equals(order.getShippingModuleCode());

		VtxTaxCalc vtxEngineCalculation=new VtxTaxCalc();
		VtxTaxCalcReq calcRequest=new VtxTaxCalcReq();
		String 	accessToken = "";
		try {
			accessToken = getAuthentication(taxConfiguration.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientSecret(), taxConfiguration.getTaxAuthURL());
			calcRequest.setDocumentDate(taxDocumentDate(summary.getTaxDateOverride()));
			calcRequest.setSaleMessageType("INVOICE");
			calcRequest.setTransactionType("SALE");
			Seller seller = new Seller();

			calcRequest.setSeller(seller);

			Delivery orderDelivery = order.getDelivery();
			Delivery shipTo = orderDelivery != null && orderDelivery.getCountry() != null
					? orderDelivery : customer.getDelivery();
			var cust = vertexBuyer(customer, billing, validateBillingVat(billing, taxConfiguration),
					storePickup ? null : shipTo);
			var quoted = summary.getTaxRouting();
			var resolution = quoted == null
					? OseriesAddressRouting.apply(taxConfiguration, store, merchantStoreService, billing, shipTo,
							storePickup, summary.getBusinessCustomer(), seller, cust)
					: OseriesAddressRouting.fromQuote(quoted, store, merchantStoreService, seller, cust);
			applyCroatianRegistration(seller, resolution.invoiceSeller(), cust.destination);

			calcRequest.setCustomer(cust);

			ArrayList<LineItem> itemsVtx=new ArrayList<LineItem>();

			for (OrderProduct it :order.getOrderProducts())
			{
				LineItem itVtx=new LineItem();

				itVtx.unitPrice = it.getOneTimeCharge();
				if (itVtx.unitPrice != null) {
					itVtx.extendedPrice = itVtx.unitPrice.multiply(BigDecimal.valueOf(it.getProductQuantity()));
				}
				itVtx.quantity=new Quantity();
				itVtx.quantity.value=it.getProductQuantity();
				itVtx.product=new Product();
				if (it.getSku()!=null) {
					itVtx.product.value= it.getSku();
					var product = productService.getByCode(it.getSku(), store);
					setProductMeasurement(itVtx, product);

				}
				if (it.getProductName()!=null)
					itVtx.product.productClass=it.getProductName();
				itemsVtx.add(itVtx);

			}

			if (!storePickup) {
				for (OrderTotal total : summary.getTotals()) {
					if (!"order.total.shipping".equals(total.getOrderTotalCode())) {
						continue;
					}
					LineItem shippingLine = new LineItem();
					shippingLine.extendedPrice = summary.getGrossShipping() == null
							? total.getValue() : summary.getGrossShipping();
					shippingLine.quantity = new Quantity();
					shippingLine.quantity.value = 1;
					shippingLine.product = new Product();
					shippingLine.product.value = total.getModule();
					shippingLine.product.productClass = SHIPPING_PRODUCT_CLASS;
					itemsVtx.add(shippingLine);
				}
			}

			calcRequest.setLineItems(itemsVtx);

			vtxEngineCalculation=doCalculation(calcRequest, accessToken, taxConfiguration.getTaxCalcURL());
			if (vtxEngineCalculation != null) {
				order.setInvoiceMerchant(resolution.invoiceSeller());
				vtxEngineCalculation.taxRouting = resolution.routing().withTaxResult(
						cust.customerCode.isBusinessIndicator, situs(vtxEngineCalculation));
				order.recordOseriesRouting(vtxEngineCalculation.taxRouting);
				vtxEngineCalculation.physicalOriginCountry = resolution.physicalOriginCountry();
				vtxEngineCalculation.destinationCountry = cust.destination.country;
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}

		//vtx end


		if (vtxEngineCalculation==null || vtxEngineCalculation.data==null || vtxEngineCalculation.data.getlineItems()==null || vtxEngineCalculation.data.getlineItems().isEmpty()){
			return null;
		}

		return vtxEngineCalculation;
	}

	@Override
	public Invoice currencyConversion(MerchantStore store, String destinationCountry, String zone, BigDecimal grandTotal) throws ServiceException {

		TaxConfiguration taxConfiguration = getTaxConfiguration(store);
		TransactionRequest transaction = new TransactionRequest();
		transaction.setForce_country_code(destinationCountry);
		transaction.setBilling_country_code(destinationCountry);
		transaction.setCurrency_code(store.getCurrency().getCode());
		Invoice_address address = new Invoice_address();
		address.setCountry(destinationCountry);
		address.setRegion(zone);
		transaction.setInvoice_address(address);
		Transaction_line line = new Transaction_line();
		line.setDescription("Online Subscription Purchase");
		line.setAmount(grandTotal);
		line.setInformative("true");
		line.setCustom_id("1");
		line.setTax_rate(0);
		line.setQuantity(1);
		transaction.transaction_lines = new ArrayList<>(List.of(line));

		String service = "Taxamo currency conversion";
		String endpoint = taxamoEndpoint(taxConfiguration, TaxamoClient.CALCULATE_TAX);
		try {
			TaxamoClient.Exchange response = new TaxamoClient(taxConfiguration).post(TaxamoClient.CALCULATE_TAX, transaction);
			TransactionResponse calculated = response.read(TaxamoResponse.class).getTransaction();
			recordRestCall(service, "POST", endpoint, response.status());
			if (calculated == null || calculated.getAdditional_currencies() == null) {
				return null;
			}
			Invoice invoice = calculated.getAdditional_currencies().invoice;
			return invoice == null || invoice.amount == null || StringUtils.isBlank(invoice.currency_code) ? null : invoice;
		} catch (TaxamoClient.Failure e) {
			recordRestCall(service, "POST", endpoint, e.status(), "", e.getMessage());
			return null;
		}
	}

	private String taxamoEndpoint(TaxConfiguration configuration, String path) {
		String baseUrl = configuration == null ? null : configuration.getTaxamoValidationURL();
		return StringUtils.trimToEmpty(baseUrl).replaceFirst("/+$", "") + path;
	}

	@Override
	public VtxTaxCalc quotePhiladelphiaProduct(TaxConfiguration settings, String company,
			com.salesmanager.core.model.catalog.product.Product product, String productClass,
			BigDecimal amount) throws IOException {
		var request = new VtxTaxCalcReq();
		request.setSaleMessageType("QUOTATION");
		request.setTransactionType("SALE");
		var seller = new Seller();
		seller.company = company;
		request.setSeller(seller);
		var customer = new com.salesmanager.core.business.services.tax.vertex.Customer();
		customer.destination = new Destination();
		customer.destination.streetAddress1 = "1400 John F Kennedy Blvd";
		customer.destination.city = "Philadelphia";
		customer.destination.mainDivision = "PA";
		customer.destination.country = "US";
		customer.destination.postalCode = "19107";
		request.setCustomer(customer);
		var line = new LineItem();
		line.unitPrice = line.extendedPrice = amount;
		line.quantity = new Quantity();
		line.quantity.value = 1;
		line.product = new Product();
		line.product.value = product == null ? SHIPPING_PRODUCT_CLASS : product.getSku();
		line.product.productClass = productClass;
		setProductMeasurement(line, product);
		request.setLineItems(new ArrayList<>(List.of(line)));
		try {
			String token = getAuthentication(settings.getTaxCalcClientId(), settings.getTaxCalcClientSecret(),
					settings.getTaxAuthURL());
			return doCalculation(request, token, settings.getTaxCalcURL());
		} finally {
			restCalls.remove();
		}
	}

	private void setProductMeasurement(LineItem line, com.salesmanager.core.model.catalog.product.Product product) {
		BigDecimal value = product == null ? null : product.getProductWeight();
		if (value == null || value.signum() <= 0) {
			return;
		}

		Quantity measurement = new Quantity();
		if (product.getTaxMeasurementUnit() == TaxMeasurementUnit.POUNDS) {
			measurement.unitOfMeasure = "KG";
			measurement.value = value.multiply(KILOGRAMS_PER_POUND).doubleValue();
			line.weight = measurement;
		} else {
			measurement.unitOfMeasure = "FO";
			measurement.value = value.doubleValue();
			line.volume = measurement;
		}
	}

	private String taxDocumentDate(LocalDate override) {
		return (override == null ? LocalDate.now() : override).toString();
	}

	private boolean validateBillingVat(Billing billing, TaxConfiguration taxConfiguration) {
		billing.setIsVatValid(null);
		String country = billing.getCountry().getIsoCode();
		String number = StringUtils.trimToEmpty(billing.getVatNumber());
		if (StringUtils.isBlank(country) || "US".equals(country)
				|| StringUtils.isBlank(billing.getCompany()) || number.isEmpty()) {
			return false;
		}
		Boolean valid = doVatValidation(number, country, taxConfiguration);
		billing.setIsVatValid(valid == null ? null : valid.toString());
		return Boolean.TRUE.equals(valid);
	}

	private Boolean doVatValidation(String taxRegistrationNumber, String countryCode, TaxConfiguration taxConfiguration) {
		String service = "Taxamo VAT validation";
		String endpoint = taxamoEndpoint(taxConfiguration, TaxamoClient.REDACTED_VAT_VALIDATION);
		int status = 0;
		try {
			TaxamoClient.Exchange response = new TaxamoClient(taxConfiguration).validateVatNumber(taxRegistrationNumber, countryCode);
			status = response.status();
			JsonNode result = mapper.readTree(response.body());
			ObjectNode details = mapper.createObjectNode();
			Boolean valid = null;
			if (result != null) {
				JsonNode validNumber = result.path("buyer_tax_number_valid");
				if (validNumber.isBoolean()) {
					valid = validNumber.booleanValue();
					details.put("buyer_tax_number_valid", valid);
				}
				JsonNode formatValid = result.path("buyer_tax_number_format_valid");
				if (formatValid.isBoolean()) {
					details.set("buyer_tax_number_format_valid", formatValid);
				}
				String country = result.path("billing_country_code").asText();
				if (country.matches("[A-Z]{2}")) {
					details.put("billing_country_code", country);
				}
			}
			if (valid == null) {
				details.put("status", "VAT validation unavailable");
			}
			recordRestCall(service, "GET", endpoint, status, "", details.toString());
			return valid;
		} catch (TaxamoClient.Failure e) {
			recordRestCall(service, "GET", endpoint, e.status(), "", e.getMessage());
			return null;
		} catch (IOException e) {
			recordRestCall(service, "GET", endpoint, status, "", "VAT validation response unavailable");
			return null;
		}
	}

	public String getAuthentication(String clientId, String clientSecret, String authUrl) throws IOException {
		if (StringUtils.isAnyBlank(clientId, clientSecret, authUrl)) {
			throw new IOException("Vertex authentication is not configured");
		}
		HttpPost request = new HttpPost(authUrl);
		request.setEntity(new UrlEncodedFormEntity(List.of(
				new BasicNameValuePair("client_id", clientId),
				new BasicNameValuePair("client_secret", clientSecret),
				new BasicNameValuePair("grant_type", "client_credentials")), StandardCharsets.UTF_8));
		int status = 0;
		try (var response = IntegrationHttpClient.CLIENT.executeOpen(null, request, null)) {
			status = response.getCode();
			recordRestCall("Vertex authentication", "POST", authUrl, status);
			if (status < 200 || status >= 300 || response.getEntity() == null) {
				throw new IOException("Vertex authentication failed with HTTP " + status);
			}
			JsonNode payload = mapper.readTree(response.getEntity().getContent());
			String token = payload == null ? "" : payload.path("access_token").asText();
			if (StringUtils.isBlank(token)) {
				throw new IOException("Vertex authentication response did not contain an access token");
			}
			return token;
		} catch (IOException e) {
			if (status == 0) {
				recordRestCall("Vertex authentication", "POST", authUrl, 0);
			}
			throw e;
		}
	}

	public VtxTaxCalc doCalculation(VtxTaxCalcReq calcRequest, String accessToken, String calc_url) throws IOException {
		String jsonDataReq=gson.toJson(calcRequest,VtxTaxCalcReq.class);
		HttpPost request = new HttpPost(calc_url);
		request.setEntity(new StringEntity(jsonDataReq, ContentType.APPLICATION_JSON));
		request.setHeader("Authorization", "Bearer " + accessToken);
		int status;
		String responseBody;
		try (var response = IntegrationHttpClient.CLIENT.executeOpen(null, request, null)) {
			status = response.getCode();
			responseBody = response.getEntity() == null ? ""
					: EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
		} catch (IOException | ParseException e) {
			recordRestCall("Vertex tax calculation", "POST", calc_url, 0);
			if (e instanceof IOException ioException) {
				throw ioException;
			}
			throw new IOException(e);
		}
		if (status < 200 || status >= 300) {
			recordRestCall("Vertex tax calculation", "POST", calc_url, status);
			throw new IOException("Vertex tax calculation failed with HTTP " + status);
		}
		recordRestCall("Vertex tax calculation", "POST", calc_url, status, jsonDataReq, responseBody);
		return gson.fromJson(responseBody, VtxTaxCalc.class);
	}

	@Override
	public List<String> getRestCalls() {
		return new ArrayList<>(restCalls.get());
	}

	private void recordRestCall(String service, String method, String endpoint, int status) {
		recordRestCall(service, method, endpoint, status, "", "");
	}

	private void recordRestCall(String service, String method, String endpoint, int status, String request, String response) {
		String safeEndpoint = endpoint == null ? "" : endpoint.replaceAll("[?#].*$", "")
				.replaceFirst("(://)[^/@]+@", "$1[REDACTED]@");
		String outcome = status > 0 ? "HTTP " + status : "NO RESPONSE";
		restCalls.get().add(service + " - " + method + " " + safeEndpoint + " - " + outcome
				+ "\nRequest:\n" + redactSecrets(request) + "\nResponse:\n" + redactSecrets(response));
	}

	private String redactSecrets(String value) {
		if (value == null || value.isEmpty()) return "(empty)";
		return value
				.replaceAll("(?i)(\"(?:access_token|refresh_token|id_token|client_id|client_secret|private_token|private-token|authorization|password|api[_-]?key|taxRegistrationNumber|buyer_tax_number(?:_normalized)?)\"\\s*:\\s*\")[^\"]*", "$1[REDACTED]")
				.replaceAll("(?i)(client_secret|private_token|access_token|authorization|password|api[_-]?key)=([^&\\s]+)", "$1=[REDACTED]")
				.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]+", "$1[REDACTED]");
	}








}
