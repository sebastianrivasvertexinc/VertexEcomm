package com.salesmanager.core.business.services.reference.zone;

import com.salesmanager.core.business.repositories.reference.zone.ZoneRepository;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.utils.CacheUtils;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.reference.zone.ZoneDescription;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Add missing zones on both existing shops and new installations without replacing saved addresses. */
@Service
public class MalaysiaZoneInitializer {
    private final CountryService countries;
    private final LanguageService languages;
    private final ZoneRepository zones;
    private final CacheUtils cache;

    public MalaysiaZoneInitializer(CountryService countries, LanguageService languages, ZoneRepository zones, CacheUtils cache) {
        this.countries = countries;
        this.languages = languages;
        this.zones = zones;
        this.cache = cache;
    }

    @Transactional(rollbackFor = Exception.class)
    public void ensureZones() throws Exception {
        var country = countries.getByCode("MY");
        if (country == null) return;
        var locales = languages.list();
        var codes = Arrays.stream(MalaysiaState.values()).map(MalaysiaState::zoneCode).toList();
        var existing = zones.findWithDescriptionsByCodeIn(codes).stream()
                .collect(Collectors.toMap(Zone::getCode, Function.identity()));
        var changed = new ArrayList<Zone>();
        for (var state : MalaysiaState.values()) {
            var zone = existing.get(state.zoneCode());
            if (zone == null) {
                zone = new Zone();
                zone.setCode(state.zoneCode());
                zone.setCountry(country);
            } else if (!"MY".equals(zone.getCountry().getIsoCode())) {
                throw new IllegalStateException("Country mismatch for zone " + state.zoneCode());
            }
            int before = zone.getDescriptions().size();
            for (var language : locales) {
                if (zone.getDescriptions().stream().noneMatch(d -> d.getLanguage().getId().equals(language.getId()))) {
                    zone.getDescriptions().add(new ZoneDescription(zone, language, state.label()));
                }
            }
            if (zone.getDescriptions().size() != before) changed.add(zone);
        }
        if (changed.isEmpty()) return;
        zones.saveAll(changed);
        for (var language : locales) {
            cache.removeFromCache("ZONES_MY_" + language.getCode());
            cache.removeFromCache("ZONES_" + language.getCode());
        }
    }
}
