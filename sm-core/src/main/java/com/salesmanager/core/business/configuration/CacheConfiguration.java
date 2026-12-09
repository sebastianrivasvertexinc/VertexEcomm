package com.salesmanager.core.business.configuration;

import java.time.Duration;
import javax.cache.CacheManager;
import org.ehcache.config.builders.CacheConfigurationBuilder;
import org.ehcache.config.builders.ExpiryPolicyBuilder;
import org.ehcache.config.builders.ResourcePoolsBuilder;
import org.ehcache.jsr107.Eh107Configuration;
import org.ehcache.jsr107.EhcacheCachingProvider;

import org.springframework.cache.jcache.JCacheCache;
import org.springframework.cache.jcache.JCacheCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CacheConfiguration {

    private static final String OBJECT_CACHE = "com.shopizer.OBJECT_CACHE";

    @Bean(destroyMethod = "close")
    CacheManager serviceJCacheManager() {
        CacheManager manager = new EhcacheCachingProvider().getCacheManager();
        createCache(manager, OBJECT_CACHE, 10000, Duration.ofMinutes(20));
        createCache(manager, "store", 1000, Duration.ofMinutes(2));
        createCache(manager, "countriesMap", 500, Duration.ofMinutes(2));
        createCache(manager, "countrByCode", 300, Duration.ofMinutes(2));
        createCache(manager, "zoneByCode", 800, Duration.ofMinutes(2));
        createCache(manager, "languageByCode", 50, Duration.ofMinutes(2));
        return manager;
    }

    @Bean
    JCacheCache serviceCache(CacheManager serviceJCacheManager) {
        return new JCacheCache(serviceJCacheManager.getCache(OBJECT_CACHE, Object.class, Object.class));
    }

    @Bean
    JCacheCacheManager serviceCacheManager(CacheManager serviceJCacheManager) {
        return new JCacheCacheManager(serviceJCacheManager);
    }

    private static void createCache(CacheManager manager, String name, long size, Duration ttl) {
        manager.createCache(name, Eh107Configuration.fromEhcacheCacheConfiguration(
                CacheConfigurationBuilder.newCacheConfigurationBuilder(Object.class, Object.class,
                        ResourcePoolsBuilder.heap(size)).withExpiry(ExpiryPolicyBuilder.timeToLiveExpiration(ttl)).build()));
    }
}
