package com.salesmanager.core.business.modules.cms.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContentCacheJavaCompatibilityTest {

    @Test
    void keepsLegacyStoreIntactWhenMigrationIsMissing(@TempDir Path directory) throws Exception {
        byte[] contents = {1, 2, 3};
        Path legacy = Files.write(directory.resolve("StoreRepository.dat"), contents);

        assertThrows(IllegalStateException.class,
                () -> new StoreCacheManagerImpl(directory.toString(), "assets"));
        assertArrayEquals(contents, Files.readAllBytes(legacy));
    }

    @Test
    void storesAndReadsAssetsInTheFileBackedCache(@TempDir Path directory) {
        StoreCacheManagerImpl manager = new StoreCacheManagerImpl(directory.toString(), "assets");
        byte[] image = {1, 2, 3};
        var cache = manager.getManager().getCache("StoreRepository");
        try {
            var assets = manager.getAssetCache();
            assets.folder("/assets/store/sku").put("image.png", image);
            assets.folder("assets/other/sku").put("image.png", image);
            var secondManager = new StoreCacheManagerImpl(directory.resolve(".").toString(), "assets");
            assertArrayEquals(image, secondManager.getAssetCache().folder("assets/store/sku").get("image.png"));
            cache.stop();
            VendorCacheManager.withSubject(() -> {
                cache.start();
                return null;
            });

            assertArrayEquals(image, assets.folder("assets/store/sku").get("image.png"));
            assertEquals(Set.of("image.png"), assets.folder("assets/store/sku").fileNames());
            assets.folder("assets/store").removeAll();
            assertNull(assets.folder("assets/store/sku").get("image.png"));
            assertArrayEquals(image, assets.folder("assets/other/sku").get("image.png"));
        } finally {
            cache.stop();
        }
    }
}
