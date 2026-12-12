package com.salesmanager.core.business.modules.cms.impl;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivilegedAction;

import org.infinispan.Cache;
import org.infinispan.manager.EmbeddedCacheManager;

public abstract class CacheManagerImpl implements CacheManager {

  protected String location;
  private CmsAssetCache assetCache;

  protected void init(String namedCache, String locationFolder) {
    location = locationFolder;
    Path previousStore = Path.of(location).resolve(namedCache + ".dat");
    Path storeDirectory = previousStore.getParent().resolve("infinispan14");
    if (Files.exists(previousStore) && !Files.exists(storeDirectory.resolve(previousStore.getFileName()))) {
      throw new IllegalStateException("Migrate the legacy CMS cache before starting: " + previousStore
          + " (see CMS cache upgrade in README.md)");
    }
    EmbeddedCacheManager manager = getManager();
    manager.defineConfiguration(namedCache, CmsAssetCache.configuration(storeDirectory.toString()));
    Cache<String, byte[]> cache = VendorCacheManager.withSubject(
        (PrivilegedAction<Cache<String, byte[]>>) () -> manager.getCache(namedCache));
    assetCache = new CmsAssetCache(cache);
  }

  @Override
  public EmbeddedCacheManager getManager() {
    return VendorCacheManager.getInstance().getManager();
  }

  @Override
  public CmsAssetCache getAssetCache() {
    return assetCache;
  }
}
