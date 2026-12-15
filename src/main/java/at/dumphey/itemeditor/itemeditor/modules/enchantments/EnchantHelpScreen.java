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
    private int page;

    public EnchantHelpScreen(Player player, EnchantCatalog catalog) { this(player, catalog, null); }

    private EnchantHelpScreen(Player player, EnchantCatalog catalog, Group category) {
        super(player, 54, category == null ? "Guía de encantamientos" : "Encantamientos · " + category.title);
        this.catalog = catalog;
        this.category = category;
    }

    @Override protected void onUpdate() {
        if (category == null) {
            int slot = 10;
            for (Group group : Group.values()) {
                setItem(slot++, new ActionUiItem(this, player,
                        ItemBuilder.uiItem(group.icon, group.title, "Ver encantamientos y equipo compatible"),
                        () -> open(new EnchantHelpScreen(player, catalog, group))));
            }
            setItem(53, new ActionUiItem(this, player, ItemBuilder.uiItem(Material.ARROW, "Cerrar"), () ->
                    org.bukkit.Bukkit.getScheduler().runTask(at.dumphey.itemeditor.UltimateItemsEditor.getInstance(), () -> {
                        if (isInventory(player.getOpenInventory().getTopInventory())) player.closeInventory();
                    })));
            fillEmptyWithFiller();
            return;
        }
        var entries = catalog.entries().stream().filter(entry -> entry.materials().stream().anyMatch(category::matches))
                .sorted(Comparator.comparing(EnchantCatalog.Entry::name, String.CASE_INSENSITIVE_ORDER)).toList();
        int pages = Math.max(1, PageBar.pages(entries.size(), PAGE_SIZE));
        page = Math.min(page, pages - 1);
        for (int i = page * PAGE_SIZE; i < Math.min(entries.size(), (page + 1) * PAGE_SIZE); i++) {
            var entry = entries.get(i);
            List<String> lore = new ArrayList<>();
            lore.add("§7ID: " + entry.id());
            lore.add(entry.rarityColor() + "Nivel máximo: " + entry.maxLevel());
            lore.add("");
            wrap(lore, entry.description().isBlank() ? "Este encantamiento no tiene descripción." : entry.description());
            lore.add("");
            lore.add("§eEquipo compatible");
            var materials = entry.materials().stream().map(Material::getKey).map(org.bukkit.NamespacedKey::getKey)
                    .sorted().map(key -> key.replace('_', ' ')).toList();
            wrap(lore, String.join(", ", materials));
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
