package at.dumphey.itemeditor.textures;

import org.bukkit.inventory.ItemStack;
import java.util.List;

public final class SelectionCheck {
    public static void run(ItemStack pick) {
        // ItemMetaMock.clone() omits the model component. Exercise the component on the actual metadata.
        var meta = pick.getItemMeta();
        if (!TextureModule.select(meta, "test")) throw new AssertionError("Selection refused");
        if (!TextureModule.selected(meta).equals("test")) throw new AssertionError("Model lost");
        if (!TextureModule.reset(meta) || !TextureModule.selected(meta).isEmpty()
                || !meta.equals(pick.getItemMeta())) throw new AssertionError("Base metadata changed");
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of(23f));
        data.setStrings(List.of("other:model", "reserved"));
        meta.setCustomModelDataComponent(data);
        if (TextureModule.select(meta, "test") || TextureModule.reset(meta)) throw new AssertionError("Foreign model modified");
        data.setStrings(List.of("", "reserved"));
        meta.setCustomModelDataComponent(data);
        if (!TextureModule.select(meta, "test") || !TextureModule.reset(meta)) throw new AssertionError("Repeat selection");
        var after = meta.getCustomModelDataComponent();
        if (!after.getStrings().equals(List.of("", "reserved")) || !after.getFloats().equals(List.of(23f)))
            throw new AssertionError("Lost unrelated model data");
        System.out.println("Texture metadata, enchantments and unrelated model fields OK");
    }
}
