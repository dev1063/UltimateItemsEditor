package at.dumphey.itemeditor.engine;

import at.dumphey.itemeditor.engine.VanillaEnchantAcquisition.Book;
import at.dumphey.itemeditor.itemeditor.ItemEditor;
import at.dumphey.itemeditor.itemeditor.modules.enchantments.EnchantHelpScreen;
import at.dumphey.itemeditor.ui.items.ActionUiItem;
import at.dumphey.itemeditor.ui.template.UiScreen;
import at.dumphey.itemeditor.utils.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Catalog indexes and quotes belong to one generation of the enchantment module. */
final class Workshop {
    private record Reward(EnchantCatalog.Entry entry, int level) {}
    private record Range(int min, int max) {
        int roll() { return ThreadLocalRandom.current().nextInt(min, max + 1); }
    }
    private record Category(String name, Range success, Range risk, List<Reward> entries) {}
    private record Supply(Material type, String name, String hint) {}
    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, Supply> extras = new LinkedHashMap<>();
    private final Map<String, Integer> prices = new LinkedHashMap<>();
    private final TriggerEngine engine;
    private final EnchantCatalog catalog;
    private final VanillaEnchantAcquisition books;
    private final int forgeRate, recycleRate, safety;
    private final NamespacedKey slotLine;
    private boolean closed;
    private final boolean forgeEnabled, recyclingEnabled, shopEnabled;

    Workshop(TriggerEngine engine, EnchantCatalog catalog, VanillaEnchantAcquisition books) {
        this.engine = engine;
        this.catalog = catalog;
        this.books = books;
        var config = engine.plugin().getConfig();
        forgeEnabled = config.getBoolean("workshop.forge-enabled",true);
        recyclingEnabled = config.getBoolean("workshop.recycling-enabled",true);
        shopEnabled = config.getBoolean("workshop.shop-enabled",true);
        slotLine = new NamespacedKey(engine.plugin(), "slots_line");
        forgeRate = setting("forge-per-level", 3, 100);
        recycleRate = setting("recycling-xp", 7, 100);
        safety = Math.max(1, setting("safety-points", 10, 100));
        var names = List.of("Común", "Poco común", "Raro", "Épico", "Legendario");
        int[] defaults = {3,6,10,16,24};
        for (EnchantRarity rarity : EnchantRarity.values()) {
            int n = rarity.ordinal();
            String path = "categories." + rarity.key() + ".";
            categories.put(rarity.key(), new Category(rarity.color + names.get(n),
                    range(path + "success", 70 - n * 10, 95 - n * 5),
                    range(path + "destruction", 5 + n * 5, 25 + n * 8), new ArrayList<>()));
            prices.put("sealed_" + rarity.key(), setting(path + "price", defaults[n], 10000));
        }
        for (var entry : catalog.publicEntries()) {
            for (int level = 1; level <= entry.maxLevel(); level++)
                categories.get(entry.rarityKey(level)).entries.add(new Reward(entry, level));
        }
        extras.put("safety", new Supply(Material.SUGAR, "§bPolvo de estabilidad", "Reduce en " + safety + " puntos el riesgo si falla."));
        extras.put("extract", new Supply(Material.INK_SAC, "§5Pergamino de extracción", "Extrae un encantamiento al azar como libro."));
        extras.put("reroll", new Supply(Material.ENDER_EYE, "§dPrisma de fortuna", "Vuelve a sortear las dos tasas de un libro."));
        extras.put("slot", new Supply(Material.AMETHYST_SHARD, "§aCristal de ranura", "Añade una ranura de encantamiento al equipo."));
        extras.put("mystery", new Supply(Material.GLOWSTONE_DUST, "§ePolvo misterioso", "Revela polvo de éxito, estabilidad o ceniza."));
        String[] ids = {"powder","safety","protector","extract","reroll","slot","mystery"};
        int[] costs = {4,4,10,12,5,15,3};
        for (int i = 0; i < ids.length; i++) {
            if (ids[i].equals("slot") && catalog.maxExtra() == 0) continue;
            prices.put(ids[i], setting("supplies." + ids[i], costs[i], 10000));
        }
    }

    private int setting(String key, int fallback, int cap) {
        return Math.max(0, Math.min(cap, engine.plugin().getConfig().getInt("workshop." + key, fallback)));
    }

    private Range range(String key, int min, int max) {
        var values = engine.plugin().getConfig().getIntegerList("workshop." + key);
        if (values.size() == 2 && values.get(0) >= 0 && values.get(0) <= values.get(1) && values.get(1) <= 100)
            return new Range(values.get(0), values.get(1));
        if (!values.isEmpty()) engine.plugin().getLogger().warning("Rango inválido en workshop." + key);
        return new Range(min, max);
    }

    void close() { closed = true; }

    ItemStack supply(String id, NamespacedKey key) {
        Supply def = extras.get(id);
        if (id.startsWith("sealed_")) {
            Category category = categories.get(id.substring(7));
            if (category == null || category.entries.isEmpty()) return null;
            def = new Supply(Material.BOOK, category.name + " §8· §fLibro sellado",
                    "Contiene uno de " + category.entries.size() + " resultados.");
        }
        if (def == null || id.equals("slot") && catalog.maxExtra() == 0) return null;
        var item = new ItemStack(def.type);
        var meta = item.getItemMeta();
        meta.setDisplayName(def.name);
        meta.setLore(List.of("§7" + def.hint, "", id.startsWith("sealed_") || id.equals("mystery")
                ? "§eClic derecho al aire para abrir." : "§eUsa el cursor en tu inventario."));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack randomBook(Reward reward) {
        var entry = reward.entry;
        var category = categories.get(entry.rarityKey(reward.level));
        var stack = books.createBook(entry, reward.level);
        var original = books.readBook(stack);
        int success = entry.token.containsKey("success-percent") ? original.success : category.success.roll();
        int risk = entry.token.containsKey("destruction-percent") ? original.destruction : category.risk.roll();
        books.writeBook(stack, entry, reward.level, success, risk);
        return stack;
    }

    boolean reveal(Player player, String id, ItemStack stack) {
        if (!id.startsWith("sealed_") && !id.equals("mystery")) return false;
        int free = player.getInventory().firstEmpty();
        if (stack.getAmount() > 1 && free < 0) {
            player.sendMessage("§cDeja un hueco libre para la recompensa.");
            return true;
        }
        ItemStack result;
        if (id.equals("mystery")) {
            result = switch (ThreadLocalRandom.current().nextInt(3)) {
                case 0 -> books.createSupply("powder");
                case 1 -> books.createSupply("safety");
                default -> new ItemStack(Material.GUNPOWDER);
            };
        } else {
            var category = categories.get(id.substring(7));
            if (category == null || category.entries.isEmpty()) {
                player.sendMessage("§cEsta categoría está vacía. Conservas el libro.");
                return true;
            }
            result = randomBook(category.entries.get(ThreadLocalRandom.current().nextInt(category.entries.size())));
        }
        if (stack.getAmount() == 1) player.getInventory().setItemInMainHand(result);
        else {
            var remaining = stack.clone();
            remaining.setAmount(stack.getAmount() - 1);
            player.getInventory().setItemInMainHand(remaining);
            player.getInventory().setItem(free, result);
        }
        player.sendMessage("§eHas obtenido " + (result.hasItemMeta() && result.getItemMeta().hasDisplayName()
                ? result.getItemMeta().getDisplayName() : "§7ceniza"));
        return true;
    }

    boolean modify(Player player, ItemStack base, Book book, String kind, Consumer<ItemStack> replace) {
        if (book == Book.INVALID || base.getAmount() != 1) return false;
        ItemStack output = base.clone();
        if (book != null) {
            var entry = catalog.get(book.id);
            if (kind.equals("safety") && book.destruction > 0) {
                books.writeBook(output, entry, book.level, book.success, Math.max(0, book.destruction - safety));
            } else if (kind.equals("reroll")) {
                var category = categories.get(entry.rarityKey(book.level));
                books.writeBook(output, entry, book.level, category.success.roll(), category.risk.roll());
            } else return false;
        } else if (kind.equals("extract")) {
            int free = player.getInventory().firstEmpty();
            var tags = catalog.inspect(base);
            if (free < 0) {
                player.sendMessage("§cDeja una ranura libre para el libro.");
                return false;
            }
            if (tags == null) return false;
            List<Reward> candidates = new ArrayList<>();
            tags.getEnchants().forEach((id, level) -> {
                var entry = catalog.get(id);
                if (entry != null && !catalog.restricted(id) && level > 0 && level <= entry.maxLevel()) candidates.add(new Reward(entry, level));
            });
            if (candidates.isEmpty()) return false;
            Reward chosen = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
            var extracted = randomBook(chosen);
            if (!catalog.apply(output, chosen.entry.id(), 0)) return false;
            player.getInventory().setItem(free, extracted);
        } else if (kind.equals("slot")) {
            if (catalog.entries().stream().noneMatch(entry -> entry.accepts(base.getType()))) return false;
            var meta = output.getItemMeta();
            int extra = engine.tags().extraSlots(meta);
            if (extra < 0 || extra >= catalog.maxExtra()) return false;
            var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
            var data = meta.getPersistentDataContainer();
            lore.remove(data.get(slotLine, PersistentDataType.STRING));
            engine.tags().setExtraSlots(meta, extra + 1);
            String line = "§aRanuras de encantamiento · " + catalog.capacity(extra + 1);
            lore.add(line);
            meta.setLore(lore);
            data.set(slotLine, PersistentDataType.STRING, meta.getLore().get(lore.size()-1));
            if (!output.setItemMeta(meta)) return false;
        } else return false;
        replace.accept(output);
        player.sendMessage("§aMejora aplicada.");
        return true;
    }

    record Quote(ItemStack left, ItemStack right, ItemStack output, int levels, int points) {}

    Quote forge(ItemStack left, ItemStack right) {
        if (!forgeEnabled || left.getAmount() != 1 || right.getAmount() != 1) return null;
        Book a = books.readBook(left), b = books.readBook(right);
        if (a == null || b == null || a == Book.INVALID || b == Book.INVALID
                || catalog.restricted(a.id) || !a.id.equals(b.id) || a.level != b.level) return null;
        var entry = catalog.get(a.id);
        int next = a.level + 1;
        if (next > entry.maxLevel()) return null;
        var result = books.createBook(entry, next);
        books.writeBook(result, entry, next, Math.max(a.success,b.success), Math.min(a.destruction,b.destruction));
        return new Quote(left.clone(), right.clone(), result, next * forgeRate, 0);
    }

    Quote recycle(ItemStack item) {
        if (!recyclingEnabled || item.getAmount() != 1) return null;
        Book book = books.readBook(item);
        if (book == Book.INVALID) return null;
        if (book != null) return new Quote(item.clone(), null, books.createSupply("mystery"), 0, recycleRate * book.level);
        var tags = catalog.inspect(item);
        if (tags == null) return null;
        int units = 0;
        for (var tag : tags.getEnchants().entrySet()) {
            var entry = catalog.get(tag.getKey());
            if (entry != null && tag.getValue() <= entry.maxLevel()) units += tag.getValue();
        }
        return units == 0 ? null : new Quote(item.clone(), null, books.createSupply("mystery"), 0, recycleRate * Math.min(units,64));
    }

    boolean commit(Player player, Quote quote) {
        var inv = player.getInventory();
        if (closed || quote == null || player.getLevel() < quote.levels || !quote.left.equals(inv.getItemInMainHand())
                || quote.right != null && !quote.right.equals(inv.getItemInOffHand())) return false;
        if (quote.levels > 0) player.giveExpLevels(-quote.levels);
        if (quote.right != null) inv.setItemInOffHand(null);
        inv.setItemInMainHand(quote.output.clone());
        if (quote.points > 0) player.giveExp(quote.points);
        return true;
    }

    void open(Player player) { ItemEditor.INSTANCE.getUiManager().open(player, new Menu(player)); }

    private final class Menu extends UiScreen {
        private Quote quote;
        private String order;
        Menu(Player player) { super(player, 54, "Taller de encantamientos"); }

        private void button(int slot, ItemStack icon, Runnable action) {
            setItem(slot, new ActionUiItem(this, player, icon, () -> {
                if (closed || !player.hasPermission("ie.workshop") || player.isDead()) {
                    player.sendMessage("§cVuelve a abrir el taller con /ie enchant.");
                    return;
                }
                action.run();
            }));
        }

        @Override protected void onUpdate() {
            if (quote != null || order != null) {
                int cost = order != null ? prices.get(order) : quote.levels;
                if (quote != null) {
                    setStaticItem(11, quote.left);
                    if (quote.right != null) setStaticItem(12, quote.right);
                }
                setStaticItem(15, order == null ? quote.output : books.createSupply(order));
                button(30, ItemBuilder.uiItem(Material.RED_STAINED_GLASS_PANE, "§cCancelar"), this::reset);
                boolean scrap = quote != null && quote.right == null;
                button(32, ItemBuilder.uiItem(Material.LIME_STAINED_GLASS_PANE, scrap ? "§cDestruir y reciclar" : "§aConfirmar",
                        scrap ? "§eRecibes " + quote.points + " puntos de XP y polvo" : "§eCoste · " + cost + " niveles",
                        "§7Tienes " + player.getLevel() + " niveles"), this::confirm);
                fillEmptyWithFiller();
                return;
            }
            int pos = 10;
            if (shopEnabled) for (var offer : prices.entrySet()) {
                String id = offer.getKey();
                ItemStack icon = books.createSupply(id);
                if (icon == null || offer.getValue() == 0) continue;
                var meta = icon.getItemMeta();
                var lore = new ArrayList<>(meta.getLore());
                lore.add("");
                lore.add("§6Precio · " + offer.getValue() + " niveles");
                meta.setLore(lore);
                icon.setItemMeta(meta);
                button(pos++, icon, () -> { order = id; update(); });
                if (pos == 17) pos = 19;
            }
            if (forgeEnabled) button(38, ItemBuilder.uiItem(Material.ANVIL, "§6Forja", "Un libro idéntico en cada mano.",
                    "Sube un nivel y conserva las mejores tasas."), () -> {
                quote = forge(player.getInventory().getItemInMainHand(), player.getInventory().getItemInOffHand());
                if (quote == null) player.sendMessage("§eUsa dos libros públicos iguales de nivel inferior al máximo.");
                else update();
            });
            if (recyclingEnabled) button(40, ItemBuilder.uiItem(Material.GRINDSTONE, "§cReciclaje", "El objeto de tu mano se destruye.",
                    "Recuperas experiencia y polvo misterioso."), () -> {
                quote = recycle(player.getInventory().getItemInMainHand());
                if (quote == null) player.sendMessage("§eSostén un libro o equipo con encantamientos del catálogo.");
                else update();
            });
            button(42, ItemBuilder.uiItem(Material.KNOWLEDGE_BOOK, "§bGuía de equipo", "Consulta los efectos y sus niveles."),
                    () -> ItemEditor.INSTANCE.getUiManager().open(player, new EnchantHelpScreen(player,catalog)));
            fillEmptyWithFiller();
        }

        private void reset() { order = null; quote = null; update(); }

        private void confirm() {
            if (order != null) {
                int free = player.getInventory().firstEmpty();
                int cost = prices.get(order);
                var item = books.createSupply(order);
                if (free < 0 || player.getLevel() < cost || item == null) {
                    player.sendMessage("§cNecesitas un hueco libre y " + cost + " niveles.");
                    return;
                }
                player.giveExpLevels(-cost);
                player.getInventory().setItem(free, item);
            } else if (!commit(player, quote)) {
                player.sendMessage("§cComprueba el equipo de tus manos y tus niveles.");
                reset();
                return;
            }
            player.sendMessage("§aOperación completada.");
            reset();
        }
    }
}
