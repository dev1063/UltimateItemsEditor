package at.dumphey.itemeditor.engine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.mockbukkit.mockbukkit.MockBukkit;

public final class CatalogRuntimeCheck {
    public static void main(String[] args) throws Exception {
        var server = MockBukkit.mock();
        try {
            var plugin = MockBukkit.createMockPlugin();
            plugin.getConfig().set("modules.rule-files", false);
            var file = plugin.getDataFolder().toPath().resolve("custom-enchantments.yml");
            Files.createDirectories(file.getParent());
            Files.copy(Path.of("src/main/resources/custom-enchantments.yml"), file);
            var engine = new TriggerEngine(plugin, false, true, false);
            engine.load();
            var catalog = engine.enchantCatalog();
            require(engine.getErrors().isEmpty(), engine.getErrors().toString());
            require(catalog.entries().size() == 100, "Incomplete catalog");
            int levels = 0;
            for (var entry : catalog.entries()) {
                var item = new ItemStack(entry.materials().iterator().next());
                var meta = item.getItemMeta();
                meta.setLore(List.of("original"));
                engine.tags().setItemId(meta, "saved");
                item.setItemMeta(meta);
                require(engine.getRule("catalog." + entry.id()) != null, entry.id());
                for (int level = 1; level <= entry.maxLevel(); level++) {
                    require(catalog.apply(item, entry.id(), level), entry.id());
                    require(catalog.refresh(item), entry.id());
                    var data = engine.tags().read(item.clone());
                    require(data.level(entry.id()) == level && "saved".equals(data.getItemId()), entry.id());
                    require(item.getItemMeta().getLore().size() == 2, entry.id() + " duplicated lore");
                    levels++;
                }
                require(!catalog.apply(item, entry.id(), entry.maxLevel() + 1), entry.id());
                require(!catalog.apply(new ItemStack(Material.DIRT), entry.id(), 1), entry.id());
                require(catalog.apply(item, entry.id(), 0), entry.id());
                require(item.getItemMeta().getLore().equals(List.of("original")), entry.id());
            }
            int listeners = engine.getListenerCount();
            engine.reloadPart("custom-enchantments");
            require(engine.getListenerCount() == listeners && engine.getErrors().isEmpty(), "Reload");
            engine.shutdown();
            require(!engine.isPeriodicRunning() && engine.getListenerCount() == 0, "Shutdown");
            System.out.println("MockBukkit: compiled 100 enchantments, applied and removed " + levels + " levels");
        } finally {
            MockBukkit.unmock();
        }
    }

    private static void require(boolean valid, String detail) {
        if (!valid) throw new AssertionError(detail);
    }
}
