package com.salesmanager.shop.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.catalog.category.CategoryService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.content.ContentService;
import com.salesmanager.core.business.services.catalog.product.image.ProductImageService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.model.catalog.category.Category;
import com.salesmanager.core.model.catalog.category.CategoryDescription;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.ProductCriteria;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.file.ProductImageSize;
import com.salesmanager.core.model.catalog.product.image.ProductImage;
import com.salesmanager.core.model.content.FileContentType;
import com.salesmanager.core.model.content.ImageContentFile;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.relationship.ProductRelationship;
import com.salesmanager.core.model.content.Content;
import com.salesmanager.core.model.content.ContentDescription;
import com.salesmanager.core.model.content.ContentType;
import com.salesmanager.core.model.content.InputContentFile;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.shop.admin.controller.merchant.HeadquartersLayoutImportService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.shop.admin.controller.products.StorefrontEditorService;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.store.security.AuthenticationRequest;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.zip.ZipInputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.persistence.EntityManager;
import javax.sql.DataSource;
import javax.imageio.ImageIO;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.transaction.annotation.Transactional;

@AutoConfigureTestRestTemplate
@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
class SecurityAccessTest {

    private static final String ADMIN_USER = "admin@shopizer.com";
    private static final String ADMIN_PASSWORD = "password";
    private static final String CUSTOMER_PASSWORD = "clear123";
    private static final String PRIVATE_CUSTOMERS = "/api/v1/private/customers";
    private static final String CUSTOMER_PROFILE = "/api/v1/auth/customer/profile";
    private static final int MIB = 1024 * 1024;

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private MerchantStoreService merchantStores;

    @Autowired
    private ProductService products;

    @Autowired
    private ProductImageService productImages;

    @Autowired
    private HeadquartersLayoutImportService layoutImporter;

    @Autowired
    private ContentService cms;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private EntityManager entities;

    @Autowired
    private CountryService countries;

    @Autowired
    private MerchantConfigurationService merchantConfigurations;

    @Test
    void superadminCanEditAndDeleteASelectedStore() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        MerchantStore active = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        String code = "STORE_" + UUID.randomUUID().toString().substring(0, 8);
        MerchantStore store = new MerchantStore();
        store.setCode(code);
        store.setStorename("Store to edit");
        store.setStorephone("555-0100");
        store.setStoreEmailAddress("fixture@example.test");
        store.setStorecity("Fixture city");
        store.setStorepostalcode("12345");
        store.setCountry(active.getCountry());
        store.setStorestateprovince("Fixture region");
        store.setCurrency(active.getCurrency());
        store.setLanguages(new java.util.ArrayList<>(active.getLanguages()));
        store.setDefaultLanguage(active.getDefaultLanguage());
        store.setInvoiceTemplate("custom-template");
        merchantStores.saveOrUpdate(store);

        try {
            assertThat(merchantConfigurations.getMerchantConfiguration("SMTP_ENABLED", store).getValue()).isEqualTo("false");
            var pageResponse = admin.getForEntity("/admin/store/editStore.html?id=" + store.getId(), String.class);
            String page = pageResponse.getBody();
            assertThat(page).contains("aria-label=\"Edit Store to edit (" + code + ")\"",
                    "aria-label=\"Delete Store to edit (" + code + ")\"", "id=\"store-save\"",
                    "Selected store <strong>Store to edit</strong>", "form=\"select-directory-store\"",
                    "<option value=\"KG\">Kilograms</option>", "<option value=\"CM\">Centimeters</option>",
                    "form=\"edit-store-home\"", "Edit store home page", "/shop/?store=" + code);
            assertThat(page).doesNotContain("id=\"storeLanding-tab\"", "id=\"storeDetails-tab\"");
            assertThat(page).contains("form=\"link-store-to-hq\"", "Link to HQ");

            var storeContext = java.util.regex.Pattern.compile("name=\"adminStoreContext\" value=\"([^\"]+)\"").matcher(page);
            assertThat(storeContext.find()).isTrue();
            var sessionCookie = pageResponse.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream()
                    .filter(cookie -> cookie.startsWith("JSESSIONID=")).findFirst().orElseThrow().split(";", 2)[0];
            var sessionHeaders = new HttpHeaders();
            sessionHeaders.add(HttpHeaders.COOKIE, sessionCookie);
            var linkForm = new LinkedMultiValueMap<String, String>();
            linkForm.add("storeId", store.getId().toString());
            linkForm.add("adminStoreContext", "stale-context");
            var noRedirect = admin.withRedirects(HttpRedirects.DONT_FOLLOW);
            var staleLink = noRedirect.postForEntity("/admin/store/linkToHq.html",
                    new HttpEntity<>(linkForm, sessionHeaders), String.class);
            assertThat(staleLink.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(merchantStores.getByCode(code).getParent()).isNull();

            linkForm.set("adminStoreContext", storeContext.group(1));
            var linked = noRedirect.postForEntity("/admin/store/linkToHq.html",
                    new HttpEntity<>(linkForm, sessionHeaders), String.class);
            assertThat(linked.getStatusCode().is3xxRedirection()).isTrue();
            assertThat(linked.getHeaders().getLocation()).hasPath("/admin/store/editStore.html")
                    .hasQuery("id=" + store.getId());
            MerchantStore linkedStore = merchantStores.getByCode(code);
            assertThat(linkedStore.getParent().getId()).isEqualTo(active.getId());
            assertThat(linkedStore.getInvoiceTemplate()).isEqualTo("custom-template");
            assertThat(linkedStore.getCountry().getId()).isEqualTo(store.getCountry().getId());
            assertThat(merchantStores.findLocalStores(active.getCode(), store.getCountry().getIsoCode()))
                    .extracting(MerchantStore::getCode).contains(code);
            var linkedPage = admin.exchange("/admin/store/editStore.html?id=" + store.getId(), HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(linkedPage.getBody()).contains("Store linked to HQ.", "Linked to " + active.getStorename() + " (DEFAULT)")
                    .doesNotContain("form=\"link-store-to-hq\"");

            MerchantStore duplicate = createLayoutStore(active, "HQ_DUPLICATE", store.getCountry());
            try {
                linkForm.set("storeId", duplicate.getId().toString());
                var rejected = noRedirect.postForEntity("/admin/store/linkToHq.html",
                        new HttpEntity<>(linkForm, sessionHeaders), String.class);
                assertThat(rejected.getStatusCode().is3xxRedirection()).isTrue();
                var conflictPage = admin.exchange("/admin/store/editStore.html?id=" + duplicate.getId(),
                        HttpMethod.GET, new HttpEntity<>(sessionHeaders), String.class);
                assertThat(conflictPage.getBody()).contains("HQ already has a linked store for this country.");
                assertThat(merchantStores.getByCode(duplicate.getCode()).getParent()).isNull();
            } finally {
                merchantStores.delete(duplicate);
            }

            var switchForm = new LinkedMultiValueMap<String, String>();
            switchForm.add("section", "store-home");
            switchForm.add("storeId", store.getId().toString());
            switchForm.add("adminStoreContext", storeContext.group(1));
            var homeRedirect = admin.withRedirects(HttpRedirects.DONT_FOLLOW)
                    .postForEntity("/admin/store/switch.html", new HttpEntity<>(switchForm, sessionHeaders), String.class);
            assertThat(homeRedirect.getStatusCode().is3xxRedirection()).isTrue();
            assertThat(homeRedirect.getHeaders().getLocation()).hasPath("/admin/store/storeLanding.html");
            var homePage = admin.exchange("/admin/store/storeLanding.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(homePage.getBody()).contains("Editing the home page for Store to edit (" + code + ")",
                    "Back to store settings").doesNotContain("id=\"storeLanding-tab\"");
            assertThat(homePage.getBody()).contains("Import HQ layout");
            var layoutPage = admin.exchange("/admin/store/importHqLayout.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(layoutPage.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(layoutPage.getBody()).contains("Import HQ layout", active.getStorename(), "Store to edit", code);
            verifyHeadquartersCopy(admin, sessionHeaders, active, store);

            var taxPage = admin.exchange("/admin/tax/taxconfiguration/edit.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(taxPage.getBody()).contains("name=\"saveAddressMap\"", "data-address-source=\"SELLER\"")
                    .doesNotContain("id=\"admin-active-store\"", "class=\"admin-store-switch\"");
            var storeDirectory = admin.exchange("/admin/store/store.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            var taxStoreContext = java.util.regex.Pattern.compile("name=\"adminStoreContext\" value=\"([^\"]+)\"")
                    .matcher(storeDirectory.getBody());
            assertThat(taxStoreContext.find()).isTrue();
            switchForm.set("section", "tax");
            switchForm.set("storeId", active.getId().toString());
            switchForm.set("adminStoreContext", taxStoreContext.group(1));
            var taxRedirect = noRedirect.postForEntity("/admin/store/switch.html",
                    new HttpEntity<>(switchForm, sessionHeaders), String.class);
            assertThat(taxRedirect.getStatusCode().is3xxRedirection()).isTrue();
            assertThat(taxRedirect.getHeaders().getLocation()).hasPath("/admin/tax/taxconfiguration/edit.html");
            var headquartersTaxPage = admin.exchange("/admin/tax/taxconfiguration/edit.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(headquartersTaxPage.getBody()).doesNotContain("id=\"admin-active-store\"").contains(
                    "name=\"saveAddressMap\"", "data-address-source=\"SELLER\"",
                    "/admin/tax/e-invoicing/edit.html?storeId=" + store.getId());

            var headquartersStorePage = admin.exchange("/admin/store/store.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            var directoryContext = java.util.regex.Pattern.compile("name=\"adminStoreContext\" value=\"([^\"]+)\"")
                    .matcher(headquartersStorePage.getBody());
            assertThat(directoryContext.find()).isTrue();
            assertThat(headquartersStorePage.getBody()).contains("name=\"section\" value=\"store-settings\"",
                    "Active store <strong>" + active.getStorename() + "</strong>");
            switchForm.set("section", "store-settings");
            switchForm.set("storeId", store.getId().toString());
            switchForm.set("adminStoreContext", directoryContext.group(1));
            var directoryRedirect = noRedirect.postForEntity("/admin/store/switch.html",
                    new HttpEntity<>(switchForm, sessionHeaders), String.class);
            assertThat(directoryRedirect.getStatusCode().is3xxRedirection()).isTrue();
            assertThat(directoryRedirect.getHeaders().getLocation()).hasPath("/admin/store/store.html");
            var selectedStorePage = admin.exchange("/admin/store/store.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(selectedStorePage.getBody()).contains("Active store <strong>Store to edit</strong>",
                    "id=\"store-business-address\"", "name=\"_businessAddress\"",
                    "aria-label=\"Edit Store to edit (" + code + ")\" aria-current=\"page\"");
            var selectedTaxPage = admin.exchange("/admin/tax/taxconfiguration/edit.html", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(selectedTaxPage.getBody()).contains("name=\"saveAddressMap\"")
                    .doesNotContain("id=\"admin-active-store\"");

            var preview = http.exchange("/shop/?store=" + code, HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(preview.getBody()).contains("/services/public/" + code + "/products/group/FEATURED_ITEM");
            var mainShop = http.withRedirects(HttpRedirects.DONT_FOLLOW).exchange("/", HttpMethod.GET,
                    new HttpEntity<>(sessionHeaders), String.class);
            assertThat(mainShop.getStatusCode().is3xxRedirection()).isTrue();
            assertThat(mainShop.getHeaders().getLocation()).hasPath("/shop/").hasQuery("store=DEFAULT");

            var form = new LinkedMultiValueMap<String, String>();
            form.add("id", store.getId().toString());
            form.add("code", code);
            form.add("storename", "Renamed store");
            form.add("storephone", store.getStorephone());
            form.add("storeEmailAddress", store.getStoreEmailAddress());
            form.add("storecity", store.getStorecity());
            form.add("storepostalcode", store.getStorepostalcode());
            form.add("storestateprovince", store.getStorestateprovince());
            form.add("weightunitcode", "KG");
            form.add("seizeunitcode", "CM");
            form.add("_businessAddress", "on");
            form.add("businessAddress", "true");
            form.add("country.isoCode", active.getCountry().getIsoCode());
            form.add("currency.id", active.getCurrency().getId().toString());
            form.add("defaultLanguage.id", active.getDefaultLanguage().getId().toString());
            for (var language : active.getLanguages()) {
                form.add("languages", language.getId().toString());
            }
            var saved = admin.postForEntity("/admin/store/save.html", form, String.class);
            assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(saved.getBody()).contains("Renamed store", "alert-success");

            MerchantStore updated = merchantStores.getByCode(code);
            assertThat(updated.getStorename()).isEqualTo("Renamed store");
            assertThat(updated.isBusinessAddress()).isTrue();
            assertThat(updated.isHeadquarters()).isFalse();
            assertThat(admin.getForObject("/admin/tax/taxconfiguration/edit.html", String.class))
                    .contains("Renamed store (" + code + ") · Business");
            assertThat(updated.getParent().getId()).isEqualTo(active.getId());
            assertThat(updated.getInvoiceTemplate()).isEqualTo("custom-template");
            assertThat(updated.getWeightunitcode()).isEqualTo("KG");
            assertThat(updated.getSeizeunitcode()).isEqualTo("CM");
            assertThat(merchantStores.getByCode(MerchantStore.DEFAULT_STORE).getStorename()).isEqualTo(active.getStorename());

            form.remove("weightunitcode");
            form.remove("seizeunitcode");
            form.remove("businessAddress");
            assertThat(admin.postForObject("/admin/store/save.html", form, String.class)).contains("alert-success");
            MerchantStore unchangedUnits = merchantStores.getByCode(code);
            assertThat(unchangedUnits.isBusinessAddress()).isFalse();
            assertThat(unchangedUnits.getWeightunitcode()).isEqualTo("KG");
            assertThat(unchangedUnits.getSeizeunitcode()).isEqualTo("CM");

            var remove = new LinkedMultiValueMap<String, String>();
            remove.add("storeId", active.getId().toString());
            assertThat(admin.postForObject("/admin/store/remove.html", remove, String.class)).contains("\"status\":-1");
            remove.set("storeId", store.getId().toString());
            assertThat(admin.postForObject("/admin/store/remove.html", remove, String.class)).contains("\"status\":9999");
            assertThat(merchantStores.getByCode(code)).isNull();
            assertThat(merchantConfigurations.getMerchantConfiguration("SMTP_ENABLED", store)).isNull();
        } finally {
            MerchantStore remaining = merchantStores.getByCode(code);
            if (remaining != null) {
                merchantStores.delete(remaining);
            }
        }
    }

    private void verifyHeadquartersCopy(TestRestTemplate admin, HttpHeaders sessionHeaders, MerchantStore headquarters,
            MerchantStore destination) throws Exception {
        String sku = "HQ_COPY_" + UUID.randomUUID().toString().replace("-", "");
        var original = new Product();
        original.setMerchantStore(headquarters);
        original.setSku(sku);
        original.setProductShipeable(true);
        var description = new ProductDescription();
        description.setLanguage(headquarters.getDefaultLanguage());
        description.setName("HQ copy integration fixture");
        description.setProduct(original);
        original.getDescriptions().add(description);
        var availability = new ProductAvailability(original, headquarters);
        availability.setProductQuantity(12);
        var price = new ProductPrice();
        price.setDefaultPrice(true);
        price.setProductAvailability(availability);
        price.setProductPriceAmount(new BigDecimal("25.00"));
        availability.getPrices().add(price);
        original.getAvailabilities().add(availability);
        products.save(original);

        String path = "/admin/products/copyFromHq.html";
        try {
            var jdbc = new JdbcTemplate(dataSource);
            assertThat(jdbc.update("update SALESMANAGER.PRODUCT_AVAILABILITY set FREE_SHIPPING = null where PRODUCT_ID = ?",
                    original.getId())).isEqualTo(1);
            var criteria = new ProductCriteria();
            criteria.setProductIds(List.of(original.getId()));
            assertThat(products.listByStore(headquarters, headquarters.getDefaultLanguage(), criteria).getProducts())
                    .singleElement().satisfies(product -> assertThat(product.getAvailabilities()).singleElement()
                            .satisfies(item -> assertThat(item.getProductIsAlwaysFreeShipping()).isFalse()));
            var pixels = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(3, 3, BufferedImage.TYPE_INT_RGB), "png", pixels);
            var image = new ProductImage();
            image.setProductImage("hq-copy.png");
            var file = new ImageContentFile();
            file.setFileName(image.getProductImage());
            file.setFileContentType(FileContentType.PRODUCT);
            file.setFile(new ByteArrayInputStream(pixels.toByteArray()));
            productImages.addProductImage(original, image, file);
            var catalogue = admin.exchange("/admin/products/products.html", HttpMethod.GET, new HttpEntity<>(sessionHeaders), String.class);
            assertThat(catalogue.getBody()).contains("Select the store to manage", "Copy products from HQ", destination.getStorename(),
                    "data-empty-message=\"This store has no products yet. Choose Create product or Copy products from HQ to get started.\"");
            var picker = admin.exchange(path + "?sku=" + sku, HttpMethod.GET, new HttpEntity<>(sessionHeaders), String.class);
            assertThat(picker.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(picker.getBody()).contains("HQ copy integration fixture", sku, destination.getStorename());
            var csrf = java.util.regex.Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(picker.getBody());
            assertThat(csrf.find()).isTrue();

            var form = new LinkedMultiValueMap<String, String>();
            form.add("destinationId", destination.getId().toString());
            form.add("productIds", original.getId().toString());
            assertThat(admin.postForEntity(path, new HttpEntity<>(form, sessionHeaders), String.class).getStatusCode())
                    .isEqualTo(HttpStatus.FORBIDDEN);
            form.add("_csrf", csrf.group(1));
            var noRedirect = admin.withRedirects(HttpRedirects.DONT_FOLLOW);
            assertThat(noRedirect.postForEntity(path, new HttpEntity<>(form, sessionHeaders), String.class)
                    .getHeaders().getLocation()).hasPath("/admin/products/products.html");

            Product copy = products.getByCode(sku, destination);
            assertThat(copy).isNotNull();
            assertThat(copy.isAvailable()).isFalse();
            assertThat(copy.isProductShipeable()).isTrue();
            assertThat(copy.getDescriptions()).anyMatch(item -> "HQ copy integration fixture".equals(item.getName()));
            var copiedImage = productImages.getProductImage(destination.getCode(), sku, image.getProductImage(), ProductImageSize.LARGE);
            assertThat(copiedImage).isNotNull();
            assertThat(copiedImage.getFile().toByteArray()).isNotEmpty();
            assertThat(jdbc.queryForObject("select QUANTITY from SALESMANAGER.PRODUCT_AVAILABILITY where PRODUCT_ID = ?",
                    Integer.class, copy.getId())).isZero();
            assertThat(jdbc.queryForObject("""
                    select PRODUCT_PRICE_AMOUNT from SALESMANAGER.PRODUCT_PRICE
                    join SALESMANAGER.PRODUCT_AVAILABILITY using (PRODUCT_AVAIL_ID) where PRODUCT_ID = ?
                    """, BigDecimal.class, copy.getId())).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(noRedirect.postForEntity(path, new HttpEntity<>(form, sessionHeaders), String.class).getStatusCode())
                    .isEqualTo(HttpStatus.FOUND);
            assertThat(products.getByCode(sku, destination).getId()).isEqualTo(copy.getId());
            assertThat(products.getByCode(sku, headquarters).isAvailable()).isTrue();
        } finally {
            Product copy = products.getByCode(sku, destination);
            if (copy != null) {
                products.delete(copy);
            }
            products.delete(original);
        }
    }

    @Test
    @Transactional
    void importsHqLayoutAndMediaWithoutReplacingLocalStoreSettings() throws Exception {
        MerchantStore baseline = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore source = createLayoutStore(baseline, "LAYOUT_HQ", baseline.getCountry());
        MerchantStore local = createLayoutStore(baseline, "LAYOUT_LOCAL", countries.getByCode("DE"));
        source.setStoreTemplate("december");
        source.setStoreLogo("layout-logo.png");
        local.setStoreTemplate("generic");
        local.setVatNumber("DE123456789");
        local.setDomainName("local.example.test");
        merchantStores.saveOrUpdate(source);
        merchantStores.saveOrUpdate(local);

        var pixels = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", pixels);
        byte[] imageBytes = pixels.toByteArray();
        addLayoutAsset(source, FileContentType.LOGO, source.getStoreLogo(), imageBytes);
        addLayoutAsset(source, FileContentType.IMAGE, "layout-banner.png", imageBytes);
        try {
            storeLayoutContent(source, "bannerImage", "<img src=\"/static/files/" + source.getCode() + "/IMAGE/layout-banner.png\">");
            storeLayoutContent(local, "bannerImage", "Original local banner");
            storeLayoutContent(local, "localNotes", "Local content to keep");

            var parent = createLayoutCategory(source, null, "Accessories");
            var category = createLayoutCategory(source, parent, "Bags");
            parent.setParent(parent);
            var product = new Product();
            product.setMerchantStore(source);
            product.setSku("LAYOUT_BAG");
            product.getCategories().add(category);
            var description = new ProductDescription();
            description.setName("HQ layout bag");
            description.setLanguage(source.getDefaultLanguage());
            description.setProduct(product);
            product.getDescriptions().add(description);
            product.getAvailabilities().add(new ProductAvailability(product, source));
            products.save(product);
            var feature = new ProductRelationship();
            feature.setStore(source);
            feature.setCode("FEATURED_ITEM");
            feature.setRelatedProduct(product);
            feature.setFeaturedOrder(0);
            entities.persist(feature);
            entities.flush();
            entities.createQuery("update CategoryDescription d set d.name = '' where d.category.id = :category")
                    .setParameter("category", category.getId()).executeUpdate();
            entities.clear();

            var result = layoutImporter.copy(source, local.getId(), "");
            assertThat(result.content()).isEqualTo(1);
            assertThat(result.categories()).isEqualTo(2);
            assertThat(result.drafts()).isEqualTo(1);
            assertThat(result.unavailableAssets()).isZero();

            MerchantStore updated = merchantStores.findByIdWithDetails(local.getId());
            assertThat(updated.getStoreTemplate()).isEqualTo("december");
            assertThat(updated.getVatNumber()).isEqualTo("DE123456789");
            assertThat(updated.getCountry().getIsoCode()).isEqualTo("DE");
            assertThat(updated.getDomainName()).isEqualTo("local.example.test");
            assertThat(cms.getContentFile(local.getCode(), FileContentType.LOGO, updated.getStoreLogo())
                    .getFile().toByteArray()).isEqualTo(imageBytes);

            String banner = cms.getByCode("bannerImage", local).getDescription().getDescription();
            assertThat(banner).contains("/static/files/" + local.getCode() + "/IMAGE/hq-").doesNotContain(source.getCode());
            String filename = banner.substring(banner.lastIndexOf('/') + 1, banner.indexOf("\">"));
            assertThat(cms.getContentFile(local.getCode(), FileContentType.IMAGE, filename).getFile().toByteArray()).isEqualTo(imageBytes);
            assertThat(cms.getByCode("localNotes", local).getDescription().getDescription()).isEqualTo("Local content to keep");

            Product draft = products.getByCode(product.getSku(), local);
            assertThat(draft.isAvailable()).isFalse();
            assertThat(draft.getCategories()).singleElement().satisfies(imported -> {
                assertThat(imported.getCode()).isEqualTo("Bags");
                assertThat(imported.getDescriptions()).allSatisfy(descriptionRow -> assertThat(descriptionRow.getName()).isEqualTo("Bags"));
                assertThat(imported.getParent().getCode()).isEqualTo("Accessories");
                assertThat(imported.getParent().getParent()).isNull();
                assertThat(imported.getParent().getDepth()).isZero();
                assertThat(imported.getMerchantStore().getId()).isEqualTo(local.getId());
            });
            assertThat(layoutImporter.copy(source, local.getId(), "").drafts()).isZero();
            var featured = entities.createQuery("""
                    select r from ProductRelationship r where r.store.id = :store and r.code = 'FEATURED_ITEM'
                    """, ProductRelationship.class).setParameter("store", local.getId()).getResultList();
            assertThat(featured).singleElement().satisfies(relationship -> {
                assertThat(relationship.getRelatedProduct().getId()).isEqualTo(draft.getId());
                assertThat(relationship.getFeaturedOrder()).isZero();
            });
            assertThat(products.getByCode(product.getSku(), source).isAvailable()).isTrue();
        } finally {
            cms.removeFile(source.getCode(), FileContentType.LOGO, source.getStoreLogo());
            cms.removeFile(source.getCode(), FileContentType.IMAGE, "layout-banner.png");
        }
    }

    @Autowired
    private com.salesmanager.core.business.services.order.InvoiceClassificationCatalog invoiceCatalog;

    @Test
    void headquartersApprovesInvoiceMappingsBeforeTheyAffectCheckout() throws Exception {
        var store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        String sku = "COLA_" + UUID.randomUUID().toString().replace("-", "");
        var product = new Product();
        product.setMerchantStore(store);
        product.setSku(sku);
        product.setProductShipeable(true);
        var desc = new ProductDescription();
        desc.setLanguage(store.getDefaultLanguage());
        desc.setProduct(product);
        desc.setName("Retail Coca-Cola 16oz");
        product.getDescriptions().add(desc);
        products.save(product);
        String url = "/admin/products/invoice-classifications/";
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Requested-With", "XMLHttpRequest");
        var settings = new com.salesmanager.core.model.tax.TaxConfiguration();
        settings.setPeppolCheckoutSandbox(true);
        settings.setEinvoicingSandboxInputs(Map.of("country", "MY"));
        var seller = new MerchantStore(777, "MY_TEST", "Malaysian physical origin");
        seller.setCountry(countries.getByCode("MY"));
        var business = com.salesmanager.core.model.common.InvoiceBuyerType.BUSINESS;
        try {
            assertThat(admin.getForObject(url + "edit.html", String.class))
                    .contains("Product invoice classifications", "ic-save", "<dialog id=\"ic-approval\"",
                            "aria-labelledby=\"ic-title\"", "aria-describedby=\"ic-summary ic-message\"",
                            "id=\"ic-cancel\"", "id=\"ic-confirm\"");
            assertThat(admin.getForObject(url + "data.html", String.class)).contains(sku, "50202306", "220210");
            assertThat(admin.getForObject(url + "suggest.html?sku=" + sku, String.class)).contains("022", "47.25.20");
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> invoiceCatalog.resolve(store, seller, "MY", business, settings, List.of(sku), null, null));
            String edit = "[{\"sku\":\"" + sku + "\",\"rule\":\"MY\",\"code\":\"022\",\"unit\":\"C62\"}]";
            assertThat(admin.postForEntity(url + "save.html", new HttpEntity<>(edit.replace("022", "999"), headers),
                    String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(admin.postForEntity(url + "save.html", new HttpEntity<>(edit, headers), String.class)
                    .getStatusCode()).isEqualTo(HttpStatus.OK);
            var result = invoiceCatalog.resolve(store, seller, "MY", business, settings, List.of("CB100", sku), null, null);
            assertThat(result.line(sku).code()).isEqualTo("022");
            assertThat(result.line("CB100").code()).isEqualTo("022");
            assertThat(admin.postForEntity(url + "save.html", new HttpEntity<>(edit, headers), String.class)
                    .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(invoiceCatalog.resolve(store, seller, "HR", business, settings, List.of(sku), null, null)).isNull();
        } finally {
            var rows = invoiceCatalog.entries().stream().filter(r -> sku.equals(r.getSku()))
                    .map(r -> new com.salesmanager.core.business.services.order.InvoiceClassificationCatalog.Edit(sku,
                            com.salesmanager.core.business.services.order.InvoiceClassificationRule.MY, "", "", r.getRevision())).toList();
            invoiceCatalog.save(rows);
            products.delete(product);
        }
    }

    @Test
    void estoniaVrblDownloadContainsAnnotatedCheckoutXmlAndCurrentSellerInputs() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        var baseline = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        var store = createLayoutStore(baseline, "ESTONIA_VRBL_GUIDE", countries.getByCode("EE"));
        try {
            var page = admin.getForObject("/admin/tax/e-invoicing/edit.html?storeId=" + store.getId() + "&countryTab=EE",
                    String.class);
            assertThat(page).contains("Generate local VRBL drafts", "Download VRBL field guide and example",
                    "/admin/tax/e-invoicing/estonia/vrbl-guide.zip");
            var fields = new LinkedMultiValueMap<String, String>();
            fields.add("storeId", store.getId().toString());
            fields.add("peppolCheckoutPreview", "true");
            fields.add("peppolCheckoutSandbox", "true");
            fields.add("peppolCheckoutSender", "example-sender");
            fields.add("peppolCheckoutSellerScheme", "0191");
            fields.add("peppolCheckoutSellerEndpoint", "00000123");
            fields.add("peppolCheckoutPayeeIban", "EE00 0000 0000 0000 0000");
            fields.add("taxEinvClientSecret", "excluded-fixture-secret");
            var response = admin.postForEntity("/admin/tax/e-invoicing/estonia/vrbl-guide.zip", fields, byte[].class);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("estonia-vrbl-guide.zip");
            assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
            var entries = new LinkedHashMap<String, String>();
            try (var zip = new ZipInputStream(new ByteArrayInputStream(response.getBody()))) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            assertThat(entries).containsOnlyKeys("estonia-vrbl-field-guide.html", "estonia-example.vrbl.xml");
            String itemDescription = "Synthetic test item";
            assertThat(entries.get("estonia-vrbl-field-guide.html")).contains("Vertex sender ID", "example-sender",
                    "EndpointID/@schemeID", "Fields in the example XML", "ecosio Connect documentation", itemDescription)
                    .doesNotContain("excluded-fixture-secret");
            assertThat(entries.get("estonia-example.vrbl.xml")).contains("example-sender", "00000123",
                    "EE000000000000000000", "Example public authority", "EXAMPLE-ITEM", itemDescription, "120.00",
                    "GENERIC_PEPPOL_UBL_EE_1p0p0")
                    .doesNotContain("excluded-fixture-secret");
            var config = merchantConfigurations.getMerchantConfiguration("TAX_CONFIG", store);
            assertThat(config).isNull();
            fields.set("storeId", baseline.getId().toString());
            assertThat(admin.postForEntity("/admin/tax/e-invoicing/estonia/vrbl-guide.zip", fields, byte[].class)
                    .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        } finally {
            merchantStores.delete(store);
        }
    }

    private MerchantStore createLayoutStore(MerchantStore baseline, String prefix, Country country) throws Exception {
        var store = new MerchantStore();
        store.setCode(prefix + "_" + UUID.randomUUID().toString().substring(0, 8));
        store.setStorename(prefix);
        store.setStorephone("555-0100");
        store.setStoreEmailAddress("fixture@example.test");
        store.setStorecity("Fixture city");
        store.setStorepostalcode("12345");
        store.setCountry(country);
        store.setCurrency(baseline.getCurrency());
        store.setDefaultLanguage(baseline.getDefaultLanguage());
        store.setLanguages(new java.util.ArrayList<>(baseline.getLanguages()));
        merchantStores.saveOrUpdate(store);
        return store;
    }

    private void addLayoutAsset(MerchantStore store, FileContentType type, String name, byte[] image) throws Exception {
        var file = new InputContentFile();
        file.setFileName(name);
        file.setMimeType("image/png");
        file.setFileContentType(type);
        file.setFile(new ByteArrayInputStream(image));
        cms.addContentFile(store.getCode(), file);
    }

    private void storeLayoutContent(MerchantStore store, String code, String text) throws Exception {
        var section = new Content();
        section.setMerchantStore(store);
        section.setCode(code);
        section.setContentType(ContentType.SECTION);
        section.setVisible(true);
        var description = new ContentDescription();
        description.setLanguage(store.getDefaultLanguage());
        description.setName(code);
        description.setDescription(text);
        description.setContent(section);
        section.getDescriptions().add(description);
        cms.saveOrUpdate(section);
    }

    private Category createLayoutCategory(MerchantStore store, Category parent, String name) throws Exception {
        var category = new Category();
        category.setCode(name);
        category.setVisible(true);
        category.setCategoryStatus(true);
        category.setMerchantStore(store);
        var description = new CategoryDescription();
        description.setLanguage(store.getDefaultLanguage());
        description.setName(name);
        description.setCategory(category);
        category.getDescriptions().add(description);
        categoryService.addChild(parent, category);
        return category;
    }

    @Test
    void storefrontEditorPublishesCategoriesProductsAndHomepageOrderTogether() throws Exception {
        String base = "/admin/catalogue/featured/";
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        assertThat(admin.getForObject(base + "list.html", String.class)).contains("Storefront Editor", "Revert changes");
        var original = admin.getForObject(base + "layout.html", StorefrontEditorService.Layout.class);
        List<String> originalOrder = original.featured().stream().map(StorefrontEditorService.Card::id).toList();
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String parentName = "Editor accessories " + suffix;
        String childName = "Editor bags " + suffix;
        var order = new java.util.ArrayList<>(List.of("product-2", "product-1"));
        order.addAll(originalOrder);
        var publish = new StorefrontEditorService.Publish(originalOrder, order,
                List.of(new StorefrontEditorService.CategoryDraft("category-1", parentName, null),
                        new StorefrontEditorService.CategoryDraft("category-2", childName, "category-1")),
                List.of(new StorefrontEditorService.ProductDraft("product-1", "Editor bag", "BAG_" + suffix,
                                new java.math.BigDecimal("24.00"), 10, true),
                        new StorefrontEditorService.ProductDraft("product-2", "Editor tote", "TOTE_" + suffix,
                                new java.math.BigDecimal("19.00"), 5, true)),
                List.of(new StorefrontEditorService.Placement("category-2", "product-1", false, true)), List.of());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Requested-With", "XMLHttpRequest");
        var response = admin.postForEntity(base + "publish.html", new HttpEntity<>(publish, headers), String.class);
        assertThat(response.getStatusCode()).withFailMessage(response.getBody()).isEqualTo(HttpStatus.OK);
        var published = new ObjectMapper().readValue(response.getBody(), StorefrontEditorService.Layout.class);
        String toteId = published.featured().get(0).id();
        String bagId = published.featured().get(1).id();
        String parentId = published.categories().stream().filter(category -> category.name().equals(parentName))
                .findFirst().orElseThrow().id();
        var child = published.categories().stream().filter(category -> category.name().equals(childName))
                .findFirst().orElseThrow();
        try {
            assertThat(child.parentId()).isEqualTo(parentId);
            assertThat(child.productCount()).isEqualTo(1);
            var catalog = admin.getForObject(base + "products.html?query={sku}", StorefrontEditorService.ProductPage.class,
                    "BAG_" + suffix);
            assertThat(catalog.products()).extracting(StorefrontEditorService.Card::id).containsExactly(bagId);
            var members = admin.getForObject(base + "products.html?categoryId={id}", StorefrontEditorService.ProductPage.class,
                    child.id());
            assertThat(members.products()).extracting(StorefrontEditorService.Card::id).containsExactly(bagId);

            for (String path : List.of("/admin/products/editProduct.html", "/admin/products/attributes/list.html",
                    "/admin/products/prices.html", "/admin/products/reviews.html", "/admin/products/images/list.html",
                    "/admin/products/images/url/list.html", "/admin/products/product/keywords.html",
                    "/admin/products/digitalProduct.html", "/admin/products/displayProductToCategories.html",
                    "/admin/catalogue/related/list.html")) {
                var page = admin.getForEntity(path + "?id={id}", String.class, bagId);
                assertThat(page.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
                assertThat(page.getBody()).as(path).contains("aria-label=\"Product management\"");
            }
            assertThat(admin.getForObject("/admin/products/attribute/createAttribute.html?productId={id}", String.class, bagId))
                    .contains("Attribute and value", "Storefront behavior", "Price and weight");

            String storefront = http.getForObject("/services/public/DEFAULT/products/group/FEATURED_ITEM", String.class);
            JsonNode items = new ObjectMapper().readTree(storefront).path("products");
            assertThat(items.get(0).path("id").asText()).isEqualTo(toteId);
            assertThat(items.get(1).path("id").asText()).isEqualTo(bagId);

            var blockedRemoval = new StorefrontEditorService.Publish(null, null, List.of(), List.of(), List.of(),
                    List.of(child.id()));
            assertThat(admin.postForEntity(base + "publish.html", new HttpEntity<>(blockedRemoval, headers), String.class)
                    .getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        } finally {
            var restore = new StorefrontEditorService.Publish(published.featured().stream()
                    .map(StorefrontEditorService.Card::id).toList(), originalOrder, List.of(), List.of(),
                    List.of(new StorefrontEditorService.Placement(child.id(), bagId, true, false)), List.of(child.id(), parentId));
            var restored = admin.postForEntity(base + "publish.html", new HttpEntity<>(restore, headers), String.class);
            assertThat(restored.getStatusCode()).withFailMessage(restored.getBody()).isEqualTo(HttpStatus.OK);
            for (String id : List.of(bagId, toteId)) {
                admin.postForEntity("/admin/products/remove.html?productId={id}", null, String.class, id);
            }
        }
    }

    @Autowired
    private DataSource dataSource;

    @Test
    void adminSavesAndEditsRichBannerContentAndShowsDuplicateCodeErrorsInTheEditor() {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        var jdbc = new JdbcTemplate(dataSource);
        String code = "bannerImage-" + UUID.randomUUID();
        String html = "<p>" + "Banner description. ".repeat(300) + "</p>"
                + "<img src=\"/static/DEFAULT/banner.png\" alt=\"Banner\" data-example=\"remove-me\">";
        var form = new LinkedMultiValueMap<String, String>();
        form.add("code", code);
        form.add("contentPosition", "LEFT");
        form.add("visible", "true");
        form.add("descriptions[0].language.code", "en");
        form.add("descriptions[0].name", "Store banner");
        form.add("descriptions[0].description", html);
        String save = "/admin/content/boxes/save.html";
        try {
            var created = admin.postForEntity(save, form, String.class);
            assertThat(created.getStatusCode()).withFailMessage(created.getBody()).isEqualTo(HttpStatus.OK);
            Long id = jdbc.queryForObject("select CONTENT_ID from SALESMANAGER.CONTENT where CODE = ?", Long.class, code);
            Long descriptionId = jdbc.queryForObject(
                    "select DESCRIPTION_ID from SALESMANAGER.CONTENT_DESCRIPTION where CONTENT_ID = ?", Long.class, id);
            String selectDescription =
                    "select DESCRIPTION from SALESMANAGER.CONTENT_DESCRIPTION where CONTENT_ID = ?";
            assertThat(jdbc.queryForObject(selectDescription, String.class, id))
                    .contains("/static/DEFAULT/banner.png", "Banner description.").doesNotContain("data-example");

            form.set("id", id.toString());
            form.set("descriptions[0].id", descriptionId.toString());
            form.set("descriptions[0].description", "<img src=\"/static/DEFAULT/banner-updated.png\" alt=\"Updated banner\">");
            var updated = admin.postForEntity(save, form, String.class);
            assertThat(updated.getStatusCode()).withFailMessage(updated.getBody()).isEqualTo(HttpStatus.OK);
            assertThat(jdbc.queryForObject(selectDescription, String.class, id)).contains("/static/DEFAULT/banner-updated.png");

            form.set("descriptions[0].description", "<p>" + "x".repeat(262_144) + "</p>");
            var oversized = admin.postForEntity(save, form, String.class);
            assertThat(oversized.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(oversized.getBody()).contains("upload the file to the image library");
            assertThat(jdbc.queryForObject(selectDescription, String.class, id)).contains("/static/DEFAULT/banner-updated.png");

            form.remove("id");
            form.remove("descriptions[0].id");
            form.set("descriptions[0].description", html);
            var duplicate = admin.postForEntity(save, form, String.class);
            assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(duplicate.getBody()).contains("code.errors", code);
        } finally {
            jdbc.update("delete from SALESMANAGER.CONTENT_DESCRIPTION where CONTENT_ID in "
                    + "(select CONTENT_ID from SALESMANAGER.CONTENT where CODE = ?)", code);
            jdbc.update("delete from SALESMANAGER.CONTENT where CODE = ?", code);
        }
    }

    @Test
    void adminSavesChildUnderLegacyCategoriesWithMissingHierarchyMetadata() {
        var jdbc = new JdbcTemplate(dataSource);
        String prefix = "hierarchy-" + UUID.randomUUID();
        String rootCode = prefix + "-root";
        String parentCode = prefix + "-parent";
        String childCode = prefix + "-child";
        String leafCode = prefix + "-leaf";
        try {
            saveAdminCategory(rootCode, -1L, null, null);
            Long rootId = jdbc.queryForObject("select CATEGORY_ID from SALESMANAGER.CATEGORY where CODE = ?",
                    Long.class, rootCode);
            saveAdminCategory(parentCode, rootId, null, null);
            Long parentId = jdbc.queryForObject("select CATEGORY_ID from SALESMANAGER.CATEGORY where CODE = ?",
                    Long.class, parentCode);
            saveAdminCategory(childCode, rootId, null, null);
            Long childId = jdbc.queryForObject("select CATEGORY_ID from SALESMANAGER.CATEGORY where CODE = ?",
                    Long.class, childCode);
            Long descriptionId = jdbc.queryForObject(
                    "select DESCRIPTION_ID from SALESMANAGER.CATEGORY_DESCRIPTION where CATEGORY_ID = ?",
                    Long.class, childId);
            saveAdminCategory(leafCode, childId, null, null);
            jdbc.update("update SALESMANAGER.CATEGORY set DEPTH = null, LINEAGE = null where CATEGORY_ID in (?, ?)",
                    rootId, parentId);

            saveAdminCategory(childCode, parentId, childId, descriptionId);

            var child = jdbc.queryForMap(
                    "select PARENT_ID, DEPTH, LINEAGE from SALESMANAGER.CATEGORY where CATEGORY_ID = ?", childId);
            String childLineage = "/" + rootId + "/" + parentId + "/" + childId + "/";
            assertThat(child.get("PARENT_ID")).isEqualTo(parentId);
            assertThat(child.get("DEPTH")).isEqualTo(2);
            assertThat(child.get("LINEAGE")).isEqualTo(childLineage);
            var leaf = jdbc.queryForMap(
                    "select CATEGORY_ID, DEPTH, LINEAGE from SALESMANAGER.CATEGORY where CODE = ?", leafCode);
            assertThat(leaf.get("DEPTH")).isEqualTo(3);
            assertThat(leaf.get("LINEAGE")).isEqualTo(childLineage + leaf.get("CATEGORY_ID") + "/");
            assertThat(jdbc.queryForObject("select DEPTH from SALESMANAGER.CATEGORY where CATEGORY_ID = ?",
                    Integer.class, parentId)).isEqualTo(1);
            assertThat(jdbc.queryForObject("select DEPTH from SALESMANAGER.CATEGORY where CATEGORY_ID = ?",
                    Integer.class, rootId)).isZero();
        } finally {
            for (String code : List.of(leafCode, childCode, parentCode, rootCode)) {
                jdbc.update("delete from SALESMANAGER.CATEGORY_DESCRIPTION where CATEGORY_ID in "
                        + "(select CATEGORY_ID from SALESMANAGER.CATEGORY where CODE = ?)", code);
                jdbc.update("delete from SALESMANAGER.CATEGORY where CODE = ?", code);
            }
        }
    }

    private void saveAdminCategory(String code, Long parentId, Long categoryId, Long descriptionId) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("category.code", code);
        form.add("category.parent.id", parentId.toString());
        form.add("category.visible", "true");
        form.add("descriptions[0].language.code", "en");
        form.add("descriptions[0].name", code);
        form.add("descriptions[0].seUrl", code);
        if (categoryId != null) {
            form.add("category.id", categoryId.toString());
            form.add("descriptions[0].id", descriptionId.toString());
        }
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        ResponseEntity<String> response = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD)
                .postForEntity("/admin/categories/save.html", new HttpEntity<>(form, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void productEditorAcceptsAnUploadAboveTheOldTransportLimit() throws Exception {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", png);
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("image", upload(Arrays.copyOf(png.toByteArray(), 5 * MIB), "image.png"));
        form.add("product.sku", "upload-test-" + UUID.randomUUID());
        form.add("product.manufacturer.id", "");
        form.add("product.type.id", "");
        form.add("product.taxClass.id", "");
        form.add("availability.productQuantity", "1");
        form.add("price.id", "");
        form.add("productImage.productImage", "");
        form.add("productPrice", "invalid price");
        for (int field = 0; field < 60; field++) {
            form.add("extraField" + field, "test");
        }

        ResponseEntity<String> response = postAdminMultipart("/admin/products/save.html", form);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("invalid price", "productPriceAmount", "admin-uploads.js");
    }

    @Test
    void administrationUploadFormsReturnAnHtmlErrorWhenTheFileIsTooLarge() {
        ResponseEntity<String> manufacturer = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD)
                .getForEntity("/admin/catalogue/manufacturer/create.html", String.class);
        assertThat(manufacturer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(manufacturer.getBody()).contains("enctype=\"multipart/form-data\"", "data-image-upload=\"true\"");

        byte[] oversized = new byte[11 * MIB];
        for (String path : List.of("/admin/products/save.html", "/admin/products/images/save.html",
                "/admin/products/product/saveDigitalProduct.html", "/admin/catalogue/manufacturer/save.html",
                "/admin/options/saveOptionValue.html", "/admin/store/saveBranding.html",
                "/admin/content/saveContentImages.html", "/admin/content/static/saveFiles.html")) {
            var form = new LinkedMultiValueMap<String, Object>();
            form.add("file", upload(oversized, "too-large.bin"));
            ResponseEntity<String> response = postAdminMultipart(path, form);

            assertThat(response.getStatusCode().value()).as(path).isEqualTo(413);
            assertThat(response.getHeaders().getContentType()).as(path).isNotNull();
            assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.TEXT_HTML)).as(path).isTrue();
            assertThat(response.getBody()).as(path).contains("Upload too large", "10 MiB", "32 MiB", "Back to the form");
        }
    }

    @Test
    void uploadApiReturnsJsonWhenTheCombinedRequestExceedsTheLimit() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(login("/api/v1/private/login", ADMIN_USER, ADMIN_PASSWORD));
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        var form = new LinkedMultiValueMap<String, Object>();
        byte[] file = new byte[9 * MIB];
        for (int index = 0; index < 4; index++) {
            form.add("file[]", upload(file, "upload-" + index + ".bin"));
        }

        ResponseEntity<String> response = http.postForEntity("/api/v1/private/files",
                new HttpEntity<>(form, headers), String.class);
        assertThat(response.getStatusCode().value()).isEqualTo(413);
        assertThat(response.getHeaders().getContentType()).isNotNull();
        assertThat(response.getHeaders().getContentType().isCompatibleWith(MediaType.APPLICATION_JSON)).isTrue();
        assertThat(response.getBody()).contains("Maximum upload size exceeded");
    }

    private ResponseEntity<String> postAdminMultipart(String path, LinkedMultiValueMap<String, Object> form) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setAccept(List.of(MediaType.TEXT_HTML));
        return http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).postForEntity(path,
                new HttpEntity<>(form, headers), String.class);
    }

    private static ByteArrayResource upload(byte[] data, String name) {
        return new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return name;
            }
        };
    }

    @Test
    void openApiEndpointReturnsAJsonDocument() throws Exception {
        ResponseEntity<String> response = http.getForEntity("/v3/api-docs", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode document = new ObjectMapper().readTree(response.getBody());
        assertThat(document.path("openapi").asText()).startsWith("3.");
        assertThat(document.path("paths").isEmpty()).isFalse();
    }

    @Test
    void swaggerUiServesItsJavaScriptBundle() {
        ResponseEntity<String> page = http.getForEntity("/swagger-ui/index.html", String.class);
        assertThat(page.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(page.getBody()).contains("swagger-ui-bundle.js");

        ResponseEntity<String> bundle = http.getForEntity("/swagger-ui/swagger-ui-bundle.js", String.class);
        assertThat(bundle.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(bundle.getBody()).contains("SwaggerUIBundle");
    }

    @Test
    void storefrontListsAndRendersConfiguredCategories() throws Exception {
        String prefix = "menu-" + UUID.randomUUID();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(login("/api/v1/private/login", ADMIN_USER, ADMIN_PASSWORD));
        for (int position = 1; position <= 2; position++) {
            String code = prefix + "-" + position;
            Map<String, Object> category = Map.of("code", code, "visible", true, "sortOrder", position,
                    "descriptions", List.of(Map.of("language", "en", "name", code, "friendlyUrl", code)));
            ResponseEntity<String> created = http.postForEntity("/api/v1/private/category",
                    new HttpEntity<>(category, headers), String.class);
            assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        ResponseEntity<String> response = http.getForEntity(
                "/api/v1/category?name={name}&count=1&page=1", String.class, prefix);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode result = new ObjectMapper().readTree(response.getBody());
        assertThat(result.path("recordsTotal").asInt()).isEqualTo(2);
        assertThat(result.path("categories").size()).isEqualTo(1);
        assertThat(result.path("categories").path(0).path("code").asText()).isEqualTo(prefix + "-2");
        assertThat(http.getForEntity("/shop/", String.class).getBody())
                .contains("/shop/category/" + prefix + "-1.html", "/shop/category/" + prefix + "-2.html");
        assertThat(http.getForEntity("/shop/category/" + prefix + "-1.html", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void registrationLinksToTheSignInPageAndUnknownCatalogPagesReturnNotFound() {
        ResponseEntity<String> registration = http.getForEntity("/shop/customer/registration.html", String.class);
        assertThat(registration.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(registration.getBody())
                .contains("class=\"btn customer-signin-register\" href=\"/shop/customer/customLogon.html\"");
        for (String path : List.of("/shop/category/missing-category.html", "/shop/product/missing-product.html",
                "/api/v1/products/slug/missing-product")) {
            assertThat(http.getForEntity(path, String.class).getStatusCode()).as(path)
                    .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }

    @Test
    void firstVisitCanLoadStylesAndDropdownScripts() {
        ResponseEntity<String> storefront = new TestRestTemplate().getForEntity(http.getRootUri() + "/shop", String.class);
        assertThat(storefront.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(storefront.getBody())
                .contains("/resources/css/bootstrap-5.3.9.min.css", "/resources/js/bootstrap/bootstrap-5.3.9.bundle.min.js")
                .doesNotContain(";jsessionid=");
        assertThat(http.getForEntity("/resources/js/bootstrap/bootstrap-5.3.9.bundle.min.js", String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void storefrontBrandingSavesThemeFromStoreHomePage() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).withRedirects(HttpRedirects.DONT_FOLLOW);
        MerchantStore original = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        String originalTheme = original.getStoreTemplate();
        String theme = "december".equals(originalTheme) ? "generic" : "december";
        String logoName = "branding-test-" + UUID.randomUUID() + ".png";
        try {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("storeTemplate", theme);
            assertBrandingRedirect(admin.postForEntity("/admin/store/saveTemplate.html", form, String.class));
            assertThat(merchantStores.getByCode(MerchantStore.DEFAULT_STORE).getStoreTemplate()).isEqualTo(theme);

            form.set("storeTemplate", "unknown-theme");
            assertBrandingRedirect(admin.postForEntity("/admin/store/saveTemplate.html", form, String.class));
            assertThat(merchantStores.getByCode(MerchantStore.DEFAULT_STORE).getStoreTemplate()).isEqualTo(theme);
            assertBrandingRedirect(admin.getForEntity("/admin/store/storeBranding.html", String.class));

            var png = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png", png);
            var logo = new LinkedMultiValueMap<String, Object>();
            logo.add("file", upload(png.toByteArray(), logoName));
            assertBrandingRedirect(admin.postForEntity("/admin/store/saveBranding.html", logo, String.class));
            assertThat(merchantStores.getByCode(MerchantStore.DEFAULT_STORE).getStoreLogo()).isEqualTo(logoName);
            assertThat(admin.getForObject("/admin/store/storeLanding.html", String.class)).contains(logoName);
            assertThat(admin.postForObject("/admin/store/removeImage.html", null, String.class)).contains("\"status\":0");
            assertThat(merchantStores.getByCode(MerchantStore.DEFAULT_STORE).getStoreLogo()).isNull();
        } finally {
            MerchantStore store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
            if (logoName.equals(store.getStoreLogo())) {
                admin.postForEntity("/admin/store/removeImage.html", null, String.class);
                store = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
            }
            store.setStoreLogo(original.getStoreLogo());
            store.setStoreTemplate(originalTheme);
            merchantStores.saveOrUpdate(store);
        }
    }

    private static void assertBrandingRedirect(ResponseEntity<String> response) {
        assertThat(response.getStatusCode().is3xxRedirection()).isTrue();
        URI location = response.getHeaders().getLocation();
        assertThat(location).isNotNull();
        assertThat(location.getPath()).isEqualTo("/admin/store/storeLanding.html");
        assertThat(location.getFragment()).isEqualTo("store-branding");
    }

    @Test
    void taxAndEinvoicingHaveSeparateSettingsPages() {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        assertThat(admin.getForObject("/admin/tax/taxconfiguration/edit.html", String.class))
                .contains("href=\"/admin/tax/e-invoicing/edit.html\"", "id=\"taxAuthURL\"")
                .doesNotContain("id=\"taxEinvClientId\"", "id=\"einvoicing-sandbox\"");
        assertThat(admin.getForObject("/admin/tax/e-invoicing/edit.html", String.class))
                .contains("id=\"einvoicing-connection\"", "id=\"taxEinvClientId\"",
                        "action=\"/admin/tax/e-invoicing/save.html\"", "e-invoicing-globe.jpg",
                        "role=\"tablist\"", "aria-controls=\"einvoicing-germany\"", "aria-controls=\"einvoicing-france\"",
                        "einvoicing-flag-de", "einvoicing-flag-fr")
                .doesNotContain("id=\"taxCalcClientId\"");
        assertThat(http.getForEntity("/resources/img/e-invoicing-globe.jpg", byte[].class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    @Test
    void einvoicingSettingsCanUpdateALegacyConfigurationWithoutAuditMetadata() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).withRedirects(HttpRedirects.DONT_FOLLOW);
        MerchantStore active = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        MerchantStore store = new MerchantStore();
        store.setCode("EINV_" + UUID.randomUUID().toString().substring(0, 8));
        store.setStorename("German e-invoicing fixture");
        store.setStorephone("555-0100");
        store.setStoreEmailAddress("fixture@example.test");
        store.setStorecity("Berlin");
        store.setStorepostalcode("10115");
        store.setCountry(countries.getByCode("DE"));
        store.setCurrency(active.getCurrency());
        store.setDefaultLanguage(active.getDefaultLanguage());
        store.setLanguages(new java.util.ArrayList<>(active.getLanguages()));
        store.setParent(active);
        merchantStores.saveOrUpdate(store);

        try {
            var form = new LinkedMultiValueMap<String, String>();
            form.add("storeId", store.getId().toString());
            form.add("countryTab", "DE");
            assertThat(admin.postForEntity("/admin/tax/e-invoicing/save.html", form, String.class).getStatusCode())
                    .isEqualTo(HttpStatus.FOUND);

            var jdbc = new JdbcTemplate(dataSource);
            assertThat(jdbc.update("""
                    UPDATE SALESMANAGER.MERCHANT_CONFIGURATION
                    SET DATE_CREATED = NULL, DATE_MODIFIED = NULL, UPDT_ID = NULL
                    WHERE MERCHANT_ID = ? AND CONFIG_KEY = 'TAX_CONFIG'
                    """, store.getId())).isEqualTo(1);

            form.add("taxEinvClientId", "einvoicing-save-fixture");
            form.add("taxEinvURL", "https://einvoicing.example.test/documents");
            form.add("germanySandboxB2b.peppolScheme", "0088");
            form.add("einvoicing-sandbox-route", "GERMANY_B2G");
            form.add("einvoicing-sandbox-seller-vat", "DE123456789");
            form.add("einvoicing-sandbox-message-id", "408dcaa4-bbf6-4d03-955d-c51f884ff428");
            form.add("einvoicing-sandbox-order-id", "4711");

            var saved = admin.postForEntity("/admin/tax/e-invoicing/save.html", form, String.class);
            assertThat(saved.getStatusCode()).isEqualTo(HttpStatus.FOUND);
            assertThat(admin.getForObject(saved.getHeaders().getLocation(), String.class))
                    .contains("Shared Vertex connection", "value=\"0088\"",
                            "value=\"GERMANY_B2G\" selected", "value=\"408dcaa4-bbf6-4d03-955d-c51f884ff428\"",
                            "data-field=\"einvoicing-sandbox-seller-vat\" data-value=\"DE123456789\"",
                            "data-field=\"einvoicing-sandbox-order-id\" data-value=\"4711\"", "Fill in blanks")
                    .doesNotContain("id=\"taxEinvClientId\"", "einvoicing-save-fixture", "https://einvoicing.example.test/documents");
            var configuration = merchantConfigurations.getMerchantConfiguration("TAX_CONFIG", store);
            assertThat(configuration.getValue()).doesNotContain("taxEinvURL", "taxEinvClientId", "taxEinvClientSecret");
            assertThat(configuration.getAuditSection())
                    .satisfies(audit -> {
                        assertThat(audit.getDateCreated()).isNotNull();
                        assertThat(audit.getDateModified()).isNotNull();
                    });
        } finally {
            for (var configuration : merchantConfigurations.listByStore(store)) {
                merchantConfigurations.delete(configuration);
            }
            merchantStores.delete(store);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"AE", "AU", "BE", "DE", "DK", "EE", "ES", "FI", "FR", "GB", "HR", "IE", "IS", "LT", "LU", "LV", "MX", "NO", "PL", "SI", "SK", "US"})
    void einvoicingCountryFieldsSurviveSaveAndCanFillBlanks(String country) throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).withRedirects(HttpRedirects.DONT_FOLLOW);
        var baseline = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        var store = createLayoutStore(baseline, "EINV_" + country, countries.getByCode(country));
        try {
            String pageUrl = "/admin/tax/e-invoicing/edit.html?storeId=" + store.getId() + "&countryTab=" + country;
            var page = Jsoup.parse(admin.getForObject(pageUrl, String.class));
            var form = page.selectFirst("form.einvoicing-form");
            assertThat(form).isNotNull();
            if (java.util.Set.of("FR", "HR", "IS", "LU", "LV", "ES").contains(country)) {
                if ("HR".equals(country)) {
                    assertThat(form.select("[data-croatia-workflow=CROATIA_B2G] #peppolCheckoutSellerEndpoint")).hasSize(1);
                    assertThat(form.select("[data-croatia-workflow=CROATIA_B2B] #croatia-checkout-kpd")).hasSize(1);
                    assertThat(form.select("[data-croatia-workflow=CROATIA_B2G]").text()).contains("HR32586971314");
                    assertThat(form.select("[data-sandbox-vrbl]")).hasSize(1);
                }
                assertThat(form.select("#peppolCheckoutSender")).hasSize("IS".equals(country) ? 0 : 1);
                assertThat(form.select("#einvoicing-sandbox-route option[value$=_B2G]")).hasSize(1);
            }
            var data = new LinkedMultiValueMap<String, String>();
            data.add("storeId", store.getId().toString());
            data.add("countryTab", country);
            Map<String, String> expected = new LinkedHashMap<>();
            for (var field : form.select("input[type=text][name], input:not([type])[name], textarea[name], select[name]")) {
                if (field.hasAttr("readonly") || field.hasAttr("disabled") || field.hasAttr("form")) continue;
                String name = field.attr("name");
                String value = switch (name) {
                    case "einvoicing-sandbox-route" -> field.select("option").last().val();
                    case "einvoicing-seller-profile", "einvoicing-buyer-profile" -> field.selectFirst("option[selected]").val();
                    case "einvoicing-sandbox-buyer-oib" -> "65782857021";
                    case "einvoicing-sandbox-buyer-nip" -> "5250007558";
                    case "einvoicing-sandbox-order-id" -> "4711";
                    case "einvoicing-sandbox-message-id", "croatia-payment-invoice-id", "croatia-payment-report-id" -> UUID.randomUUID().toString();
                    case "slovakiaSandboxBuyerDic", "slovakiaSellerDic" -> "2020213393";
                    case "croatiaCheckoutKpd" -> "SUPPORT=62.90.90\nSHIPPING=53.20.19";
                    case "mexicoCheckoutSat" -> "SUPPORT=81111800,H87\nSHIPPING=78102200,E48";
                    default -> name.toLowerCase(java.util.Locale.ROOT).endsWith("scheme") ? "0088" : "saved-" + country;
                };
                data.set(name, value);
                expected.put(field.id(), value);
            }
            assertThat(form.select("#taxEinvURL, #taxEinvClientId, #taxEinvClientSecret")).isEmpty();
            if (!"US".equals(country)) assertThat(expected).containsKey("einvoicing-sandbox-route");
            var saved = admin.postForEntity("/admin/tax/e-invoicing/save.html", data, String.class);
            assertThat(saved.getStatusCode()).as("save %s settings. Form errors: %s", country,
                    Jsoup.parse(saved.getBody() == null ? "" : saved.getBody()).select(".alert-danger,.error").text()).isEqualTo(HttpStatus.FOUND);

            var reloaded = Jsoup.parse(admin.getForObject(pageUrl, String.class));
            if (expected.isEmpty()) {
                assertThat(reloaded.select("#taxEinvURL, #taxEinvClientId, #taxEinvClientSecret")).isEmpty();
                return;
            }
            assertThat(reloaded.selectFirst("#einvoicing-fill-test-fields").text()).isEqualTo("Fill in blanks");
            var template = reloaded.getElementById("einvoicing-test-fields");
            assertThat(template).isNotNull();
            expected.forEach((id, value) -> {
                var field = reloaded.getElementById(id);
                String rendered = switch (field.tagName()) {
                    case "select" -> field.selectFirst("option[selected]").val();
                    case "textarea" -> field.wholeText().strip();
                    default -> field.val();
                };
                assertThat(rendered).as("%s saved %s", country, id).isEqualTo(value);
                var defaultValue = template.selectFirst("[data-field=" + id + "]");
                assertThat(defaultValue).as("%s fill value for %s", country, id).isNotNull();
                assertThat(defaultValue.attr("data-value")).isEqualTo(value);
            });
            assertThat(template.select("[data-field=taxEinvClientId], [data-field=taxEinvClientSecret]")).isEmpty();
        } finally {
            for (var configuration : merchantConfigurations.listByStore(store)) {
                merchantConfigurations.delete(configuration);
            }
            merchantStores.delete(store);
        }
    }

    @Test
    void adminListsUseTheCatalogueTable() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        for (String path : List.of("/admin/shipping/shippingMethods.html", "/admin/payments/paymentMethods.html")) {
            assertThat(admin.getForObject(path, String.class)).as(path)
                    .contains("data-method-list", "catalogue-table admin-methods", "class=\"catalogue-filters\"");
        }
        for (String path : List.of("shipping/shippingConfigs", "orders/list", "customers/list",
                "customers/options/list", "customers/options/values/list", "customers/optionsset/list",
                "shipping/weightBased", "user/groups", "user/permissions", "users/list",
                "tax/taxclass/list", "tax/taxrates/list")) {
            assertThat(admin.getForObject("/admin/" + path + ".html", String.class)).as(path)
                    .contains("data-catalogue-list", "class=\"catalogue-table\"", "class=\"catalogue-filters\"")
                    .containsOnlyOnce("admin-catalogue.js")
                    .doesNotContain("isc.AdminListGrid.create", "id=\"admin-grid\"");
        }
        var form = new LinkedMultiValueMap<String, String>();
        form.add("_startRow", "0");
        form.add("_endRow", "1");
        for (String path : List.of("/admin/orders/paging.html", "/admin/customers/page.html")) {
            var page = new ObjectMapper().readTree(admin.postForObject(path, form, String.class)).path("response");
            assertThat(page.path("status").asInt(-1)).as(path).isZero();
            assertThat(page.path("data").size()).as(path).isEqualTo(Math.min(1, page.path("endRow").asInt()));
        }
    }

    @Test
    void shippingCountryChangesSurviveReload() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        assertThat(admin.getForObject("/admin/shipping/shippingConfigs.html", String.class))
                .contains("name=\"shipType\"", "name=\"shipBaseType\"", "name=\"shipOptionPriceType\"",
                        "data-boolean-filter=\"supported\"", "data-column=\"supported\" data-type=\"toggle\"",
                        "data-update=\"/admin/shipping/countries/update.html\"")
                .doesNotContain("catalogue-actions-heading");
        var mapper = new ObjectMapper();
        String url = "/admin/shipping/countries/paging.html";
        var filter = new LinkedMultiValueMap<String, String>();
        filter.add("name", "Norway");
        var country = mapper.readTree(admin.postForObject(url, filter, String.class)).at("/response/data/0");
        assertThat(country.path("code").asText()).isEqualTo("NO");
        boolean original = country.path("supported").asBoolean();
        for (boolean enabled : List.of(!original, original)) {
            var update = new LinkedMultiValueMap<String, String>();
            update.add("_oldValues", "{\"code\":\"NO\"}");
            update.add("supported", Boolean.toString(enabled));
            assertThat(admin.postForObject("/admin/shipping/countries/update.html", update, String.class))
                    .contains("\"status\":9999");
            var saved = mapper.readTree(admin.postForObject(url, filter, String.class)).at("/response/data/0");
            assertThat(saved.path("supported").booleanValue()).isEqualTo(enabled);
        }
    }

    @Test
    void adminNavigationTargetsExistingPages() {
        TestRestTemplate admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        for (String path : List.of("/admin/store/storeCreate.html", "/admin/store/storeBranding.html",
                "/admin/groups/new.html", "/admin/customers/customer.html", "/admin/customers/options/create.html",
                "/admin/customers/options/values/create.html", "/admin/shipping/shippingOptions.html",
                "/admin/shipping/shippingPackaging.html", "/admin/shipping/origin/get.html",
                "/admin/cache/cacheManagement.html", "/admin/configuration/accounts.html",
                "/admin/configuration/email.html", "/admin/configuration/system.html",
                "/admin/categories/hierarchy.html", "/admin/products/invoice-classifications/edit.html",
                "/admin/tax/taxconfiguration/edit.html", "/admin/tax/e-invoicing/edit.html",
                "/admin/users/displayUser.html", "/admin/users/password.html", "/admin/users/list.html",
                "/admin/users/createUser.html", "/admin/options/options.html", "/admin/options/createOption.html",
                "/admin/options/optionvalues.html", "/admin/options/createOptionValue.html",
                "/admin/products/groups/list.html", "/admin/products/group/edit.html?id=TEST",
                "/admin/categories/categories.html",
                "/admin/categories/createCategory.html", "/admin/catalogue/manufacturer/list.html",
                "/admin/catalogue/manufacturer/create.html", "/admin/content/pages/list.html",
                "/admin/content/boxes/list.html", "/admin/content/pages/create.html", "/admin/content/boxes/create.html",
                "/admin/content/contentImages.html", "/admin/content/static/contentFiles.html",
                "/admin/content/fileBrowser.html")) {
            var page = admin.getForEntity(path, String.class);
            assertThat(page.getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
            assertThat(page.getBody()).as(path).contains("admin-workspace.css", "admin-workspace.js")
                    .doesNotContain("isc.AdminListGrid.create");
        }
        assertThat(admin.getForObject("/admin/products/products.html", String.class))
                .contains("Manage catalogue", "data-catalogue-list",
                        "href=\"/admin/products/createProduct.html\"",
                        "class=\"admin-nav-link\" href=\"/admin/products/products.html\"")
                .doesNotContain("id=\"catalogue-categories-create-link\"", "isc.AdminCategoryTree.create", "id=\"storefront-editor-link\"");
        assertThat(admin.getForObject("/admin/catalogue/featured/list.html", String.class))
                .contains("<title>Store home page</title>", "action=\"/admin/store/saveLanding.html\"");
        assertThat(admin.getForObject("/admin/store/storeLanding.html", String.class))
                .contains("Back to store settings", "<title>Store home page</title>",
                        "<h3 id=\"storefront-editor-title\">Storefront Editor</h3>",
                        "id=\"store-branding\"", "href=\"#store-branding\"", "action=\"/admin/store/saveBranding.html\"",
                        "action=\"/admin/store/saveTemplate.html\"",
                        "action=\"/admin/store/saveLanding.html\"",
                        "href=\"/admin/products/createProduct.html\"", "target=\"_blank\"", "New category")
                .doesNotContain("storefront-product-form", "id=\"storeBranding-link\"");
        for (String path : List.of("/admin/store/store.html", "/admin/store/list.html", "/admin/store/storeCreate.html")) {
            assertThat(admin.getForObject(path, String.class)).as(path)
                    .contains("data-store-workspace", "id=\"store-settings-form\"", "id=\"store-directory-title\"")
                    .doesNotContain("id=\"create-store-link\"", "isc.ListGrid.create");
        }
        assertThat(admin.getForObject("/admin/products/createProduct.html", String.class))
                .contains("id=\"smart-categorization\"", "Smart Categorization");
        assertThat(admin.getForObject("/admin/content/pages/list.html", String.class))
                .contains("data-catalogue-list", "contentType=PAGE", "href=\"/admin/content/pages/create.html\"")
                .doesNotContain("isc.ListGrid.create");
        assertThat(admin.getForObject("/admin/content/fileBrowser.html", String.class))
                .contains("data-pick-image=\"true\"", "Choose an image")
                .doesNotContain("isc.TileGrid.create");
    }

    @Test
    void contentLibraryUploadsAndListsAssets() throws Exception {
        var admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        String imageName = "banner " + UUID.randomUUID() + ".png";
        String fileName = "guide " + UUID.randomUUID() + ".txt";
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
        try {
            var form = new LinkedMultiValueMap<String, Object>();
            form.add("file", upload(png.toByteArray(), imageName));
            var image = postAdminMultipart("/admin/content/saveContentImages.html", form);
            assertThat(image.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(image.getBody()).contains("data-asset=\"picture\"", "alert-success");
            String images = admin.postForObject("/admin/content/images/paging.html", null, String.class);
            assertThat(images).contains(imageName, imageName.replace(" ", "%20"));

            form.set("file", upload("Store guide".getBytes(java.nio.charset.StandardCharsets.UTF_8), fileName));
            var file = postAdminMultipart("/admin/content/static/saveFiles.html", form);
            assertThat(file.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(file.getBody()).contains("data-asset=\"path\"", "alert-success");
            String files = admin.postForObject("/admin/content/static/page.html", null, String.class);
            assertThat(files).contains(fileName, fileName.replace(" ", "%20"));
        } finally {
            admin.postForEntity("/admin/content/removeImage.html?name={name}", null, String.class, imageName);
            admin.postForEntity("/admin/content/static/removeFile.html?name={name}", null, String.class, fileName);
        }
    }

    @Test
    void storefrontAllowsBrowsingAndProtectsTheCustomerDashboard() {
        assertThat(http.getForEntity("/shop/", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.getForEntity("/shop/customer/customLogon.html", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertChallenge("/shop/customer/dashboard.html", "shop-realm");

        String customer = registerCustomer();
        ResponseEntity<String> dashboard = http.withBasicAuth(customer, CUSTOMER_PASSWORD)
                .getForEntity("/shop/customer/dashboard.html", String.class);
        assertThat(dashboard.getStatusCode()).isEqualTo(HttpStatus.OK);
        ResponseEntity<String> address = http.withBasicAuth(customer, CUSTOMER_PASSWORD)
                .getForEntity("/shop/customer/editAddress.html", String.class);
        assertThat(address.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(address.getBody()).contains("name=\"billingAddress\" value=\"true\"");
    }

    @Test
    void adminRedirectsBrowsersToLoginAndAcceptsTheAuthenticatedSession() throws Exception {
        CookieManager cookies = new CookieManager();
        HttpClient browser = HttpClient.newBuilder().cookieHandler(cookies)
                .followRedirects(HttpClient.Redirect.NEVER).build();
        URI root = URI.create(http.getRootUri());
        HttpRequest home = HttpRequest.newBuilder(root.resolve("/admin/home.html"))
                .header("Accept", "text/html").build();
        HttpResponse<String> anonymous = browser.send(home, HttpResponse.BodyHandlers.ofString());
        assertThat(anonymous.statusCode()).isEqualTo(HttpStatus.FOUND.value());
        assertThat(URI.create(anonymous.headers().firstValue("Location").orElseThrow())).hasPath("/admin/logon.html");
        assertThat(http.getForEntity("/admin/logon.html", String.class).getStatusCode()).isEqualTo(HttpStatus.OK);

        HttpRequest loginRequest = HttpRequest.newBuilder(root.resolve("/admin/performUserLogin"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=" + ADMIN_USER + "&password=" + ADMIN_PASSWORD))
                .build();
        HttpResponse<String> login = browser.send(loginRequest, HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(HttpStatus.FOUND.value());
        assertThat(URI.create(login.headers().firstValue("Location").orElseThrow())).hasPath("/admin/home.html");
        assertThat(cookies.getCookieStore().getCookies()).anyMatch(cookie -> "JSESSIONID".equals(cookie.getName()));

        HttpResponse<String> dashboard = browser.send(home, HttpResponse.BodyHandlers.ofString());
        assertThat(dashboard.statusCode()).isEqualTo(HttpStatus.OK.value());
        assertThat(dashboard.body()).contains("admin-navigation", "admin-home.css", "store-directory-banner.jpg",
                "admin-workspace.css", "admin-workspace.js", "admin-panel-header",
                "home-store-title", "home-profile-title", "home-orders-title", "admin-home-orders.js",
                "orders/recent.html", "orders/editOrder.html", "orders/list.html", "ic-scroll")
                .doesNotContain("id=\"admin-grid\"", "isc.ListGrid.create", "orders/remove.html");
    }

    @Test
    void homeOrderSearchUsesTheActiveStoreAndEachOrdersOwnPaymentAndCurrency() throws Exception {
        var active = merchantStores.getByCode(MerchantStore.DEFAULT_STORE);
        var jdbc = new JdbcTemplate(dataSource);
        String fixture = "home" + UUID.randomUUID().toString().substring(0, 8);
        try {
            for (int i = 1; i <= 12; i++) {
                jdbc.update("""
                        insert into SALESMANAGER.ORDERS (ORDER_ID, MERCHANTID, CUSTOMER_EMAIL_ADDRESS, BILLING_FIRST_NAME,
                            BILLING_LAST_NAME, ORDER_STATUS, PAYMENT_MODULE_CODE, ORDER_TOTAL, CURRENCY_ID,
                            BILLING_COUNTRY_ID, DATE_PURCHASED)
                        values (?, ?, 'buyer@example.test', 'Buyer', ?, 'ORDERED', ?, 12.50, ?, ?, '2026-01-20')
                        """, 900000L + i, i == 12 ? null : active.getId(), fixture,
                        i == 10 ? null : "card", active.getCurrency().getId(), active.getCountry().getId());
            }
            var rows = recentOrders("search=" + fixture.toUpperCase(java.util.Locale.ROOT) + "&status=&payment=");
            assertThat(rows.length()).isEqualTo(10);
            assertThat(rows.getJSONObject(0).getLong("id")).isEqualTo(900011L);
            assertThat(rows.getJSONObject(0).getString("currency")).isEqualTo(active.getCurrency().getCode());
            assertThat(rows.getJSONObject(0).getString("date")).isEqualTo("2026-01-20");
            assertThat(rows.getJSONObject(0).getString("paymentModule")).isEqualTo("card");
            assertThat(rows.getJSONObject(1).isNull("paymentModule")).isTrue();
            assertThat(recentOrders("search=%23900001&payment=CARD&status=ORDERED").length()).isEqualTo(1);
            assertThat(recentOrders("search=Buyer+" + fixture + "&status=REFUNDED").length()).isZero();
            assertThat(recentOrders("search=900010&payment=card").length()).isZero();
        } finally {
            jdbc.update("delete from SALESMANAGER.ORDERS where BILLING_LAST_NAME = ?", fixture);
        }
    }

    private org.json.JSONArray recentOrders(String filters) throws Exception {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        var response = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).postForEntity(
                "/admin/orders/recent.html", new HttpEntity<>(filters, headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return new org.json.JSONArray(response.getBody());
    }

    @Test
    void legacyServicesKeepPublicAccessAndPrivateBasicAuthentication() {
        assertThat(http.getForEntity("/services/public/category/DEFAULT/en", String.class).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        String orders = "/services/private/DEFAULT/orders/";
        assertChallenge(orders, "rest-customer-realm");
        assertThat(http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD).getForEntity(orders, String.class).getStatusCode())
                .isEqualTo(HttpStatus.ACCEPTED);
    }

    @Test
    void privateApiRequiresAdminCredentialsAndAcceptsAnAdminBearerToken() {
        assertChallenge(PRIVATE_CUSTOMERS, "api-admin-realm");
        assertPreflight(PRIVATE_CUSTOMERS);

        String token = login("/api/v1/private/login", ADMIN_USER, ADMIN_PASSWORD);
        assertThat(getWithBearerToken(PRIVATE_CUSTOMERS, token).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void customerApiAllowsRegistrationAndLoginAndProtectsCustomerData() {
        assertChallenge(CUSTOMER_PROFILE, "api-customer-realm");
        assertPreflight(CUSTOMER_PROFILE);
        ResponseEntity<String> invalid = http.postForEntity("/api/v1/customer/register", Map.of(), String.class);
        assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(invalid.getBody()).contains("Email address is required");

        String customer = registerCustomer();
        String token = login("/api/v1/customer/login", customer, CUSTOMER_PASSWORD);
        ResponseEntity<String> profile = getWithBearerToken(CUSTOMER_PROFILE, token);
        assertThat(profile.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(profile.getBody()).contains(customer);
        assertThat(http.withBasicAuth(customer, CUSTOMER_PASSWORD)
                .getForEntity(PRIVATE_CUSTOMERS, String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private void assertChallenge(String path, String realm) {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        ResponseEntity<String> response = http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Basic realm=\"" + realm + "\"");
    }

    private void assertPreflight(String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setOrigin("http://localhost");
        headers.setAccessControlRequestMethod(HttpMethod.GET);
        ResponseEntity<String> response = http.exchange(path, HttpMethod.OPTIONS, new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getHeaders().getAccessControlAllowOrigin()).isEqualTo("http://localhost");
    }

    private String registerCustomer() {
        String email = "security-" + UUID.randomUUID() + "@example.com";
        PersistableCustomer customer = new PersistableCustomer();
        customer.setEmailAddress(email);
        customer.setPassword(CUSTOMER_PASSWORD);
        customer.setGender("M");
        customer.setLanguage("en");
        customer.setStoreCode("DEFAULT");
        Address billing = new Address();
        billing.setFirstName("Test");
        billing.setLastName("Customer");
        billing.setCountry("BE");
        customer.setBilling(billing);

        assertThat(http.postForEntity("/api/v1/customer/register", customer, AuthenticationResponse.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        return email;
    }

    private String login(String path, String username, String password) {
        ResponseEntity<AuthenticationResponse> response = http.postForEntity(path,
                new AuthenticationRequest(username, password), AuthenticationResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getToken()).isNotBlank();
        return response.getBody().getToken();
    }

    private ResponseEntity<String> getWithBearerToken(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return http.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }
}
