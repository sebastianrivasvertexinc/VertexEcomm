package com.salesmanager.core.business.modules.email;

public interface EmailModule {
  
  void send(Email email, EmailConfig emailConfig) throws Exception;

}
