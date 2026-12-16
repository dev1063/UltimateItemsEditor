package at.dumphey.itemeditor.textures;

import org.bukkit.inventory.ItemStack;

public final class SelectionCheck {
    public static void run(ItemStack pick) {
        ItemStack original = pick.clone();
        if (!TextureModule.select(pick, "test")) throw new AssertionError("Selection refused");
        ItemStack saved = pick.clone();
        if (!TextureModule.selected(saved).equals("test")) throw new AssertionError("Model lost");
        if (!TextureModule.reset(saved) || !saved.isSimilar(original)) throw new AssertionError("Base item changed");
        System.out.println("Texture marker round trip on an enchanted pickaxe OK");
    }
}
