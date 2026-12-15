package at.dumphey.itemeditor;

import at.dumphey.itemeditor.api.ConsumableRewards;
import at.dumphey.itemeditor.commands.UltimateItemsEditorCommand;
import at.dumphey.itemeditor.compatibility.VersionUtils;
import at.dumphey.itemeditor.events.InventoryClickListener;
import at.dumphey.itemeditor.events.PlayerChatListener;
import at.dumphey.itemeditor.events.PlayerQuitListener;
import at.dumphey.itemeditor.itemeditor.ItemEditor;
import at.dumphey.itemeditor.itemeditor.storage.SavedItemCategories;
import org.bukkit.configuration.file.FileConfiguration;
import at.dumphey.itemeditor.itemeditor.modules.components.ArmorSets;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.ServicePriority;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.logging.Level;

public final class UltimateItemsEditor extends JavaPlugin {

    /** Name of the data folder (and plugin) before the rename to UltimateItemsEditor. */
    private static final String LEGACY_NAME = "ItemEditor";

    private static UltimateItemsEditor instance;
    private PluginModules modules;
    private at.dumphey.itemeditor.textures.TextureModule textures;

    public at.dumphey.itemeditor.textures.TextureModule textures() { return textures; }
    private ArmorSets armorSets;
    private FileConfiguration categoriesConfig;
    private SavedItemCategories savedItemCategories;

    public static UltimateItemsEditor getInstance() {
        return instance;
    }

    public UltimateItemsEditor() {
        instance = this;
    }

    @Override
    public void onLoad() {
        VersionUtils.ensureCorrectMinecraftVersion();
    }

    @Override
    public void onEnable() {
        migrateLegacyDataFolder();
        warnIfLegacyPluginIsPresent();

        saveDefaultConfig();
        try {
            java.nio.file.Path backup = ModuleConfig.migrate(moduleFile());
            if (backup != null) getLogger().info("Configuración migrada. Copia: " + backup);
            reloadConfig();
        } catch (IOException | org.bukkit.configuration.InvalidConfigurationException failure) {
            getLogger().log(Level.SEVERE, "Revisa config.yml. No se ha iniciado el plugin: " + failure.getMessage(), failure);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        for (String key : getConfig().getConfigurationSection("modules").getKeys(true)) {
            if (!key.equals("editors") && !ModuleConfig.KEYS.contains(key))
                getLogger().warning("Opción desconocida en config.yml: modules." + key);
        }
        modules = new PluginModules(getConfig(), VersionUtils.hasModernItemApi());

        final ItemEditor editor = ItemEditor.INSTANCE;
        editor.getStyleService().load();
        if (modules.active("armor-sets")) {
            armorSets = new ArmorSets(this);
            armorSets.start();
        }
        if (modules.triggerEngine()) {
            editor.getTriggerEngine().load();
        }

        if (modules.consumables()) {
            getServer().getServicesManager().register(ConsumableRewards.class,
                    editor.getTriggerEngine().consumables()::createRewardItem, this, ServicePriority.Normal);
        }

        if (modules.active("textures")) {
            textures = new at.dumphey.itemeditor.textures.TextureModule(this);
            textures.start();
        }
        getCommand("uiepack").setExecutor((sender, command, label, args) -> {
            if (textures == null) sender.sendMessage("Las texturas están desactivadas.");
            else textures.command(sender, args.length == 0 ? new String[]{"textures", "pack"}
                    : new String[]{"textures", args[0]}, false);
            return true;
        });
        registerCommands();
        getServer().getPluginManager().registerEvents(new InventoryClickListener(), this);
        if (modules.itemEditor() || modules.savedItems()) {
            getServer().getPluginManager().registerEvents(new PlayerChatListener(), this);
        }
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(), this);
        if (modules.savedItems()) editor.getItemStorage().reload();

        if (modules.vanilla() && isPlaceholderApiEnabled()) {
            getLogger().info("Enabled PlaceholderAPI support.");
        }
    }

    public SavedItemCategories savedItemCategories() {
        final FileConfiguration config = getConfig();
        if (config != categoriesConfig) {
            savedItemCategories = SavedItemCategories.fromConfig(config);
            categoriesConfig = config;
        }
        return savedItemCategories;
    }

    public ArmorSets armorSets() {
        return armorSets;
    }

    public java.nio.file.Path moduleFile() {
        return getDataFolder().toPath().resolve("config.yml");
    }

    public PluginModules modules() {
        return modules;
    }

    public boolean isPlaceholderApiEnabled() {
        return modules.placeholder() && getServer().getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    @Override
    public void onDisable() {
        if (modules == null) {
            return;
        }
        if (textures != null) textures.stop();
        if (armorSets != null) {
            armorSets.stop();
            armorSets = null;
        }
        getServer().getServicesManager().unregisterAll(this);
        final ItemEditor editor = ItemEditor.INSTANCE;
        if (modules.triggerEngine()) {
            editor.getTriggerEngine().shutdown();
        }
        editor.getItemStorage().shutdown();
    }

    private void registerCommands() {
        final UltimateItemsEditorCommand cmd = new UltimateItemsEditorCommand();
        getCommand("ultimateitemseditor").setExecutor(cmd);
        getCommand("ultimateitemseditor").setTabCompleter(cmd);
    }

    /** plugins/ItemEditor (saved items, nothing else) becomes plugins/UltimateItemsEditor on the first start. */
    private void migrateLegacyDataFolder() {
        final File current = getDataFolder();
        final File legacy = new File(current.getParentFile(), LEGACY_NAME);
        if (!legacy.isDirectory() || legacy.equals(current)) {
            return;
        }
        if (current.exists()) {
            final String[] children = current.list();
            if (children == null || children.length > 0) {
                getLogger().warning("Found the old data folder plugins/" + LEGACY_NAME + " but plugins/" + current.getName()
                        + " already has files: nothing was migrated. Copy the 'items' folder over by hand if you need it.");
                return;
            }
            current.delete(); // an empty folder (created by the server before onEnable) must not block the migration
        }
        try {
            Files.move(legacy.toPath(), current.toPath());
            getLogger().info("Migrated plugins/" + LEGACY_NAME + " to plugins/" + current.getName() + ".");
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not migrate plugins/" + LEGACY_NAME + " - move it to plugins/"
                    + current.getName() + " manually.", e);
        }
    }

    private void warnIfLegacyPluginIsPresent() {
        if (getServer().getPluginManager().isPluginEnabled(LEGACY_NAME)) {
            getLogger().severe("The old '" + LEGACY_NAME + "' plugin is still installed. Delete ItemEditor-*.jar from "
                    + "the plugins folder: both plugins use the /ie command and the same items.");
        }
    }
}
