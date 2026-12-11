package com.salesmanager.core.business.modules.integration.shipping.impl;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.core5.net.URIBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.shipping.PackageDetails;
import com.salesmanager.core.model.shipping.ShippingConfiguration;
import com.salesmanager.core.model.shipping.ShippingOrigin;
import com.salesmanager.core.model.shipping.ShippingQuote;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import com.salesmanager.core.model.system.IntegrationModule;
import com.salesmanager.core.modules.constants.Constants;
import com.salesmanager.core.modules.integration.IntegrationException;
import com.salesmanager.core.modules.integration.shipping.model.ShippingQuotePrePostProcessModule;

/**
 * Uses google api to get lng, lat and distance in km for a given delivery address
 * The route will be displayed on a map to the end user and available
 * from the admin section
 * 
 * The module can be configured to use miles by changing distance.inMeters
 * 
 * To use this pre-processor you will need a google api-key
 * 
 * Access google developers console
 * https://console.developers.google.com/project
 * 
 * Geocoding
 * Distance Matrix
 * Directions
 * 
 * Create new key for server application
 * Copy API key
 * https://console.developers.google.com
 * 
 * https://developers.google.com/maps/documentation/distance-matrix
 * 
 * @author carlsamson
 *
 */
@Component("shippingDistancePreProcessor")
public class ShippingDistancePreProcessorImpl implements ShippingQuotePrePostProcessModule {
	
	private static final Logger LOGGER = LoggerFactory.getLogger(ShippingDistancePreProcessorImpl.class);
	private static final String MAPS_API = "https://maps.googleapis.com/maps/api/";
	private final ObjectMapper mapper = new ObjectMapper();
	
	private final static String BLANK = " ";
	
	private final static String MODULE_CODE = "shippingDistanceModule";

	@Value("${config.shippingDistancePreProcessor.apiKey}")
	private String apiKey;

	@Value("#{'${config.shippingDistancePreProcessor.acceptedZones}'.split(',')}") 
	private List<String> allowedZonesCodes = null;



	public List<String> getAllowedZonesCodes() {
		return allowedZonesCodes;
	}





	public void setAllowedZonesCodes(List<String> allowedZonesCodes) {
		this.allowedZonesCodes = allowedZonesCodes;
	}





	public void prePostProcessShippingQuotes(ShippingQuote quote,
			List<PackageDetails> packages, BigDecimal orderTotal,
			Delivery delivery, ShippingOrigin origin, MerchantStore store,
			IntegrationConfiguration globalShippingConfiguration,
			IntegrationModule currentModule,
			ShippingConfiguration shippingConfiguration,
			List<IntegrationModule> allModules, Locale locale)
			throws IntegrationException {
		
		
		/** which destinations are supported by this module **/
		
		if(delivery.getZone()==null) {
			return;
		}
		
		boolean zoneAllowed = false;
		if(allowedZonesCodes!=null) {
			for(String zoneCode : allowedZonesCodes) {
				if(zoneCode.equals(delivery.getZone().getCode())) {
					zoneAllowed = true;
					break;
				}
			}
		}
		
		if(!zoneAllowed) {
			return;
		}
		
		if(StringUtils.isBlank(delivery.getPostalCode())) {
			return;
		}
		
		Validate.notNull(apiKey, "Requires the configuration of google apiKey");
		
		//build origin address
		StringBuilder originAddress = new StringBuilder();
		
		originAddress.append(origin.getAddress()).append(BLANK)
		.append(origin.getCity()).append(BLANK)
		.append(origin.getPostalCode()).append(BLANK);
		
		if(!StringUtils.isBlank(origin.getState())) {
			originAddress.append(origin.getState()).append(" ");
		}
		if(origin.getZone()!=null) {
			originAddress.append(origin.getZone().getCode()).append(" ");
		}
		originAddress.append(origin.getCountry().getIsoCode());

		
		//build destination address
		StringBuilder destinationAddress = new StringBuilder();
		
		destinationAddress.append(delivery.getAddress()).append(BLANK);
		if(!StringUtils.isBlank(delivery.getCity())) {
			destinationAddress.append(delivery.getCity()).append(BLANK);
		}
		destinationAddress.append(delivery.getPostalCode()).append(BLANK);
		
		if(!StringUtils.isBlank(delivery.getState())) {
			destinationAddress.append(delivery.getState()).append(" ");
		}
		if(delivery.getZone()!=null) {
			destinationAddress.append(delivery.getZone().getCode()).append(" ");
		}
		destinationAddress.append(delivery.getCountry().getIsoCode());
		
		
		try {
			Coordinates originCoordinates = geocode(originAddress.toString());
			Coordinates destinationCoordinates = geocode(destinationAddress.toString());
			if (originCoordinates == null || destinationCoordinates == null) {
				return;
			}

			delivery.setLatitude(Double.toString(destinationCoordinates.latitude()));
			delivery.setLongitude(Double.toString(destinationCoordinates.longitude()));

			JsonNode result = getMapsResponse(new URIBuilder(MAPS_API + "distancematrix/json")
					.addParameter("origins", originCoordinates.asQueryValue())
					.addParameter("destinations", destinationCoordinates.asQueryValue()));
			JsonNode element = result.path("rows").path(0).path("elements").path(0);
			JsonNode meters = element.path("distance").path("value");
			if ("OK".equals(element.path("status").asText()) && meters.isIntegralNumber()) {
				quote.getQuoteInformations().put(Constants.DISTANCE_KEY, 0.001 * meters.longValue());
			}
		
		} catch (Exception e) {
			LOGGER.error("Exception while calculating the shipping distance",e);
		}

	}

	private Coordinates geocode(String address) throws IOException, URISyntaxException {
		JsonNode result = getMapsResponse(new URIBuilder(MAPS_API + "geocode/json")
				.addParameter("address", address));
		JsonNode location = result.path("results").path(0).path("geometry").path("location");
		JsonNode latitude = location.path("lat");
		JsonNode longitude = location.path("lng");
		if (!latitude.isNumber() || !longitude.isNumber()) {
			return null;
		}
		return new Coordinates(latitude.doubleValue(), longitude.doubleValue());
	}

	private JsonNode getMapsResponse(URIBuilder uri) throws IOException, URISyntaxException {
		HttpGet request = new HttpGet(uri.addParameter("key", apiKey).build());
		return IntegrationHttpClient.CLIENT.execute(request, response -> {
			int status = response.getCode();
			if (status < 200 || status >= 300 || response.getEntity() == null) {
				throw new IOException("Google Maps request failed with HTTP " + status);
			}
			JsonNode result = mapper.readTree(response.getEntity().getContent());
			String mapsStatus = result == null ? "" : result.path("status").asText();
			if (!"OK".equals(mapsStatus) && !"ZERO_RESULTS".equals(mapsStatus)) {
				throw new IOException("Google Maps request failed with status " + mapsStatus);
			}
			return result;
		});
	}

	private record Coordinates(double latitude, double longitude) {
		String asQueryValue() {
			return latitude + "," + longitude;
		}
	}




	
	public String getModuleCode() {
		return MODULE_CODE;
	}














}
