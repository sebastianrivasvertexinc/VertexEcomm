package com.salesmanager.shop.utils;

import com.salesmanager.core.business.modules.email.Email;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.system.EmailService;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.Order;
import com.salesmanager.core.model.order.orderstatus.OrderStatus;
import com.salesmanager.core.model.payments.PaymentType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.shop.constants.EmailConstants;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class EmailTemplatesUtilsTest {
    @Test
    void skipsPreparingTemplatesWhenDeliveryIsDisabled() throws Exception {
        MerchantStore store = new MerchantStore();
        EmailService mail = mock(EmailService.class);
        ZoneService zones = mock(ZoneService.class);
        CountryService countries = mock(CountryService.class);
        EmailUtils emailUtils = mock(EmailUtils.class);
        EmailTemplatesUtils templates = new EmailTemplatesUtils();
        ReflectionTestUtils.setField(templates, "emailService", mail);
        ReflectionTestUtils.setField(templates, "zoneService", zones);
        ReflectionTestUtils.setField(templates, "countryService", countries);
        ReflectionTestUtils.setField(templates, "emailUtils", emailUtils);

        templates.sendOrderEmail("buyer@example.test", new Customer(), new Order(), Locale.US, new Language("en"), store, "");
        templates.sendRegistrationEmail(null, store, Locale.US, "");
        templates.sendContactEmail(null, store, Locale.US, "");
        templates.sendUpdateOrderStatusEmail(null, null, null, store, Locale.US, "");
        templates.sendOrderDownloadEmail(null, null, store, Locale.US, "");
        templates.changePasswordNotificationEmail(null, store, Locale.US, "");

        verify(mail, times(6)).isEmailDeliveryEnabled(store);
        verifyNoMoreInteractions(mail);
        verifyNoInteractions(zones, countries, emailUtils);
    }

    @ParameterizedTest
    @CsvSource({
            "https://example.test/invoice/7002.pdf, ''",
            "storePickUp, Store Pickup",
            "customCarrier, customCarrier"
    })
    void sendsConfirmationWithLegacyInvoicesAndUnknownShippingLabels(String shippingValue, String expectedLabel)
            throws Exception {
        Locale locale = Locale.US;
        Language language = new Language("en");
        MerchantStore store = new MerchantStore();
        store.setStorename("Fixture Store");
        store.setStoreEmailAddress("store@example.test");
        Customer customer = new Customer();
        customer.setEmailAddress("buyer@example.test");
        Billing billing = new Billing();
        Country country = new Country();
        country.setIsoCode("US");
        billing.setCountry(country);
        Order order = new Order();
        order.setId(7002L);
        order.setBilling(billing);
        order.setDatePurchased(new Date());
        order.setStatus(OrderStatus.ORDERED);
        order.setPaymentType(PaymentType.MONEYORDER);
        order.setShippingModuleCode(shippingValue);

        CountryService countries = mock(CountryService.class);
        when(countries.getCountriesMap(language)).thenReturn(Map.of());
        ZoneService zones = mock(ZoneService.class);
        when(zones.getZones(language)).thenReturn(Map.of());
        EmailUtils emailUtils = mock(EmailUtils.class);
        EmailService mail = mock(EmailService.class);
        LabelUtils labels = new LabelUtils();
        when(mail.isEmailDeliveryEnabled(store)).thenReturn(true);
        EmailTemplatesUtils templates = new EmailTemplatesUtils();
        ReflectionTestUtils.setField(templates, "countryService", countries);
        ReflectionTestUtils.setField(templates, "zoneService", zones);
        ReflectionTestUtils.setField(templates, "emailUtils", emailUtils);
        ReflectionTestUtils.setField(templates, "emailService", mail);
        ReflectionTestUtils.setField(templates, "messages", labels);

        try (var context = new GenericApplicationContext()) {
            ResourceBundleMessageSource source = new ResourceBundleMessageSource();
            source.setBasenames("bundles/messages", "bundles/shopizer", "bundles/shipping");
            context.getBeanFactory().registerSingleton("messageSource", source);
            context.refresh();
            labels.setApplicationContext(context);
            when(emailUtils.createEmailObjectsMap("", store, labels, locale)).thenReturn(new HashMap<>());
            templates.sendOrderEmail(customer.getEmailAddress(), customer, order, locale, language, store, "");
        }

        var email = ArgumentCaptor.forClass(Email.class);
        verify(mail).sendHtmlEmail(eq(store), email.capture());
        assertEquals(customer.getEmailAddress(), email.getValue().getTo());
        assertEquals(expectedLabel, email.getValue().getTemplateTokens().get(EmailConstants.SHIPPING_METHOD_DETAILS));
    }
}
