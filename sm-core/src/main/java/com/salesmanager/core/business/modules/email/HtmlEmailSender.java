package com.salesmanager.core.business.modules.email;


public interface HtmlEmailSender {
	
	void send(Email email, EmailConfig emailConfig) throws Exception;

}
