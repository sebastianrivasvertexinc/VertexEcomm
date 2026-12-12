package com.salesmanager.shop.application.config;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.salesmanager.shop.admin.security.UserAuthenticationSuccessHandler;
import com.salesmanager.shop.admin.security.WebUserServices;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacadeImpl;
import com.salesmanager.shop.store.security.AuthenticationTokenFilter;
import com.salesmanager.shop.store.security.ServicesAuthenticationSuccessHandler;
import com.salesmanager.shop.store.security.services.CredentialsService;
import com.salesmanager.shop.store.security.services.CredentialsServiceImpl;

@Configuration
@EnableWebSecurity
public class MultipleEntryPointsSecurityConfig {

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();

    private static final ObjectPostProcessor<AuthorizationFilter> DISPATCH_AUTHORIZATION =
            new ObjectPostProcessor<AuthorizationFilter>() {
                @Override
                public <T extends AuthorizationFilter> T postProcess(T filter) {
                    filter.setObserveOncePerRequest(true);
                    filter.setFilterErrorDispatch(false);
                    filter.setFilterAsyncDispatch(false);
                    return filter;
                }
            };

    private static final String API_VERSION = "/api/v*";
    private static final String PRIVATE_API = API_VERSION + "/private";
    private static final String CUSTOMER_API = API_VERSION + "/auth";

    @Bean
    public AuthenticationTokenFilter authenticationTokenFilter() {
        return new AuthenticationTokenFilter();
    }

    @Bean
    public CredentialsService credentialsService() {
        return new CredentialsServiceImpl();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public UserAuthenticationSuccessHandler userAuthenticationSuccessHandler() {
        return new UserAuthenticationSuccessHandler();
    }

    @Bean
    public ServicesAuthenticationSuccessHandler servicesAuthenticationSuccessHandler() {
        return new ServicesAuthenticationSuccessHandler();
    }

    @Bean
    public CustomerFacade customerFacade() {
        return new CustomerFacadeImpl();
    }

    @Bean
    public WebSecurityCustomizer publicResources() {
        return web -> web.ignoring().requestMatchers(paths(
                "/", "/shop", "/admin", "/error", "/resources/**", "/static/**",
                "/WEB-INF/**", "/services/public/**", "/swagger-ui.html"));
    }

    @Bean
    public DaoAuthenticationProvider storefrontAuthenticationProvider(
            @Qualifier("customerDetailsService") UserDetailsService users, PasswordEncoder encoder) {
        return passwordProvider(users, encoder);
    }

    @Bean
    public AuthenticationManager customerAuthenticationManager(DaoAuthenticationProvider storefrontAuthenticationProvider) {
        return new ProviderManager(storefrontAuthenticationProvider);
    }

    @Bean
    public AuthenticationManager adminAuthenticationManager(WebUserServices users, PasswordEncoder encoder) {
        return new ProviderManager(passwordProvider(users, encoder));
    }

    @Bean
    public AuthenticationManager jwtAdminAuthenticationManager(
            @Qualifier("jwtAdminDetailsService") UserDetailsService users, PasswordEncoder encoder) {
        return new ProviderManager(passwordProvider(users, encoder));
    }

    @Bean
    public AuthenticationManager jwtCustomerAuthenticationManager(
            @Qualifier("jwtCustomerDetailsService") UserDetailsService users, PasswordEncoder encoder) {
        return new ProviderManager(passwordProvider(users, encoder));
    }

    @Bean
    @Order(1)
    public SecurityFilterChain storefrontSecurity(HttpSecurity http,
            @Qualifier("customerAuthenticationManager") AuthenticationManager manager) throws Exception {
        http.securityMatcher(PATHS.matcher("/shop/**"))
                .authenticationManager(manager)
                .securityContext(context -> context.requireExplicitSave(false))
                .csrf(csrf -> csrf.disable())
                // Protected customer operations enforce their roles through method security.
                .authorizeHttpRequests(auth -> auth.withObjectPostProcessor(DISPATCH_AUTHORIZATION).anyRequest().permitAll())
                .httpBasic(basic -> basic.authenticationEntryPoint(basicEntryPoint("shop-realm")))
                .logout(logout -> logout.logoutUrl("/shop/customer/logout")
                        .logoutSuccessUrl("/shop/").invalidateHttpSession(false).deleteCookies("JSESSIONID"))
                .exceptionHandling(exceptions -> exceptions.accessDeniedPage("/shop/"));
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain servicesSecurity(HttpSecurity http,
            @Qualifier("adminAuthenticationManager") AuthenticationManager manager,
            ServicesAuthenticationSuccessHandler successHandler) throws Exception {
        http.securityMatcher(PATHS.matcher("/services/**"))
                .authenticationManager(manager)
                .securityContext(context -> context.requireExplicitSave(false))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.withObjectPostProcessor(DISPATCH_AUTHORIZATION)
                        .requestMatchers(paths("/services/public/**")).permitAll()
                        .requestMatchers(paths("/services/private/**")).hasRole("AUTH")
                        .anyRequest().authenticated())
                .httpBasic(basic -> basic.authenticationEntryPoint(basicEntryPoint("rest-customer-realm")))
                .formLogin(form -> form.successHandler(successHandler));
        return http.build();
    }

    @Bean
    @Order(3)
    public SecurityFilterChain adminSecurity(HttpSecurity http,
            @Qualifier("adminAuthenticationManager") AuthenticationManager manager,
            UserAuthenticationSuccessHandler successHandler) throws Exception {
        http.securityMatcher(PATHS.matcher("/admin/**"))
                .authenticationManager(manager)
                .securityContext(context -> context.requireExplicitSave(false))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.withObjectPostProcessor(DISPATCH_AUTHORIZATION)
                        .requestMatchers(paths("/admin/logon*", "/admin/resources/**", "/admin/layout/**",
                                "/admin/denied*", "/admin/unauthorized*", "/admin/users/resetPassword*")).permitAll()
                        .anyRequest().hasRole("AUTH"))
                .httpBasic(basic -> basic.authenticationEntryPoint(basicEntryPoint("admin-realm")))
                .formLogin(form -> form.usernameParameter("username").passwordParameter("password")
                        .loginPage("/admin/logon.html").loginProcessingUrl("/admin/performUserLogin")
                        .successHandler(successHandler).failureUrl("/admin/logon.html?login_error=true"))
                .logout(logout -> logout.logoutUrl("/admin/logout")
                        .logoutSuccessUrl("/admin/home.html").invalidateHttpSession(true))
                .exceptionHandling(exceptions -> exceptions.accessDeniedPage("/admin/denied.html"));
        return http.build();
    }

    @Bean
    @Order(5)
    public SecurityFilterChain privateApiSecurity(HttpSecurity http,
            @Qualifier("jwtAdminAuthenticationManager") AuthenticationManager manager,
            AuthenticationTokenFilter tokenFilter) throws Exception {
        http.securityMatcher(PATHS.matcher(PRIVATE_API + "/**"))
                .authenticationManager(manager)
                .securityContext(context -> context.requireExplicitSave(false))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.withObjectPostProcessor(DISPATCH_AUTHORIZATION)
                        .requestMatchers(paths(PRIVATE_API + "/login*", PRIVATE_API + "/refresh")).permitAll()
                        .requestMatchers(PATHS.matcher(HttpMethod.OPTIONS, PRIVATE_API + "/**"))
                        .permitAll()
                        .anyRequest().hasRole("AUTH"))
                .httpBasic(basic -> basic.authenticationEntryPoint(basicEntryPoint("api-admin-realm")))
                .addFilterAfter(tokenFilter, BasicAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(6)
    public SecurityFilterChain customerApiSecurity(HttpSecurity http,
            @Qualifier("jwtCustomerAuthenticationManager") AuthenticationManager manager,
            AuthenticationTokenFilter tokenFilter) throws Exception {
        http.securityMatcher(PATHS.matcher(CUSTOMER_API + "/**"))
                .authenticationManager(manager)
                .securityContext(context -> context.requireExplicitSave(false))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.withObjectPostProcessor(DISPATCH_AUTHORIZATION)
                        .requestMatchers(paths(CUSTOMER_API + "/refresh", CUSTOMER_API + "/login",
                                CUSTOMER_API + "/register")).permitAll()
                        .requestMatchers(PATHS.matcher(HttpMethod.OPTIONS, CUSTOMER_API + "/**"))
                        .permitAll()
                        .anyRequest().hasRole("AUTH_CUSTOMER"))
                .httpBasic(basic -> basic.authenticationEntryPoint(basicEntryPoint("api-customer-realm")))
                .addFilterAfter(tokenFilter, BasicAuthenticationFilter.class);
        return http.build();
    }

    private static DaoAuthenticationProvider passwordProvider(UserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return provider;
    }

    private static BasicAuthenticationEntryPoint basicEntryPoint(String realm) {
        BasicAuthenticationEntryPoint entryPoint = new BasicAuthenticationEntryPoint();
        entryPoint.setRealmName(realm);
        return entryPoint;
    }

    private static RequestMatcher[] paths(String... patterns) {
        return Arrays.stream(patterns).map(PATHS::matcher).toArray(RequestMatcher[]::new);
    }
}
