import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivilegedAction;
import java.util.Arrays;
import java.util.Set;
import javax.security.auth.Subject;

import com.salesmanager.core.business.modules.cms.impl.CmsAssetCache;
import org.infinispan.Cache;
import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.security.Security;

class ImportCmsCache {
    private static final Set<String> CACHE_NAMES = Set.of("StoreRepository", "FilesRepository", "DownlaodRepository");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: ImportCmsCache <export file> <staging directory>");
        }
        Path source = Path.of(args[0]);
        Path staging = Files.createDirectory(Path.of(args[1]));
        var subject = new Subject();
        try (var manager = Security.doAs(subject, (PrivilegedAction<DefaultCacheManager>) DefaultCacheManager::new);
             var input = open(source)) {
            String cacheName = input.readUTF();
            if (!CACHE_NAMES.contains(cacheName)) {
                throw new IOException("Unknown CMS cache: " + cacheName);
            }
            manager.defineConfiguration(cacheName, CmsAssetCache.configuration(staging.toString()));
            Cache<String, byte[]> cache = Security.doAs(subject,
                    (PrivilegedAction<Cache<String, byte[]>>) () -> manager.getCache(cacheName));
            var assets = new CmsAssetCache(cache);
            long exportSize = Files.size(source);
            int files = transfer(input, assets, exportSize, false);
            cache.stop();
            Security.doAs(subject, (Runnable) cache::start);
            try (var verification = open(source)) {
                verification.readUTF();
                transfer(verification, assets, exportSize, true);
            }
            System.out.printf("Imported and verified %d assets in %s%n", files, cacheName);
        }
    }

    private static DataInputStream open(Path source) throws IOException {
        return new DataInputStream(new BufferedInputStream(Files.newInputStream(source)));
    }

    private static int transfer(DataInputStream input, CmsAssetCache assets, long exportSize, boolean verify)
            throws IOException {
        int files = 0;
        while (input.readBoolean()) {
            String path = input.readUTF();
            String name = input.readUTF();
            int length = input.readInt();
            if (length < 0 || length > exportSize) {
                throw new IOException("Invalid asset length in export");
            }
            byte[] bytes = input.readNBytes(length);
            if (bytes.length != length) {
                throw new IOException("Truncated asset in export");
            }
            var folder = assets.folder(path);
            if (verify) {
                if (!Arrays.equals(bytes, folder.get(name))) {
                    throw new IOException("Asset verification failed: " + path + "/" + name);
                }
            } else if (name.isEmpty()) {
                folder.create();
            } else {
                folder.put(name, bytes);
            }
            if (!name.isEmpty()) {
                files++;
            }
        }
        if (input.read() != -1) {
            throw new IOException("Unexpected data after export records");
        }
        return files;
    }
}
