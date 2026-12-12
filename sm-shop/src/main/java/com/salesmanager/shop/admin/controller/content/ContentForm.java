package com.salesmanager.shop.admin.controller.content;

import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.model.content.Content;
import com.salesmanager.core.model.content.ContentDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.store.api.exception.ServiceRuntimeException;
import com.salesmanager.shop.utils.SanitizeUtils;
import java.beans.PropertyEditorSupport;
import java.util.ArrayList;
import java.util.Objects;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;

final class ContentForm {
    private ContentForm() {
    }

    static void bind(WebDataBinder binder) {
        binder.setDisallowedFields("contentType");
        binder.registerCustomEditor(String.class, "descriptions.description", new PropertyEditorSupport() {
            @Override
            public void setAsText(String html) {
                try {
                    setValue(SanitizeUtils.getSafeAdminContent(html));
                } catch (ServiceRuntimeException exception) {
                    throw new IllegalArgumentException("Invalid rich text content", exception);
                }
            }
        });
    }

    static boolean rejectDuplicateCode(Content content, MerchantStore store, BindingResult result,
                                       ContentService contentService) throws ServiceException {
        Content existing = contentService.getByCode(content.getCode(), store);
        if (existing == null || Objects.equals(existing.getId(), content.getId())) {
            return false;
        }
        result.rejectValue("code", "message.code.exist", "This code is already in use.");
        return true;
    }

    static void setEditorLanguages(Content content, MerchantStore store) {
        var descriptions = new ArrayList<ContentDescription>();
        for (var language : store.getLanguages()) {
            content.getDescriptions().stream()
                    .filter(saved -> language.getCode().equals(saved.getLanguage().getCode()))
                    .findFirst().ifPresent(descriptions::add);
        }
        if (descriptions.isEmpty()) descriptions.addAll(content.getDescriptions());
        if (descriptions.isEmpty()) {
            var description = new ContentDescription();
            description.setLanguage(store.getDefaultLanguage());
            descriptions.add(description);
        }
        content.setDescriptions(descriptions);
    }
}
