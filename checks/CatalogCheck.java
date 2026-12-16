package at.dumphey.itemeditor.engine;

import java.io.File;
import java.nio.file.Files;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public class CatalogCheck {
    public static void main(String[] args) throws Exception {
        YamlConfiguration defaults = new YamlConfiguration();
        defaults.load(new File("src/main/resources/custom-enchantments.yml"));
        ConfigurationSection all = defaults.getConfigurationSection("enchantments");
        check(all.getKeys(false).size() == 100);
        int added = 0;
        for (String id : all.getKeys(false)) {
            ConfigurationSection entry = all.getConfigurationSection(id);
            if (entry.getInt("introduced") != 5) continue;
            added++;
            check(ItemTags.isValidId(id));
            check(!entry.getString("description", "").isEmpty());
            check(TriggerType.parse(entry.getString("trigger")) != null);
            check(!entry.getStringList("materials").isEmpty());
            for (String mat : entry.getStringList("materials")) Material.valueOf(mat);
            ConfigurationSection levels = entry.getConfigurationSection("levels");
            check(!levels.getKeys(false).isEmpty());
            for (int n=1;n<=levels.getKeys(false).size();n++) check(!levels.getMapList(""+n).isEmpty());
        }
        check(added == 41);
        YamlConfiguration old = new YamlConfiguration();
        old.set("catalog-version",4);
        old.set("enchantments.blood_pact.name","Local");
        old.set("enchantments.tide_lung.enabled",false);
        EnchantCatalog.mergeDefaults(old,defaults);
        check(old.getInt("catalog-version")==5);
        check(!old.contains("enchantments.ember_edge"));
        check(old.getString("enchantments.blood_pact.name").equals("Local"));
        check(!old.getBoolean("enchantments.tide_lung.enabled",true));
        check(old.getConfigurationSection("enchantments").getKeys(false).size()==42);
        File temp = Files.createTempFile("catalog-test",".yml").toFile();
        DefinitionFiles.write(temp,Cfg.map(Cfg.plain(old)));
        old.load(temp);
        Files.delete(temp.toPath());
        check(!old.getMapList("enchantments.angler_wisdom.levels.3").isEmpty());
        old.set("enchantments.angler_wisdom",null);
        EnchantCatalog.mergeDefaults(old,defaults);
        check(!old.contains("enchantments.angler_wisdom"));
        System.out.println("100 entries, 41 additions, migration and persistence OK");
    }
    static void check(boolean pass) { if (!pass) throw new AssertionError(); }
}
