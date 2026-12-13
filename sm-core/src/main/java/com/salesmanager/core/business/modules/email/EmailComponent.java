package com.salesmanager.core.business.modules.email;

import jakarta.inject.Inject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component("htmlEmailSender")
public class EmailComponent implements HtmlEmailSender {
  
  @Value("${config.emailSender}")
  private String emailSender;

  @Inject
  private EmailModule defaultEmailSender;

  @Inject
  private EmailModule sesEmailSender;

  @Override
  public void send(Email email, EmailConfig emailConfig, boolean smtpEnabled) throws Exception {
    switch (emailSender) {
      case "default" -> {
        if (smtpEnabled) {
          defaultEmailSender.send(email, emailConfig);
        }
      }
      case "ses" -> sesEmailSender.send(email, emailConfig);
      default -> throw new Exception("No email implementation for " + emailSender);
    }
  }

}
