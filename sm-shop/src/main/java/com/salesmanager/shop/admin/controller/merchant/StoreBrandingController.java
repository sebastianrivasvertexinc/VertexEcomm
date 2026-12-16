package com.salesmanager.shop.admin.controller.merchant;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import jakarta.annotation.Resource;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.utils.ajax.AjaxResponse;
import com.salesmanager.core.model.content.FileContentType;
import com.salesmanager.core.model.content.InputContentFile;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.constants.Constants;

@Controller
@PreAuthorize("hasRole('STORE')")
public class StoreBrandingController {

    private static final Logger LOGGER = LoggerFactory.getLogger(StoreBrandingController.class);
    private static final String BRANDING_PAGE = "redirect:/admin/store/storeLanding.html#store-branding";

    @Inject
    private MerchantStoreService merchantStoreService;

    @Inject
    private ContentService contentService;

    @Resource(name = "templates")
    private List<String> templates;

    @GetMapping("/admin/store/storeBranding.html")
    public String displayStoreBranding() {
        return BRANDING_PAGE;
    }

    @PostMapping("/admin/store/saveBranding.html")
    public String saveStoreBranding(@RequestParam(value = "file", required = false) MultipartFile file,
                                    HttpServletRequest request, RedirectAttributes redirect) {
        if (file == null || file.isEmpty()) {
            redirect.addFlashAttribute("brandingError", "message.store.branding.logoRequired");
            return BRANDING_PAGE;
        }

        MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        try (InputStream input = file.getInputStream()) {
            String name = file.getOriginalFilename();
            InputContentFile logo = new InputContentFile();
            logo.setFileName(name);
            logo.setMimeType(file.getContentType());
            logo.setFile(input);
            contentService.addLogo(store.getCode(), logo);
            store.setStoreLogo(name);
            merchantStoreService.update(store);
            request.getSession().setAttribute(Constants.ADMIN_STORE, store);
            redirect.addFlashAttribute("brandingSaved", true);
        } catch (IOException | ServiceException e) {
            LOGGER.error("Cannot save logo for store {}", store.getCode(), e);
            redirect.addFlashAttribute("brandingError", "message.store.branding.logoFailed");
        }
        return BRANDING_PAGE;
    }

    @PostMapping("/admin/store/saveTemplate.html")
    public String saveTemplate(@RequestParam("storeTemplate") String template, HttpServletRequest request,
                               RedirectAttributes redirect) throws ServiceException {
        if (!templates.contains(template)) {
            redirect.addFlashAttribute("brandingError", "message.store.branding.templateInvalid");
            return BRANDING_PAGE;
        }

        MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        store.setStoreTemplate(template);
        merchantStoreService.saveOrUpdate(store);
        request.getSession().setAttribute(Constants.ADMIN_STORE, store);
        redirect.addFlashAttribute("brandingSaved", true);
        return BRANDING_PAGE;
    }

    @PostMapping(value = "/admin/store/removeImage.html", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public String removeImage(HttpServletRequest request) {
        MerchantStore store = (MerchantStore) request.getAttribute(Constants.ADMIN_STORE);
        AjaxResponse response = new AjaxResponse();
        try {
            if (store.getStoreLogo() != null) {
                contentService.removeFile(store.getCode(), FileContentType.LOGO, store.getStoreLogo());
                store.setStoreLogo(null);
                merchantStoreService.update(store);
                request.getSession().setAttribute(Constants.ADMIN_STORE, store);
            }
            response.setStatus(AjaxResponse.RESPONSE_STATUS_SUCCESS);
        } catch (Exception e) {
            LOGGER.error("Cannot remove logo for store {}", store.getCode(), e);
            response.setStatus(AjaxResponse.RESPONSE_STATUS_FAIURE);
        }
        return response.toJSONString();
    }
}
