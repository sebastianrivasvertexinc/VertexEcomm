package com.salesmanager.core.business.modules.cms.impl;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.infinispan.Cache;
import org.infinispan.configuration.cache.Configuration;
import org.infinispan.configuration.cache.ConfigurationBuilder;

public final class CmsAssetCache {

  private static final char FILE_SEPARATOR = '\0';
  private final Cache<String, byte[]> cache;

  public CmsAssetCache(Cache<String, byte[]> cache) {
    this.cache = cache;
  }

  public static Configuration configuration(String location) {
    return new ConfigurationBuilder().persistence().passivation(false)
        .addSingleFileStore().segmented(false).location(location)
        .preload(false).shared(false).build();
  }

  public Folder folder(String path) {
    if (path.indexOf(FILE_SEPARATOR) >= 0) {
      throw new IllegalArgumentException("A CMS folder path cannot contain a NUL character");
    }
    return new Folder(path.replaceAll("/+", "/").replaceAll("^/|/$", ""));
  }

  public final class Folder {
    private final String path;

    private Folder(String path) {
      this.path = path;
    }

    public void create() {
      cache.putIfAbsent(key(""), new byte[0]);
    }

    public byte[] get(String name) {
      return cache.get(key(name));
    }

    public void put(String name, byte[] bytes) {
      cache.put(key(name), bytes);
    }

    public void remove(String name) {
      cache.remove(key(name));
    }

    public Set<String> fileNames() {
      String prefix = key("");
      try (Stream<String> keys = cache.keySet().stream()) {
        return keys.filter(key -> key.startsWith(prefix) && key.length() > prefix.length())
            .map(key -> key.substring(prefix.length()))
            .collect(Collectors.toCollection(LinkedHashSet::new));
      }
    }

    public Set<Folder> children() {
      String prefix = path.isEmpty() ? "" : path + "/";
      try (Stream<String> keys = cache.keySet().stream()) {
        Set<String> paths = keys.map(key -> key.substring(0, key.indexOf(FILE_SEPARATOR)))
            .filter(child -> child.startsWith(prefix) && child.length() > prefix.length())
            .map(child -> child.substring(prefix.length()).split("/", 2)[0])
            .collect(Collectors.toCollection(LinkedHashSet::new));
        return paths.stream().map(child -> folder(prefix + child))
            .collect(Collectors.toCollection(LinkedHashSet::new));
      }
    }

    public void removeAll() {
      String prefix = path + "/";
      String files = key("");
      try (Stream<String> keys = cache.keySet().stream()) {
        keys.filter(key -> path.isEmpty() || key.startsWith(prefix) || key.startsWith(files))
            .toList().forEach(cache::remove);
      }
    }

    private String key(String name) {
      return path + FILE_SEPARATOR + Objects.requireNonNull(name, "CMS asset name");
    }
  }
}
