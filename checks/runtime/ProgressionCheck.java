package at.dumphey.itemeditor.engine;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.List;

public class ProgressionCheck {
    static void run(JavaPlugin plugin, Player player) throws Exception {
        var inv = player.getInventory();
        inv.clear();
        var config = plugin.getConfig();
        String key = "custom-enchant-acquisition.blacklist";
        config.set(key,List.of("VIPER","revive"));
        var engine = new TriggerEngine(plugin,false,true,false);
        engine.load();
        var catalog = engine.enchantCatalog();
        check(catalog.publicEntries().size() == 98 && catalog.restricted("viper"),"public pool");
        var book = catalog.createToken("viper",1);
        var sword = new ItemStack(Material.DIAMOND_SWORD);
        check(book != null && catalog.apply(sword,"viper",1),"admin grant");
        var books = new VanillaEnchantAcquisition(engine,catalog);
        var workshop = new Workshop(engine,catalog,books);
        check(workshop.forge(book,book.clone()) == null,"exclusive forge");
        check(!workshop.modify(player,sword,null,"extract",it -> { throw new AssertionError(); }),"exclusive extraction");
        workshop.close();
        config.set(key,List.of("*"));
        engine.reloadPart("custom-enchantments");
        check(catalog.publicEntries().isEmpty() && catalog.createSupply("sealed_common") == null,"all restricted");
        engine.shutdown();
        config.set(key,List.of());
        engine = new TriggerEngine(plugin,true,true,false);
        var yaml = new YamlConfiguration();
        yaml.loadFromString("""
                enchantments:
                  test:
                    trigger: DEFEND
                    slots: armor
                    materials: [DIAMOND_BOOTS, DIAMOND_HELMET]
                    activation: [100, 100]
                    levels:
                      '1': [{feed: 1}]
                      '2': [{feed: 3}]
                """);
        catalog = engine.enchantCatalog();
        engine.addRules(catalog.compile(yaml));
        check(engine.getErrors().isEmpty(),engine.getErrors().toString());
        var hat = new ItemStack(Material.DIAMOND_HELMET);
        var boots = new ItemStack(Material.DIAMOND_BOOTS);
        check(catalog.apply(boots,"test",1) && catalog.apply(hat,"test",2),"apply");
        inv.setHelmet(hat);
        inv.setBoots(boots);
        player.setFoodLevel(1);
        engine.fire(TriggerType.DEFEND,player,null);
        check(player.getFoodLevel() == 4,"strongest only: " + player.getFoodLevel());
        inv.clear();
        var pc = new ParseContext(engine,"test");
        player.setFireTicks(40);
        check(engine.parseCondition("on-fire",true,pc).test(context(engine,player)),"on-fire");
        engine.parseAction("extinguish","self",pc).execute(context(engine,player));
        check(player.getFireTicks() == 0,"extinguish");
        try { engine.parseAction("dash",Double.NaN,pc); throw new AssertionError(); }
        catch (ConfigException expected) { }
        var items = engine.customItems();
        var styleBase = new ItemStack(Material.LEATHER_HELMET);
        var styleMeta = styleBase.getItemMeta();
        var templateMarker = new org.bukkit.NamespacedKey(plugin,"template_marker");
        var textType = org.bukkit.persistence.PersistentDataType.STRING;
        styleMeta.getPersistentDataContainer().set(templateMarker,textType,"original");
        styleMeta.setLore(List.of("original"));
        styleBase.setItemMeta(styleMeta);
        items.create("helmet",styleBase);
        items.addSkill("helmet","clean","DEFEND","cleanse","poison");
        items.style("helmet","unbreakable","true");
        items.style("helmet","leather-color","#00FFFF");
        items.style("helmet","lore-add","Luz");
        engine.reloadPart("custom-items");
        var styled = items.get("helmet");
        var stored = styled.getTemplate().getItemMeta();
        check(styled.getSkill("clean") != null && stored.isUnbreakable() && stored.getLore().size() == 2
                && "original".equals(stored.getPersistentDataContainer().get(templateMarker,textType)),"style, template and skill");
        engine.shutdown();
        System.out.println("Acquisition blacklist, exclusive rewards, reload, strongest level and skill checks OK");
    }
    private static TriggerContext context(TriggerEngine engine,Player player) {
        var ctx = new TriggerContext();
        ctx.player = player;
        return ctx;
    }
    static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }
}
