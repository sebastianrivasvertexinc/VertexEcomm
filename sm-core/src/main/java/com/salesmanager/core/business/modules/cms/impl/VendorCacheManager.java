package com.salesmanager.core.business.modules.cms.impl;

import java.security.PrivilegedAction;
import javax.security.auth.Subject;

import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.manager.EmbeddedCacheManager;
import org.infinispan.security.Security;

public class VendorCacheManager {

  private final EmbeddedCacheManager manager;

  private static final class Holder {
    private static final VendorCacheManager INSTANCE = new VendorCacheManager();
  }

  private VendorCacheManager() {

    manager = withSubject(DefaultCacheManager::new);
  }


  public static VendorCacheManager getInstance() {
    return Holder.INSTANCE;
  }


  public EmbeddedCacheManager getManager() {
    return manager;
  }

  static <T> T withSubject(PrivilegedAction<T> action) {
    // Infinispan 14 falls back to Subject.getSubject on Java 25 when no subject is bound.
    Subject subject = Subject.current();
    return Security.doAs(subject == null ? new Subject() : subject, action);
  }

}
