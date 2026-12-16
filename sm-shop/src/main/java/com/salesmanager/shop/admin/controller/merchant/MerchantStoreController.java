package com.salesmanager.shop.admin.controller.merchant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;

import com.salesmanager.core.business.modules.email.Email;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.GermanyInvoice;
import com.salesmanager.core.business.services.order.HardcodedValueFetcher;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.currency.CurrencyService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.system.EmailService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.business.services.user.UserService;
import com.salesmanager.core.business.utils.ajax.AjaxResponse;
import com.salesmanager.core.constants.MeasureUnit;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.currency.Currency;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.user.User;
import com.salesmanager.shop.admin.controller.ControllerConstants;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.constants.EmailConstants;
import com.salesmanager.shop.utils.DateUtil;
import com.salesmanager.shop.utils.EmailUtils;
import com.salesmanager.shop.utils.FilePathUtils;
import com.salesmanager.shop.utils.LabelUtils;
import com.salesmanager.shop.utils.LocaleUtils;
import com.salesmanager.shop.utils.UserUtils;

@Controller
public class MerchantStoreController {

	private static final Logger LOGGER = LoggerFactory.getLogger(MerchantStoreController.class);
	private static final List<String> WEIGHT_UNITS = List.of(MeasureUnit.LB.name(), MeasureUnit.KG.name());
	private static final List<String> SIZE_UNITS = List.of(MeasureUnit.CM.name(), MeasureUnit.IN.name());

	@Inject
	private MerchantStoreService merchantStoreService;

	@Inject
	private TaxService taxService;

	@Inject
	private CountryService countryService;

	@Inject
	private ZoneService zoneService;

	@Inject
	private LanguageService languageService;

	@Inject
	private CurrencyService currencyService;

	@Inject
	private UserService userService;

	@Inject
	private LabelUtils messages;

	@Inject
	private EmailService emailService;

	@Inject
	private EmailUtils emailUtils;

	@Inject
	private FilePathUtils filePathUtils;

	private final static String NEW_STORE_TMPL = "email_template_new_store.ftl";

	private boolean rejectHeadquartersConflict(MerchantStore store, BindingResult result) {
		Country country = store.getCountry();
		if (country == null || StringUtils.isBlank(country.getIsoCode())) {
			return false;
		}
		MerchantStore headquarters = merchantStoreService.findHeadquarters().stream()
				.filter(candidate -> !Objects.equals(store.getId(), candidate.getId()))
				.filter(candidate -> country.getIsoCode().equalsIgnoreCase(candidate.getCountry().getIsoCode()))
				.findFirst().orElse(null);
		if (headquarters == null) {
			return false;
		}
		result.rejectValue("headquarters", "merchant.headquarters.alreadySet",
				"Clear the headquarters setting on " + headquarters.getStorename()
						+ " before assigning another headquarters in this country.");
		return true;
	}

	@PreAuthorize("hasRole('ADMIN')")
	@RequestMapping(value = "/admin/store/list.html", method = RequestMethod.GET)
	public String displayStores(Model model, HttpServletRequest request, HttpServletResponse response, Locale locale)
			throws Exception {

		if (!request.isUserInRole("SUPERADMIN")) {
			setMenu(model, request);
			return ControllerConstants.Tiles.Store.stores;
		}
		return displayMerchantStore(model, request, response, locale);
	}

	@PreAuthorize("hasRole('ADMIN')")
	@RequestMapping(value = "/admin/store/paging.html", method = RequestMethod.POST)
	public @ResponseBody ResponseEntity<String> pageStores(HttpServletRequest request, HttpServletResponse response) {

		AjaxResponse resp = new AjaxResponse();

		try {

			List<MerchantStore> stores = merchantStoreService.findAllStoreCodeNameEmail();

			for (MerchantStore store : stores) {

				if (!store.getCode().equals(MerchantStore.DEFAULT_STORE)) {
					Map<String, String> entry = new HashMap<String, String>();
					entry.put("storeId", String.valueOf(store.getId()));
					entry.put("code", store.getCode());
					entry.put("name", store.getStorename());
					entry.put("email", store.getStoreEmailAddress());
					resp.addDataEntry(entry);
				}

			}

			resp.setStatus(AjaxResponse.RESPONSE_STATUS_SUCCESS);

		} catch (Exception e) {
			LOGGER.error("Error while paging products", e);
			resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
		}

		String returnString = resp.toJSONString();

		final HttpHeaders httpHeaders = new HttpHeaders();
		httpHeaders.setContentType(MediaType.APPLICATION_JSON);
		return new ResponseEntity<String>(returnString, httpHeaders, HttpStatus.OK);
	}

	@PreAuthorize("hasRole('STORE')")
	@RequestMapping(value = "/admin/store/storeCreate.html", method = RequestMethod.GET)
	public String displayMerchantStoreCreate(Model model, HttpServletRequest request, HttpServletResponse response,
			Locale locale) throws Exception {

		MerchantStore store = new MerchantStore();

		MerchantStore sessionStore = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		store.setCurrency(sessionStore.getCurrency());
		store.setCountry(sessionStore.getCountry());
		store.setZone(sessionStore.getZone());
		store.setStorestateprovince(sessionStore.getStorestateprovince());
		store.setLanguages(sessionStore.getLanguages());
		store.setDefaultLanguage(sessionStore.getDefaultLanguage());
		store.setDomainName(sessionStore.getDomainName());

		return displayMerchantStore(store, model, request, response, locale);
	}

	@PreAuthorize("hasRole('STORE')")
	@RequestMapping(value = "/admin/store/store.html", method = RequestMethod.GET)
	public String displayMerchantStore(Model model, HttpServletRequest request, HttpServletResponse response,
			Locale locale) throws Exception {

		MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		return displayMerchantStore(store, model, request, response, locale);
	}

	@PreAuthorize("hasRole('STORE')")
	@RequestMapping(value = "/admin/store/editStore.html", method = RequestMethod.GET)
	public String displayMerchantStore(@RequestParam("id") Integer id, Model model, HttpServletRequest request,
			HttpServletResponse response, Locale locale) throws Exception {

		MerchantStore store = merchantStoreService.getById(id);
		if (store == null) {
			return "redirect:/admin/store/store.html";
		}
		return displayMerchantStore(store, model, request, response, locale);
	}

	private String displayMerchantStore(MerchantStore store, Model model, HttpServletRequest request,
			HttpServletResponse response, Locale locale) throws Exception {

		Date dt = store.getInBusinessSince();
		if (dt != null) {
			store.setDateBusinessSince(DateUtil.formatDate(dt));
		} else {
			store.setDateBusinessSince(DateUtil.formatDate(new Date()));
		}

		model.addAttribute("store", store);
		populateStorePage(store, model, request);
		return ControllerConstants.Tiles.Store.store;

	}

	private void populateStorePage(MerchantStore store, Model model, HttpServletRequest request) throws Exception {
		setMenu(model, request);
		MerchantStore activeStore = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		Language language = (Language) request.getAttribute(Constants.LANGUAGE);
		List<Country> countries = countryService.getCountries(language);
		Map<String, String> configuredVatNumbers = new HashMap<>();
		for (Country country : countries) {
			String configuredVat = HardcodedValueFetcher.configuredSellerVat(country.getIsoCode());
			if (configuredVat != null) {
				configuredVatNumbers.put(country.getIsoCode(), configuredVat);
			}
		}
		String countryCode = store.getCountry() == null ? null : store.getCountry().getIsoCode();
		String vatNumber = "DE".equals(countryCode) && store.getId() != null && StringUtils.isBlank(store.getVatNumber())
				? GermanyInvoice.sellerVat(taxService.getTaxConfiguration(store), store) : HardcodedValueFetcher.sellerVat(store);
		model.addAttribute("storeVatNumber", vatNumber);
		model.addAttribute("storeVatDefaulted", StringUtils.isBlank(store.getVatNumber()));
		model.addAttribute("configuredVatNumbers", configuredVatNumbers);
		Country selectedCountry = store.getCountry() == null ? null : countries.stream()
				.filter(country -> country.getIsoCode().equals(store.getCountry().getIsoCode())).findFirst().orElse(null);
		model.addAttribute("countries", countries);
		model.addAttribute("zones", selectedCountry == null ? List.of() : zoneService.getZones(selectedCountry, language));
		model.addAttribute("languages", languageService.getLanguages());
		model.addAttribute("currencies", currencyService.list().stream().sorted(Comparator.comparing(Currency::getName)).toList());
		model.addAttribute("weightUnits", WEIGHT_UNITS);
		model.addAttribute("sizeUnits", SIZE_UNITS);
		model.addAttribute("activeStore", activeStore);
		model.addAttribute("storeEditable", store.getId() == null || canEditStore(store.getId(), activeStore, request));
		if (request.isUserInRole("SUPERADMIN")) {
			model.addAttribute("stores", merchantStoreService.findAllStoreCodeNameEmail().stream()
					.sorted(Comparator.comparing(MerchantStore::getStorename, String.CASE_INSENSITIVE_ORDER)
							.thenComparing(MerchantStore::getCode)).toList());
		}
	}

	private boolean canEditStore(Integer id, MerchantStore activeStore, HttpServletRequest request) {
		return Objects.equals(id, activeStore.getId()) || request.isUserInRole("SUPERADMIN");
	}

	@PreAuthorize("hasRole('STORE')")
	@RequestMapping(value = "/admin/store/save.html", method = RequestMethod.POST)
	public String saveMerchantStore(@Valid @ModelAttribute("store") MerchantStore store, BindingResult result,
			Model model, HttpServletRequest request, HttpServletResponse response, Locale locale) throws Exception {

		MerchantStore sessionStore = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);

		boolean creating = store.getId() == null;
		MerchantStore savedStore = store;
		if (!creating) {
			if (!canEditStore(store.getId(), sessionStore, request)) {
				return "redirect:/admin/store/store.html";
			}
			savedStore = merchantStoreService.getById(store.getId());
			if (savedStore == null) {
				return "redirect:/admin/store/store.html";
			}
			if (MerchantStore.DEFAULT_STORE.equals(savedStore.getCode())) {
				store.setCode(savedStore.getCode());
			}
			if (request.getParameter("weightunitcode") == null) {
				store.setWeightunitcode(savedStore.getWeightunitcode());
			}
			if (request.getParameter("seizeunitcode") == null) {
				store.setSeizeunitcode(savedStore.getSeizeunitcode());
			}
		}
		String weightUnit = request.getParameter("weightunitcode");
		if (weightUnit != null && !WEIGHT_UNITS.contains(weightUnit)) {
			result.rejectValue("weightunitcode", "merchant.weightUnit.invalid", "Select a weight unit.");
		}
		String sizeUnit = request.getParameter("seizeunitcode");
		if (sizeUnit != null && !SIZE_UNITS.contains(sizeUnit)) {
			result.rejectValue("seizeunitcode", "merchant.sizeUnit.invalid", "Select a size unit.");
		}
		if (StringUtils.isNotBlank(store.getCode()) && (creating || !Objects.equals(store.getCode(), savedStore.getCode()))
				&& merchantStoreService.existByCode(store.getCode())) {
			result.rejectValue("code", "message.code.exist", "This code is already in use.");
		}

		Date date = new Date();
		if (!StringUtils.isBlank(store.getDateBusinessSince())) {
			try {
				date = DateUtil.getDate(store.getDateBusinessSince());
				store.setInBusinessSince(date);
			} catch (Exception e) {
				ObjectError error = new ObjectError("dateBusinessSince",
						messages.getMessage("message.invalid.date", locale));
				result.addError(error);
			}
		}

		Language language = (Language) request.getAttribute("LANGUAGE");
		Country c = store.getCountry();
		List<Zone> zonesList = c == null ? List.of() : zoneService.getZones(c, language);

		if ((zonesList == null || zonesList.size() == 0) && StringUtils.isBlank(store.getStorestateprovince())) {

			ObjectError error = new ObjectError("zone.code", messages.getMessage("merchant.zone.invalid", locale));
			result.addError(error);

		}

		if (store.isHeadquarters()) {
			if (StringUtils.isBlank(store.getStoreaddress())) {
				result.rejectValue("storeaddress", "merchant.headquarters.addressRequired", "Enter the headquarters street address.");
			}
			rejectHeadquartersConflict(store, result);
		}

		if (result.hasErrors()) {
			populateStorePage(store, model, request);
			return "admin-store";
		}

		// get country
		Country country = store.getCountry();
		country = countryService.getByCode(country.getIsoCode());
		Zone zone = store.getZone();
		if (zone != null) {
			zone = zoneService.getByCode(zone.getCode());
		}
		Currency currency = store.getCurrency();
		currency = currencyService.getById(currency.getId());

		List<Language> supportedLanguages = store.getLanguages();
		List<Language> supportedLanguagesList = new ArrayList<Language>();
		Map<String, Language> languagesMap = languageService.getLanguagesMap();
		for (Language lang : supportedLanguages) {

			Language l = languagesMap.get(lang.getCode());
			if (l != null) {
				supportedLanguagesList.add(l);
			}

		}

		Language defaultLanguage = store.getDefaultLanguage();
		defaultLanguage = languageService.getById(defaultLanguage.getId());
		if (defaultLanguage != null) {
			store.setDefaultLanguage(defaultLanguage);
		}

		Locale storeLocale = LocaleUtils.getLocale(defaultLanguage);

		store.setCountry(country);
		String submittedVat = !creating && request.getParameter("vatNumber") == null
				? savedStore.getVatNumber() : store.getVatNumber();
		store.setVatNumber(StringUtils.isBlank(submittedVat) ? HardcodedValueFetcher.configuredSellerVat(country.getIsoCode())
				: submittedVat.trim());
		store.setZone(zone);
		store.setCurrency(currency);
		store.setDefaultLanguage(defaultLanguage);
		store.setLanguages(supportedLanguagesList);
		if (creating) {
			store.setStoreTemplate(sessionStore.getStoreTemplate());
		} else {
			applyStoreSettings(savedStore, store);
		}

		try {
			merchantStoreService.saveOrUpdate(savedStore);
		} catch (DataIntegrityViolationException | ServiceException e) {
			if (!store.isHeadquarters() || !rejectHeadquartersConflict(store, result)) {
				throw e;
			}
			populateStorePage(store, model, request);
			return ControllerConstants.Tiles.Store.store;
		}

		if (creating) {
			// send email

			try {

				Map<String, String> templateTokens = emailUtils.createEmailObjectsMap(request.getContextPath(), store,
						messages, storeLocale);
				templateTokens.put(EmailConstants.EMAIL_NEW_STORE_TEXT,
						messages.getMessage("email.newstore.text", storeLocale));
				templateTokens.put(EmailConstants.EMAIL_STORE_NAME,
						messages.getMessage("email.newstore.name", new String[] { store.getStorename() }, storeLocale));
				templateTokens.put(EmailConstants.EMAIL_ADMIN_STORE_INFO_LABEL,
						messages.getMessage("email.newstore.info", storeLocale));

				templateTokens.put(EmailConstants.EMAIL_ADMIN_URL_LABEL,
						messages.getMessage("label.adminurl", storeLocale));
				templateTokens.put(EmailConstants.EMAIL_ADMIN_URL, filePathUtils.buildAdminUri(store, request));

				Email email = new Email();
				email.setFrom(store.getStorename());
				email.setFromEmail(store.getStoreEmailAddress());
				email.setSubject(messages.getMessage("email.newstore.title", storeLocale));
				email.setTo(store.getStoreEmailAddress());
				email.setTemplateName(NEW_STORE_TMPL);
				email.setTemplateTokens(templateTokens);

				emailService.sendHtmlEmail(store, email);

			} catch (Exception e) {
				LOGGER.error("Cannot send email to user", e);
			}

		}

		if (Objects.equals(savedStore.getId(), sessionStore.getId())) {
			MerchantStore refreshedStore = merchantStoreService.getByCode(savedStore.getCode());
			request.getSession().setAttribute(Constants.ADMIN_STORE, refreshedStore);
			request.setAttribute(Constants.ADMIN_STORE, refreshedStore);
		}

		model.addAttribute("success", "success");
		populateStorePage(savedStore, model, request);

		return "admin-store";
	}

	private void applyStoreSettings(MerchantStore target, MerchantStore form) {
		target.setCode(form.getCode());
		target.setStorename(form.getStorename());
		target.setStorephone(form.getStorephone());
		target.setStoreEmailAddress(form.getStoreEmailAddress());
		target.setStoreaddress(form.getStoreaddress());
		target.setVatNumber(form.getVatNumber());
		target.setStorecity(form.getStorecity());
		target.setCountry(form.getCountry());
		target.setZone(form.getZone());
		target.setStorestateprovince(form.getStorestateprovince());
		target.setStorepostalcode(form.getStorepostalcode());
		target.setHeadquarters(form.isHeadquarters());
		target.setLanguages(form.getLanguages());
		target.setDefaultLanguage(form.getDefaultLanguage());
		target.setCurrency(form.getCurrency());
		target.setCurrencyFormatNational(form.isCurrencyFormatNational());
		target.setWeightunitcode(form.getWeightunitcode());
		target.setSeizeunitcode(form.getSeizeunitcode());
		target.setDomainName(form.getDomainName());
		target.setInBusinessSince(form.getInBusinessSince());
		target.setUseCache(form.isUseCache());
	}

	@PreAuthorize("hasRole('AUTH')")
	@RequestMapping(value = "/admin/store/checkStoreCode.html", method = RequestMethod.POST)
	public @ResponseBody ResponseEntity<String> checkStoreCode(HttpServletRequest request, HttpServletResponse response,
			Locale locale) {
		String code = request.getParameter("code");

		AjaxResponse resp = new AjaxResponse();

		final HttpHeaders httpHeaders = new HttpHeaders();
		httpHeaders.setContentType(MediaType.APPLICATION_JSON);

		try {

			if (StringUtils.isBlank(code)) {
				resp.setStatus(AjaxResponse.CODE_ALREADY_EXIST);
				return new ResponseEntity<String>(resp.toJSONString(), httpHeaders, HttpStatus.OK);
			}

			MerchantStore store = merchantStoreService.getByCode(code);

			if (store != null) {
				resp.setStatus(AjaxResponse.CODE_ALREADY_EXIST);
				return new ResponseEntity<String>(resp.toJSONString(), httpHeaders, HttpStatus.OK);
			}

			resp.setStatus(AjaxResponse.RESPONSE_OPERATION_COMPLETED);

		} catch (Exception e) {
			LOGGER.error("Error while getting user", e);
			resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
			resp.setErrorMessage(e);
		}

		String returnString = resp.toJSONString();

		return new ResponseEntity<String>(returnString, httpHeaders, HttpStatus.OK);
	}

	@PreAuthorize("hasRole('ADMIN')")
	@RequestMapping(value = "/admin/store/remove.html", method = RequestMethod.POST)
	public @ResponseBody ResponseEntity<String> removeMerchantStore(HttpServletRequest request, Locale locale)
			throws Exception {

		String sMerchantStoreId = request.getParameter("storeId");

		AjaxResponse resp = new AjaxResponse();
		final HttpHeaders httpHeaders = new HttpHeaders();
		httpHeaders.setContentType(MediaType.APPLICATION_JSON);

		try {

			Integer storeId = Integer.parseInt(sMerchantStoreId);
			User user = userService.getByUserName(request.getRemoteUser());

			/**
			 * In order to remove a Store the logged in ser must be SUPERADMIN
			 */

			// check if the user removed has group SUPERADMIN
			boolean isSuperAdmin = false;
			if (UserUtils.userInGroup(user, Constants.GROUP_SUPERADMIN)) {
				isSuperAdmin = true;
			}

			if (!isSuperAdmin) {
				resp.setStatusMessage(messages.getMessage("message.security.caanotremovesuperadmin", locale));
				resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
				String returnString = resp.toJSONString();
				return new ResponseEntity<String>(returnString, httpHeaders, HttpStatus.OK);
			}

			MerchantStore store = merchantStoreService.getById(storeId);
			MerchantStore activeStore = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
			if (store == null || MerchantStore.DEFAULT_STORE.equals(store.getCode())
					|| Objects.equals(storeId, activeStore.getId())) {
				resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
				resp.setStatusMessage(messages.getMessage("message.store.remove.protected", locale,
						"The default store and your active store cannot be deleted."));
			} else if (!store.getStores().isEmpty()) {
				resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
				resp.setStatusMessage(messages.getMessage("message.store.remove.hasChildren", locale,
						"This store has linked stores. Move or delete them first."));
			} else {
				merchantStoreService.delete(store);
				resp.setStatus(AjaxResponse.RESPONSE_OPERATION_COMPLETED);
			}

		} catch (Exception e) {
			LOGGER.error("Error while deleting merchant store", e);
			resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
			resp.setStatusMessage(messages.getMessage("message.store.remove.failed", locale,
					"The store could not be deleted."));
		}

		String returnString = resp.toJSONString();

		return new ResponseEntity<String>(returnString, httpHeaders, HttpStatus.OK);

	}

	private void setMenu(Model model, HttpServletRequest request) throws Exception {

		// display menu
		Map<String, String> activeMenus = new HashMap<String, String>();
		activeMenus.put("store", "store");
		activeMenus.put("storeDetails", "storeDetails");

		@SuppressWarnings("unchecked")
		Map<String, Menu> menus = (Map<String, Menu>) request.getAttribute("MENUMAP");

		Menu currentMenu = (Menu) menus.get("store");
		model.addAttribute("currentMenu", currentMenu);
		model.addAttribute("activeMenus", activeMenus);
		//

	}

}
