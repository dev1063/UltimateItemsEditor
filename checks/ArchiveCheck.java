package at.dumphey.itemeditor.itemeditor.storage;

import java.util.*;
import java.nio.file.*;
import java.io.*;

public class ArchiveCheck {
    // A serializable stand-in permits a storage round trip without a running Bukkit server.
    public static final class TestStack extends org.bukkit.inventory.ItemStack implements Serializable {
        final String marker = "test-stack";
    }
    interface Operation { void run() throws IOException; }
    static void reject(Operation op) throws IOException {
        try { op.run(); throw new AssertionError("Expected failure"); }
        catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("uie-test");
        SerializedItem original = new SerializedItem("espada", new TestStack(), "armas");
        String payload = ItemStorage.serializeItem(original);
        ItemArchive.write(dir, "single", Collections.singletonList("espada"), name -> ItemFiles.encode(payload));
        SerializedItem restored = ItemStorage.deserializeItem(ItemFiles.payload(ItemArchive.read(dir,"single").get(0)));
        if (!"espada".equals(restored.getName()) || !"armas".equals(restored.getCategory())
                || !"test-stack".equals(((TestStack) restored.getItemStack()).marker)) throw new AssertionError();
        Files.delete(dir.resolve("single.uie"));
        System.out.println("Storage serialization and category round trip OK");
        List<String> names = new ArrayList<>();
        for (int i=0; i<2000; i++) names.add("item_" + i);
        ItemArchive.write(dir, "test", names, ItemFiles::encode);
        List<byte[]> records = ItemArchive.read(dir,"test");
        if (records.size()!=names.size()) throw new AssertionError();
        for (int i=0; i<names.size(); i++)
            if (!ItemFiles.payload(records.get(i)).equals(names.get(i))) throw new AssertionError();
        if (!ItemArchive.list(dir).equals(Collections.singletonList("test"))) throw new AssertionError();
        Path file = dir.resolve("test.uie");
        byte[] bytes = Files.readAllBytes(file);
        reject(() -> ItemArchive.write(dir,"test",Collections.singletonList("x"),ItemFiles::encode));
        if (!Arrays.equals(bytes,Files.readAllBytes(file))) throw new AssertionError();
        reject(() -> ItemArchive.read(dir,"../test"));
        reject(() -> ItemArchive.write(dir,"empty",Collections.emptyList(),ItemFiles::encode));
        reject(() -> ItemArchive.write(dir,"partial",names,key -> {throw new IOException();}));
        Files.write(file, Arrays.copyOf(bytes, bytes.length/2));
        reject(() -> ItemArchive.read(dir,"test"));
        bytes[bytes.length-6] ^= 1;
        Files.write(file,bytes);
        reject(() -> ItemArchive.read(dir,"test"));
        Files.delete(file);
        var root = Files.createDirectory(dir.resolve("source"));
        Files.writeString(root.resolve("config.yml"),"test: ok");
        Files.createDirectory(root.resolve("customitems"));
        Files.writeString(root.resolve("customitems/espada.yml"),"skills: {}");
        Files.createDirectory(root.resolve("palettes"));
        Files.writeString(root.resolve("palettes/original.yml"),"style: original");
        Files.createDirectories(root.resolve("textures/models"));
        Files.writeString(root.resolve("textures/models/test.bbmodel"),"{}");
        Files.writeString(root.resolve("private.dat"),"never");
        var assets = BackupAssets.collect(root,true);
        if (assets.size() != 4 || BackupAssets.collect(root,false).size() != 3) throw new AssertionError("Wrong scope");
        ItemArchive.write(dir,"full",List.of("x"),ItemFiles::encode,assets);
        var data = ItemArchive.snapshot(dir,"full");
        if (data.version()!=2 || data.items().size()!=1 || data.assets().size()!=4) throw new AssertionError();
        var target = Files.createDirectory(dir.resolve("target"));
        Files.writeString(target.resolve("config.yml"),"unchanged");
        var imported = BackupAssets.install(target,data.assets());
        if (imported.added()!=3 || imported.skipped()!=1 || !Files.readString(target.resolve("config.yml")).equals("unchanged")
                || !Files.readString(target.resolve("palettes/original.yml")).equals("style: original")
                || BackupAssets.install(target,data.assets()).added()!=0) throw new AssertionError("Overwrite");
        reject(() -> ItemArchive.write(dir,"bad",List.of(),ItemFiles::encode,Map.of("../config.yml",new byte[1])));
        reject(() -> BackupAssets.install(target,Map.of("customitems/../../other.yml",new byte[1])));
        var outside = Files.createDirectory(dir.resolve("outside"));
        Files.createSymbolicLink(target.resolve("rules"),outside);
        reject(() -> BackupAssets.install(target,Map.of("rules/other.yml",new byte[1])));
        if (Files.exists(outside.resolve("other.yml"))) throw new AssertionError();
        try (var out = new DataOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(dir.resolve("old.uie"))))) {
            out.writeUTF("UltimateItemsEditor/items/1");
            out.writeInt(1);
            var record = ItemFiles.encode(payload);
            out.writeInt(record.length);
            out.write(record);
        }
        if (ItemArchive.snapshot(dir,"old").version()!=1 || ItemArchive.read(dir,"old").size()!=1) throw new AssertionError();
        try (var paths = Files.walk(dir)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
        System.out.println("Legacy + v2 archives, assets, safe paths and no overwrite OK");
        System.out.println("2000 records OK; duplicate, traversal, empty, write failure, truncation and CRC rejected");
    }
}
