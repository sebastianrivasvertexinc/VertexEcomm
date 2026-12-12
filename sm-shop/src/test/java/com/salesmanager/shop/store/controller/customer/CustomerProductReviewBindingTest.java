package com.salesmanager.shop.store.controller.customer;

import com.salesmanager.core.business.services.catalog.product.PricingService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.review.ProductReviewService;
import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import com.salesmanager.shop.utils.DateUtil;
import com.salesmanager.shop.utils.ImageFilePath;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerProductReviewBindingTest {

    @Test
    void reviewIsSavedWithTheServerDateWhenTheRequestHasADateHeader() throws Exception {
        var controller = new CustomerProductReviewController();
        var productService = mock(ProductService.class);
        var reviewService = mock(ProductReviewService.class);
        var customerService = mock(CustomerService.class);
        var customerFacade = mock(CustomerFacade.class);
        var languageService = mock(LanguageService.class);
        ReflectionTestUtils.setField(controller, "productService", productService);
        ReflectionTestUtils.setField(controller, "pricingService", mock(PricingService.class));
        ReflectionTestUtils.setField(controller, "imageUtils", mock(ImageFilePath.class));
        ReflectionTestUtils.setField(controller, "productReviewService", reviewService);
        ReflectionTestUtils.setField(controller, "customerService", customerService);
        ReflectionTestUtils.setField(controller, "customerFacade", customerFacade);
        ReflectionTestUtils.setField(controller, "languageService", languageService);

        var store = new MerchantStore();
        store.setId(1);
        var language = new Language("en");
        var product = new Product();
        product.setId(7L);
        product.setMerchantStore(store);
        var customer = new Customer();
        customer.setId(9L);
        customer.setMerchantStore(store);
        when(productService.getById(7L)).thenReturn(product);
        when(customerFacade.getCustomerByUserName("reviewer", store)).thenReturn(customer);
        when(customerService.getById(9L)).thenReturn(customer);
        when(languageService.getByCode("en")).thenReturn(language);

        String dateBeforeSave = DateUtil.formatDate(new Date());
        MockMvcBuilders.standaloneSetup(controller).build()
                .perform(post("/shop/customer/review/submit.html")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .header(HttpHeaders.DATE, "Sat, 01 Jan 2000 00:00:00 GMT")
                        .with(request -> {
                            request.setRemoteUser("reviewer");
                            return request;
                        })
                        .sessionAttr(Constants.MERCHANT_STORE, store)
                        .requestAttr(Constants.LANGUAGE, language)
                        .param("productId", "7").param("rating", "5").param("description", "Great product"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("success", "success"));

        String dateAfterSave = DateUtil.formatDate(new Date());
        verify(reviewService).create(argThat(review -> {
            if (review.getReviewDate() == null) {
                return false;
            }
            String savedDate = DateUtil.formatDate(review.getReviewDate());
            return dateBeforeSave.equals(savedDate) || dateAfterSave.equals(savedDate);
        }));
    }
}
