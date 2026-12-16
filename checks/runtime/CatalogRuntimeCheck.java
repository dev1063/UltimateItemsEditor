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
            var queue = new CatalogWorkQueue(plugin);
            queue.loadLimits();
            int[] processed = {0};
            for (int i = 0; i < 10_000; i++) queue.offer(CatalogWorkQueue.AREA, () -> processed[0]++);
            require(queue.pending() == 256 && queue.discarded() == 9744, "Queue capacity");
            server.getScheduler().performTicks(1);
            require(processed[0] == 4, "Tick budget");
            server.getScheduler().performTicks(12);
            require(queue.pending() == 0 && processed[0] + queue.discarded() == 10_000, "Backlog expiration");
            queue.offer(CatalogWorkQueue.AREA, () -> { throw new AssertionError("Ran after stop"); });
            queue.stop();
            server.getScheduler().performTicks(2);
            System.out.println("10,000 submissions: bounded queue, tick budget, expiration and shutdown OK");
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
            String original = Files.readString(file);
            Rule before = engine.getRule("catalog.auto_collect");
            for (String invalid : List.of("enchantments: [", "enchantments: {bad: {trigger: impossible}}")) {
                Files.writeString(file, invalid);
                try {
                    engine.reloadPart("custom-enchantments");
                    throw new AssertionError("Invalid catalog accepted");
                } catch (IllegalStateException expected) {
                    require(engine.getRule("catalog.auto_collect") == before && catalog.entries().size() == 100,
                            "Broken reload removed active rules");
                }
            }
            Files.writeString(file, original);
            var player = server.addPlayer();
            WorkshopCheck.run(engine, player);
            at.dumphey.itemeditor.itemeditor.modules.components.ArmorCheck.run(plugin, player);
            var pick = new ItemStack(Material.DIAMOND_PICKAXE);
            require(catalog.apply(pick, "auto_collect", 1), "collect");
            require(catalog.apply(pick, "autocook", 1), "smelt");
            player.getInventory().setItemInMainHand(pick);
            var recipe = new org.bukkit.inventory.FurnaceRecipe(new org.bukkit.NamespacedKey(plugin, "test_iron"),
                    new ItemStack(Material.IRON_INGOT), Material.RAW_IRON, 0.7f, 200);
            server.addRecipe(recipe);
            var block = player.getWorld().getBlockAt(5, 65, 5);
            block.setType(Material.IRON_ORE);
            for (int i = 0; i < 32; i++) {
                var broken = new org.bukkit.event.block.BlockBreakEvent(block, player);
                server.getPluginManager().callEvent(broken);
                var entity = player.getWorld().dropItem(block.getLocation(), new ItemStack(Material.RAW_IRON, 2));
                var drops = new org.bukkit.event.block.BlockDropItemEvent(block, block.getState(), player,
                        new java.util.ArrayList<>(List.of(withOwner(entity, i == 30 ? java.util.UUID.randomUUID() : null))));
                server.getPluginManager().callEvent(drops);
                if (i == 31) drops.setCancelled(true);
                if (i == 0) drops.getItems().clear(); // Simulate server list cleanup after entity spawn.
            }
            server.getScheduler().performTicks(2);
            int count = java.util.Arrays.stream(player.getInventory().getStorageContents())
                    .filter(item -> item != null && item.getType() == Material.IRON_INGOT).mapToInt(ItemStack::getAmount).sum();
            require(count == 60, "Expected 60 ingots, found " + count + " · " + catalog.workload());
            var custom = new ItemStack(Material.RAW_IRON);
            var customMeta = custom.getItemMeta();
            engine.tags().setItemId(customMeta, "protected_ore");
            custom.setItemMeta(customMeta);
            simulateDrop(player, block, custom);
            server.getScheduler().performTicks(2);
            require(player.getInventory().containsAtLeast(custom, 1), "Converted or lost a custom item");
            pick.addUnsafeEnchantment(org.bukkit.enchantments.Enchantment.SILK_TOUCH, 1);
            player.getInventory().setItemInMainHand(pick);
            simulateDrop(player, block, new ItemStack(Material.RAW_IRON, 3));
            server.getScheduler().performTicks(2);
            require(player.getInventory().containsAtLeast(new ItemStack(Material.RAW_IRON), 3), "Silk Touch");
            for (int i = 1; i < player.getInventory().getSize(); i++)
                player.getInventory().setItem(i, new ItemStack(Material.DIRT, 64));
            player.getInventory().setItem(1, new ItemStack(Material.RAW_IRON, 63));
            var leftover = simulateDrop(player, block, new ItemStack(Material.RAW_IRON, 4));
            server.getScheduler().performTicks(2);
            require(leftover.isValid() && leftover.getItemStack().getAmount() == 3
                    && player.getInventory().getItem(1).getAmount() == 64,
                    "Incorrect overflow: " + leftover.isValid() + " · " + leftover.getItemStack() + " · "
                            + player.getInventory().getItem(1) + " · " + catalog.workload());
            require(engine.getRuleErrors() == 0, "Runtime errors");
            System.out.println("Drop batch, owner, cancellation, metadata, Silk Touch and partial inventory OK");
            at.dumphey.itemeditor.textures.SelectionCheck.run(pick);
            engine.shutdown();
            ProgressionCheck.run(plugin, player);
            at.dumphey.itemeditor.itemeditor.storage.NativeStackCheck.run(pick);
            require(!engine.isPeriodicRunning() && engine.getListenerCount() == 0, "Shutdown");
            System.out.println("MockBukkit: compiled 100 enchantments, applied and removed " + levels + " levels");
        } finally {
            MockBukkit.unmock();
        }
    }

    private static org.bukkit.entity.Item simulateDrop(org.bukkit.entity.Player player, org.bukkit.block.Block block, ItemStack stack) {
        var plugins = org.bukkit.Bukkit.getPluginManager();
        plugins.callEvent(new org.bukkit.event.block.BlockBreakEvent(block, player));
        var entity = player.getWorld().dropItem(block.getLocation(), stack);
        plugins.callEvent(new org.bukkit.event.block.BlockDropItemEvent(block, block.getState(), player,
                new java.util.ArrayList<>(List.of(withOwner(entity, null)))));
        return entity;
    }

    // ItemMock does not implement getOwner. Delegate all other calls to the spawned item.
    private static org.bukkit.entity.Item withOwner(org.bukkit.entity.Item entity, java.util.UUID owner) {
        var type = org.bukkit.entity.Item.class;
        return type.cast(java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> method.getName().equals("getOwner") ? owner : method.invoke(entity, args)));
    }

    private static void require(boolean valid, String detail) {
        if (!valid) throw new AssertionError(detail);
    }
}
