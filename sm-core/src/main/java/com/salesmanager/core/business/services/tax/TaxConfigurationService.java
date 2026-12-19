package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.salesmanager.core.business.exception.ServiceException;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.springframework.stereotype.Service;

@Service
class TaxConfigurationService {

    private static final String TAX_CONFIGURATION = "TAX_CONFIG";

    private final MerchantConfigurationService configurations;
    private final MerchantStoreService stores;
    private final ObjectMapper mapper = new ObjectMapper();

    TaxConfigurationService(MerchantConfigurationService configurations, MerchantStoreService stores) {
        this.configurations = configurations;
        this.stores = stores;
    }

    TaxConfiguration get(MerchantStore store) throws ServiceException {
        TaxConfiguration local = load(store);
        if (MerchantStore.DEFAULT_STORE.equals(store.getCode())) {
            return local;
        }

        MerchantStore headquarters = stores.getByCode(MerchantStore.DEFAULT_STORE);
        TaxConfiguration shared = headquarters == null ? null : load(headquarters);
        if (local == null && shared == null) {
            return null;
        }

        TaxConfiguration result = local == null ? new TaxConfiguration() : local;
        result.copyAddressRoutingFrom(shared);
        result.setTaxAuthURL(shared == null ? null : shared.getTaxAuthURL());
        result.setTaxCalcURL(shared == null ? null : shared.getTaxCalcURL());
        result.setTaxCalcClientId(shared == null ? null : shared.getTaxCalcClientId());
        result.setTaxCalcClientSecret(shared == null ? null : shared.getTaxCalcClientSecret());
        result.setTaxamoValidationURL(shared == null ? null : shared.getTaxamoValidationURL());
        result.setTaxamoAuthToken(shared == null ? null : shared.getTaxamoAuthToken());
        result.setTaxEinvURL(shared == null ? null : shared.getTaxEinvURL());
        result.setTaxEinvClientId(shared == null ? null : shared.getTaxEinvClientId());
        result.setTaxEinvClientSecret(shared == null ? null : shared.getTaxEinvClientSecret());
        return result;
    }

    void save(TaxConfiguration settings, MerchantStore store) throws ServiceException {
        MerchantConfiguration configuration = configurations.getMerchantConfiguration(TAX_CONFIGURATION, store);
        if (configuration == null) {
            configuration = new MerchantConfiguration();
            configuration.setMerchantStore(store);
            configuration.setKey(TAX_CONFIGURATION);
        }
        configuration.setValue(settings.toJSONString(MerchantStore.DEFAULT_STORE.equals(store.getCode())));
        configurations.saveOrUpdate(configuration);
    }

    private TaxConfiguration load(MerchantStore store) throws ServiceException {
        MerchantConfiguration configuration = configurations.getMerchantConfiguration(TAX_CONFIGURATION, store);
        if (configuration == null) {
            return null;
        }
        try {
            return mapper.readValue(configuration.getValue(), TaxConfiguration.class);
        } catch (IllegalArgumentException | JsonProcessingException error) {
            throw new ServiceException("Cannot parse tax configuration");
        }
    }
}
