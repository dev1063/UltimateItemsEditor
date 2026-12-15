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
        Files.delete(dir);
        System.out.println("2000 records OK; duplicate, traversal, empty, write failure, truncation and CRC rejected");
    }
}
