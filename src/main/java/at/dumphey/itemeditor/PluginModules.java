package at.dumphey.itemeditor;

import org.bukkit.configuration.Configuration;

import java.util.Locale;

/** Startup switches. Changes take effect at the next server restart. */
public final class PluginModules {
    public static final String VANILLA = "vanilla";
    public static final String CUSTOM_COMMANDS = "custom-commands";
    public static final String CONSUMABLES = "consumables";
    public static final String CUSTOM_ENCHANTMENTS = "custom-enchantments";

    private final java.util.Map<String, Boolean> requested = new java.util.LinkedHashMap<>();
    private final java.util.Set<String> active = new java.util.HashSet<>();
    private final boolean modernApi;

    public PluginModules(Configuration config) { this(config, true); }

    public PluginModules(Configuration config, boolean modernApi) {
        this.modernApi = modernApi;
        for (String id : ModuleConfig.KEYS) {
            boolean on = config.getBoolean("modules." + id, !"armor-sets".equals(id) && !"textures".equals(id));
            requested.put(id, on);
            if (on && dependency(id) == null) active.add(id);
        }
    }

    public boolean requested(String id) { return Boolean.TRUE.equals(requested.get(id)); }
    public boolean active(String id) { return active.contains(id); }
    public String dependency(String id) {
        if (id.startsWith("editors.") || id.equals("templates") || id.equals("components")) {
            if (!vanilla()) return "vanilla";
        }
        if (id.equals("armor-sets") && !components()) return "components";
        if (id.equals("custom-items") && !customCommands()) return CUSTOM_COMMANDS;
        if ((id.equals(CUSTOM_COMMANDS) || id.equals(CUSTOM_ENCHANTMENTS)) && !active("triggers")) return "triggers";
        if ((id.equals("rule-files") || id.equals("mythicmobs")) && !(customCommands() || customEnchantments()))
            return "custom-commands / custom-enchantments";
        if (!modernApi && (id.equals("components") || id.equals("templates") || id.equals("editors.attributes")
                || id.equals(CUSTOM_ENCHANTMENTS) || id.equals("textures"))) return "API moderna";
        return null;
    }
    public boolean templates() { return active("templates"); }
    public boolean savedItems() { return active("saved-items"); }
    public boolean components() { return active("components"); }
    public boolean placeholder() { return active("placeholderapi"); }
    public boolean ruleFiles() { return active("rule-files"); }
    public boolean vanilla() { return active(VANILLA); }
    public boolean customCommands() { return active(CUSTOM_COMMANDS); }
    public boolean customEnchantments() { return active(CUSTOM_ENCHANTMENTS); }
    public boolean consumables() { return active(CONSUMABLES); }
    public void configure(at.dumphey.itemeditor.itemeditor.modules.home.EditorMenu menu) {
        if (!templates()) menu.unregisterOption("template");
        if (!components()) menu.unregisterOption("components");
        for (String id : ModuleConfig.EDITORS) if (!active("editors." + id)) menu.unregisterOption(id);
    }
    public boolean itemEditor() {
        return active("textures") || templates() || components() || active("custom-items") || customEnchantments() || consumables()
                || ModuleConfig.EDITORS.stream().anyMatch(id -> active("editors." + id));
    }
    public boolean triggerEngine() { return customCommands() || customEnchantments() || consumables(); }

    /** Config key of the disabled module that owns a command, or null if available. */
    public String disabledCommand(String command, String subcommand) {
        switch (command.toLowerCase(Locale.ROOT)) {
            case "textures":
                return active("textures") ? null : "textures";
            case "armor": return active("armor-sets") ? null : "armor-sets";
            case "enchant":
                return customEnchantments() ? null : CUSTOM_ENCHANTMENTS;
            case "template":
                return templates() ? null : (vanilla() ? "templates" : VANILLA);
            case "backup": case "restore": case "save": case "get": case "manage": case "give": case "delete": case "list":
                return savedItems() ? null : "saved-items";
            case "edit":
            case "reopen":
                return itemEditor() ? null : "vanilla / custom-commands / consumables / custom-enchantments";
            case "consumable":
                return consumables() ? null : CONSUMABLES;
            case "customitem":
            case "citem":
                return active("custom-items") ? null : "custom-items";
            case "rules":
                return customCommands() || customEnchantments() ? null : "triggers / custom-commands / custom-enchantments";
            case "tag":
                if ("enchant".equalsIgnoreCase(subcommand) || "refresh".equalsIgnoreCase(subcommand)) {
                    return customEnchantments() ? null : CUSTOM_ENCHANTMENTS;
                }
                if ("item".equalsIgnoreCase(subcommand)) {
                    return customCommands() ? null : CUSTOM_COMMANDS;
                }
                return customCommands() || customEnchantments() ? null : CUSTOM_COMMANDS + ", " + CUSTOM_ENCHANTMENTS;
            default:
                return null;
        }
    }
}
