package com.salesmanager.shop.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.salesmanager.core.business.services.search.SearchService;
import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.store.security.AuthenticationRequest;
import com.salesmanager.shop.store.security.AuthenticationResponse;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@MockitoBean(name = "productSearchService", types = SearchService.class, enforceOverride = true)
class SecurityAccessTest {

    private static final String ADMIN_USER = "admin@shopizer.com";
    private static final String ADMIN_PASSWORD = "password";
    private static final String CUSTOMER_PASSWORD = "clear123";
    private static final String PRIVATE_CUSTOMERS = "/api/v1/private/customers";
    private static final String CUSTOMER_PROFILE = "/api/v1/auth/customer/profile";

    @Autowired
    private TestRestTemplate http;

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
