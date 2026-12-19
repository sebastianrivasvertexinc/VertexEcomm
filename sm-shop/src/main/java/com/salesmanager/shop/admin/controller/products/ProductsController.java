package com.salesmanager.shop.admin.controller.products;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.utils.ajax.AjaxPageableResponse;
import com.salesmanager.core.business.utils.ajax.AjaxResponse;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.ProductCriteria;
import com.salesmanager.core.model.catalog.product.ProductList;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.admin.model.web.Menu;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.utils.CategoryUtils;
import com.salesmanager.shop.utils.LabelUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Controller
public class ProductsController {
	private static final int HQ_COPY_PAGE_SIZE = 25;
	private static final String HQ_COPY_PATH = "/admin/products/copyFromHq.html";

	private final HttpSessionCsrfTokenRepository hqCopyTokens = new HttpSessionCsrfTokenRepository();

	@Inject
	private MerchantStoreService merchantStores;

	@Inject
	private HeadquartersProductCopyService hqProductCopy;
	
	@Inject
	CategoryService categoryService;
	
	@Inject
	ProductService productService;
	
	@Inject
	LabelUtils messages;
	
	private static final Logger LOGGER = LoggerFactory.getLogger(ProductsController.class);
	
	@PreAuthorize("hasRole('PRODUCTS')")
	@RequestMapping(value="/admin/products/products.html", method=RequestMethod.GET)
	public String displayProducts(Model model, HttpServletRequest request, HttpServletResponse response) throws Exception {
		
		
		setMenu(model,request);
		
		Language language = (Language)request.getAttribute("LANGUAGE");
		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		List<Category> categories = categoryService.listByStore(store, language);
		
		List<com.salesmanager.shop.admin.model.catalog.Category> readableCategories = CategoryUtils.readableCategoryListConverter(categories, language);
		
		model.addAttribute("categories", readableCategories);
		
		return "admin-products";
		
	}

	
	
	@SuppressWarnings({ "rawtypes", "unchecked" })
	@PreAuthorize("hasRole('PRODUCTS')")
	@RequestMapping(value="/admin/products/paging.html", method=RequestMethod.POST)
	public @ResponseBody ResponseEntity<String> pageProducts(HttpServletRequest request, HttpServletResponse response) {
		
		//TODO what if ROOT
		
		String categoryId = request.getParameter("categoryId");
		String sku = request.getParameter("sku");
		String available = request.getParameter("available");
		String searchTerm = request.getParameter("searchTerm");
		String name = request.getParameter("name");
		
		AjaxPageableResponse resp = new AjaxPageableResponse();
		
		try {
			
		
			int startRow = Integer.parseInt(request.getParameter("_startRow"));
			int endRow = Integer.parseInt(request.getParameter("_endRow"));
			
			Language language = (Language)request.getAttribute("LANGUAGE");
			MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
			
			ProductCriteria criteria = new ProductCriteria();
			
			criteria.setStartIndex(startRow);
			criteria.setMaxCount(Math.max(1, endRow - startRow));
			
			
			if(!StringUtils.isBlank(categoryId) && !categoryId.equals("-1")) {
				
				//get other filters
				Long lcategoryId = 0L;
				try {
					lcategoryId = Long.parseLong(categoryId);
				} catch (Exception e) {
					LOGGER.error("Product page cannot parse categoryId " + categoryId );
					resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
					String returnString = resp.toJSONString();
					return new ResponseEntity<String>(returnString,HttpStatus.BAD_REQUEST);
				} 
				
				

				if(lcategoryId>0) {
				
					Category category = categoryService.getById(lcategoryId, store.getId());
	
					if(category==null || category.getMerchantStore().getId()!=store.getId()) {
						resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
						String returnString = resp.toJSONString();
						return new ResponseEntity<String>(returnString,HttpStatus.BAD_REQUEST);
					}
					
					//get all sub categories
					StringBuilder lineage = new StringBuilder();
					lineage.append(category.getLineage()).append(category.getId()).append("/");
					
					List<Category> categories = categoryService.getListByLineage(store, lineage.toString());
					
					List<Long> categoryIds = new ArrayList<Long>();
					
					for(Category cat : categories) {
						categoryIds.add(cat.getId());
					}
					categoryIds.add(category.getId());
					criteria.setCategoryIds(categoryIds);
				
				}
				


				
			}
			
			if(!StringUtils.isBlank(sku)) {
				criteria.setCode(sku);
			}
			
			if(!StringUtils.isBlank(name)) {
				criteria.setProductName(name);
			}
			
			if(!StringUtils.isBlank(available)) {
				if(available.equals("true")) {
					criteria.setAvailable(new Boolean(true));
				} else {
					criteria.setAvailable(new Boolean(false));
				}
			}
			
			ProductList productList = productService.listByStore(store, language, criteria);
			resp.setEndRow(Math.toIntExact(productList.getTotalCount()));
			resp.setStartRow(startRow);
			List<Product> plist = productList.getProducts();
			
			if(plist!=null) {
			
				for(Product product : plist) {
					
					Map entry = new HashMap();
					entry.put("productId", product.getId());
					
					entry.put("name", displayName(product, language, store.getDefaultLanguage()));
					entry.put("sku", product.getSku());
					entry.put("available", product.isAvailable());
					resp.addDataEntry(entry);
					
					
					
				}
			
			}

			resp.setStatus(AjaxPageableResponse.RESPONSE_STATUS_SUCCESS);
		
		} catch (Exception e) {
			LOGGER.error("Error while paging products", e);
			resp.setStatus(AjaxPageableResponse.RESPONSE_STATUS_FAIURE);
			resp.setStatusMessage("Could not load products. Please try again.");
		}
		
		String returnString = resp.toJSONString();
		return new ResponseEntity<String>(returnString,HttpStatus.OK);


	}

	@PreAuthorize("hasRole('PRODUCTS')")
	@GetMapping(HQ_COPY_PATH)
	public String displayHqProducts(@RequestParam(defaultValue = "") String name,
			@RequestParam(defaultValue = "") String sku, @RequestParam(defaultValue = "1") int page,
			Model model, HttpServletRequest request, HttpServletResponse response) throws Exception {
		MerchantStore destination = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		MerchantStore headquarters = headquartersFor(destination);
		setMenu(model, request);

		int pageNumber = Math.clamp(page, 1, 100_000);
		ProductCriteria criteria = new ProductCriteria();
		criteria.setStartIndex((pageNumber - 1) * HQ_COPY_PAGE_SIZE);
		criteria.setMaxCount(HQ_COPY_PAGE_SIZE);
		criteria.setProductName(StringUtils.left(name.strip(), 120));
		criteria.setCode(StringUtils.left(sku.strip(), 120));
		Language language = headquarters.getDefaultLanguage();
		ProductList list = productService.listByStore(headquarters, language, criteria);
		List<Product> matches = list.getProducts() == null ? List.of() : list.getProducts();
		model.addAttribute("hqProducts", matches.stream().map(product ->
				Map.of("id", product.getId(), "name", displayName(product, language, language), "sku", product.getSku())).toList());
		model.addAttribute("hqStoreName", headquarters.getStorename());
		model.addAttribute("hqCopyToken", hqCopyTokens.loadDeferredToken(request, response).get());
		model.addAttribute("hqName", criteria.getProductName());
		model.addAttribute("hqSku", criteria.getCode());
		model.addAttribute("hqPage", pageNumber);
		model.addAttribute("hqHasNext", pageNumber < 100_000 && (long) pageNumber * HQ_COPY_PAGE_SIZE < list.getTotalCount());
		return "admin-products-copy-hq";
	}

	@PreAuthorize("hasRole('PRODUCTS')")
	@PostMapping(HQ_COPY_PATH)
	public String copyHqProducts(@RequestParam int destinationId,
			@RequestParam(required = false) List<Long> productIds, HttpServletRequest request,
			RedirectAttributes redirect) throws ServiceException {
		var token = hqCopyTokens.loadToken(request);
		String submitted = token == null ? null : request.getParameter(token.getParameterName());
		if (submitted == null || !MessageDigest.isEqual(token.getToken().getBytes(StandardCharsets.UTF_8),
				submitted.getBytes(StandardCharsets.UTF_8))) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Open the HQ catalogue again before copying products.");
		}
		MerchantStore destination = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
		MerchantStore headquarters = headquartersFor(destination);
		if (!destination.getId().equals(destinationId)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "The active store changed. Open the HQ catalogue again.");
		}
		if (productIds == null || productIds.isEmpty()) {
			redirect.addFlashAttribute("hqCopyEmpty", true);
			return "redirect:" + HQ_COPY_PATH;
		}
		if (productIds.size() > HQ_COPY_PAGE_SIZE) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select up to 25 products to copy.");
		}
		try {
			redirect.addFlashAttribute("hqCopyResult", hqProductCopy.copy(headquarters, destinationId, new LinkedHashSet<>(productIds)));
			return "redirect:/admin/products/products.html";
		} catch (ServiceException | DataIntegrityViolationException exception) {
			LOGGER.warn("Could not copy HQ products to store {}", destinationId, exception);
			redirect.addFlashAttribute("hqCopyError", true);
			return "redirect:" + HQ_COPY_PATH;
		}
	}

	@ExceptionHandler(ResponseStatusException.class)
	public ResponseEntity<String> productRequestError(ResponseStatusException exception) {
		return ResponseEntity.status(exception.getStatusCode()).body(exception.getReason());
	}

	private MerchantStore headquartersFor(MerchantStore destination) throws ServiceException {
		if (destination == null || MerchantStore.DEFAULT_STORE.equals(destination.getCode())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a local store to copy products to.");
		}
		MerchantStore headquarters = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
		if (headquarters == null) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The HQ catalogue is unavailable.");
		}
		return headquarters;
	}

	private String displayName(Product product, Language language, Language defaultLanguage) {
		Set<ProductDescription> descriptions = product.getDescriptions();
		if (descriptions == null) {
			return product.getSku();
		}

		// The description set is unordered, so a reload can put a blank translation first.
		// Prefer a nonblank name in the admin language, then the store default.
		return descriptions.stream()
				.filter(description -> StringUtils.isNotBlank(description.getName()))
				.min(Comparator.comparing((ProductDescription description) -> !isLanguage(description, language))
						.thenComparing(description -> !isLanguage(description, defaultLanguage))
						.thenComparing(ProductDescription::getName))
				.map(ProductDescription::getName)
				.orElse(product.getSku());
	}

	private boolean isLanguage(ProductDescription description, Language language) {
		return language != null && description.getLanguage() != null
				&& Objects.equals(description.getLanguage().getCode(), language.getCode());
	}
	
	@PreAuthorize("hasRole('PRODUCTS')")
	@RequestMapping(value="/admin/products/remove.html", method=RequestMethod.POST)
	public @ResponseBody ResponseEntity<String> deleteProduct(HttpServletRequest request, HttpServletResponse response, Locale locale) {
		String sid = request.getParameter("productId");

		MerchantStore store = (MerchantStore)request.getAttribute(Constants.ADMIN_STORE);
		
		AjaxResponse resp = new AjaxResponse();

		
		try {
			
			Long id = Long.parseLong(sid);
			
			Product product = productService.getById(id);

			if(product==null || product.getMerchantStore().getId()!=store.getId()) {

				resp.setStatusMessage(messages.getMessage("message.unauthorized", locale));
				resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);			
				
			} else {
				
				productService.delete(product);
				resp.setStatus(AjaxResponse.RESPONSE_OPERATION_COMPLETED);
				
			}
		
		
		} catch (Exception e) {
			LOGGER.error("Error while deleting product", e);
			resp.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
			resp.setErrorMessage(e);
		}
		
		String returnString = resp.toJSONString();
		final HttpHeaders httpHeaders= new HttpHeaders();
	    httpHeaders.setContentType(MediaType.APPLICATION_JSON);
		return new ResponseEntity<String>(returnString,httpHeaders,HttpStatus.OK);
	}
	
	
	private void setMenu(Model model, HttpServletRequest request) throws Exception {
		
		//display menu
		Map<String,String> activeMenus = new HashMap<String,String>();
		activeMenus.put("catalogue", "catalogue");
		activeMenus.put("catalogue-products", "catalogue-products");
		
		@SuppressWarnings("unchecked")
		Map<String, Menu> menus = (Map<String, Menu>)request.getAttribute("MENUMAP");
		
		Menu currentMenu = (Menu)menus.get("catalogue");
		model.addAttribute("currentMenu",currentMenu);
		model.addAttribute("activeMenus",activeMenus);
		//
		
	}
	
}
