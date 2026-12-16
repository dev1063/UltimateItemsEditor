package at.dumphey.itemeditor.itemeditor.modules.components;

import java.nio.file.*;
import java.util.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class ArmorCheck {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void run(JavaPlugin plugin, Player player) throws Exception {
        var file = plugin.getDataFolder().toPath().resolve("armory.yml");
        Files.copy(Path.of("src/main/resources/armory.yml"),file);
        var armor = new ArmorSets(plugin);
        check(armor.prepare() && armor.ids().size() == 4 && armor.tiers().size() == 5,"Armory defaults");
        for (String id : armor.ids()) {
            var slots = new ArrayList<ArmorSets.Piece>();
            check(armor.upgradeItem("shard",id) != null,"Missing shard");
            for (int i=0; i<4; i++) {
                var item = armor.piece(id,i);
                check(ArmorLibrary.matches(item.getType(),i),"Wrong slot");
                check(armor.improve(item,"crystal/abisal") == null,"Skipped tier");
                check(armor.improve(item,"shard/unknown") == null,"Wrong set");
                var first = armor.improve(item,"crystal/forjado");
                check(armor.inspect(item.getItemMeta()).tier().equals("base"),"Changed input");
                var next = armor.improve(first,"crystal/brisa");
                check(armor.improve(next,"crystal/bastion") == null,"Switched paths");
                check(armor.improve(next,"crystal/vendaval") != null,"Speed path");
                check(armor.improve(armor.improve(first,"crystal/bastion"),"crystal/abisal") != null,"Defense path");
                var ascended = armor.improve(first,"shard/" + id);
                check(armor.improve(ascended,"shard/" + id) == null,"Repeated ascension");
                check(ascended.getItemMeta().getLore().size() == first.getItemMeta().getLore().size(),"Duplicate lore");
                slots.add(armor.inspect(ascended.getItemMeta()));
            }
            var state = armor.resolve(slots);
            check(state.powers().size() == 2 && state.bonuses().size() == 11,"Full ascension " + id);
            check(state.bonuses().stream().map(b -> b.modifier().getKey()).distinct().count() == 11,"Duplicate keys");
            slots.set(0,new ArmorSets.Piece(id,"base",false));
            check(armor.resolve(slots).powers().size() == 1,"Three ascended pieces");
            slots.set(0,null);
            slots.set(1,null);
            check(armor.resolve(slots).powers().isEmpty() && armor.resolve(slots).bonuses().size() == 5,"Half set");
        }
        var config = YamlConfiguration.loadConfiguration(file.toFile());
        config.set("tiers.forjado.from","bastion");
        try {
            new ArmorLibrary(plugin,config);
            throw new AssertionError("Cyclic tier path");
        } catch (IllegalArgumentException expected) { check(expected.getMessage().contains("Ruta"),"Wrong error"); }
        var inventory = player.getInventory();
        var price = armor.library.recipes.get("piece/guardian");
        var reward = armor.piece("guardian",0);
        player.setLevel(20);
        inventory.clear();
        var metal = new ItemStack(org.bukkit.Material.NETHERITE_INGOT,2);
        var meta = metal.getItemMeta();
        meta.setDisplayName("personalizado");
        metal.setItemMeta(meta);
        inventory.setItem(0,metal);
        check(!armor.craft(player,price,reward) && player.getLevel() == 20,"Consumed named material");
        inventory.setItem(1,new ItemStack(org.bukkit.Material.NETHERITE_INGOT,2));
        check(armor.craft(player,price,reward),"Missing ingredient " + price + " found " + inventory.getItem(1));
        check(player.getLevel() == 4, "Incorrect levels " + player.getLevel());
        check(inventory.getItem(0).equals(metal),"Modified special metal");
        check(inventory.getItem(1).equals(reward),"Missing result " + inventory.getItem(1));
        inventory.clear();
        var before = inventory.getArmorContents();
        var enabled = new ItemStack[4];
        for (int i=0;i<4;i++) enabled[i] = armor.improve(armor.piece("guardian",i),"shard/guardian");
        var health = player.getAttribute(Attribute.MAX_HEALTH);
        double initial = health.getValue();
        inventory.setArmorContents(enabled);
        armor.update(player);
        armor.update(player);
        check(health.getValue() == initial + 4,"Max health stacking");
        inventory.setArmorContents(before);
        armor.update(player);
        check(health.getValue() == initial,"Unequip leaked bonus");
        System.out.println("Armory: four sets, five tiers, branch validation, ascension and equip/unequip OK");
    }
}
