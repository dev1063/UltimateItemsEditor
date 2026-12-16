package at.dumphey.itemeditor.itemeditor.modules.enchantments;

import at.dumphey.itemeditor.engine.EnchantCatalog;
import at.dumphey.itemeditor.ui.design.PageBar;
import at.dumphey.itemeditor.ui.items.ActionUiItem;
import at.dumphey.itemeditor.ui.items.StaticUiItem;
import at.dumphey.itemeditor.ui.template.UiScreen;
import at.dumphey.itemeditor.utils.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class EnchantHelpScreen extends UiScreen {
    private static final int PAGE_SIZE = 45;
    private final EnchantCatalog catalog;
    private final Group category;
    private final Material held;
    private int page;

    public EnchantHelpScreen(Player player, EnchantCatalog catalog) { this(player, catalog, null, null); }

    private EnchantHelpScreen(Player player, EnchantCatalog catalog, Group category, Material held) {
        super(player, 54, held != null ? "Para tu objeto" :
                category == null ? "Guía de encantamientos" : "Encantamientos · " + category.title);
        this.held = held;
        this.catalog = catalog;
        this.category = category;
    }

    @Override protected void onUpdate() {
        var hand = player.getInventory().getItemInMainHand();
        var all = catalog.entries();
        if (category == null && held == null) {
            int slot = 10;
            for (Group group : Group.values()) {
                long count = all.stream().filter(entry -> entry.materials().stream().anyMatch(group::matches)).count();
                setItem(slot++, new ActionUiItem(this, player,
                        ItemBuilder.uiItem(group.icon, "§e" + group.title, "§7" + count + " encantamientos", "§aClic para consultar"),
                        () -> open(new EnchantHelpScreen(player, catalog, group, null))));
            }
            Material type = hand.getType();
            if (type.isAir()) {
                setItem(31, new StaticUiItem(this, player, ItemBuilder.uiItem(Material.COMPASS, "§bPara tu objeto",
                        "§7Abre la guía con el objeto en la mano.")));
            } else {
                long count = all.stream().filter(entry -> entry.accepts(type)).count();
                setItem(31, new ActionUiItem(this, player, ItemBuilder.uiItem(type, "§bPara tu objeto",
                        "§7" + count + " compatibles con el material", "§aVer niveles y posibles mejoras"),
                        () -> open(new EnchantHelpScreen(player, catalog, null, type))));
            }
            setItem(53, new ActionUiItem(this, player, ItemBuilder.uiItem(Material.ARROW, "Cerrar"), () ->
                    org.bukkit.Bukkit.getScheduler().runTask(at.dumphey.itemeditor.UltimateItemsEditor.getInstance(), () -> {
                        if (isInventory(player.getOpenInventory().getTopInventory())) player.closeInventory();
                    })));
            fillEmptyWithFiller();
            return;
        }
        var tags = held == null || hand.getType() != held ? null : catalog.inspect(hand);
        var entries = all.stream().filter(entry -> held != null ? entry.accepts(held)
                        : entry.materials().stream().anyMatch(category::matches))
                .sorted(Comparator.comparing(EnchantCatalog.Entry::name, String.CASE_INSENSITIVE_ORDER)).toList();
        int pages = Math.max(1, PageBar.pages(entries.size(), PAGE_SIZE));
        page = Math.min(page, pages - 1);
        for (int i = page * PAGE_SIZE; i < Math.min(entries.size(), (page + 1) * PAGE_SIZE); i++) {
            var entry = entries.get(i);
            List<String> lore = new ArrayList<>();
            if (catalog.restricted(entry.id())) lore.add("§6★ Exclusivo · Entrega especial");
            lore.add("§7Nivel máximo §f" + entry.maxLevel());
            if (entry.activation(1) != 100 || entry.activation(entry.maxLevel()) != 100) {
                var chances = new java.util.ArrayList<String>();
                for (int n = 1; n <= entry.maxLevel(); n++) chances.add(
                        java.math.BigDecimal.valueOf(entry.activation(n)).stripTrailingZeros().toPlainString() + "%");
                wrap(lore, "Activación por nivel · " + String.join(" / ", chances));
            }
            if (entry.cooldownMillis() > 0) lore.add("§7Espera entre usos §f"
                    + java.math.BigDecimal.valueOf(entry.cooldownMillis(), 3).stripTrailingZeros().toPlainString() + " s");
            if (held != null && hand.getType() == held) {
                int level = tags == null ? 0 : tags.level(entry.id());
                if (level > 0) lore.add("§bNivel actual " + level);
                if (level >= entry.maxLevel()) lore.add("§6Ya tienes el nivel máximo");
                else if (!catalog.allows(tags, entry.id())) lore.add("§cConflicto o límite de encantamientos");
                else lore.add("§aSiguiente nivel " + (level + 1));
            }
            lore.add("");
            wrap(lore, entry.description().isBlank() ? "Este encantamiento no tiene descripción." : entry.description());
            lore.add("");
            if (held == null) {
                lore.add("§eEquipo compatible");
                var kinds = entry.materials().stream().map(EnchantHelpScreen::equipment).distinct().sorted().toList();
                wrap(lore, String.join(", ", kinds));
                lore.add("§8Consulta el material en «Para tu objeto»");
            }
            lore.add("§8ID " + entry.id());
            setItem(i % PAGE_SIZE, new StaticUiItem(this, player,
                    ItemBuilder.uiItem(Material.ENCHANTED_BOOK, entry.rarityColor() + entry.name(), lore.toArray(String[]::new))));
        }
        if (entries.isEmpty()) setItem(22, new StaticUiItem(this, player, ItemBuilder.uiItem(Material.PAPER, "Sin encantamientos")));
        if (pages > 1) {
            var controls = PageBar.create(this, player, page, pages, "", value -> { page = value; update(); });
            for (int i = 0; i < controls.length; i++) setItem(48 + i, controls[i]);
        }
        setItem(53, new ActionUiItem(this, player, ItemBuilder.uiItem(Material.ARROW, "Categorías"),
                () -> open(new EnchantHelpScreen(player, catalog))));
        fillEmptyWithFiller();
    }

    private static String equipment(Material type) {
        String name = type.name();
        return switch (name.substring(name.lastIndexOf('_') + 1)) {
            case "BOOTS" -> "Botas";
            case "LEGGINGS" -> "Pantalones";
            case "CHESTPLATE" -> "Peto";
            case "HELMET" -> "Casco";
            case "SWORD" -> "Espada";
            case "AXE" -> "Hacha";
            case "HOE" -> "Azada";
            case "SHOVEL" -> "Pala";
            case "PICKAXE" -> "Pico";
            case "BOW" -> "Arco";
            case "CROSSBOW" -> "Ballesta";
            case "ELYTRA" -> "Élitros";
            case "MACE" -> "Maza";
            case "TRIDENT" -> "Tridente";
            case "ROD" -> name.equals("FISHING_ROD") ? "Caña de pescar" : name;
            case "SHEARS" -> "Tijeras";
            case "SHIELD" -> "Escudo";
            case "STEEL" -> name.equals("FLINT_AND_STEEL") ? "Mechero" : name;
            case "BRUSH" -> "Pincel";
            default -> name.toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        };
    }

    private static void wrap(List<String> lines, String text) {
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (line.length() != 0 && line.length() + word.length() > 41) {
                lines.add("§7" + line);
                line.setLength(0);
            }
            if (line.length() != 0) line.append(' ');
            line.append(word);
        }
        if (line.length() != 0) lines.add("§7" + line);
    }

    private enum Group {
        ARMOR("Armadura", Material.DIAMOND_CHESTPLATE, "_HELMET", "_CHESTPLATE", "_LEGGINGS", "_BOOTS", "ELYTRA"),
        SWORD("Espada", Material.DIAMOND_SWORD, "_SWORD"),
        PICKAXE("Pico", Material.DIAMOND_PICKAXE, "_PICKAXE"),
        SHOVEL("Pala", Material.DIAMOND_SHOVEL, "_SHOVEL"),
        BOW("Arco y ballesta", Material.BOW, "BOW", "CROSSBOW"),
        FISHING("Caña de pescar", Material.FISHING_ROD, "FISHING_ROD"),
        OTHER("Otros equipos", Material.MACE);

        final String title;
        final Material icon;
        final List<String> keys;

        Group(String title, Material icon, String... keys) {
            this.title = title;
            this.icon = icon;
            this.keys = List.of(keys);
        }

        boolean matches(Material material) {
            if (this == OTHER) {
                for (Group group : values()) if (group != OTHER && group.matches(material)) return false;
                return true;
            }
            return keys.stream().anyMatch(key -> key.startsWith("_") ? material.name().endsWith(key) : material.name().equals(key));
        }
    }
}
