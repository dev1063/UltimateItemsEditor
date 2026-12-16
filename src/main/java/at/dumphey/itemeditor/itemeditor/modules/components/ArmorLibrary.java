package at.dumphey.itemeditor.itemeditor.modules.components;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

/** Parse once on reload. Armor indexes match PlayerInventory.getArmorContents(). */
final class ArmorLibrary {
    static final List<String> PARTS = List.of("boots","leggings","chestplate","helmet");
    static final List<String> LABELS = List.of("Botas","Pantalones","Peto","Casco");
    static final String PREFIX = "vanilla_set/";
    enum Trigger { HIT, HURT, MINE }
    record Power(String key, Trigger trigger, PotionEffect effect, int chance, int seconds, boolean advanced) {
        String label() {
            String name = switch (trigger) {
                case HIT -> "Golpear";
                case HURT -> "Recibir daño";
                case MINE -> "Minar";
            };
            String effectName = switch (effect.getType().getKey().getKey()) {
                case "regeneration" -> "Regeneración";
                case "resistance" -> "Resistencia";
                case "haste" -> "Prisa";
                case "night_vision" -> "Visión nocturna";
                case "speed" -> "Velocidad";
                case "strength" -> "Fuerza";
                case "water_breathing" -> "Respiración acuática";
                default -> effect.getType().getKey().getKey().replace('_',' ');
            };
            return name + " · " + effectName + " " + (effect.getAmplifier()+1) + " · " + chance + "%";
        }
    }
    record Bonus(int pieces, boolean exact, boolean advanced, Attribute attribute, AttributeModifier modifier) {
        boolean eligible(int count, int awakened) {
            return (!advanced || awakened == 4) && (exact ? count == pieces : count >= pieces);
        }
        String label() {
            String name = switch (attribute.getKey().getKey()) {
                case "armor" -> "Armadura";
                case "armor_toughness" -> "Dureza";
                case "attack_damage" -> "Daño";
                case "knockback_resistance" -> "Resistencia al empuje";
                case "attack_speed" -> "Velocidad de ataque";
                case "max_health" -> "Vida máxima";
                case "movement_speed" -> "Velocidad";
                case "block_break_speed" -> "Velocidad de minería";
                case "mining_efficiency" -> "Eficiencia al minar";
                case "block_interaction_range" -> "Alcance";
                case "water_movement_efficiency" -> "Movilidad acuática";
                case "submerged_mining_speed" -> "Minería bajo el agua";
                case "oxygen_bonus" -> "Oxígeno";
                default -> attribute.getKey().getKey().replace('_',' ');
            };
            return (modifier.getAmount() > 0 ? "+" : "") + java.math.BigDecimal.valueOf(modifier.getAmount())
                    .stripTrailingZeros().toPlainString() + " " + name;
        }
    }
    record Tier(String id, String name, String from, List<List<Bonus>> stats) {}
    record Suit(String id, String name, String description, List<Material> pieces, List<Bonus> bonuses, List<Power> powers) {}

    record Cost(Material material, int count, int levels) {
        String label() {
            String name = switch (material.name()) {
                case "NETHERITE_INGOT" -> "lingote de netherita";
                case "DIAMOND" -> "diamante";
                case "PRISMARINE_CRYSTALS" -> "cristal de prismarina";
                case "AMETHYST_SHARD" -> "fragmento de amatista";
                case "ECHO_SHARD" -> "fragmento de eco";
                case "BREEZE_ROD" -> "vara de brisa";
                case "HEART_OF_THE_SEA" -> "corazón del mar";
                default -> material.name().toLowerCase(Locale.ROOT).replace('_',' ');
            };
            return count + " × " + name + " · " + levels + " niveles";
        }
    }
    final Map<String,Cost> recipes = new HashMap<>();
    final Map<String,Tier> tiers = new LinkedHashMap<>();
    final Map<String,Suit> sets = new LinkedHashMap<>();
    private final JavaPlugin plugin;

    ArmorLibrary(JavaPlugin plugin, ConfigurationSection config) {
        this.plugin = plugin;
        var tierSection = section(config, "tiers");
        for (String id : tierSection.getKeys(false)) {
            checkId(id);
            if ("base".equals(id)) throw bad("base es un rango reservado");
            var spec = section(tierSection, id);
            recipe(spec,"recipe","crystal/" + id);
            var values = section(spec, "attributes");
            List<List<Bonus>> stats = new ArrayList<>();
            for (int slot = 0; slot < 4; slot++) {
                List<Bonus> attrs = new ArrayList<>();
                for (String attribute : values.getKeys(false))
                    attrs.add(bonus("tier/" + id + "/" + slot + "/" + attrs.size(), attribute, values.get(attribute),1,false,false));
                if (attrs.isEmpty() || attrs.size() > 16) throw bad(id + ".attributes");
                stats.add(List.copyOf(attrs));
            }
            tiers.put(id, new Tier(id, color(spec.getString("name", id)), spec.getString("from","base"),List.copyOf(stats)));
        }
        for (String id : tiers.keySet()) {
            Set<String> seen = new HashSet<>();
            for (String current = id; !"base".equals(current); current = tiers.get(current).from)
                if (!tiers.containsKey(current) || !seen.add(current)) throw bad("Ruta de rango inválida en " + id);
        }
        var setSection = section(config, "sets");
        for (String id : setSection.getKeys(false)) {
            checkId(id);
            var spec = section(setSection,id);
            if (!spec.getBoolean("enabled",true)) continue;
            recipe(spec,"recipe","piece/" + id);
            recipe(spec,"shard-recipe","shard/" + id);
            var pieces = new ArrayList<Material>();
            String base = spec.getString("material","DIAMOND");
            for (String part : PARTS) {
                Material material = Material.matchMaterial(spec.getString("pieces." + part, base + "_" + part));
                if (material == null || !matches(material, pieces.size())) throw bad(id + "." + part);
                pieces.add(material);
            }
            List<Bonus> bonuses = new ArrayList<>();
            for (var entry : maps(spec, "bonuses")) {
                int count = number(entry.get("pieces"), 1, 4);
                boolean advanced = flag(entry, "advanced");
                if (advanced && count != 4) throw bad(id + " · un bono avanzado exige 4 piezas");
                bonuses.add(bonus("set/" + id + "/" + bonuses.size(), String.valueOf(entry.get("attribute")),
                        entry.get("amount"), count, flag(entry, "exact"), advanced));
            }
            List<Power> powers = new ArrayList<>();
            for (var entry : maps(spec,"powers")) {
                var trigger = Trigger.valueOf(String.valueOf(entry.get("trigger")).toUpperCase(Locale.ROOT));
                var type = PotionEffectType.getByKey(NamespacedKey.minecraft(String.valueOf(entry.get("effect"))));
                if (type == null || type.isInstant()) throw bad(id + " · efecto no válido");
                var effect = new PotionEffect(type, number(entry.get("duration"),1,300)*20, number(entry.get("level"),1,10)-1);
                powers.add(new Power("armor/" + id + "/" + powers.size(), trigger, effect,
                        number(entry.get("chance"),1,100),number(entry.get("cooldown"),1,3600),flag(entry,"advanced")));
            }
            if (powers.isEmpty() && bonuses.isEmpty()) throw bad("Conjunto vacío " + id);
            sets.put(id, new Suit(id, color(spec.getString("name",id)), color(spec.getString("description","")),
                    List.copyOf(pieces), List.copyOf(bonuses), List.copyOf(powers)));
        }
    }

    private void recipe(ConfigurationSection spec,String field,String key) {
        if (!spec.contains(field)) return;
        var cfg = section(spec,field);
        if (!cfg.getBoolean("enabled",true)) return;
        Material material = Material.matchMaterial(cfg.getString("ingredient",""));
        if (material == null || !material.isItem() || material.isAir()) throw bad(key + " · ingrediente");
        recipes.put(key,new Cost(material,number(cfg.get("count"),1,256),number(cfg.get("levels"),0,1000)));
    }

    static boolean matches(Material type, int slot) {
        return slot == 2 && type == Material.ELYTRA || type.name().endsWith("_" + PARTS.get(slot).toUpperCase(Locale.ROOT));
    }

    private Bonus bonus(String path, String name, Object amount, int count, boolean exact, boolean advanced) {
        var key = NamespacedKey.fromString(name);
        var attribute = key == null ? null : Registry.ATTRIBUTE.get(key);
        if (attribute == null || !(amount instanceof Number n) || !Double.isFinite(n.doubleValue())
                || Math.abs(n.doubleValue()) > 100) throw bad(path + " · atributo o cantidad inválida " + name);
        var modifier = new AttributeModifier(new NamespacedKey(plugin, PREFIX + path), n.doubleValue(),
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY);
        return new Bonus(count, exact, advanced, attribute, modifier);
    }

    private static ConfigurationSection section(ConfigurationSection parent,String key) {
        var child = parent.getConfigurationSection(key);
        if (child == null) throw bad(parent.getCurrentPath() + "." + key);
        return child;
    }

    private static List<Map<?,?>> maps(ConfigurationSection section, String key) {
        var rows = section.getMapList(key);
        if (section.contains(key) && (!section.isList(key) || rows.size() != section.getList(key).size() || rows.size() > 32))
            throw bad(section.getCurrentPath() + "." + key);
        return rows;
    }
    private static boolean flag(Map<?,?> row, String name) {
        if (row.containsKey(name) && !(row.get(name) instanceof Boolean)) throw bad(name);
        return Boolean.TRUE.equals(row.get(name));
    }
    private static void checkId(String id) { if (!id.matches("[a-z0-9_-]{1,48}")) throw bad(id); }
    private static int number(Object value, int min, int max) {
        if (!(value instanceof Number n) || n.doubleValue() != n.intValue() || n.intValue() < min || n.intValue() > max)
            throw bad("Se esperaba un entero entre " + min + " y " + max + ", recibido " + value);
        return n.intValue();
    }
    private static String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }
    private static IllegalArgumentException bad(String path) { return new IllegalArgumentException("armory.yml · " + path); }
}
