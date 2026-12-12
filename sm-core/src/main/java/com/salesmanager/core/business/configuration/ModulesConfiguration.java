package com.salesmanager.core.business.configuration;

import com.salesmanager.core.business.modules.integration.shipping.impl.canadapost.CanadaPostShippingQuote;
import jakarta.xml.bind.JAXBException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ModulesConfiguration {

    @Bean
    public CanadaPostShippingQuote canadapost() throws JAXBException {
        return new CanadaPostShippingQuote();
    }
}
