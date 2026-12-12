package com.salesmanager.core.business.services.tax.ecosio.vrbl;

import org.glassfish.jaxb.runtime.marshaller.NamespacePrefixMapper;

import java.util.HashMap;
import java.util.Map;

public class DefaultNamespacePrefixMapper extends NamespacePrefixMapper {

    private Map<String, String> namespaceMap = new HashMap<>();

    /**
     * Create mappings.
     */
    public DefaultNamespacePrefixMapper() {
        namespaceMap.put("urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2", "cbc");
        namespaceMap.put("urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2", "cac");
        namespaceMap.put("urn:vertexinc:vrbl:ExtensionComponent:1", "vrbl");
        namespaceMap.put("urn:oasis:names:specification:ubl:schema:xsd:CommonExtensionComponents-2", "cec");
        namespaceMap.put("urn:oasis:names:specification:ubl:schema:xsd:Invoice-2", "ubl");
        namespaceMap.put("urn:vertexinc:vrbl:ExtensionComponent:", "vrbl");
    }

    @Override
    public String getPreferredPrefix(String namespaceUri, String suggestion, boolean requirePrefix) {
        return namespaceMap.getOrDefault(namespaceUri, suggestion);
    }
}
