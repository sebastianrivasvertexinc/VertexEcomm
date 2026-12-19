package com.salesmanager.shop.admin.controller.merchant;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;

@Controller
@PreAuthorize("hasRole('STORE') and hasRole('PRODUCTS') and hasRole('CONTENT')")
public class HeadquartersLayoutImportController {

    private static final Logger LOGGER = LoggerFactory.getLogger(HeadquartersLayoutImportController.class);
    private static final String IMPORT_PATH = "/admin/store/importHqLayout.html";
    private final MerchantStoreService stores;
    private final HeadquartersLayoutImportService importer;
    private final HttpSessionCsrfTokenRepository tokens = new HttpSessionCsrfTokenRepository();

    public HeadquartersLayoutImportController(MerchantStoreService stores, HeadquartersLayoutImportService importer) {
        this.stores = stores;
        this.importer = importer;
        tokens.setSessionAttributeName(HeadquartersLayoutImportController.class.getName() + ".TOKEN");
    }

    @GetMapping(IMPORT_PATH)
    public String display(HttpServletRequest request, HttpServletResponse response, Model model) throws ServiceException {
        MerchantStore destination = destination(request);
        model.addAttribute("hqSource", headquarters());
        model.addAttribute("hqDestination", destination);
        model.addAttribute("hqLayoutToken", tokens.loadDeferredToken(request, response).get());
        if (request.getAttribute("MENUMAP") instanceof Map<?, ?> menus) {
            model.addAttribute("currentMenu", menus.get("store"));
        }
        model.addAttribute("activeMenus", Map.of("store", "store"));
        return "admin-store-import-hq-layout";
    }

    @PostMapping(IMPORT_PATH)
    public String importLayout(@RequestParam int destinationId, HttpServletRequest request, RedirectAttributes redirect)
            throws ServiceException {
        var token = tokens.loadToken(request);
        String submitted = token == null ? null : request.getParameter(token.getParameterName());
        if (submitted == null || !MessageDigest.isEqual(token.getToken().getBytes(StandardCharsets.UTF_8),
                submitted.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Open the HQ layout import again before continuing.");
        }
        MerchantStore destination = destination(request);
        if (!destination.getId().equals(destinationId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The active store changed. Open the HQ layout import again.");
        }
        HeadquartersLayoutImportService.Result result;
        try {
            result = importer.copy(headquarters(), destinationId, request.getContextPath());
        } catch (ServiceException | DataIntegrityViolationException failure) {
            LOGGER.warn("Could not import HQ layout into store {}", destinationId, failure);
            redirect.addFlashAttribute("hqLayoutImportFailed", true);
            return "redirect:" + IMPORT_PATH;
        }

        MerchantStore updated = stores.findByIdWithDetails(destinationId);
        var session = request.getSession();
        synchronized (WebUtils.getSessionMutex(session)) {
            if (updated != null && session.getAttribute(Constants.ADMIN_STORE) instanceof MerchantStore active
                    && active.getId().equals(destinationId)) {
                session.setAttribute(Constants.ADMIN_STORE, updated);
            }
        }
        redirect.addFlashAttribute("hqLayoutImported", result);
        return "redirect:/admin/store/storeLanding.html";
    }

    private MerchantStore destination(HttpServletRequest request) {
        if (request.getAttribute(Constants.ADMIN_STORE) instanceof MerchantStore store
                && !MerchantStore.DEFAULT_STORE.equals(store.getCode())) {
            return store;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a local store before importing the HQ layout.");
    }

    private MerchantStore headquarters() throws ServiceException {
        MerchantStore source = stores.getByCode(MerchantStore.DEFAULT_STORE);
        if (source == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The HQ storefront is unavailable.");
        }
        return source;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<String> importError(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode()).body(exception.getReason());
    }
}
