package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.ProductCriteria;
import com.salesmanager.core.model.catalog.product.ProductList;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.constants.Constants;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductsControllerTest {

    @Test
    void pagingUsesTheRequestedRowRange() {
        MerchantStore store = new MerchantStore();
        Language language = new Language("en");
        ProductsController controller = new ProductsController();
        controller.productService = mock(ProductService.class);
        when(controller.productService.listByStore(same(store), same(language), any(ProductCriteria.class)))
                .thenReturn(new ProductList());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, store);
        request.setAttribute("LANGUAGE", language);
        request.setParameter("_startRow", "25");
        request.setParameter("_endRow", "50");
        controller.pageProducts(request, new MockHttpServletResponse());

        var criteria = ArgumentCaptor.forClass(ProductCriteria.class);
        verify(controller.productService).listByStore(same(store), same(language), criteria.capture());
        assertEquals(25, criteria.getValue().getStartIndex());
        assertEquals(25, criteria.getValue().getMaxCount());
    }

    @Test
    void productGridPrefersTheAdminLanguageEvenWhenAnotherTranslationComesFirst() throws Exception {
        assertEquals("Chocolate bar", listedName(
                description("fr", "Tablette de chocolat"),
                description("en", "Chocolate bar")));
    }

    @Test
    void productGridFallsBackFromABlankTranslationToTheStoreDefault() throws Exception {
        assertEquals("Tablette de chocolat", listedName(
                description("en", " "),
                description("de", "Schokoladentafel"),
                description("fr", "Tablette de chocolat")));
    }

    @Test
    void productGridFallsBackToAnotherNamedTranslationOrTheSku() throws Exception {
        assertEquals("Schokoladentafel", listedName(
                description("en", ""),
                description("de", "Schokoladentafel")));
        assertEquals("CB100", listedName(description("en", ""), description("fr", " ")));
        assertEquals("CB100", listedName());
    }

    private static String listedName(ProductDescription... descriptions) throws Exception {
        MerchantStore store = new MerchantStore();
        store.setDefaultLanguage(new Language("fr"));
        Language adminLanguage = new Language("en");

        Product product = new Product();
        product.setId(501L);
        product.setSku("CB100");
        product.setDescriptions(new LinkedHashSet<>(List.of(descriptions)));
        ProductList products = new ProductList();
        products.setProducts(List.of(product));
        products.setTotalCount(1);

        ProductsController controller = new ProductsController();
        controller.productService = mock(ProductService.class);
        when(controller.productService.listByStore(same(store), same(adminLanguage), any(ProductCriteria.class))).thenReturn(products);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(Constants.ADMIN_STORE, store);
        request.setAttribute("LANGUAGE", adminLanguage);
        request.setParameter("_startRow", "0");
        request.setParameter("_endRow", "20");

        String body = controller.pageProducts(request, new MockHttpServletResponse()).getBody();
        JsonNode response = new ObjectMapper().readTree(body).path("response");
        assertEquals(0, response.path("status").asInt(-1));
        return response.at("/data/0/name").asText();
    }

    private static ProductDescription description(String language, String name) {
        ProductDescription description = new ProductDescription();
        description.setLanguage(new Language(language));
        description.setName(name);
        return description;
    }
}
