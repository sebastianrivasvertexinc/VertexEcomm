package com.salesmanager.shop.admin.controller.tax;

import com.fasterxml.jackson.databind.JsonNode;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.shop.admin.controller.products.VertexProductCategorization;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.utils.OseriesConfigurationUrl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Controller
public class TaxConfigurationController {
	
	@Inject
	private TaxService taxService = null;

	@Inject
	private VertexProductCategorization vertex;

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
		
		setMenu(model, request);
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		
		TaxConfiguration taxConfiguration = taxService.getTaxConfiguration(store);
		if(taxConfiguration == null) {
			
			taxConfiguration = new TaxConfiguration();
			
		}
		
		model.addAttribute("taxConfiguration", taxConfiguration);
		
		return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
	}
	
	@PreAuthorize("hasRole('TAX')")
	@RequestMapping(value="/admin/tax/taxconfiguration/save.html", method=RequestMethod.POST)
	public String saveTaxConfiguration(@Valid @ModelAttribute("taxConfiguration") TaxConfiguration taxConfiguration, BindingResult result, Model model, HttpServletRequest request, Locale locale) throws Exception {
		
		
		setMenu(model, request);
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		TaxConfiguration previous = taxService.getTaxConfiguration(store);
		if (previous != null) {
			boolean sameAuthUrl = Objects.equals(previous.getTaxAuthURL(), taxConfiguration.getTaxAuthURL());
			taxConfiguration.setTaxCalcClientSecret(savedSecret(taxConfiguration.getTaxCalcClientSecret(),
					previous.getTaxCalcClientSecret(), sameAuthUrl && Objects.equals(previous.getTaxCalcClientId(), taxConfiguration.getTaxCalcClientId())));
			taxConfiguration.setTaxEinvClientSecret(savedSecret(taxConfiguration.getTaxEinvClientSecret(),
					previous.getTaxEinvClientSecret(), sameAuthUrl && Objects.equals(previous.getTaxEinvClientId(), taxConfiguration.getTaxEinvClientId())));
			taxConfiguration.setTaxamoAuthToken(savedSecret(taxConfiguration.getTaxamoAuthToken(),
					previous.getTaxamoAuthToken(), Objects.equals(previous.getTaxamoValidationURL(), taxConfiguration.getTaxamoValidationURL())));
			taxConfiguration.setSmartCategorizationClientSecret(savedSecret(taxConfiguration.getSmartCategorizationClientSecret(),
					previous.getSmartCategorizationClientSecret(), Objects.equals(previous.getSmartCategorizationClientId(),
							taxConfiguration.getSmartCategorizationClientId())));
			taxConfiguration.setOseriesClientSecret(savedSecret(taxConfiguration.getOseriesClientSecret(),
					previous.getOseriesClientSecret(), sameOseriesConnection(previous, taxConfiguration)));
		}
		taxService.saveTaxConfiguration(taxConfiguration, store);
		
		model.addAttribute("success","success");
		
		return com.salesmanager.shop.admin.controller.ControllerConstants.Tiles.Tax.taxConfiguration;
		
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
	
	
	private void setMenu(Model model, HttpServletRequest request)
	throws Exception {

		// display menu
		Map<String, String> activeMenus = new HashMap<String, String>();
		activeMenus.put("tax", "tax");
		activeMenus.put("taxconfiguration", "taxconfiguration");
		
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
