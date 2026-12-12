package com.salesmanager.shop.admin.controller.products;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.application.ShopApplication;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
@Transactional
class ProductCategorizationPersistenceTest {
    @Autowired
    private EntityManager entities;
    @Autowired
    private MerchantStoreService stores;
    @Autowired
    private ProductCategorizationRecord records;

    @Test
    void savesConfirmedCategoryForAnImportedProductWithABlankTranslatedTitle() throws Exception {
        MerchantStore store = stores.getByCode(MerchantStore.DEFAULT_STORE);
        Language language = store.getDefaultLanguage();
        Language translationLanguage = entities.createQuery(
                        "select l from Language l where l.id <> :id", Language.class)
                .setParameter("id", language.getId()).setMaxResults(1).getSingleResult();
        Product product = new Product();
        product.setSku("categorization_persistence");
        product.setMerchantStore(store);
        addDescription(product, language, "Fixture product");
        ProductDescription translation = addDescription(product, translationLanguage, "Translated title");
        entities.persist(product);
        entities.flush();
        entities.createQuery("update ProductDescription set name = '' where id = :id")
                .setParameter("id", translation.getId()).executeUpdate();
        entities.clear();

        Product loaded = entities.find(Product.class, product.getId());
        assertEquals(2, loaded.getDescriptions().size());
        var publication = new ObjectMapper().createObjectNode()
                .put("category", "Confectionery").put("mappingId", "fixture-mapping");
        records.confirm(product.getId(), store.getId(), product.getSku(), "fixture-category",
                publication, "", "");
        entities.flush();

        loaded.getDescriptions().forEach(description -> assertEquals("Confectionery", description.getMetatagDescription()));
        entities.clear();
        Product saved = entities.find(Product.class, product.getId());
        assertEquals("fixture-mapping", records.read(saved).at("/confirmation/mappingId").asText());
        saved.getDescriptions().forEach(description -> assertEquals("Confectionery", description.getMetatagDescription()));
        assertEquals("", entities.find(ProductDescription.class, translation.getId()).getName());
    }

    private static ProductDescription addDescription(Product product, Language language, String name) {
        ProductDescription description = new ProductDescription();
        description.setProduct(product);
        description.setLanguage(language);
        description.setName(name);
        product.getDescriptions().add(description);
        return description;
    }
}
