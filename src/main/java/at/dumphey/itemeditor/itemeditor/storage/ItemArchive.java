package at.dumphey.itemeditor.itemeditor.storage;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Versioned, bounded container. No paths from the archive are extracted. */
final class ItemArchive {
    private static final String MAGIC = "UltimateItemsEditor/items/1";
    private static final String V2 = "UltimateItemsEditor/items/2";
    record Snapshot(List<byte[]> items, Map<String,byte[]> assets, int version) {}
    private static final int MAX_COUNT = 100000;
    private static final long MAX_BYTES = 128L * 1024 * 1024;

    private static Path resolve(Path dir, String id) throws IOException {
        if (!id.matches("[A-Za-z0-9_-]{1,80}")) throw new IOException("Invalid backup ID");
        Files.createDirectories(dir);
        if (Files.isSymbolicLink(dir)) throw new IOException("Invalid backups directory");
        return dir.resolve(id + ".uie");
    }

    interface Source { byte[] get(String name) throws IOException; }

    static void write(Path dir, String id, List<String> names, Source source) throws IOException {
        write(dir,id,names,source,Map.of());
    }

    static void write(Path dir, String id, List<String> names, Source source, Map<String,byte[]> assets) throws IOException {
        Path target = resolve(dir, id);
        if ((names.isEmpty() && assets.isEmpty()) || names.size() > MAX_COUNT) throw new IOException("Invalid item count");
        Path tmp = Files.createTempFile(dir, "uie-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(tmp))))) {
                out.writeUTF(V2);
                out.writeInt(names.size());
                long total = 0;
                for (String name : names) {
                    byte[] data = ItemFiles.encode(ItemFiles.payload(source.get(name)));
                    if ((total += data.length) > MAX_BYTES) throw new IOException("Backup exceeds 128 MiB");
                    out.writeInt(data.length);
                    out.write(data);
                }
                BackupAssets.write(out,assets);
            }
            Files.move(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    static List<byte[]> read(Path dir, String id) throws IOException {
        return snapshot(dir,id).items();
    }

    static Snapshot snapshot(Path dir, String id) throws IOException {
        Path file = resolve(dir, id);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES * 2)
            throw new IOException("Backup not found or too large");
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(
                new BufferedInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS))))) {
            String magic = in.readUTF();
            boolean v2 = V2.equals(magic);
            if (!v2 && !MAGIC.equals(magic)) throw new IOException("Unknown backup version");
            int count = in.readInt();
            if (count < (v2 ? 0 : 1) || count > MAX_COUNT) throw new IOException("Invalid item count");
            List<byte[]> records = new ArrayList<>();
            long total = 0;
            for (int i = 0; i < count; i++) {
                int n = in.readInt();
                if (n <= 0 || n > ItemFiles.MAX_PAYLOAD + 256 || (total += n) > MAX_BYTES)
                    throw new IOException("Invalid item length");
                byte[] record = new byte[n];
                in.readFully(record);
                String payload = ItemFiles.payload(record);
                if (!Arrays.equals(record, ItemFiles.encode(payload))) throw new IOException("Invalid item record");
                records.add(record);
            }
            Map<String,byte[]> assets = v2 ? BackupAssets.read(in) : Map.of();
            if (count == 0 && assets.isEmpty()) throw new IOException("Empty backup");
            if (in.read() != -1) throw new IOException("Unexpected backup data");
            return new Snapshot(records,assets,v2 ? 2 : 1);
        }
    }

    static List<String> list(Path dir) throws IOException {
        resolve(dir, "list");
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "*.uie")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.matches("[A-Za-z0-9_-]{1,80}\\.uie") && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    names.add(name.substring(0, name.length() - 4));
            }
        }
        names.sort(Comparator.reverseOrder());
        return names;
    }
}
