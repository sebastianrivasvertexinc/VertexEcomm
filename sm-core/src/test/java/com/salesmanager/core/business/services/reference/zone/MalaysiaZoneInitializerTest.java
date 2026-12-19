package com.salesmanager.core.business.services.reference.zone;

import com.salesmanager.core.business.repositories.reference.zone.ZoneRepository;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.utils.CacheUtils;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.reference.zone.ZoneDescription;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MalaysiaZoneInitializerTest {
    @Test
    void addsOnlyMissingStatesAndDescriptionsAndCanRunAgain() throws Exception {
        var countries = mock(CountryService.class);
        var languages = mock(LanguageService.class);
        var zones = mock(ZoneRepository.class);
        var cache = mock(CacheUtils.class);
        var country = new Country("MY");
        var en = new Language("en");
        en.setId(1);
        var fr = new Language("fr");
        fr.setId(2);
        when(countries.getByCode("MY")).thenReturn(country);
        when(languages.list()).thenReturn(List.of(en, fr));
        var existing = new Zone();
        existing.setCode("MY-14");
        existing.setCountry(country);
        existing.getDescriptions().add(new ZoneDescription(existing, en, "Saved Kuala Lumpur"));
        var saved = new ArrayList<>(List.of(existing));
        when(zones.findWithDescriptionsByCodeIn(anyList())).thenReturn(saved);
        when(zones.saveAll(anyList())).thenAnswer(call -> {
            List<Zone> changes = call.getArgument(0);
            changes.stream().filter(zone -> zone != existing).forEach(saved::add);
            return changes;
        });
        var initializer = new MalaysiaZoneInitializer(countries, languages, zones, cache);
        initializer.ensureZones();
        initializer.ensureZones();
        assertEquals(16, saved.size());
        assertEquals(16, saved.stream().map(Zone::getCode).distinct().count());
        assertTrue(saved.stream().allMatch(z -> z.getDescriptions().size() == 2));
        assertEquals("Saved Kuala Lumpur", existing.getDescriptions().getFirst().getName());
        verify(zones).saveAll(anyList());
        verify(cache).removeFromCache("ZONES_MY_en");
    }
}
