package com.salesmanager.shop.admin.controller.merchant;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.WebUtils;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.shop.constants.Constants;

@Controller
public class AdminStoreContextController {

    private final MerchantStoreService stores;

    public AdminStoreContextController(MerchantStoreService stores) {
        this.stores = stores;
    }

    @PreAuthorize("hasRole('SUPERADMIN') and ((#section == 'catalogue' and hasRole('PRODUCTS')) or "
            + "(#section == 'shipping' and hasRole('SHIPPING')) or (#section == 'store-home' and hasRole('STORE')) or "
            + "(#section == 'store-settings' and hasRole('STORE')) or "
            + "(#section == 'tax' and hasRole('TAX')))")
    @PostMapping("/admin/store/switch.html")
    public String switchStore(@RequestParam int storeId, @RequestParam String section,
            @RequestParam(Constants.ADMIN_STORE_CONTEXT) String context, HttpServletRequest request) throws ServiceException {
        String destination = switch (section) {
            case "catalogue" -> "redirect:/admin/products/products.html";
            case "shipping" -> "redirect:/admin/shipping/shippingConfigs.html";
            case "store-home" -> "redirect:/admin/store/storeLanding.html";
            case "store-settings" -> "redirect:/admin/store/store.html";
            case "tax" -> "redirect:/admin/tax/taxconfiguration/edit.html";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid admin section.");
        };

        var session = request.getSession();
        synchronized (WebUtils.getSessionMutex(session)) {
            if (!context.equals(session.getAttribute(Constants.ADMIN_STORE_CONTEXT))) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The active store changed. Reload this page before continuing.");
            }
            var store = stores.findByIdWithDetails(storeId);
            if (store == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Store not found.");
            }
            session.setAttribute(Constants.ADMIN_STORE, store);
            session.setAttribute(Constants.ADMIN_STORE_CONTEXT, UUID.randomUUID().toString());
        }
        return destination;
    }
}
