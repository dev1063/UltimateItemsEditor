import at.dumphey.itemeditor.PluginModules;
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
        for (String key : keys) check(cfg.isBoolean("modules."+key));
        for (int mask=0;mask<1024;mask++) {
            for(int i=0;i<keys.length;i++) cfg.set("modules."+keys[i], (mask & (1<<i))!=0);
            boolean modern = (mask & 512)!=0;
            PluginModules m = new PluginModules(cfg, modern);
            check(m.templates() == ((mask & 17)==17 && modern));
            check(m.components() == ((mask & 65)==65 && modern));
            check(m.ruleFiles() == ((mask & 128)!=0));
            check(m.placeholder() == ((mask & 256)!=0));
            check(m.triggerEngine() == ((mask & 6)!=0 || (modern && (mask & 8)!=0)));
            check((m.disabledCommand("tag","refresh")==null)==(modern && (mask & 8)!=0));
            check((m.disabledCommand("edit",null)==null)==((mask & 1)!=0 || m.triggerEngine()));
            for(String cmd : "save get manage give delete list".split(" "))
                check((m.disabledCommand(cmd,null)==null)==((mask & 32)!=0));
        }
        System.out.println("1024 module combinations OK");
    }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
}
