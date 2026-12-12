package com.salesmanager.core.business.modules.integration.shipping.impl.canadapost;

import com.salesmanager.core.business.services.common.IntegrationHttpClient;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.shipping.PackageDetails;
import com.salesmanager.core.model.shipping.ShippingConfiguration;
import com.salesmanager.core.model.shipping.ShippingOption;
import com.salesmanager.core.model.shipping.ShippingOrigin;
import com.salesmanager.core.model.shipping.ShippingQuote;
import com.salesmanager.core.model.system.CustomIntegrationConfiguration;
import com.salesmanager.core.model.system.IntegrationConfiguration;
import com.salesmanager.core.model.system.IntegrationModule;
import com.salesmanager.core.modules.integration.IntegrationException;
import com.salesmanager.core.modules.integration.shipping.model.ShippingQuoteModule;
import jakarta.xml.bind.JAXBContext;
import jakarta.xml.bind.JAXBException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class CanadaPostShippingQuote implements ShippingQuoteModule {
    private static final String MEDIA_TYPE = "application/vnd.cpc.ship.rate-v4+xml";
    private static final BigDecimal CENTIMETRES_PER_INCH = new BigDecimal("2.54");
    private static final BigDecimal KILOGRAMS_PER_POUND = new BigDecimal("0.453592");

    private final URI productionUrl;
    private final URI developmentUrl;
    private final JAXBContext xml;

    public CanadaPostShippingQuote() throws JAXBException {
        this(URI.create("https://soa-gw.canadapost.ca/rs/ship/price"),
                URI.create("https://ct.soa-gw.canadapost.ca/rs/ship/price"));
    }

    CanadaPostShippingQuote(URI productionUrl, URI developmentUrl) throws JAXBException {
        this.productionUrl = productionUrl;
        this.developmentUrl = developmentUrl;
        xml = JAXBContext.newInstance(CanadaPostRateXml.MailingScenario.class,
                CanadaPostRateXml.PriceQuotes.class, CanadaPostRateXml.Messages.class);
    }

    @Override
    public void validateModuleConfiguration(IntegrationConfiguration configuration, MerchantStore store)
            throws IntegrationException {
        Map<String, String> keys = configuration.getIntegrationKeys();
        List<String> missing = List.of("username", "password", "account", "apikey").stream()
                .filter(key -> keys == null || StringUtils.isBlank(keys.get(key)))
                .toList();
        if (!missing.isEmpty()) {
            IntegrationException error = new IntegrationException(IntegrationException.ERROR_VALIDATION_SAVE);
            error.setErrorFields(missing);
            throw error;
        }
    }

    @Override
    public CustomIntegrationConfiguration getCustomModuleConfiguration(MerchantStore store) {
        return null;
    }

    @Override
    public List<ShippingOption> getShippingQuotes(ShippingQuote quote, List<PackageDetails> packages,
            BigDecimal orderTotal, Delivery delivery, ShippingOrigin origin, MerchantStore store,
            IntegrationConfiguration configuration, IntegrationModule module,
            ShippingConfiguration shippingConfiguration, Locale locale) throws IntegrationException {
        Validate.notNull(store, "MerchantStore is null");
        Validate.notNull(shippingConfiguration, "Module Canadapost is not configured");
        Validate.notNull(packages, "Packages are null");
        Validate.notNull(delivery, "Delivery is null");
        Validate.notNull(origin, "Origin is null");
        Validate.notNull(origin.getPostalCode(), "Origin postal code is null");
        if (StringUtils.isBlank(delivery.getPostalCode())) {
            return null;
        }

        String country = delivery.getCountry().getIsoCode();
        if (!"CA".equals(country) && !"US".equals(country)) {
            throw new IntegrationException("Canadapost Not configured for shipping in country " + country);
        }
        boolean domestic = "CA".equals(country);
        Map<String, String> keys = configuration.getIntegrationKeys();
        Map<String, List<String>> options = configuration.getIntegrationOptions();
        if (keys == null) {
            throw new IntegrationException("Canadapost missing configuration keys");
        }
        if (options == null) {
            throw new IntegrationException("Canadapost missing configuration options");
        }
        for (String key : List.of("username", "password", "account")) {
            if (StringUtils.isBlank(keys.get(key))) {
                throw new IntegrationException("Canadapost missing configuration key " + key);
            }
        }
        List<String> services = options.get(domestic ? "services-domestic" : "services-usa");
        if (services == null || services.isEmpty()) {
            throw new IntegrationException("Canadapost selected " + (domestic ? "domestic" : "USA")
                    + " services are missing");
        }

        CanadaPostRateXml.MailingScenario request = new CanadaPostRateXml.MailingScenario();
        request.customerNumber = keys.get("account");
        request.originPostalCode = normalizePostalCode(origin.getPostalCode());
        request.services = services;
        if (domestic) {
            request.destination.domestic = new CanadaPostRateXml.Domestic();
            request.destination.domestic.postalCode = normalizePostalCode(delivery.getPostalCode());
        } else {
            request.destination.unitedStates = new CanadaPostRateXml.UnitedStates();
            request.destination.unitedStates.zipCode = delivery.getPostalCode().trim();
        }

        URI endpoint = "PROD".equals(configuration.getEnvironment()) ? productionUrl : developmentUrl;
        String credentials = keys.get("username") + ":" + keys.get("password");
        String authorization = "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        Map<String, ShippingOption> totals = new LinkedHashMap<>();
        try {
            for (PackageDetails pack : packages) {
                request.parcel = toParcel(pack, store);
                for (CanadaPostRateXml.PriceQuote rate : requestRates(endpoint, authorization, request).quotes) {
                    ShippingOption option = totals.get(rate.serviceCode);
                    if (option == null) {
                        option = new ShippingOption();
                        option.setOptionCode(rate.serviceCode);
                        option.setOptionName(rate.serviceName);
                        option.setOptionPrice(shippingConfiguration.isTaxOnShipping() ? rate.price.due : rate.price.base);
                        totals.put(rate.serviceCode, option);
                    } else {
                        // Preserve the existing aggregation rule for additional packages.
                        option.setOptionPrice(option.getOptionPrice().add(rate.price.due));
                    }
                }
            }
        } catch (IOException | JAXBException e) {
            IntegrationException error = new IntegrationException("Canada Post rating request failed", e);
            error.setErrorCode(IntegrationException.TRANSACTION_EXCEPTION);
            throw error;
        }
        return new ArrayList<>(totals.values());
    }

    private CanadaPostRateXml.PriceQuotes requestRates(URI endpoint, String authorization,
            CanadaPostRateXml.MailingScenario request) throws JAXBException, IOException, IntegrationException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        xml.createMarshaller().marshal(request, payload);

        HttpPost post = new HttpPost(endpoint);
        post.setHeader(HttpHeaders.AUTHORIZATION, authorization);
        post.setHeader(HttpHeaders.ACCEPT, MEDIA_TYPE);
        post.setHeader(HttpHeaders.ACCEPT_LANGUAGE, "en-CA");
        post.setEntity(new ByteArrayEntity(payload.toByteArray(), ContentType.create(MEDIA_TYPE)));

        Object reply = IntegrationHttpClient.CLIENT.execute(post, response -> {
            int status = response.getCode();
            if (response.getEntity() == null) {
                throw new IOException("Canada Post returned an empty response (HTTP " + status + ")");
            }
            try (var body = response.getEntity().getContent()) {
                Object result = xml.createUnmarshaller().unmarshal(body);
                if (result instanceof CanadaPostRateXml.Messages
                        || status >= HttpStatus.SC_SUCCESS && status < HttpStatus.SC_REDIRECTION) {
                    return result;
                }
                throw new IOException("Canada Post returned HTTP " + status);
            } catch (JAXBException e) {
                throw new IOException("Invalid Canada Post XML response (HTTP " + status + ")", e);
            }
        });
        if (reply instanceof CanadaPostRateXml.PriceQuotes rates) {
            for (CanadaPostRateXml.PriceQuote rate : rates.quotes) {
                if (StringUtils.isBlank(rate.serviceCode) || rate.price == null
                        || rate.price.base == null || rate.price.due == null) {
                    throw new IOException("Canada Post returned an incomplete price quote");
                }
            }
            return rates;
        }
        if (reply instanceof CanadaPostRateXml.Messages messages) {
            String message = messages.messages.stream()
                    .map(error -> error.code + " - " + error.description)
                    .collect(Collectors.joining(" "));
            IntegrationException error = new IntegrationException(IntegrationException.TRANSACTION_EXCEPTION, message);
            error.setMessageCode(message);
            throw error;
        }
        throw new IOException("Canada Post returned an unexpected XML response");
    }

    private static CanadaPostRateXml.Parcel toParcel(PackageDetails pack, MerchantStore store) {
        CanadaPostRateXml.Parcel parcel = new CanadaPostRateXml.Parcel();
        BigDecimal dimensionMultiplier = "CM".equals(store.getSeizeunitcode()) ? null : CENTIMETRES_PER_INCH;
        BigDecimal weightMultiplier = "KG".equals(store.getWeightunitcode()) ? null : KILOGRAMS_PER_POUND;
        parcel.weight = metricValue(pack.getShippingWeight(), weightMultiplier);
        parcel.dimensions.length = metricValue(pack.getShippingLength(), dimensionMultiplier);
        parcel.dimensions.width = metricValue(pack.getShippingWidth(), dimensionMultiplier);
        parcel.dimensions.height = metricValue(pack.getShippingHeight(), dimensionMultiplier);
        return parcel;
    }

    private static BigDecimal metricValue(double value, BigDecimal multiplier) {
        BigDecimal decimal = BigDecimal.valueOf(value);
        return multiplier == null ? decimal : decimal.multiply(multiplier).setScale(0, RoundingMode.CEILING);
    }

    private static String normalizePostalCode(String value) {
        return value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }
}
