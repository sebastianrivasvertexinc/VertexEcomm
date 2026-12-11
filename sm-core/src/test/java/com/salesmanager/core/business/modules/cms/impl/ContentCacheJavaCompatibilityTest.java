package com.salesmanager.core.business.modules.cms.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContentCacheJavaCompatibilityTest {

    @Test
    @SuppressWarnings("unchecked")
    void storesAndReadsAssetsInTheFileBackedCache(@TempDir Path directory) {
        StoreCacheManagerImpl manager = new StoreCacheManagerImpl(directory.toString(), "assets");

        var tree = manager.getTreeCache();
        assertNotNull(tree);
        try {
            tree.put("/assets", "image.png", "sample asset");
            assertEquals("sample asset", tree.get("/assets", "image.png"));
        } finally {
            manager.getManager().getCache("StoreRepository").stop();
        }
    }
}
