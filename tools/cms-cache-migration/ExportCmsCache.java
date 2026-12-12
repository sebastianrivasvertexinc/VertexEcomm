import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.PrivilegedAction;

import org.infinispan.Cache;
import org.infinispan.configuration.cache.ConfigurationBuilder;
import org.infinispan.manager.DefaultCacheManager;
import org.infinispan.security.Security;
import org.infinispan.tree.Node;
import org.infinispan.tree.TreeCacheFactory;

class ExportCmsCache {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: ExportCmsCache <copy of legacy .dat file> <export file>");
        }
        Path source = Path.of(args[0]).toAbsolutePath();
        String fileName = source.getFileName().toString();
        if (!fileName.endsWith(".dat") || !Files.isRegularFile(source)) {
            throw new IllegalArgumentException("Expected a copy of a legacy .dat file: " + source);
        }
        String cacheName = fileName.substring(0, fileName.length() - 4);

        var configuration = new ConfigurationBuilder().persistence().passivation(false)
                .addSingleFileStore().segmented(false).location(source.getParent().toString())
                .preload(false).shared(false).invocationBatching().enable().build();
        try (var manager = Security.doAs(null, (PrivilegedAction<DefaultCacheManager>) DefaultCacheManager::new)) {
            manager.defineConfiguration(cacheName, configuration);
            Cache<String, byte[]> cache = Security.doAs(null,
                    (PrivilegedAction<Cache<String, byte[]>>) () -> manager.getCache(cacheName));
            var tree = new TreeCacheFactory().createTreeCache(cache);
            try (var output = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)))) {
                output.writeUTF(cacheName);
                int files = export(tree.getRoot(), output);
                output.writeBoolean(false);
                System.out.printf("Exported %d assets from %s%n", files, cacheName);
            }
        }
    }

    private static int export(Node<String, byte[]> node, DataOutputStream output) throws Exception {
        String path = node.getFqn().toString();
        write(output, path, "", new byte[0]);
        int files = 0;
        for (var asset : node.getData().entrySet()) {
            write(output, path, asset.getKey(), asset.getValue());
            files++;
        }
        for (var child : node.getChildren()) {
            files += export(child, output);
        }
        return files;
    }

    private static void write(DataOutputStream output, String path, String name, byte[] bytes) throws Exception {
        output.writeBoolean(true);
        output.writeUTF(path);
        output.writeUTF(name);
        output.writeInt(bytes.length);
        output.write(bytes);
    }
}
