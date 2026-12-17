package at.dumphey.itemeditor.itemeditor.storage;

import org.bukkit.inventory.ItemStack;

public class NativeStackCheck {
    public static void run(ItemStack pick) throws Exception {
        var item = new SerializedItem("mine",pick,"tools");
        String payload = ItemStorage.serializeItem(item);
        var restored = ItemStorage.deserializeItem(ItemFiles.payload(ItemFiles.encode(payload)));
        if (!pick.equals(restored.getItemStack()) || !"tools".equals(restored.getCategory())
                || !"mine".equals(restored.getName())) throw new AssertionError("Metadata or category lost");
        System.out.println("Item + metadata round trip, native codec = " + payload.startsWith("U2:"));
    }
}
