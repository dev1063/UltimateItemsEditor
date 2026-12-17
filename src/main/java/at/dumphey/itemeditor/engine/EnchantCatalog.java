package at.dumphey.itemeditor.engine;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compiles the catalog once per reload into the engine's existing enchantment index. */
public final class EnchantCatalog {
    private static final String RESOURCE = "custom-enchantments.yml";
    private static final int MAX_LEVEL = 16;

    private final TriggerEngine engine;
    private static final String[] ROMAN = {"", "I","II","III","IV","V","VI","VII","VIII","IX","X","XI","XII","XIII","XIV","XV","XVI"};
    private final Map<String, java.util.Set<String>> conflicts = new LinkedHashMap<>();
    private int limit, maxExtra;
    int maxExtra() { return limit == 0 ? 0 : maxExtra; }
    int capacity(int extra) { return limit == 0 ? 0 : limit + Math.min(maxExtra, Math.max(0, extra)); }
    public void openWorkshop(org.bukkit.entity.Player player) { acquisition.open(player); }
    private boolean display, glint, roman, rarityColors;
    private ConfigurationSection bundledDescriptions;
    private final CatalogMining mining;
    private final CatalogWorkQueue work;
    private final CatalogEffects effects;
    private final CatalogCombat combat;
    private final VanillaEnchantAcquisition acquisition;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    EnchantCatalog(TriggerEngine engine) {
        this.engine = engine;
        this.work = new CatalogWorkQueue(engine.plugin());
        this.mining = new CatalogMining(engine);
        this.effects = new CatalogEffects(engine, work);
        this.combat = new CatalogCombat(engine, effects, work);
        this.acquisition = new VanillaEnchantAcquisition(engine, this);
    }

    boolean isSecondaryDamage() {
        return combat.isSecondaryDamage();
    }

    public long discardedWork() {
        return work.discarded() + mining.discarded() + effects.discarded();
    }

    public String workload() {
        return "Excavaciones " + mining.pendingJobs() + " · Drops pendientes " + effects.pendingDrops()
                + " · Efectos pendientes " + work.pending() + " · Descartes " + discardedWork();
    }

    public org.bukkit.inventory.ItemStack createToken(String id, int level) {
        Entry entry = get(id);
        return entry == null || level < 1 || level > entry.maxLevel() ? null : acquisition.createBook(entry, level);
    }

    public org.bukkit.inventory.ItemStack createSupply(String id) { return acquisition.createSupply(id); }

    void startAcquisition() {
        acquisition.start();
    }

    void stop() {
        acquisition.stop();
        work.stop();
        mining.stop();
        effects.stop();
        combat.stop();
    }

    private java.util.Set<String> restricted = java.util.Set.of();
    public boolean restricted(String id) { return restricted.contains(id) || restricted.contains("*"); }
    List<Entry> publicEntries() {
        return entries.values().stream().filter(entry -> !restricted(entry.id())).toList();
    }

    List<Rule> load() {
        conflicts.clear();
        org.bukkit.configuration.Configuration config = engine.plugin().getConfig();
        String key = "custom-enchant-display.";
        limit = Math.max(0, Math.min(64, config.getInt(key + "max-per-item", 4)));
        maxExtra = Math.max(0, Math.min(32, config.getInt("workshop.extra-slots", 4)));
        display = config.getBoolean(key + "enabled", true);
        glint = config.getBoolean(key + "glint", true);
        roman = config.getBoolean(key + "roman", true);
        rarityColors = config.getBoolean(key + "rarity-colors", true);
        work.loadLimits();
        mining.loadLimits();
        effects.loadLimits();
        try (InputStream stream = engine.plugin().getResource(RESOURCE)) {
            if (stream != null) {
                try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    bundledDescriptions = YamlConfiguration.loadConfiguration(reader).getConfigurationSection("enchantments");
                }
            }
        } catch (java.io.IOException ex) {
            engine.addError(RESOURCE + ": " + ex.getMessage());
        }
        final File file = new File(engine.plugin().getDataFolder(), RESOURCE);
        final YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (!file.exists()) {
                engine.plugin().saveResource(RESOURCE, false);
            }
            yaml.load(file);
            upgrade(file, yaml);
        } catch (Exception ex) {
            engine.addError(RESOURCE + ": " + ex.getMessage());
            entries.clear();
            return Collections.emptyList();
        }
        var compiled = compile(yaml);
        String path = "custom-enchant-acquisition.blacklist";
        java.util.Set<String> excluded = new java.util.HashSet<>();
        if (config.contains(path) && !config.isList(path)) {
            engine.plugin().getLogger().warning(path + " debe ser una lista. Adquisición pública suspendida.");
            excluded.add("*");
        }
        for (Object value : config.getList(path, java.util.List.of())) {
            String id = String.valueOf(value).trim().toLowerCase(java.util.Locale.ROOT);
            if (!(value instanceof String) || (!id.equals("*") && !ItemTags.isValidId(id))) {
                engine.plugin().getLogger().warning(path + " contiene un ID inválido. Adquisición pública suspendida.");
                excluded.add("*");
            } else {
                if (!id.equals("*") && !entries.containsKey(id)) engine.plugin().getLogger().warning(path + " · ID desconocido " + id);
                excluded.add(id);
            }
        }
        restricted = java.util.Set.copyOf(excluded);
        return compiled;
    }

    private void upgrade(File file, YamlConfiguration yaml) {
        final ConfigurationSection userEntries = yaml.getConfigurationSection("enchantments");
        if (yaml.getInt("catalog-version") >= 7 || userEntries == null) {
            return;
        }
        final YamlConfiguration bundled = new YamlConfiguration();
        try (InputStream stream = engine.plugin().getResource(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("missing bundled catalog");
            }
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                bundled.load(reader);
            }
            java.nio.file.Path backup = java.nio.file.Files.createTempFile(file.toPath().getParent(), "catalog-pre-v7-", ".bak");
            java.nio.file.Files.copy(file.toPath(), backup, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            mergeDefaults(yaml, bundled);
            final Map<String, Object> raw = Cfg.map(Cfg.plain(yaml));
            DefinitionFiles.write(file, raw);
        } catch (Exception ex) {
            engine.addError(RESOURCE + " upgrade: " + ex.getMessage());
        }
    }

    static void mergeDefaults(YamlConfiguration yaml, YamlConfiguration bundled) {
        final ConfigurationSection userEntries = yaml.getConfigurationSection("enchantments");
        if (userEntries == null || yaml.getInt("catalog-version") >= 7) return;
        final ConfigurationSection defaults = bundled.getConfigurationSection("enchantments");
        final boolean missingEntries = yaml.getInt("catalog-version") < 3;
        for (String id : defaults.getKeys(false)) {
            if (!userEntries.contains(id)) {
                if (missingEntries || defaults.getInt(id + ".introduced", 0) > yaml.getInt("catalog-version")) {
                    userEntries.createSection(id, Cfg.map(Cfg.plain(defaults.get(id))));
                }
                continue;
            }
            if (yaml.getInt("catalog-version") >= 4) continue;
            final ConfigurationSection configured = userEntries.getConfigurationSection(id);
            final ConfigurationSection original = defaults.getConfigurationSection(id);
            if (configured == null || original == null) continue;
            if (!configured.contains("rarity")) configured.set("rarity", original.get("rarity"));
            if (!configured.contains("level-rarities")) {
                final ConfigurationSection configuredLevels = configured.getConfigurationSection("levels");
                final ConfigurationSection defaultLevels = original.getConfigurationSection("level-rarities");
                if (configuredLevels == null || defaultLevels == null) continue;
                final Map<String, Object> applicable = new LinkedHashMap<>();
                for (String level : defaultLevels.getKeys(false)) {
                    if (configuredLevels.contains(level)) applicable.put(level, defaultLevels.get(level));
                }
                if (!applicable.isEmpty()) configured.set("level-rarities", applicable);
            }
        }
        ConfigurationSection autoCook = userEntries.getConfigurationSection("autocook");
        if (autoCook != null && java.util.Objects.equals(Cfg.plain(autoCook.get("conditions")),
                List.of(Map.of("chance", 45)))) autoCook.set("conditions", null);
        updateDefaultDescription(userEntries, defaults, "autocook", "Puede fundir los drops compatibles con recetas de horno.");
        updateDefaultDescription(userEntries, defaults, "tunneler", "Excava planos de 3×3 a 6×6 con pico o pala.");
        // Migrate only unmodified chance values and matching level counts.
        for (String id : userEntries.getKeys(false)) {
            var entry = userEntries.getConfigurationSection(id);
            var rates = defaults.getIntegerList(id + ".activation");
            if (entry == null || entry.contains("activation") || rates.isEmpty()
                    || !entry.isConfigurationSection("levels")
                    || rates.size() != entry.getConfigurationSection("levels").getKeys(false).size()) continue;
            var old = new ArrayList<>(entry.getMapList("conditions"));
            if (old.size() == entry.getList("conditions", List.of()).size()
                    && old.remove(Map.of("chance", rates.get(0)))) {
                entry.set("conditions", old.isEmpty() ? null : old);
                entry.set("activation", rates);
            }
        }
        yaml.set("catalog-version", 7);
    }

    private static void updateDefaultDescription(ConfigurationSection current, ConfigurationSection bundled,
                                                 String id, String previous) {
        String key = id + ".description";
        if (previous.equals(current.getString(key))) current.set(key, bundled.getString(key));
    }

    /** Compile into isolated maps before tearing down the running listeners or changing the catalog. */
    public void validateReload() {
        File file = new File(engine.plugin().getDataFolder(), RESOURCE);
        if (!file.exists() && entries.isEmpty()) return;
        YamlConfiguration candidate = new YamlConfiguration();
        try {
            candidate.load(file);
        } catch (Exception ex) {
            throw new IllegalStateException(RESOURCE + " · " + ex.getMessage(), ex);
        }
        List<String> problems = new ArrayList<>();
        compile(candidate, new LinkedHashMap<>(), new LinkedHashMap<>(), problems::add);
        if (!problems.isEmpty()) throw new IllegalStateException(problems.get(0));
    }

    List<Rule> compile(ConfigurationSection yaml) {
        entries.clear();
        conflicts.clear();
        return compile(yaml, entries, conflicts, engine::addError);
    }

    private List<Rule> compile(ConfigurationSection yaml, Map<String, Entry> entries,
            Map<String, java.util.Set<String>> conflicts, java.util.function.Consumer<String> error) {
        final List<Rule> rules = new ArrayList<>();
        final ConfigurationSection catalog = yaml.getConfigurationSection("enchantments");
        if (catalog == null) {
            error.accept(RESOURCE + ": falta la sección 'enchantments'");
            return rules;
        }

        for (String id : catalog.getKeys(false)) {
            final ParseContext pc = new ParseContext(engine, RESOURCE).child(id);
            try {
                final Map<String, Object> map = Cfg.map(Cfg.plain(catalog.get(id)));
                if (id == null || !ItemTags.isValidId(id) || map == null) {
                    throw pc.error("expected a valid lowercase enchantment ID and a configuration section");
                }
                if (map.get("enabled") != null && !Cfg.bool(map.get("enabled"), pc.child("enabled"))) {
                    continue;
                }

                final String name = String.valueOf(map.getOrDefault("name", id));
                final Map<String, Object> levels = Cfg.map(map.remove("levels"));
                final Object rarityValue = map.remove("rarity");
                final EnchantRarity rarity = rarityValue == null ? EnchantRarity.COMMON
                        : EnchantRarity.parse(rarityValue, pc.child("rarity"));
                final Object levelRarityValue = map.remove("level-rarities");
                final Map<String, Object> levelRarities = Cfg.map(levelRarityValue);
                if (levelRarityValue != null && levelRarities == null) {
                    throw pc.child("level-rarities").error("expected a level-to-rarity map");
                }
                map.remove("name");
                map.remove("introduced");
                String defaultDescription = bundledDescriptions == null ? "" : bundledDescriptions.getString(id + ".description", "");
                String description = String.valueOf(map.getOrDefault("description", defaultDescription));
                map.remove("description");
                Object tokenValue = map.remove("token");
                Map<String, Object> token = Cfg.map(tokenValue);
                if (tokenValue != null && token == null) throw pc.error("token must be a section");
                if (token == null) token = Collections.emptyMap();
                Cfg.checkKeys(token, pc.child("token"), "material", "success-percent", "destruction-percent",
                        "methods", "color");
                VanillaEnchantAcquisition.validateToken(token, pc.child("token"));
                java.util.Set<String> blocked = new java.util.HashSet<>();
                Object values = map.remove("conflicts");
                if (values != null) {
                    if (!(values instanceof List)) throw pc.error("conflicts must be a list of IDs");
                    for (Object value : (List<?>) values) {
                        String other = String.valueOf(value);
                        if (!ItemTags.isValidId(other) || id.equals(other)) throw pc.error("invalid conflict: " + other);
                        blocked.add(other);
                    }
                }
                final Object alternate = map.remove("alternate-trigger");
                if (levels == null || levels.isEmpty() || levels.size() > MAX_LEVEL) {
                    throw pc.child("levels").error("expected 1 to " + MAX_LEVEL + " consecutive levels");
                }
                if (map.containsKey("actions") || map.containsKey("item") || map.containsKey("enchant")
                        || Cfg.list(map.get("materials")).isEmpty()) {
                    throw pc.error("provide materials and actions inside levels; item/enchant bindings are automatic");
                }

                final RuleAction[] actions = new RuleAction[levels.size() + 1];
                final double[] chance = new double[actions.length];
                java.util.Arrays.fill(chance, 100);
                Object rates = map.remove("activation");
                if (rates != null) {
                    if (!(rates instanceof List<?> list) || list.size() != levels.size())
                        throw pc.error("activation requires one percentage per level");
                    for (int n = 1; n < chance.length; n++) {
                        chance[n] = Cfg.number(list.get(n-1), pc.child("activation"));
                        if (!Double.isFinite(chance[n]) || chance[n] < 0 || chance[n] > 100)
                            throw pc.error("activation must be between 0 and 100");
                    }
                }
                final EnchantRarity[] rarityByLevel = new EnchantRarity[actions.length];
                if (levelRarities != null) {
                    for (String level : levelRarities.keySet()) {
                        if (!levels.containsKey(level)) {
                            throw pc.child("level-rarities").child(level).error("level is not defined");
                        }
                    }
                }
                map.put("enchant", id);
                map.put("actions", levels.get("1"));
                final Rule base = RuleLoader.compile(engine, "catalog." + id, RESOURCE, map);
                for (int level = 1; level < actions.length; level++) {
                    final ParseContext levelContext = pc.child("levels").child(String.valueOf(level));
                    final Object tier = levelRarities == null ? null : levelRarities.get(String.valueOf(level));
                    rarityByLevel[level] = tier == null ? rarity
                            : EnchantRarity.parse(tier, pc.child("level-rarities").child(String.valueOf(level)));
                    final RuleAction[] compiled = level == 1 ? base.actions()
                            : Actions.parseAll(levels.get(String.valueOf(level)), levelContext);
                    if (compiled.length == 0) {
                        throw levelContext.error("expected at least one action");
                    }
                    actions[level] = Actions.sequence(compiled);
                }
                Rule alternateRule = null;
                if (alternate != null) {
                    map.put("trigger", alternate);
                    alternateRule = RuleLoader.compile(engine, "catalog." + id + ".alternate", RESOURCE, map)
                            .withLevelActions(actions, chance);
                }
                entries.put(id, new Entry(id, name, description, token, rarity, rarityByLevel, base, chance));
                conflicts.put(id, blocked);
                rules.add(base.withLevelActions(actions, chance));
                if (alternateRule != null) {
                    rules.add(alternateRule);
                }
            } catch (ConfigException | RuntimeException ex) {
                error.accept(pc.path() + ": " + ex.getMessage());
            }
        }
        return rules;
    }

    public Entry get(String id) {
        return entries.get(id);
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries.values()));
    }

    public static final class Entry {
        private final String id;
        private final String name;
        private final String description;
        final Map<String, Object> token;
        private final EnchantRarity rarity;
        private final EnchantRarity[] rarityByLevel;
        private final Rule rule;
        private final double[] chance;
        public double activation(int level) { return chance[level]; }

        Entry(String id, String name, String description, Map<String, Object> token, EnchantRarity rarity, EnchantRarity[] rarityByLevel, Rule rule, double[] chance) {
            this.chance = chance;
            this.id = id;
            this.name = name;
            this.description = description;
            this.token = token;
            this.rarity = rarity;
            this.rarityByLevel = rarityByLevel;
            this.rule = rule;
        }

        public String id() {
            return id;
        }

        public String name() {
            return name;
        }

        public String description() { return description; }

        public long cooldownMillis() { return rule.getCooldownMs(); }

        public String rarityColor() { return rarity.color.toString(); }

        String label(int level, boolean roman) {
            String suffix = maxLevel() == 1 ? "" : " " + (roman ? ROMAN[level] : level);
            return name.replace('\n', ' ').replace('\r', ' ') + suffix;
        }

        String color(int level) {
            Object value = token.get("color");
            return value == null ? rarity(level).color.toString()
                    : org.bukkit.ChatColor.translateAlternateColorCodes('&', value.toString());
        }

        public int maxLevel() {
            return rarityByLevel.length - 1;
        }

        EnchantRarity rarity() {
            return rarity;
        }

        EnchantRarity rarity(int level) {
            return rarityByLevel[level];
        }

        public String rarityKey() {
            return rarity.key();
        }

        public String rarityKey(int level) {
            return rarity(level).key();
        }

        public java.util.Set<Material> materials() {
            return rule.getMaterials();
        }

        public boolean accepts(Material material) {
            return rule.getMaterials().contains(material);
        }
    }

    public ItemTagData inspect(ItemStack item) { return engine.tags().read(item); }

    public boolean allows(ItemTagData tags, String id) {
        if (tags == null) return true;
        Map<String, Integer> existing = tags.getEnchants();
        if (limit > 0 && !existing.containsKey(id)
                && existing.keySet().stream().filter(entries::containsKey).count() >= capacity(tags.extraSlots())) return false;
        for (String other : existing.keySet()) {
            if (conflicts.getOrDefault(id, Collections.emptySet()).contains(other)
                    || conflicts.getOrDefault(other, Collections.emptySet()).contains(id)) return false;
        }
        return true;
    }

    private org.bukkit.NamespacedKey key(String name) {
        return new org.bukkit.NamespacedKey(engine.plugin(), name);
    }

    // Only remove lines previously written by us, once per recorded line.
    public void detach(ItemMeta meta) {
        org.bukkit.persistence.PersistentDataContainer data = meta.getPersistentDataContainer();
        String old = data.get(key("catalog_lines"), org.bukkit.persistence.PersistentDataType.STRING);
        if (old != null && meta.hasLore()) {
            List<String> lore = new ArrayList<>(meta.getLore());
            for (String line : old.split("\n")) {
                lore.remove(line);
            }
            meta.setLore(lore.isEmpty() ? null : lore);
        }
        data.remove(key("catalog_lines"));
    }

    public void render(ItemMeta meta) {
        detach(meta);
        List<String> lines = new ArrayList<>();
        ItemTagData tags = engine.tags().read(meta);
        if (display && tags != null) {
            var ordered = new ArrayList<>(tags.getEnchants().entrySet());
            ordered.removeIf(tag -> get(tag.getKey()) == null || tag.getValue() <= 0
                    || tag.getValue() > get(tag.getKey()).maxLevel());
            ordered.sort(java.util.Comparator.<Map.Entry<String,Integer>>comparingInt(tag ->
                    get(tag.getKey()).rarity(tag.getValue()).ordinal()).reversed().thenComparing(Map.Entry::getKey));
            for (Map.Entry<String, Integer> tag : ordered) {
                Entry entry = get(tag.getKey());
                int level = tag.getValue();
                if (entry == null || level < 1 || level > entry.maxLevel()) continue;
                lines.add("§r" + (rarityColors ? entry.color(level) : "§7") + entry.label(level, roman));
            }
        }
        org.bukkit.persistence.PersistentDataContainer data = meta.getPersistentDataContainer();
        if (!lines.isEmpty()) {
            int count = lines.size();
            if (meta.hasLore()) lines.addAll(meta.getLore());
            meta.setLore(lines);
            data.set(key("catalog_lines"), org.bukkit.persistence.PersistentDataType.STRING,
                    String.join("\n", meta.getLore().subList(0, count)));
        }
        org.bukkit.NamespacedKey owned = key("catalog_glint");
        if (data.has(owned, org.bukkit.persistence.PersistentDataType.BYTE)) {
            if (meta.hasEnchantmentGlintOverride() && Boolean.TRUE.equals(meta.getEnchantmentGlintOverride())) meta.setEnchantmentGlintOverride(null);
            data.remove(owned);
        }
        if (glint && !lines.isEmpty() && !meta.hasEnchantmentGlintOverride()) {
            meta.setEnchantmentGlintOverride(true);
            data.set(owned, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        }
    }

    public boolean refresh(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        render(meta);
        return item.setItemMeta(meta);
    }

    public boolean apply(ItemStack item, String id, int level) {
        final Entry entry = get(id);
        if (item == null || level < 0 || (level > 0
                && (entry == null || level > entry.maxLevel() || !entry.accepts(item.getType())))) {
            return false;
        }
        final ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (id == null || !ItemTags.isValidId(id) || (level > 0 && !allows(engine.tags().read(meta), id))) return false;
        engine.tags().setEnchant(meta, id, level);
        render(meta);
        return item.setItemMeta(meta);
    }
}
