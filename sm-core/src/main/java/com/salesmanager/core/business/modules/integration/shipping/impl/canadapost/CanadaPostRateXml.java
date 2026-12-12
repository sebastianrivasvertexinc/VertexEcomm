package com.salesmanager.core.business.modules.integration.shipping.impl.canadapost;

import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlElementWrapper;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

final class CanadaPostRateXml {
    private static final String MESSAGES_NAMESPACE = "http://www.canadapost.ca/ws/messages";

    private CanadaPostRateXml() {
    }

    @XmlRootElement(name = "mailing-scenario")
    @XmlType(propOrder = {"customerNumber", "parcel", "services", "originPostalCode", "destination"})
    static class MailingScenario {
        @XmlElement(name = "customer-number")
        String customerNumber;
        @XmlElement(name = "parcel-characteristics")
        Parcel parcel;
        @XmlElementWrapper
        @XmlElement(name = "service-code")
        List<String> services;
        @XmlElement(name = "origin-postal-code")
        String originPostalCode;
        Destination destination = new Destination();
    }

    @XmlType(propOrder = {"weight", "dimensions"})
    static class Parcel {
        BigDecimal weight;
        Dimensions dimensions = new Dimensions();
    }

    @XmlType(propOrder = {"length", "width", "height"})
    static class Dimensions {
        BigDecimal length;
        BigDecimal width;
        BigDecimal height;
    }

    static class Destination {
        Domestic domestic;
        @XmlElement(name = "united-states")
        UnitedStates unitedStates;
    }

    static class Domestic {
        @XmlElement(name = "postal-code")
        String postalCode;
    }

    static class UnitedStates {
        @XmlElement(name = "zip-code")
        String zipCode;
    }

    @XmlRootElement(name = "price-quotes")
    static class PriceQuotes {
        @XmlElement(name = "price-quote")
        List<PriceQuote> quotes = new ArrayList<>();
    }

    static class PriceQuote {
        @XmlElement(name = "service-code")
        String serviceCode;
        @XmlElement(name = "service-name")
        String serviceName;
        @XmlElement(name = "price-details")
        PriceDetails price;
    }

    static class PriceDetails {
        BigDecimal base;
        BigDecimal due;
    }

    @XmlRootElement(namespace = MESSAGES_NAMESPACE)
    static class Messages {
        @XmlElement(name = "message", namespace = MESSAGES_NAMESPACE)
        List<Message> messages = new ArrayList<>();
    }

    static class Message {
        @XmlElement(namespace = MESSAGES_NAMESPACE)
        String code;
        @XmlElement(namespace = MESSAGES_NAMESPACE)
        String description;
    }
}
