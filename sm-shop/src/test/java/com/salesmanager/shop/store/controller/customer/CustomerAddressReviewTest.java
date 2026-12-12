package com.salesmanager.shop.store.controller.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.salesmanager.core.business.services.customer.CustomerService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.tax.taxAreaLookup.PostalAddress;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.shop.constants.Constants;
import com.salesmanager.shop.model.customer.PersistableCustomer;
import com.salesmanager.shop.model.customer.address.Address;
import com.salesmanager.shop.populator.customer.PersistableCustomerShippingAddressPopulator;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacade;
import com.salesmanager.shop.store.controller.customer.facade.CustomerFacadeImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

class CustomerAddressReviewTest {
    private final CustomerAccountController controller = new CustomerAccountController();
    private final CustomerService customerService = mock(CustomerService.class);
    private final CustomerFacade customerFacade = mock(CustomerFacade.class);
    private final CountryService countryService = mock(CountryService.class);
    private final ZoneService zoneService = mock(ZoneService.class);
    private final MerchantStore store = new MerchantStore();
    private final Language language = new Language();
    private final Customer customer = new Customer();
    private final Country country = new Country();
    private final Address entered = new Address();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final ExtendedModelMap model = new ExtendedModelMap();
    private final RedirectAttributesModelMap redirectAttributes = new RedirectAttributesModelMap();

    @BeforeEach
    void setUp() throws Exception {
        ReflectionTestUtils.setField(controller, "customerService", customerService);
        ReflectionTestUtils.setField(controller, "customerFacade", customerFacade);
        ReflectionTestUtils.setField(controller, "countryService", countryService);
        ReflectionTestUtils.setField(controller, "zoneService", zoneService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("customer", null));
        request.addUserRole("AUTH_CUSTOMER");
        request.getSession().setAttribute(Constants.MERCHANT_STORE, store);
        request.getSession().setAttribute(Constants.LANGUAGE, language);
        customer.setId(42L);
        when(customerFacade.getCustomerByUserName("customer", store)).thenReturn(customer);
        country.setName("United States");
        when(countryService.getCountriesMap(language)).thenReturn(Map.of("US", country));
        entered.setAddress("12 Main Street");
        entered.setCity("Baltimore");
        entered.setCountry("US");
        entered.setZone("MD");
        entered.setPostalCode("21201");
        entered.setPhone("555-0100");
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void presentsBothAddressesBeforeSaving() throws Exception {
        PostalAddress suggestion = new PostalAddress();
        suggestion.setStreetAddress1("12 MAIN ST");
        suggestion.setCity("BALTIMORE");
        suggestion.setMainDivision("Maryland");
        suggestion.setPostalCode("21201-1234");
        when(customerService.suggestAddress(eq(store), any())).thenReturn(suggestion);
        Zone maryland = new Zone();
        maryland.setCode("MD");
        maryland.setName("Maryland");
        when(zoneService.getZones(country, language)).thenReturn(List.of(maryland));

        submit(false);

        ArgumentCaptor<PostalAddress> lookup = ArgumentCaptor.forClass(PostalAddress.class);
        verify(customerService).suggestAddress(eq(store), lookup.capture());
        assertEquals("MD", lookup.getValue().getMainDivision());
        assertEquals("12 Main Street", ((Address) model.get("address")).getAddress());
        Address suggested = (Address) model.get("suggestedAddress");
        assertEquals("12 MAIN ST", suggested.getAddress());
        assertEquals("21201-1234", suggested.getPostalCode());
        assertEquals("MD", suggested.getZone());
        assertEquals(entered.getPhone(), suggested.getPhone());
        assertNull(redirectAttributes.getFlashAttributes().get("savedAddress"));
        verify(customerFacade, never()).saveReviewedAddress(any(), any(), any(), any());

        var delivery = new PersistableCustomerShippingAddressPopulator()
                .populate(suggested, customer, store, language).getDelivery();
        assertEquals("21201-1234", delivery.getPostalCode());
    }

    @Test
    void editingAndSavingAnAddressShowsAFreshSuggestionBeforeSavingIt() throws Exception {
        PostalAddress suggestion = new PostalAddress();
        suggestion.setStreetAddress1("12 MAIN ST");
        suggestion.setCity("BALTIMORE");
        suggestion.setMainDivision("MD");
        suggestion.setPostalCode("21201-4321");
        PostalAddress editedSuggestion = new PostalAddress();
        editedSuggestion.setStreetAddress1("14 MAIN ST");
        editedSuggestion.setCity("BALTIMORE");
        editedSuggestion.setMainDivision("MD");
        editedSuggestion.setPostalCode("21201-4322");
        when(customerService.suggestAddress(eq(store), any())).thenReturn(suggestion, editedSuggestion);

        submit(false);
        assertEquals("12 MAIN ST", ((Address) model.get("suggestedAddress")).getAddress());

        entered.setAddress("14 Main Street");
        model.clear();
        submit(false);

        ArgumentCaptor<PostalAddress> lookup = ArgumentCaptor.forClass(PostalAddress.class);
        verify(customerService, times(2)).suggestAddress(eq(store), lookup.capture());
        assertEquals("14 Main Street", lookup.getValue().getStreetAddress1());
        assertEquals("14 Main Street", ((Address) model.get("address")).getAddress());
        assertEquals("14 MAIN ST", ((Address) model.get("suggestedAddress")).getAddress());
        assertEquals("21201-4322", ((Address) model.get("suggestedAddress")).getPostalCode());
        verify(customerFacade, never()).saveReviewedAddress(any(), any(), any(), any());
    }

    @Test
    void savesConfirmedAddressWithoutLookingItUpAgain() throws Exception {
        entered.setBillingAddress(true);
        entered.setPostalCode("02108-1234");
        String view = submit(true);

        verifyNoInteractions(countryService, zoneService);
        verify(customerService, never()).suggestAddress(any(), any());
        verify(customerFacade).saveReviewedAddress(42L, store, entered, language);
        assertEquals("02108-1234", ((Address) model.get("address")).getPostalCode());
        assertNull(model.get("suggestedAddress"));
        assertEquals("redirect:/shop/customer/billing.html#billing-address", view);
        assertEquals("billing-address", redirectAttributes.getFlashAttributes().get("savedAddress"));
    }

    @Test
    void savesEnteredAddressIfVertexHasNoSuggestion() throws Exception {
        String view = submit(false);

        verify(customerService).suggestAddress(eq(store), any());
        verify(customerFacade).saveReviewedAddress(42L, store, entered, language);
        assertNull(model.get("suggestedAddress"));
        assertEquals("redirect:/shop/customer/billing.html#shipping-address", view);
        assertEquals("shipping-address", redirectAttributes.getFlashAttributes().get("savedAddress"));
    }

    @Test
    void copiesBillingZipPlusFourToDeliveryWhenTheApiOmitsThePostalCode() throws Exception {
        CustomerFacadeImpl facade = new CustomerFacadeImpl();
        ReflectionTestUtils.setField(facade, "customerService", customerService);
        ReflectionTestUtils.setField(facade, "countryService", countryService);
        store.setDefaultLanguage(language);
        customer.setBilling(new Billing());
        when(customerService.getById(42L)).thenReturn(customer);

        entered.setZone(null);
        entered.setCity("Boston");
        entered.setPostalCode("02108-1234");
        Address delivery = new Address();
        delivery.setAddress("34 Market Street");
        PersistableCustomer update = new PersistableCustomer();
        update.setId(42L);
        update.setBilling(entered);
        update.setDelivery(delivery);

        facade.updateAddress(update, store);

        assertEquals("02108-1234", customer.getBilling().getPostalCode());
        assertEquals("02108-1234", customer.getDelivery().getPostalCode());
        assertEquals("34 Market Street", customer.getDelivery().getAddress());
        assertEquals(entered.getCity(), customer.getDelivery().getCity());
        assertEquals(country, customer.getDelivery().getCountry());
    }

    private String submit(boolean confirmed) throws Exception {
        return controller.updateCustomerAddress(entered, new BeanPropertyBindingResult(entered, "address"),
                model, request, confirmed, redirectAttributes);
    }
}
