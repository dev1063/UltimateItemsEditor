package at.dumphey.itemeditor.itemeditor.storage;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

/** Only authoring files. Never export caches, generated packs, JARs, backups or arbitrary paths. */
final class BackupAssets {
    private static final int LIMIT = 64 * 1024 * 1024, SINGLE = 12 * 1024 * 1024, COUNT = 4096;
    private static final Set<String> ROOT = Set.of("config.yml","armory.yml","armor-sets.yml",
            "custom-enchantments.yml","palettes.yml");
    private static final Set<String> DIRS = Set.of("customitems","consumables","rules","palettes","enchantsstyle","messages");
    private static final Pattern FILE = Pattern.compile("[a-zA-Z0-9_-][a-zA-Z0-9_ .-]{0,119}\\.yml");
    private static final Pattern MODEL = Pattern.compile("textures/(?:textures/[a-z0-9_-]+\\.png(?:\\.mcmeta)?"
            + "|models/[a-z0-9_-]+(?:\\.(?:bbmodel|obj|json|settings\\.json)|/(?:texture\\.png(?:\\.mcmeta)?|model(?:-settings)?\\.json)))");

    private static boolean valid(String name) {
        if (name.length() > 200 || name.contains("..")) return false;
        int split = name.indexOf('/');
        return ROOT.contains(name) || MODEL.matcher(name).matches()
                || split > 0 && DIRS.contains(name.substring(0,split)) && FILE.matcher(name.substring(split+1)).matches();
    }

    static Map<String,byte[]> collect(Path root, boolean textures) throws IOException {
        Map<String,byte[]> entries = new TreeMap<>();
        long bytes = 0;
        List<Path> paths = new ArrayList<>();
        for (String file : ROOT) paths.add(root.resolve(file));
        List<String> dirs = new ArrayList<>(DIRS);
        if (textures) dirs.add("textures");
        for (String name : dirs) {
            Path folder = root.resolve(name);
            if (Files.notExists(folder, LinkOption.NOFOLLOW_LINKS)) continue;
            if (!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid directory " + folder);
            try (var stream = Files.walk(folder, name.equals("textures") ? 3 : 1)) {
                var files = stream.iterator();
                while (files.hasNext()) {
                    Path path = files.next();
                    String relative = root.relativize(path).toString().replace(File.separatorChar,'/');
                    if (valid(relative)) paths.add(path);
                    if (paths.size() > COUNT + ROOT.size()) throw new IOException("Too many backup files");
                }
            }
        }
        for (Path path : paths) {
            if (Files.notExists(path,LinkOption.NOFOLLOW_LINKS)) continue;
            if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid source " + path);
            String key = root.relativize(path).toString().replace(File.separatorChar,'/');
            try (var in = Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)) {
                byte[] data = in.readNBytes(SINGLE + 1);
                if (data.length > SINGLE || (bytes += data.length) > LIMIT || entries.size() >= COUNT)
                    throw new IOException("Backup asset limit at " + key);
                entries.put(key,data);
            }
        }
        return entries;
    }

    private static byte[] digest(String name, byte[] data) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            hash.update(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            hash.update((byte)0);
            return hash.digest(data);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    static void write(DataOutputStream out,Map<String,byte[]> entries) throws IOException {
        if (entries.size() > COUNT) throw new IOException("Too many assets");
        out.writeInt(entries.size());
        long total = 0;
        for (var entry : entries.entrySet()) {
            String name = entry.getKey();
            byte[] data = entry.getValue();
            if (!valid(name) || data.length > SINGLE || (total += data.length) > LIMIT)
                throw new IOException("Invalid asset " + name);
            out.writeUTF(name);
            out.writeInt(data.length);
            out.write(digest(name,data));
            out.write(data);
        }
    }

    static Map<String,byte[]> read(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > COUNT) throw new IOException("Invalid asset count");
        Map<String,byte[]> entries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        long total = 0;
        for (int i = 0; i < count; i++) {
            String name = in.readUTF();
            int len = in.readInt();
            if (!valid(name) || entries.containsKey(name) || len < 0 || len > SINGLE || (total += len) > LIMIT)
                throw new IOException("Invalid or duplicate asset");
            byte[] expected = new byte[32], data = new byte[len];
            in.readFully(expected);
            in.readFully(data);
            if (!MessageDigest.isEqual(expected,digest(name,data))) throw new IOException("Corrupt asset " + name);
            entries.put(name,data);
        }
        return entries;
    }

    record Result(int added, int skipped) {}
    static Result install(Path root, Map<String,byte[]> files) throws IOException {
        int added = 0;
        if (!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid restore root");
        for (var file : files.entrySet()) {
            if (!valid(file.getKey())) throw new IOException("Invalid restore path");
            Path target = root.resolve(file.getKey());
            Path parent = root;
            for (Path dir : root.relativize(target.getParent())) {
                parent = parent.resolve(dir);
                if (Files.notExists(parent,LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(parent);
                if (!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid restore directory");
            }
            if (Files.exists(target,LinkOption.NOFOLLOW_LINKS)) continue;
            Path tmp = Files.createTempFile(parent,"uie-restore-", ".tmp");
            try {
                Files.write(tmp,file.getValue());
                Files.move(tmp,target);
                added++;
            } finally { Files.deleteIfExists(tmp); }
        }
        return new Result(added,files.size()-added);
    }
}
