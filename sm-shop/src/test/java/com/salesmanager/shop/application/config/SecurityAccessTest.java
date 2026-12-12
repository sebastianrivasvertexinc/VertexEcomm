package com.salesmanager.shop.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.store.security.AuthenticationRequest;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.LinkedMultiValueMap;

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
    void adminNavigationTargetsExistingPages() {
        TestRestTemplate admin = http.withBasicAuth(ADMIN_USER, ADMIN_PASSWORD);
        for (String path : List.of("/admin/store/storeCreate.html", "/admin/store/storeBranding.html",
                "/admin/users/displayUser.html", "/admin/users/password.html", "/admin/users/list.html",
                "/admin/users/createUser.html", "/admin/options/options.html", "/admin/options/createOption.html",
                "/admin/options/optionvalues.html", "/admin/products/groups/list.html")) {
            assertThat(admin.getForEntity(path, String.class).getStatusCode()).as(path).isEqualTo(HttpStatus.OK);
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
        assertThat(dashboard.body()).contains("admin-navigation");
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
