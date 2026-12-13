package com.salesmanager.core.business.modules.email;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class DefaultEmailSenderImplTest {

    @Test
    void keepsStoreSettingsSeparateFromOneAnotherAndFromTheDefaultSender() {
        DefaultEmailSenderImpl module = new DefaultEmailSenderImpl();
        JavaMailSenderImpl defaultSender = new JavaMailSenderImpl();
        defaultSender.setHost("default.example.test");
        module.setMailSender(defaultSender);

        EmailConfig firstConfig = configuration("first.example.test", "smtp", "587");
        firstConfig.setStarttls(true);
        EmailConfig secondConfig = configuration("second.example.test", "smtps", "465");

        var first = (JavaMailSenderImpl) module.senderFor(firstConfig);
        var second = (JavaMailSenderImpl) module.senderFor(secondConfig);

        assertNotSame(first, second);
        assertEquals("first.example.test", first.getHost());
        assertEquals("first.example.test", first.getUsername());
        assertEquals("true", first.getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
        assertEquals("second.example.test", second.getHost());
        assertEquals("second.example.test", second.getUsername());
        assertEquals("true", second.getJavaMailProperties().getProperty("mail.smtps.auth"));
        assertSame(defaultSender, module.senderFor(null));
        assertEquals("default.example.test", defaultSender.getHost());
    }

    private EmailConfig configuration(String host, String protocol, String port) {
        EmailConfig settings = new EmailConfig();
        settings.setHost(host);
        settings.setUsername(host);
        settings.setPassword("test-password");
        settings.setProtocol(protocol);
        settings.setPort(port);
        settings.setSmtpAuth(true);
        return settings;
    }
}
