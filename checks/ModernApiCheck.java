import at.dumphey.itemeditor.PluginModules;
import at.dumphey.itemeditor.compatibility.VersionUtils;
import org.bukkit.configuration.file.YamlConfiguration;

/** Run against each modern server API classpath, including Paper, which lacks ItemMeta#getConsumable. */
public final class ModernApiCheck {
    public static void main(String[] args) {
        if (!VersionUtils.hasModernItemApi()) throw new AssertionError(VersionUtils.modernItemApiError());
        YamlConfiguration config = new YamlConfiguration();
        config.set("modules.custom-enchantments", true);
        config.set("modules.textures", true);
        PluginModules modules = new PluginModules(config, VersionUtils.hasModernItemApi());
        if (!modules.customEnchantments() || !modules.active("textures") || !modules.components())
            throw new AssertionError("Modern modules should be available on this API");
        System.out.println("Modern modules available on " + args[0]);
    }
}
