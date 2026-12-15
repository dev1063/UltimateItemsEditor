package at.dumphey.itemeditor;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.InvalidConfigurationException;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Read the physical YAML without Bukkit defaults, which can hide missing switches. */
public final class ModuleConfig {
    private ModuleConfig() {}
    public static final List<String> EDITORS = Collections.unmodifiableList(Arrays.asList(
            "name", "lore", "flags", "enchantments", "attributes", "durability",
            "unbreakable", "potions", "book", "skull", "leather"));
    public static final List<String> KEYS;
    private static final Map<String,String> LEGACY = new LinkedHashMap<>();
    static {
        List<String> keys = new ArrayList<>(Arrays.asList("vanilla", "templates", "components",
                "armor-sets", "saved-items", "consumables", "triggers", "custom-commands",
                "custom-items", "custom-enchantments", "rule-files", "mythicmobs", "placeholderapi", "textures"));
        for (String id : EDITORS) keys.add("editors." + id);
        KEYS = Collections.unmodifiableList(keys);
        LEGACY.put("triggers", "triggers.enabled");
        LEGACY.put("custom-items", "customitems.enabled");
        LEGACY.put("armor-sets", "vanilla-armor-sets.enabled");
        LEGACY.put("mythicmobs", "integrations.mythicmobs.enabled");
        LEGACY.put("consumables", "consumables.enabled");
    }

    public static YamlConfiguration read(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.load(file.toFile());
        for (String section : Arrays.asList("modules", "modules.editors")) {
            if (cfg.contains(section) && !cfg.isConfigurationSection(section))
                throw new InvalidConfigurationException(section + " must be a YAML section");
        }
        for (String key : KEYS) validate(cfg, "modules." + key);
        for (String path : LEGACY.values()) validate(cfg, path);
        return cfg;
    }

    private static void validate(YamlConfiguration cfg, String path) throws InvalidConfigurationException {
        if (cfg.contains(path) && !cfg.isBoolean(path))
            throw new InvalidConfigurationException(path + " must be true or false (without quotes)");
    }

    public static Path migrate(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration cfg = read(file);
        boolean changed = false;
        for (String key : KEYS) {
            String path = "modules." + key;
            String old = LEGACY.get(key);
            boolean value = !"armor-sets".equals(key) && !"textures".equals(key);
            if ("consumables".equals(key)) value = cfg.getBoolean("modules.custom-commands", true);
            if (old != null && cfg.contains(old)) {
                value = cfg.getBoolean(old) && (!"consumables".equals(key) || cfg.getBoolean(path, value));
                if ("consumables".equals(key)) cfg.set(path, value);
                cfg.set(old, null);
                String parent = old.substring(0, old.lastIndexOf('.'));
                if (cfg.getConfigurationSection(parent).getKeys(false).isEmpty()) cfg.set(parent, null);
                changed = true;
            }
            if (!cfg.contains(path)) {
                cfg.set(path, value);
                changed = true;
            }
        }
        if (!changed) return null;
        cfg.setComments("modules", Arrays.asList("true = ON, false = OFF. /ie modules. Reinicia para aplicar.",
                "vanilla > templates, components > armor-sets. triggers > custom-commands > custom-items.",
                "triggers > custom-enchantments. consumables y saved-items son independientes."));
        Path backup = Files.createTempFile(file.getParent(), "config-pre-2.3.1-", ".bak");
        Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
        save(file, cfg);
        return backup;
    }

    public static void set(Path file, String key, boolean value) throws IOException, InvalidConfigurationException {
        if (!KEYS.contains(key)) throw new IllegalArgumentException(key);
        YamlConfiguration cfg = read(file);
        cfg.set("modules." + key, value);
        save(file, cfg);
    }

    private static void save(Path file, YamlConfiguration cfg) throws IOException, InvalidConfigurationException {
        Path tmp = Files.createTempFile(file.getParent(), "modules-", ".tmp");
        try {
            cfg.save(tmp.toFile());
            read(tmp);
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unavailable) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
