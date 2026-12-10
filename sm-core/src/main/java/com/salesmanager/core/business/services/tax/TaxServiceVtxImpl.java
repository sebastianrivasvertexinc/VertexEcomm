package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.gson.Gson;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.business.services.tax.taxamo.*;
import com.salesmanager.core.business.services.tax.vertex.*;
import com.salesmanager.core.model.catalog.product.Product.TaxMeasurementUnit;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.orderproduct.OrderProduct;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.squareup.okhttp.*;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.inject.Inject;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.time.LocalDate;
import java.util.*;

@Service("taxServiceVtx")
public class  TaxServiceVtxImpl
		implements TaxServiceVtx {
	
	private final static String TAX_CONFIGURATION = "TAX_CONFIG";
	private final static String DEFAULT_TAX_CLASS = "DEFAULT";
	private static final BigDecimal KILOGRAMS_PER_POUND = new BigDecimal("0.45359237");

	private final OkHttpClient client = new OkHttpClient();
	private final ObjectMapper mapper = new ObjectMapper();
	private final Gson gson = new Gson();
	private final ThreadLocal<List<String>> restCalls = ThreadLocal.withInitial(ArrayList::new);

	@Inject
	private MerchantConfigurationService merchantConfigurationService;
	
	@Inject
	private TaxRateService taxRateService;
	
	@Inject
	private TaxClassService taxClassService;

	@Inject
	private ProductService productService;
	
	@Override
	public TaxConfiguration getTaxConfiguration(MerchantStore store) throws ServiceException {
		
		
		
		MerchantConfiguration configuration = merchantConfigurationService.getMerchantConfiguration(TAX_CONFIGURATION, store);
		TaxConfiguration taxConfiguration = null;
		if(configuration!=null) {
			String value = configuration.getValue();
			
			try {
				taxConfiguration = mapper.readValue(value, TaxConfiguration.class);
			} catch(Exception e) {
				throw new ServiceException("Cannot parse tax configuration");
			}
		}


		return taxConfiguration;
	}
	
	
	@Override
	public void saveTaxConfiguration(TaxConfiguration shippingConfiguration, MerchantStore store) throws ServiceException {
		
		MerchantConfiguration configuration = merchantConfigurationService.getMerchantConfiguration(TAX_CONFIGURATION, store);

		if(configuration==null) {
			configuration = new MerchantConfiguration();
			configuration.setMerchantStore(store);
			configuration.setKey(TAX_CONFIGURATION);
		}
		
		String value = shippingConfiguration.toJSONString();
		configuration.setValue(value);
		merchantConfigurationService.saveOrUpdate(configuration);
		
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

		Country country = customer.getBilling().getCountry();
		Zone zone = customer.getBilling().getZone();
		String stateProvince = customer.getBilling().getState();


		if(zone == null && StringUtils.isBlank(stateProvince)) {
			return null;
		}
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
			seller.company=store.getStorename();

			calcRequest.setSeller(seller);

			com.salesmanager.core.business.services.tax.vertex.Customer cust = new com.salesmanager.core.business.services.tax.vertex.Customer();
			CustomerCode custCode=new CustomerCode();
			custCode.value	=customer.getEmailAddress();

			cust.customerCode=custCode;
		/*	if (validVAT==Boolean.TRUE)//TODO need to make sure this logic is valid for US
				cust.isTaxExempt= true;*/
			Destination destination= new Destination();
			if	(!StringUtils.isBlank(customer.getBilling().getCity()))
				destination.city=customer.getBilling().getCity();
			destination.mainDivision = zone == null ? stateProvince : zone.getCode();
			if 	(!StringUtils.isBlank(customer.getBilling().getAddress()))
				destination.streetAddress1=customer.getBilling().getAddress();
			if 	(!StringUtils.isBlank(customer.getBilling().getCountry().getIsoCode()))
				destination.country= customer.getBilling().getCountry().getIsoCode();
			if 	(!StringUtils.isBlank(customer.getBilling().getPostalCode()))
				destination.postalCode=customer.getBilling().getPostalCode();
			cust.destination=destination;

			cust.taxRegistrations = new ArrayList<TaxRegistration>();
			TaxRegistration tr = new TaxRegistration();
			if (validVAT) {
				tr.setTaxRegistrationNumber(customer.getBilling().getVatNumber()); //modified to get VAT number from front page
				tr.setIsoCountryCode(customer.getBilling().getCountry().getIsoCode());
				cust.customerCode.isBusinessIndicator=true;
				cust.taxRegistrations.add(tr)		;
			}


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

			//ADD SHIPPING
			BigDecimal shippingAmnt = BigDecimal.ZERO;
			ShippingSummary shippingSummary = orderSummary.getShippingSummary();
			if(shippingSummary!=null && shippingSummary.getShipping()!=null && shippingSummary.getShipping().doubleValue()>0) {
				shippingAmnt = shippingAmnt.add(shippingSummary.getShipping());
				if(shippingSummary.getHandling()!=null && shippingSummary.getHandling().doubleValue()>0) {
					shippingAmnt = shippingAmnt.add(shippingSummary.getHandling());
				}
			}
			LineItem itVtx=new LineItem();
			itVtx.extendedPrice=shippingAmnt;
			itVtx.unitPrice=shippingAmnt;
			itVtx.quantity=new Quantity();
			itVtx.quantity.value=1;
			itVtx.product=new Product();
			itVtx.product.value= "SHIPPING";
			itVtx.product.productClass="SHIPPING";
			itemsVtx.add(itVtx);
			//SHIPPING ADDED

			calcRequest.setLineItems(itemsVtx);

			vtxEngineCalculation=doCalculation(calcRequest, accessToken, taxConfiguration.getTaxCalcURL());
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
	public VtxTaxCalc commitTax(Order order, Customer customer, MerchantStore store, OrderTotalSummary summary)throws ServiceException {
		if (customer == null || customer.getBilling() == null || customer.getBilling().getCountry() == null) {
			return null;
		}

		//set all the config information
		TaxConfiguration taxConfiguration = getTaxConfiguration(store);
		if(taxConfiguration == null) {
			throw new ServiceException("error getting taxConfig in Vertex Tax Calculation");
		}



		Set<OrderProduct> items = order.getOrderProducts();
		if(items==null) {
			return null;
		}

		Country country = customer.getBilling().getCountry();
		Zone zone = customer.getBilling().getZone();
		String stateProvince = customer.getBilling().getState();

		if(zone == null && StringUtils.isBlank(stateProvince)) {
			return null;
		}

		VtxTaxCalc vtxEngineCalculation=new VtxTaxCalc();
		VtxTaxCalcReq calcRequest=new VtxTaxCalcReq();
		String 	accessToken = "";
		try {
			accessToken = getAuthentication(taxConfiguration.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientSecret(), taxConfiguration.getTaxAuthURL());
			calcRequest.setDocumentDate(taxDocumentDate(summary.getTaxDateOverride()));
			calcRequest.setSaleMessageType("INVOICE");
			calcRequest.setTransactionType("SALE");
			Seller seller = new Seller();
			seller.company=store.getStorename();

			calcRequest.setSeller(seller);

			com.salesmanager.core.business.services.tax.vertex.Customer cust = new com.salesmanager.core.business.services.tax.vertex.Customer();
			CustomerCode custCode=new CustomerCode();
			custCode.value	=customer.getEmailAddress();



			boolean validVAT = validateBillingVat(customer.getBilling(), taxConfiguration);
			cust.customerCode=custCode;
			Destination destination= new Destination();
			if	(!StringUtils.isBlank(customer.getBilling().getCity()))
				destination.city=customer.getBilling().getCity();
			destination.mainDivision = zone == null ? stateProvince : zone.getCode();
			if 	(!StringUtils.isBlank(customer.getBilling().getAddress()))
				destination.streetAddress1=customer.getBilling().getAddress();
			if 	(!StringUtils.isBlank(customer.getBilling().getCountry().getIsoCode()))
				destination.country= customer.getBilling().getCountry().getIsoCode();
			if 	(!StringUtils.isBlank(customer.getBilling().getPostalCode()))
				destination.postalCode=customer.getBilling().getPostalCode();
			cust.destination=destination;

			cust.taxRegistrations = new ArrayList<TaxRegistration>();
			TaxRegistration tr = new TaxRegistration();
			if (validVAT) {
				tr.setTaxRegistrationNumber(customer.getBilling().getVatNumber()); //modified to get VAT number from front page
				tr.setIsoCountryCode(customer.getBilling().getCountry().getIsoCode());
				cust.customerCode.isBusinessIndicator=true;
				cust.taxRegistrations.add(tr);
			}

			calcRequest.setCustomer(cust);

			ArrayList<LineItem> itemsVtx=new ArrayList<LineItem>();

			for (OrderProduct it :order.getOrderProducts())
			{
				LineItem itVtx=new LineItem();

				itVtx.extendedPrice=it.getOneTimeCharge();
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

			//ADD SHIPPING
			LineItem itVtx=new LineItem();
			for(OrderTotal tot:summary.getTotals()){
				if (tot.getOrderTotalCode().equals("order.total.shipping"))
				{
					itVtx.extendedPrice=tot.getValue();
					itVtx.quantity=new Quantity();
					itVtx.quantity.value=1;
					itVtx.product=new Product();
					itVtx.product.value= tot.getModule();
					itVtx.product.productClass=tot.getOrderTotalType().name();
					itemsVtx.add(itVtx);
				}
			}
			//SHIPPING ADDED

			calcRequest.setLineItems(itemsVtx);

			vtxEngineCalculation=doCalculation(calcRequest, accessToken, taxConfiguration.getTaxCalcURL());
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
	public Invoice currencyConversion(MerchantStore store, String destCurrency,String zone, BigDecimal grandTotal) throws ServiceException{

		TaxConfiguration taxConfiguration = getTaxConfiguration(store);
		if(taxConfiguration == null) {
			throw new ServiceException("error getting taxConfig in Vertex Tax Calculation");
		}


		// Don't want to throw exception back since we're overriding createInvoice, so ignore exception
		TaxamoRequest taxamoRequest=new TaxamoRequest();
		MediaType mediaType = MediaType.parse("application/json");

		taxamoRequest.setPrivate_token(taxConfiguration.getTaxamoAuthToken());
		TransactionRequest trans =new TransactionRequest();
		trans.setForce_country_code(destCurrency);
		trans.setCurrency_code(store.getCurrency().getCode());
		Invoice_address invoice_address=new Invoice_address();
		invoice_address.setCountry(destCurrency);
		invoice_address.setRegion(zone);

		trans.setInvoice_address(invoice_address);
		ArrayList<Transaction_line> transaction_lines= new  ArrayList<Transaction_line>();
			Transaction_line tLine= new Transaction_line();
			tLine.setDescription("Online Subscription Purchase");
			tLine.setAmount(grandTotal);
			tLine.setInformative("true");//TODO
			tLine.setCustom_id("1");//TODO
			tLine.setTax_rate(0);
			tLine.setQuantity(1);
		transaction_lines.add(tLine);

		trans.transaction_lines=transaction_lines;

		taxamoRequest.setTransaction(trans);
		String jsonDataReq=gson.toJson(taxamoRequest, TaxamoRequest.class);
		RequestBody body = RequestBody.create(mediaType, jsonDataReq);

		Request request = new Request.Builder()
				.url(taxConfiguration.getTaxamoValidationURL() + "/transactions")
				.method("POST", body)
				.addHeader("Content-Type", "application/json")
				.build();
		Response response = null;
		String responseBody = "";
		try {
			response = client.newCall(request).execute();
			responseBody = response.body() == null ? "" : response.body().string();
			recordRestCall("Taxamo currency conversion", "POST", taxConfiguration.getTaxamoValidationURL() + "/transactions", response.code());
			if (!response.isSuccessful()) {
				return null;
			}
		} catch (IOException e) {
			recordRestCall("Taxamo currency conversion", "POST", taxConfiguration.getTaxamoValidationURL() + "/transactions", 0);
			throw new RuntimeException(e);
		}

		TaxamoResponse taxamoResponse = gson.fromJson(responseBody, TaxamoResponse.class);
		if (taxamoResponse == null || taxamoResponse.getTransaction() == null
				|| taxamoResponse.getTransaction().getAdditional_currencies() == null) {
			return null;
		}
		return taxamoResponse.getTransaction().getAdditional_currencies().invoice;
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
		Boolean valid = doVatValidation(number, taxConfiguration);
		billing.setIsVatValid(valid == null ? null : valid.toString());
		return Boolean.TRUE.equals(valid);
	}

	private Boolean doVatValidation(String taxRegistrationNumber, TaxConfiguration taxConfiguration) {
		String taxamoValidationURL = taxConfiguration.getTaxamoValidationURL();
		String taxamoAuthToken = taxConfiguration.getTaxamoAuthToken();
		String service = "Taxamo VAT validation";
		String endpoint = taxamoValidationURL + "/tax/vat_numbers/[REDACTED]/validate";
		if (StringUtils.isBlank(taxamoValidationURL) || StringUtils.isBlank(taxamoAuthToken)) {
			recordRestCall(service, "GET", endpoint, 0, "", "VAT validation service is not configured");
			return null;
		}

		int status = 0;
		try {
			String encodedNumber = URLEncoder.encode(taxRegistrationNumber, "UTF-8").replace("+", "%20");
			Request request = new Request.Builder()
					.url(taxamoValidationURL + "/tax/vat_numbers/" + encodedNumber + "/validate")
					.get()
					.addHeader("Content-Type", "application/json")
					.addHeader("Private-Token", taxamoAuthToken)
					.build();
			Response response = client.newCall(request).execute();
			status = response.code();
			JsonNode result = response.body() == null ? null : mapper.readTree(response.body().string());
			ObjectNode details = mapper.createObjectNode();
			Boolean valid = null;
			if (result != null) {
				JsonNode validNumber = result.path("buyer_tax_number_valid");
				if (response.isSuccessful() && validNumber.isBoolean()) {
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
				for (String key : Arrays.asList("message", "warnings")) {
					if (result.path(key).isTextual()) {
						String message = result.path(key).asText()
								.replace(taxRegistrationNumber, "[REDACTED]")
								.replace(encodedNumber, "[REDACTED]")
								.replace(taxamoAuthToken, "[REDACTED]");
						String normalizedNumber = result.path("buyer_tax_number_normalized").asText();
						if (!normalizedNumber.isEmpty()) {
							message = message.replace(normalizedNumber, "[REDACTED]");
						}
						details.put(key, message.substring(0, Math.min(message.length(), 500)));
					}
				}
			}
			if (valid == null) {
				details.put("status", "VAT validation unavailable");
			}
			recordRestCall(service, "GET", endpoint, status, "", details.toString());
			return valid;
		} catch (IOException | IllegalArgumentException e) {
			recordRestCall(service, "GET", endpoint, status, "", "VAT validation response unavailable");
			return null;
		}
	}

	public String getAuthentication(String clientId, String clientSecret, String authUrl) throws IOException {
		if (StringUtils.isAnyBlank(clientId, clientSecret, authUrl)) {
			throw new IOException("Vertex authentication is not configured");
		}
		RequestBody body = new FormEncodingBuilder()
				.add("client_id", clientId)
				.add("client_secret", clientSecret)
				.add("grant_type", "client_credentials")
				.build();
		Request request = new Request.Builder()
				.url(authUrl)
				.post(body)
				.build();
		Response response;
		try {
			response = client.newCall(request).execute();
		} catch (IOException e) {
			recordRestCall("Vertex authentication", "POST", authUrl, 0);
			throw e;
		}
		recordRestCall("Vertex authentication", "POST", authUrl, response.code());
		try (ResponseBody responseBody = response.body()) {
			if (!response.isSuccessful() || responseBody == null) {
				throw new IOException("Vertex authentication failed with HTTP " + response.code());
			}
			JsonNode payload = mapper.readTree(responseBody.byteStream());
			String token = payload == null ? "" : payload.path("access_token").asText();
			if (StringUtils.isBlank(token)) {
				throw new IOException("Vertex authentication response did not contain an access token");
			}
			return token;
		}
	}

	public VtxTaxCalc doCalculation(VtxTaxCalcReq calcRequest, String accessToken, String calc_url) throws IOException {
		MediaType mediaType = MediaType.parse("application/json");
		String jsonDataReq=gson.toJson(calcRequest,VtxTaxCalcReq.class);
		RequestBody body = RequestBody.create(mediaType, jsonDataReq);

		Request request = new Request.Builder()
				.url(calc_url )
				.method("POST", body)
				.addHeader("Content-Type", "application/json")
				.addHeader("Authorization", "Bearer "+accessToken)
				.build();
		Response response;
		String responseBody;
		try {
			response = client.newCall(request).execute();
			responseBody = response.body() == null ? "" : response.body().string();
		} catch (IOException e) {
			recordRestCall("Vertex tax calculation", "POST", calc_url, 0);
			throw e;
		}
		if (!response.isSuccessful()) {
			recordRestCall("Vertex tax calculation", "POST", calc_url, response.code());
			throw new IOException("Vertex tax calculation failed with HTTP " + response.code());
		}
		recordRestCall("Vertex tax calculation", "POST", calc_url, response.code(), jsonDataReq, responseBody);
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
