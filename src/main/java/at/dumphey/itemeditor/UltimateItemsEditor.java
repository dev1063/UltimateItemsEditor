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
            textures.reload((ok, detail) -> { if (!ok) getLogger().warning(detail); });
        }
        getCommand("uiepack").setExecutor((sender, command, label, args) -> {
            if (textures == null) sender.sendMessage("Las texturas están desactivadas.");
            else textures.command(sender, args.length == 0 ? new String[]{"textures", "pack"}
                    : new String[]{"textures", args[0]}, false);
            return true;
        });
        registerCommands();
        getServer().getPluginManager().registerEvents(new InventoryClickListener(), this);
        // A dormant prompt listener is cheap and makes enabling an editor at runtime safe.
        getServer().getPluginManager().registerEvents(new PlayerChatListener(), this);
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

    private boolean reloading;

    public void reloadModules(org.bukkit.command.CommandSender sender, java.util.Set<String> selected, boolean all) {
        if (reloading) {
            sender.sendMessage("§eYa hay una recarga en curso.");
            return;
        }
        reloading = true;
        getServer().getScheduler().runTask(this, () -> {
            try {
                reloadNow(sender, selected, all);
            } catch (Exception failure) {
                getLogger().log(Level.WARNING, "Error al recargar UltimateItemsEditor", failure);
                sender.sendMessage("§cRecarga interrumpida. Revisa la consola: " + failure.getMessage());
                reloading = false;
            }
        });
    }

    private void reloadNow(org.bukkit.command.CommandSender sender, java.util.Set<String> selected, boolean all)
            throws IOException, org.bukkit.configuration.InvalidConfigurationException {
        final ItemEditor editor = ItemEditor.INSTANCE;
        if (all) ModuleConfig.migrate(moduleFile());
        var candidate = ModuleConfig.read(moduleFile());
        if (all && modules.customEnchantments() && new PluginModules(candidate, VersionUtils.hasModernItemApi()).customEnchantments()) {
            editor.getTriggerEngine().enchantCatalog().validateReload();
        }
        if ((all || selected.contains("saved-items")) && editor.getItemStorage().busy()) {
            sender.sendMessage("§eEl almacenamiento tiene operaciones pendientes. Vuelve a ejecutar el comando cuando terminen.");
            reloading = false;
            return;
        }
        reloadConfig();
        if (all || selected.contains("saved-items")) categoriesConfig = null;

        if (all) {
            modules = new PluginModules(getConfig(), VersionUtils.hasModernItemApi());
            editor.configure(modules);
            editor.getStyleService().load();
            report(sender, "config", "configuración y módulos efectivos", true);
            report(sender, "vanilla", modules.vanilla() ? "editor reconstruido" : null, true);
            report(sender, "templates", modules.templates() ? "plantillas y estilos cargados" : null, true);
            report(sender, "language", editor.getStyleService().getLang().getActiveLang(), true);
            report(sender, "components", modules.components() ? "editor de componentes disponible" : null, true);
            getServer().getServicesManager().unregisterAll(this);
            if (modules.triggerEngine()) {
                var engine = editor.getTriggerEngine();
                engine.load();
                report(sender, "triggers", engine.isEnabled() ? engine.getRules().size() + " reglas activas" : null, true);
                report(sender, "custom-commands", modules.customCommands() ? "motor de acciones activo" : null, true);
                report(sender, "rule-files", modules.ruleFiles() ? engine.getDisabledInFiles()
                        + " desactivadas · " + engine.getErrors().stream().filter(error -> error.startsWith("rules/")).count()
                        + " avisos" : null, true);
                report(sender, "custom-items", modules.active("custom-items")
                        ? engine.customItems().getErrors().size() + " avisos" : null, true);
                report(sender, "custom-enchantments", modules.customEnchantments() ? engine.enchantCatalog().entries().size()
                        + " encantamientos · " + engine.getErrors().stream().filter(error -> error.startsWith("custom-enchantments.yml")).count()
                        + " avisos" : null, true);
                report(sender, "consumables", modules.consumables() ? engine.consumables().all().size()
                        + " consumibles · " + engine.consumables().getErrors().size() + " avisos" : null, true);
                report(sender, "mythicmobs", engine.hasMythicMobs() ? "integración conectada" : null, true);
            } else {
                for (String id : java.util.List.of("triggers", "custom-commands", "rule-files", "custom-items",
                        "custom-enchantments", "consumables", "mythicmobs")) report(sender, id, null, true);
            }
            if (modules.consumables()) getServer().getServicesManager().register(ConsumableRewards.class,
                    editor.getTriggerEngine().consumables()::createRewardItem, this, ServicePriority.Normal);
            report(sender, "placeholderapi", isPlaceholderApiEnabled() ? "integración disponible" : null, true);
        }

        boolean success = true;
        if (!all) {
            java.util.Set<String> done = new java.util.HashSet<>();
            for (String id : selected) {
                if (java.util.Set.of("memory", "saved-items", "armor-sets", "textures").contains(id)) continue;
                try {
                    String result;
                    switch (id) {
                        case "config" -> result = "configuración leída";
                        case "vanilla", "templates", "language", "components" -> {
                            if (!id.equals("language") && !modules.active(id)) {
                                report(sender, id, null, true);
                                continue;
                            }
                            if (done.add("styles")) editor.getStyleService().reload();
                            result = "estilos y mensajes leídos";
                        }
                        case "placeholderapi" -> result = isPlaceholderApiEnabled() ? "integración disponible" : null;
                        default -> {
                            String part = id.equals("custom-commands") ? "rule-files" : id;
                            if (!done.add(part)) continue;
                            result = editor.getTriggerEngine() == null || !modules.active(id)
                                    ? null : editor.getTriggerEngine().reloadPart(part);
                        }
                    }
                    report(sender, id, result, true);
                } catch (RuntimeException failure) {
                    success = false;
                    report(sender, id, failure.getMessage(), false);
                    getLogger().log(Level.WARNING, "No se pudo recargar " + id, failure);
                }
            }
        }

        if (all || selected.contains("armor-sets")) {
            ArmorSets replacement = modules.active("armor-sets") ? new ArmorSets(this) : null;
            boolean ok = replacement == null || replacement.prepare();
            if (ok) {
                if (armorSets != null) armorSets.stop();
                armorSets = replacement;
                if (armorSets != null) armorSets.activate();
            }
            report(sender, "armor-sets", ok ? replacement == null ? null : replacement.ids().size() + " conjuntos"
                    : "armor-sets.yml inválido", ok);
            success &= ok;
        }
        if (all || selected.contains("saved-items")) {
            boolean ok = !modules.savedItems() || editor.getItemStorage().reloadChecked();
            report(sender, "saved-items", !ok ? "no se pudo leer el almacenamiento"
                    : modules.savedItems() ? editor.getItemStorage().size() + " objetos cargados" : null, ok);
            success &= ok;
        }
        if (all || selected.contains("memory")) {
            editor.reloadMemory();
            report(sender, "memory", "cachés reconstruibles y pantallas limpiadas. Borradores y cooldowns conservados", true);
        }
        if ((all || selected.contains("textures")) &&
                (textures == null || !modules.active("textures") || !textures.sameDelivery())) {
            java.util.Set<java.util.UUID> optedIn = textures == null ? java.util.Set.of() : textures.optedPlayers();
            if (textures != null) textures.stop();
            textures = null;
            if (modules.active("textures")) {
                textures = new at.dumphey.itemeditor.textures.TextureModule(this);
                textures.start();
                textures.restoreOptedPlayers(optedIn);
            }
        } else if (all) {
            // The editor menu is new, but the live pack and player consent are still valid.
            textures.registerMenu();
        }
        if (all || selected.contains("textures")) {
            if (textures != null) {
                final boolean previous = success;
                textures.reload((ok, detail) -> {
                    report(sender, "textures", detail, ok);
                    finishReload(sender, previous && ok);
                });
                return;
            }
            report(sender, "textures", null, true);
        }
        finishReload(sender, success);
    }

    private void report(org.bukkit.command.CommandSender sender, String id, String detail, boolean success) {
        sender.sendMessage((!success ? "§c[Error] " : detail == null ? "§7[Omitido] " : "§a[Recargado] ")
                + id + (detail == null ? " · desactivado o no disponible" : " · " + detail));
    }

    private void finishReload(org.bukkit.command.CommandSender sender, boolean success) {
        reloading = false;
        sender.sendMessage(success ? "§aRecarga terminada." : "§eRecarga terminada con errores. Revisa los núcleos indicados.");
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
