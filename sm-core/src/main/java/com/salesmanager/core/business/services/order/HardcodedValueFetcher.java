package com.salesmanager.core.business.services.order;
import com.salesmanager.core.model.merchant.MerchantStore;
import org.apache.commons.lang3.StringUtils;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class HardcodedValueFetcher {

    private static JSONObject data; // JSON object to store file contents in memory
    private static final Path filePath = Files.notExists(Path.of("eInvoicing.cfg"))
            ? Path.of("sm-shop", "eInvoicing.cfg") : Path.of("eInvoicing.cfg");
    private static final String DEFAULT_ACCOUNT = "Vertex Inc - End2End";

    // Static block to load JSON data into memory
    static {
        try (BufferedReader reader = new BufferedReader(new FileReader(filePath.toFile()))) {
            StringBuilder jsonContent = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                jsonContent.append(line);
            }
            data = new JSONObject(jsonContent.toString()); // Parse JSON data
        } catch (IOException e) {
            System.err.println("Error reading JSON file: " + e.getMessage());
            data = new JSONObject(); // Initialize empty JSON object on error
        }
    }

    /**
     * Retrieves the hardcoded value for the given code and type.
     *
     * @param code The code to look up.
     * @param type The type to look up.
     * @return The corresponding value as a String, or a default message if not found.
     */
    public static String getHardcodedValue(String code, String type) {
        JSONObject accountData = data.optJSONObject(DEFAULT_ACCOUNT);
        JSONObject countries = accountData == null ? data : accountData;
        JSONObject countryData = countries.optJSONObject(code);
        return countryData != null && countryData.has(type) ? countryData.getString(type) : "";
    }

    public static String configuredSellerVat(String country) {
        if (StringUtils.isBlank(country)) {
            return null;
        }
        return StringUtils.trimToNull(getHardcodedValue(country.toUpperCase(Locale.ROOT), "AccountingSupplierPartyVAT"));
    }

    public static String checkoutTestValue(String country, String field) {
        JSONObject account = data.optJSONObject(DEFAULT_ACCOUNT);
        JSONObject defaults = account == null ? null : account.optJSONObject("CHECKOUT_TEST_DEFAULTS");
        JSONObject values = defaults == null ? null : defaults.optJSONObject(country);
        return values == null ? "" : values.optString(field);
    }

    public static String sellerVat(MerchantStore store) {
        return StringUtils.isNotBlank(store.getVatNumber()) ? store.getVatNumber().trim()
                : configuredSellerVat(store.getCountry() == null ? null : store.getCountry().getIsoCode());
    }


}
