import at.dumphey.itemeditor.PluginModules;
import at.dumphey.itemeditor.ModuleConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.nio.file.*;

public class ModuleCheck {
    public static void main(String[] args) throws Exception {
        File root = new File("src/main/resources");
        for (Path path : (Iterable<Path>) Files.walk(root.toPath()).filter(p -> p.toString().endsWith(".yml"))::iterator) {
            YamlConfiguration file = new YamlConfiguration();
            file.load(path.toFile());
            if (path.toString().contains("messages")) {
                for (int i=0; i<20; i++) check(file.isString("uie-help-" + i));
            }
            if (path.endsWith("custom-enchantments.yml"))
                System.out.println("Catalog: " + file.getConfigurationSection("enchantments").getKeys(false).size());
        }
        String[] keys = {"vanilla","custom-commands","consumables","custom-enchantments","templates",
                         "saved-items","components","rule-files","placeholderapi"};
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.load(new File(root, "config.yml"));
        for (String key : ModuleConfig.KEYS) check(cfg.isBoolean("modules."+key));
        for (int mask=0;mask<4096;mask++) {
            for(int i=0;i<keys.length;i++) cfg.set("modules."+keys[i], (mask & (1<<i))!=0);
            boolean modern = (mask & 512)!=0;
            boolean triggers = (mask & 1024)!=0;
            boolean skills = (mask & 2048)!=0;
            cfg.set("modules.triggers", triggers);
            cfg.set("modules.custom-items", skills);
            boolean commands = triggers && (mask & 2)!=0;
            boolean enchants = triggers && modern && (mask & 8)!=0;
            boolean consumables = (mask & 4)!=0;
            PluginModules m = new PluginModules(cfg, modern);
            check(m.templates() == ((mask & 17)==17 && modern));
            check(m.components() == ((mask & 65)==65 && modern));
            check(m.ruleFiles() == ((mask & 128)!=0 && (commands || enchants)));
            check(m.placeholder() == ((mask & 256)!=0));
            check(m.triggerEngine() == (commands || enchants || consumables));
            check((m.disabledCommand("tag","refresh")==null)==enchants);
            check((m.disabledCommand("customitem",null)==null)==(skills && commands));
            check((m.disabledCommand("rules",null)==null)==(commands || enchants));
            check((m.disabledCommand("edit",null)==null)==((mask & 1)!=0 || commands && skills || enchants || consumables));
            for(String cmd : "save get manage give delete list".split(" "))
                check((m.disabledCommand(cmd,null)==null)==((mask & 32)!=0));
        }
        Path dir = Files.createTempDirectory("uie-check");
        Path file = dir.resolve("config.yml");
        String old = "modules:\n  consumables: true\n  vanilla: false\nconsumables:\n  enabled: false\n"
                + "customitems:\n  enabled: false\ntriggers:\n  enabled: false\n  max-rule-errors: 9\n"
                + "vanilla-armor-sets:\n  enabled: true\nintegrations:\n  mythicmobs:\n    enabled: false\n"
                + "language: spanish\nsaved-item-categories:\n  dimont:\n    order: 25\n";
        Files.writeString(file, old);
        Path backup = ModuleConfig.migrate(file);
        check(Files.readString(backup).equals(old));
        check(ModuleConfig.migrate(file)==null);
        YamlConfiguration migrated = ModuleConfig.read(file);
        check(!migrated.contains("consumables.enabled"));
        check(!migrated.getBoolean("modules.consumables"));
        check(!migrated.getBoolean("modules.custom-items"));
        check(!migrated.getBoolean("modules.mythicmobs"));
        check(!migrated.getBoolean("modules.triggers"));
        check(!migrated.getBoolean("modules.textures"));
        ModuleConfig.set(file,"textures",true);
        check(new PluginModules(ModuleConfig.read(file),true).active("textures"));
        check(!new PluginModules(ModuleConfig.read(file),false).active("textures"));
        check(migrated.getBoolean("modules.armor-sets"));
        check(migrated.getInt("triggers.max-rule-errors")==9);
        check(migrated.getInt("saved-item-categories.dimont.order")==25);
        check("spanish".equals(migrated.getString("language")));
        for (String id : ModuleConfig.KEYS) {
            ModuleConfig.set(file,id,false);
            check(!new PluginModules(ModuleConfig.read(file)).requested(id));
            ModuleConfig.set(file,id,true);
            check(new PluginModules(ModuleConfig.read(file)).requested(id));
        }
        check(ModuleConfig.migrate(file)==null);
        String bad = "modules:\n  vanilla: 'false'\n";
        Files.writeString(file, bad);
        try { ModuleConfig.migrate(file); throw new AssertionError(); }
        catch (org.bukkit.configuration.InvalidConfigurationException expected) { check(Files.readString(file).equals(bad)); }
        Files.delete(file);
        Files.delete(backup);
        Files.delete(dir);
        System.out.println("4096 module combinations, migration, backup, validation and " + ModuleConfig.KEYS.size() + " switch round trips OK");
    }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
