package com.salesmanager.core.model.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class CheckoutTaxRoutingConverter implements AttributeConverter<CheckoutTaxRouting, String> {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(CheckoutTaxRouting routing) {
        if (routing == null) return null;
        try {
            return JSON.writeValueAsString(routing);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException("Cannot save order tax routing", error);
        }
    }

    @Override
    public CheckoutTaxRouting convertToEntityAttribute(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return JSON.readValue(value, CheckoutTaxRouting.class);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException("Cannot read order tax routing", error);
        }
    }
}
