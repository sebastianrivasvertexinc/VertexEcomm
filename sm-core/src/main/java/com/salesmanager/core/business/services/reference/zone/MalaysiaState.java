package com.salesmanager.core.business.services.reference.zone;

import com.salesmanager.core.model.reference.zone.Zone;
import org.apache.commons.lang3.StringUtils;

import java.util.Locale;

/** Domestic states and federal territories from https://sdk.myinvois.hasil.gov.my/codes/state-codes/ */
public enum MalaysiaState {
    JOHOR("01", "Johor"),
    KEDAH("02", "Kedah"),
    KELANTAN("03", "Kelantan"),
    MELAKA("04", "Melaka"),
    NEGERI_SEMBILAN("05", "Negeri Sembilan"),
    PAHANG("06", "Pahang"),
    PULAU_PINANG("07", "Pulau Pinang"),
    PERAK("08", "Perak"),
    PERLIS("09", "Perlis"),
    SELANGOR("10", "Selangor"),
    TERENGGANU("11", "Terengganu"),
    SABAH("12", "Sabah"),
    SARAWAK("13", "Sarawak"),
    KUALA_LUMPUR("14", "Kuala Lumpur"),
    LABUAN("15", "Labuan"),
    PUTRAJAYA("16", "Putrajaya");

    private final String code;
    private final String label;

    MalaysiaState(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String label() { return label; }
    public String zoneCode() { return "MY-" + code; }
    public String invoiceCode() { return "VRBL:MY:" + code; }

    public static MalaysiaState find(String value) {
        if (StringUtils.isBlank(value)) return null;
        String key = StringUtils.normalizeSpace(value).toUpperCase(Locale.ROOT)
                .replaceFirst("^(WILAYAH PERSEKUTUAN |W[.]?P[.]? |FEDERAL TERRITORY OF )", "");
        if ("MALACCA".equals(key)) return MELAKA;
        if ("PENANG".equals(key)) return PULAU_PINANG;
        for (var state : values()) {
            if (state.zoneCode().equals(key) || state.invoiceCode().equals(key)
                    || state.code.equals(key) || state.label.equalsIgnoreCase(key)) return state;
        }
        return null;
    }

    public static MalaysiaState resolve(Zone zone, String state, String city) {
        if (zone != null) {
            var selected = find(zone.getCode());
            return selected != null ? selected : find(zone.getName());
        }
        if (StringUtils.isNotBlank(state)) return find(state);
        // Older merchant records sometimes contain only the federal territory's city.
        if (StringUtils.equalsAnyIgnoreCase(StringUtils.trim(city), "Kuala Lumpur", "Labuan", "Putrajaya")) {
            return find(city);
        }
        return null;
    }
}
