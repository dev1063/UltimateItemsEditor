package at.dumphey.itemeditor.engine;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class WorkshopCheck {
    static void run(TriggerEngine engine, Player player) {
        var catalog = engine.enchantCatalog();
        var books = new VanillaEnchantAcquisition(engine, catalog);
        var workshop = new Workshop(engine, catalog, books);
        var inv = player.getInventory();
        try {
            books.start();
            var first = catalog.createToken("viper", 1);
            var second = first.clone();
            books.writeBook(first, catalog.get("viper"), 1, 80, 90);
            books.writeBook(second, catalog.get("viper"), 1, 50, 45);
            var quote = workshop.forge(first, second);
            check(quote != null && quote.levels() == 6);
            var out = books.readBook(quote.output());
            check(out.level == 2 && out.success == 80 && out.destruction == 45);
            check(workshop.forge(first, quote.output()) == null);
            check(workshop.forge(first, catalog.createToken("blood_pact",1)) == null);
            inv.setItemInMainHand(first);
            inv.setItemInOffHand(second);
            player.setLevel(5);
            check(!workshop.commit(player, quote) && inv.getItemInMainHand().equals(first));
            player.setLevel(10);
            check(workshop.commit(player, quote) && player.getLevel() == 4);
            check(!workshop.commit(player, quote) && inv.getItemInOffHand().getType().isAir());
            var dust = workshop.recycle(inv.getItemInMainHand());
            check(dust.points() == 14 && workshop.commit(player, dust));
            check(!workshop.commit(player, dust));
            for (var rarity : EnchantRarity.values()) {
                String id = "sealed_" + rarity.key();
                var sealed = catalog.createSupply(id);
                check(sealed != null);
                inv.setItemInMainHand(sealed);
                check(workshop.reveal(player, id, sealed));
                var reward = books.readBook(inv.getItemInMainHand());
                check(catalog.get(reward.id).rarity(reward.level) == rarity);
            }
            var sword = new ItemStack(Material.DIAMOND_SWORD);
            for (String id : new String[]{"blood_pact","ember_edge","viper","frostblade"})
                check(catalog.apply(sword, id, 1));
            check(!catalog.apply(sword, "blindblade", 1));
            check(workshop.modify(player, sword, null, "slot", inv::setItemInMainHand));
            sword = inv.getItemInMainHand();
            check(catalog.apply(sword, "blindblade", 1));
            check(workshop.modify(player, sword, null, "extract", inv::setItemInMainHand));
            check(catalog.inspect(inv.getItemInMainHand()).getEnchants().size() == 4);
            System.out.println("Forge, replay refusal, recycling, five sealed categories, slot limit and extraction OK");
        } finally {
            workshop.close();
            books.stop();
            inv.clear();
        }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Workshop");
    }
}
