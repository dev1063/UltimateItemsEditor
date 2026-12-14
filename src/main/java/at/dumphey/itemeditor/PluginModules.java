package at.dumphey.itemeditor;

import org.bukkit.configuration.Configuration;

import java.util.Locale;

/** Startup switches. Changes take effect at the next server restart. */
public final class PluginModules {
    public static final String VANILLA = "vanilla";
    public static final String CUSTOM_COMMANDS = "custom-commands";
    public static final String CONSUMABLES = "consumables";
    public static final String CUSTOM_ENCHANTMENTS = "custom-enchantments";

    private final java.util.Set<String> disabledEditors = new java.util.HashSet<>();
    private final boolean templates, savedItems, components, placeholder, ruleFiles;
    public boolean templates() { return templates; }
    public boolean savedItems() { return savedItems; }
    public boolean components() { return components; }
    public boolean placeholder() { return placeholder; }
    public boolean ruleFiles() { return ruleFiles; }
    public void configure(at.dumphey.itemeditor.itemeditor.modules.home.EditorMenu menu) {
        disabledEditors.forEach(menu::unregisterOption);
    }

    private final boolean vanilla;
    private final boolean customCommands;
    private final boolean customEnchantments;
    private final boolean consumables;
    private final boolean modernApi;

    public PluginModules(Configuration config) {
        this(config, true);
    }

    public PluginModules(Configuration config, boolean modernApi) {
        this.modernApi = modernApi;
        vanilla = config.getBoolean("modules." + VANILLA, true);
        templates = vanilla && modernApi && config.getBoolean("modules.templates", true);
        components = vanilla && modernApi && config.getBoolean("modules.components", true);
        savedItems = config.getBoolean("modules.saved-items", true);
        placeholder = config.getBoolean("modules.placeholderapi", true);
        ruleFiles = config.getBoolean("modules.rule-files", true);
        if (!templates) disabledEditors.add("template");
        if (!components) disabledEditors.add("components");
        for (String id : "name lore flags enchantments attributes durability unbreakable potions book skull leather".split(" ")) {
            if (!config.getBoolean("modules.editors." + id, true)) disabledEditors.add(id);
        }
        customCommands = config.getBoolean("modules." + CUSTOM_COMMANDS, true);
        consumables = config.isSet("modules." + CONSUMABLES)
                ? config.getBoolean("modules." + CONSUMABLES) : customCommands;
        customEnchantments = modernApi && config.getBoolean("modules." + CUSTOM_ENCHANTMENTS, true);
    }

    public boolean vanilla() {
        return vanilla;
    }

    public boolean customCommands() {
        return customCommands;
    }

    public boolean customEnchantments() {
        return customEnchantments;
    }

    public boolean consumables() {
        return consumables;
    }

    public boolean itemEditor() {
        return vanilla || customCommands || customEnchantments || consumables;
    }

    public boolean triggerEngine() {
        return customCommands || customEnchantments || consumables;
    }

    /** Config key of the disabled module that owns a command, or null if available. */
    public String disabledCommand(String command, String subcommand) {
        switch (command.toLowerCase(Locale.ROOT)) {
            case "template":
                return templates ? null : (vanilla ? "templates" : VANILLA);
            case "save": case "get": case "manage": case "give": case "delete": case "list":
                return savedItems ? null : "saved-items";
            case "edit":
            case "reopen":
                return itemEditor() ? null : "vanilla / custom-commands / consumables / custom-enchantments";
            case "consumable":
                return consumables ? null : CONSUMABLES;
            case "customitem":
            case "citem":
                return customCommands ? null : CUSTOM_COMMANDS;
            case "rules":
                return triggerEngine() ? null : CUSTOM_COMMANDS + ", " + CUSTOM_ENCHANTMENTS + ", " + CONSUMABLES;
            case "tag":
                if ("enchant".equalsIgnoreCase(subcommand) || "refresh".equalsIgnoreCase(subcommand)) {
                    return customEnchantments ? null : CUSTOM_ENCHANTMENTS;
                }
                if ("item".equalsIgnoreCase(subcommand)) {
                    return customCommands ? null : CUSTOM_COMMANDS;
                }
                return customCommands || customEnchantments ? null : CUSTOM_COMMANDS + ", " + CUSTOM_ENCHANTMENTS;
            default:
                return null;
        }
    }
}
