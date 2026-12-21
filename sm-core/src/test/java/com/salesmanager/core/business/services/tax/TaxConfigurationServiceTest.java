package com.salesmanager.core.business.services.tax;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.core.model.tax.TaxConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaxConfigurationServiceTest {

    private final MerchantStore headquarters = new MerchantStore(1, MerchantStore.DEFAULT_STORE, "Vertex HQ");
    private final MerchantStore storefront = new MerchantStore(2, "1234", "Daves Philly BU");
    private final MerchantStoreService stores = mock(MerchantStoreService.class);
    private final MerchantConfigurationService configurations = mock(MerchantConfigurationService.class);
    private final TaxConfigurationService service = new TaxConfigurationService(configurations, stores);

    @Test
    void standaloneStoreUsesSharedConnectionsAndHeadquartersRouting() throws Exception {
        TaxConfiguration shared = connections("https://auth.example.test/token");
        shared.setPhysicalOriginSource(TaxConfiguration.AddressSource.HQ);
        shared.setOseriesTaxpayerId("shared-id");
        shared.setOseriesTaxpayerName("Shared company");
        shared.setOseriesTaxpayerCode("shared-code");
        stored(headquarters, shared);
        when(stores.getByCode(MerchantStore.DEFAULT_STORE)).thenReturn(headquarters);

        TaxConfiguration effective = service.get(storefront);

        assertEquals(shared.getTaxAuthURL(), effective.getTaxAuthURL());
        assertEquals(shared.getTaxCalcURL(), effective.getTaxCalcURL());
        assertEquals(shared.getTaxCalcClientId(), effective.getTaxCalcClientId());
        assertEquals(shared.getTaxCalcClientSecret(), effective.getTaxCalcClientSecret());
        assertEquals(shared.getTaxamoValidationURL(), effective.getTaxamoValidationURL());
        assertEquals(shared.getTaxamoAuthToken(), effective.getTaxamoAuthToken());
        assertEquals(shared.getTaxEinvURL(), effective.getTaxEinvURL());
        assertEquals(shared.getTaxEinvClientId(), effective.getTaxEinvClientId());
        assertEquals(shared.getTaxEinvClientSecret(), effective.getTaxEinvClientSecret());
        assertEquals(TaxConfiguration.AddressSource.NONE, effective.getPhysicalOriginSource());
        assertEquals("shared-id", effective.getOseriesTaxpayerId());
        assertEquals("shared-code", effective.getOseriesTaxpayerCode());
        assertEquals("Shared company", effective.getOseriesTaxpayerName());
    }

    @Test
    void sharedConnectionsReplaceLegacyCredentialsWhilePreservingCountrySettings() throws Exception {
        TaxConfiguration shared = connections("https://auth.example.test/token");
        MerchantConfiguration sharedRecord = stored(headquarters, shared);
        when(stores.getByCode(MerchantStore.DEFAULT_STORE)).thenReturn(headquarters);

        TaxConfiguration local = connections("https://old-store-auth.example.test/token");
        local.setTaxCalcClientId("old-store-calculation-client");
        local.setTaxamoAuthToken("old-store-taxamo-token");
        local.setPhysicalOriginSource(TaxConfiguration.AddressSource.forStore(storefront.getCode()));
        local.setPeppolCheckoutSender("country-sender");
        local.setTaxEinvURL("https://old-store-invoice.example.test/documents");
        local.setTaxEinvClientId("store-invoice-client");
        local.setTaxEinvClientSecret("store-invoice-secret");
        MerchantConfiguration localRecord = stored(storefront, local);
        var mapper = new ObjectMapper();
        var legacy = (ObjectNode) mapper.readTree(localRecord.getValue());
        legacy.put("taxEinvCredentialAuthUrl", local.getTaxAuthURL());
        localRecord.setValue(legacy.toString());

        TaxConfiguration effective = service.get(storefront);
        assertEquals(shared.getTaxCalcClientId(), effective.getTaxCalcClientId());
        assertEquals(shared.getTaxamoAuthToken(), effective.getTaxamoAuthToken());
        assertEquals(TaxConfiguration.AddressSource.NONE, effective.getPhysicalOriginSource());
        assertEquals(local.getPeppolCheckoutSender(), effective.getPeppolCheckoutSender());
        assertEquals(shared.getTaxEinvURL(), effective.getTaxEinvURL());
        assertEquals(shared.getTaxEinvClientId(), effective.getTaxEinvClientId());
        assertEquals(shared.getTaxEinvClientSecret(), effective.getTaxEinvClientSecret());

        service.save(effective, storefront);
        var storedLocal = mapper.readTree(localRecord.getValue());
        for (String key : new String[] {"taxAuthURL", "taxCalcURL", "taxCalcClientId", "taxCalcClientSecret",
                "taxamoValidationURL", "taxamoAuthToken", "taxEinvURL", "taxEinvClientId", "taxEinvClientSecret",
                "oseriesTaxpayerId", "oseriesTaxpayerCode", "oseriesTaxpayerName",
                "taxEinvCredentialAuthUrl", "shippingPreset", "administrativeOriginSource", "physicalOriginSource",
                "administrativeDestinationSource", "destinationSource"}) {
            assertFalse(storedLocal.has(key), key);
        }
        assertEquals(local.getPeppolCheckoutSender(), service.get(storefront).getPeppolCheckoutSender());

        shared.setTaxAuthURL("https://replacement-auth.example.test/token");
        shared.setTaxEinvClientSecret("replacement-invoice-secret");
        sharedRecord.setValue(shared.toJSONString());
        TaxConfiguration rotated = service.get(storefront);
        assertEquals(shared.getTaxAuthURL(), rotated.getTaxAuthURL());
        assertEquals(shared.getTaxEinvClientSecret(), rotated.getTaxEinvClientSecret());
    }

    private MerchantConfiguration stored(MerchantStore store, TaxConfiguration settings) throws Exception {
        MerchantConfiguration record = new MerchantConfiguration();
        record.setMerchantStore(store);
        record.setKey("TAX_CONFIG");
        record.setValue(settings.toJSONString());
        when(configurations.getMerchantConfiguration(record.getKey(), store)).thenReturn(record);
        return record;
    }

    private TaxConfiguration connections(String authUrl) {
        TaxConfiguration settings = new TaxConfiguration();
        settings.setTaxAuthURL(authUrl);
        settings.setTaxCalcURL("https://calc.example.test/supplies");
        settings.setTaxCalcClientId("shared-client");
        settings.setTaxCalcClientSecret("shared-calculation-secret");
        settings.setTaxamoValidationURL("https://taxamo.example.test/api/v2");
        settings.setTaxamoAuthToken("shared-taxamo-token");
        settings.setTaxEinvURL("https://invoice.example.test/documents");
        settings.setTaxEinvClientId("shared-invoice-client");
        settings.setTaxEinvClientSecret("shared-invoice-secret");
        return settings;
    }
}
