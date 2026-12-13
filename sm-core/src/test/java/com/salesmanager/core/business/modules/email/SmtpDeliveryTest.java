package com.salesmanager.core.business.modules.email;

import com.salesmanager.core.business.services.system.EmailServiceImpl;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.system.MerchantConfiguration;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SmtpDeliveryTest {
    private final EmailComponent sender = new EmailComponent();
    private final EmailModule smtp = mock(EmailModule.class);
    private final EmailModule ses = mock(EmailModule.class);
    private final EmailServiceImpl service = new EmailServiceImpl();
    private final MerchantConfigurationService configurations = mock(MerchantConfigurationService.class);

    SmtpDeliveryTest() {
        ReflectionTestUtils.setField(sender, "defaultEmailSender", smtp);
        ReflectionTestUtils.setField(sender, "sesEmailSender", ses);
        ReflectionTestUtils.setField(service, "merchantConfigurationService", configurations);
        ReflectionTestUtils.setField(service, "sender", sender);
    }

    @Test
    void keepsTheDefaultEnabledAndSkipsSmtpOnlyForTheStoreThatTurnsItOff() throws Exception {
        ReflectionTestUtils.setField(sender, "emailSender", "default");
        MerchantStore disabledStore = new MerchantStore();
        MerchantStore otherStore = new MerchantStore();
        service.setSmtpEnabled(disabledStore, false);

        ArgumentCaptor<MerchantConfiguration> saved = ArgumentCaptor.forClass(MerchantConfiguration.class);
        verify(configurations).saveOrUpdate(saved.capture());
        MerchantConfiguration setting = saved.getValue();
        assertEquals("false", setting.getValue());
        when(configurations.getMerchantConfiguration(eq(setting.getKey()), eq(disabledStore))).thenReturn(setting);

        service.sendHtmlEmail(disabledStore, new Email());
        verifyNoInteractions(smtp, ses);

        Email otherEmail = new Email();
        service.sendHtmlEmail(otherStore, otherEmail);
        verify(smtp).send(otherEmail, null);

        service.setSmtpEnabled(disabledStore, true);
        Email resumedEmail = new Email();
        service.sendHtmlEmail(disabledStore, resumedEmail);
        verify(smtp).send(resumedEmail, null);
    }

    @Test
    void letsSesSendWithSmtpDisabled() throws Exception {
        ReflectionTestUtils.setField(sender, "emailSender", "ses");
        Email email = new Email();

        sender.send(email, null, false);

        verify(ses).send(email, null);
        verifyNoInteractions(smtp);
    }
}
