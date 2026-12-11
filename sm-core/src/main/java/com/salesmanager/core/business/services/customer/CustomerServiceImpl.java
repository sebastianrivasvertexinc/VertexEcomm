package com.salesmanager.core.business.services.customer;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import jakarta.inject.Inject;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;

import com.salesmanager.core.business.services.tax.TaxServiceVtx;
import com.salesmanager.core.business.services.tax.taxAreaLookup.AddressCleansingReq;
import com.salesmanager.core.business.services.tax.taxAreaLookup.AddressCleansingResp;
import com.salesmanager.core.business.services.tax.taxAreaLookup.AddressResp;
import com.salesmanager.core.business.services.tax.taxAreaLookup.PostalAddress;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.entity.UrlEncodedFormEntity;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.message.BasicNameValuePair;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.repositories.customer.CustomerRepository;
import com.salesmanager.core.business.services.common.generic.SalesManagerEntityServiceImpl;
import com.salesmanager.core.business.services.customer.attribute.CustomerAttributeService;
import com.salesmanager.core.model.common.Address;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.customer.CustomerCriteria;
import com.salesmanager.core.model.customer.CustomerList;
import com.salesmanager.core.model.customer.attribute.CustomerAttribute;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.modules.utils.GeoLocation;



@Service("customerService")
public class CustomerServiceImpl extends SalesManagerEntityServiceImpl<Long, Customer> implements CustomerService {

	private static final Logger LOGGER = LoggerFactory.getLogger(CustomerServiceImpl.class);
	
	private CustomerRepository customerRepository;
	
	@Inject
	private CustomerAttributeService customerAttributeService;
	
	@Inject
	private GeoLocation geoLocation;

	
	@Inject
	public CustomerServiceImpl(CustomerRepository customerRepository) {
		super(customerRepository);
		this.customerRepository = customerRepository;
	}

	@Override
	public List<Customer> getByName(String firstName) {
		return customerRepository.findByName(firstName);
	}
	
	@Override
	public Customer getById(Long id) {
			return customerRepository.findOne(id);		
	}
	
	@Override
	public Customer getByNick(String nick) {
		return customerRepository.findByNick(nick);	
	}
	
	@Override
	public Customer getByNick(String nick, int storeId) {
		return customerRepository.findByNick(nick, storeId);	
	}
	
	@Override
	public List<Customer> getListByStore(MerchantStore store) {
		return customerRepository.findByStore(store.getId());
	}
	
	@Override
	public CustomerList getListByStore(MerchantStore store, CustomerCriteria criteria) {
		return customerRepository.listByStore(store,criteria);
	}
	
	@Override
	public Address getCustomerAddress(MerchantStore store, String ipAddress) throws ServiceException {
		
		try {
			return geoLocation.getAddress(ipAddress);
		} catch(Exception e) {
			throw new ServiceException(e);
		}
		
	}

	@Override	
	public void saveOrUpdate(Customer customer) throws ServiceException {

		LOGGER.debug("Creating Customer");
		//customer= taxService.commitTax(order, customer, store,summary);
		customer= cleanseAddress(customer);
		if(customer.getId()!=null && customer.getId()>0) {
			super.update(customer);
		} else {			
		
			super.create(customer);

		}
	}
	@Inject
	private TaxServiceVtx taxServiceVtx;

	private final ObjectMapper addressMapper = new ObjectMapper();
	private final Gson addressGson = new Gson();

	private record AddressLookup(String url, String token) {}

	@Override
	public PostalAddress suggestAddress(MerchantStore store, PostalAddress address) {
		AddressLookup lookup = connectAddressLookup(store);
		return lookup == null ? null : lookupAddress(lookup, address);
	}

	private AddressLookup connectAddressLookup(MerchantStore store) {
		try {
			TaxConfiguration config = taxServiceVtx.getTaxConfiguration(store);
			if (config != null && StringUtils.isNoneBlank(config.getTaxCalcURL(), config.getTaxAuthURL(),
					config.getTaxCalcClientId(), config.getTaxCalcClientSecret())) {
				String url = URI.create(config.getTaxCalcURL()).resolve("address-lookup").toString();
				return new AddressLookup(url, getAuthentication(config));
			}
		} catch (ServiceException | IOException | IllegalArgumentException e) {
			LOGGER.warn("Vertex address cleansing is unavailable for the merchant");
		}
		return null;
	}

	private Customer cleanseAddress(Customer customer) {
		Billing billing = customer.getBilling();
		Delivery delivery = customer.getDelivery();
		boolean usBilling = billing != null && billing.getCountry() != null
				&& "US".equals(billing.getCountry().getIsoCode());
		boolean usDelivery = delivery != null && delivery.getCountry() != null
				&& "US".equals(delivery.getCountry().getIsoCode());
		if (customer.getMerchantStore() == null || (!usBilling && !usDelivery)) {
			return customer;
		}

		AddressLookup lookup = connectAddressLookup(customer.getMerchantStore());
		if (lookup != null) {
			if (usBilling) {
				customer.setBilling(cleanseBillingAddress(billing, lookup));
			}
			if (usDelivery) {
				customer.setDelivery(cleanseDeliveryAddress(delivery, lookup));
			}
		}
		return customer;
	}

	private AddressCleansingResp doAddressCleansing(AddressCleansingReq taxAreaLookupReq, String accessToken, String taxAreaLookupURL) throws IOException {
		String jsonDataReq=addressGson.toJson(taxAreaLookupReq, AddressCleansingReq.class);
		HttpPost request = new HttpPost(taxAreaLookupURL);
		request.setEntity(new StringEntity(jsonDataReq, ContentType.APPLICATION_JSON));
		request.setHeader("Authorization", "Bearer " + accessToken);
		return IntegrationHttpClient.CLIENT.execute(request, response -> {
			if (response.getCode() < 200 || response.getCode() >= 300 || response.getEntity() == null) {
				return null;
			}
			return addressGson.fromJson(EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8),
					AddressCleansingResp.class);
		});
	}


	private String getAuthentication(TaxConfiguration config) throws IOException {
		HttpPost request = new HttpPost(config.getTaxAuthURL());
		request.setEntity(new UrlEncodedFormEntity(List.of(
				new BasicNameValuePair("client_id", config.getTaxCalcClientId()),
				new BasicNameValuePair("client_secret", config.getTaxCalcClientSecret()),
				new BasicNameValuePair("grant_type", "client_credentials"),
				new BasicNameValuePair("scope", "calc-rest-api")), StandardCharsets.UTF_8));
		return IntegrationHttpClient.CLIENT.execute(request, response -> {
			if (response.getCode() < 200 || response.getCode() >= 300 || response.getEntity() == null) {
				throw new IOException("Vertex address authentication failed");
			}
			JsonNode payload = addressMapper.readTree(response.getEntity().getContent());
			String token = payload == null ? "" : payload.path("access_token").asText();
			if (StringUtils.isBlank(token)) {
				throw new IOException("Vertex address authentication did not return a token");
			}
			return token;
		});
	}
	private Billing cleanseBillingAddress(Billing billing, AddressLookup lookup) {
		String state = billing.getZone() == null ? billing.getState() : billing.getZone().getCode();
		PostalAddress address = lookupAddress(lookup, billing.getAddress(), billing.getCity(),
				state, billing.getPostalCode(), billing.getCountry().getName());
		if (address != null) {
			billing.setAddress(address.getStreetAddress1());
			billing.setCity(address.getCity());
			billing.setState(address.getMainDivision());
			billing.setPostalCode(address.getPostalCode());
		}
		return billing;
	}

	private Delivery cleanseDeliveryAddress(Delivery delivery, AddressLookup lookup) {
		String state = delivery.getZone() == null ? delivery.getState() : delivery.getZone().getCode();
		PostalAddress address = lookupAddress(lookup, delivery.getAddress(), delivery.getCity(),
				state, delivery.getPostalCode(), delivery.getCountry().getName());
		if (address != null) {
			delivery.setAddress(address.getStreetAddress1());
			delivery.setCity(address.getCity());
			delivery.setState(address.getMainDivision());
			delivery.setPostalCode(address.getPostalCode());
		}
		return delivery;
	}

	private PostalAddress lookupAddress(AddressLookup lookup, String street, String city,
			String state, String postalCode, String country) {
		PostalAddress address = new PostalAddress();
		address.setStreetAddress1(street);
		address.setCity(city);
		address.setMainDivision(state);
		address.setPostalCode(postalCode);
		address.setCountry(country);
		return lookupAddress(lookup, address);
	}

	private PostalAddress lookupAddress(AddressLookup connection, PostalAddress address) {
		AddressCleansingReq request = new AddressCleansingReq();
		request.setPostalAddress(address);
		request.setAsOfDate(LocalDate.now().toString());
		try {
			AddressCleansingResp result = doAddressCleansing(request, connection.token(), connection.url());
			if (result != null && result.getData() != null && result.getData().lookupResults != null) {
				for (AddressResp lookup : result.getData().lookupResults) {
					if (lookup != null && lookup.getPostalAddresses() != null) {
						for (PostalAddress candidate : lookup.getPostalAddresses()) {
							if (candidate != null) {
								return candidate;
							}
						}
					}
				}
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Vertex address lookup did not complete");
		}
		return null;
	}

	public void delete(Customer customer) throws ServiceException {
		customer = getById(customer.getId());
		
		//delete attributes
		List<CustomerAttribute> attributes =customerAttributeService.getByCustomer(customer.getMerchantStore(), customer);
		if(attributes!=null) {
			for(CustomerAttribute attribute : attributes) {
				customerAttributeService.delete(attribute);
			}
		}
		customerRepository.delete(customer);

	}

	@Override
	public Customer getByNick(String nick, String code) {
		return customerRepository.findByNick(nick, code);
	}

	@Override
	public Customer getByPasswordResetToken(String storeCode, String token) {
		return customerRepository.findByResetPasswordToken(token, storeCode);
	}
	

}
