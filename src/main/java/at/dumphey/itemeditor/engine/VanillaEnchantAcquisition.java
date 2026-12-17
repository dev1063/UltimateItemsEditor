package at.dumphey.itemeditor.engine;

import at.dumphey.itemeditor.itemeditor.ItemEditor;
import at.dumphey.itemeditor.styler.LanguageManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.Configuration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.EnchantingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Repairable;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntUnaryOperator;

/** Optional acquisition hooks. The vanilla containers still handle payment and item consumption. */
final class VanillaEnchantAcquisition implements Listener {
    private static final String CONFIG = "custom-enchant-acquisition.";
    private final TriggerEngine engine;
    private final EnchantCatalog catalog;
    private Workshop workshop;
    void open(Player player) {
        if (workshop != null) workshop.open(player);
    }
    private final NamespacedKey bookTag, successTag, destructionTag, supplyTag, usesTag, protectionLineTag;
    private static final java.util.Set<String> METHODS = java.util.Set.of("right", "left", "hands", "anvil");
    private boolean handsEnabled, leftClick, rightClick;
    private Material tokenMaterial = Material.ENCHANTED_BOOK;
    private Material powderMaterial = Material.GLOWSTONE_DUST;
    private Material protectorMaterial = Material.PAPER;
    private int powderPoints, protectorUses;
    private final Map<Material, List<EnchantCatalog.Entry>> byMaterial = new EnumMap<>(Material.class);
    private final Map<AnvilView, BukkitTask> syncingAnvils = new IdentityHashMap<>();
    private List<EnchantCatalog.Entry> tradeEntries = Collections.emptyList();
    private boolean table;
    private boolean villagers;
    private int tableChance;
    private int tradeChance;
    private int anvilCost;
    private boolean anvilEnabled;
    private boolean inventoryEnabled;
    private int successChance;
    private int destructionChance;
    private boolean destroyItem;
    private final int[] tableWeights = new int[EnchantRarity.values().length];
    private final int[] villagerWeights = new int[EnchantRarity.values().length];

    VanillaEnchantAcquisition(TriggerEngine engine, EnchantCatalog catalog) {
        this.engine = engine;
        this.catalog = catalog;
        this.bookTag = key("catalog_enchantment_book");
        this.successTag = key("catalog_success");
        this.destructionTag = key("catalog_destruction");
        this.supplyTag = key("catalog_supply");
        this.usesTag = key("catalog_protection");
        this.protectionLineTag = key("catalog_protection_line");
    }

    private NamespacedKey key(String name) { return new NamespacedKey(engine.plugin(), name); }

    static void validateToken(Map<String, Object> token, ParseContext pc) throws ConfigException {
        if (token.containsKey("material") && material(token.get("material"), null) == null)
            throw pc.child("material").error("expected an item material");
        for (String key : List.of("success-percent", "destruction-percent")) {
            if (!token.containsKey(key)) continue;
            double n = Cfg.number(token.get(key), pc.child(key));
            if (n < 0 || n > 100 || n != Math.rint(n)) throw pc.child(key).error("expected an integer from 0 to 100");
        }
        if (token.containsKey("methods")) {
            if (!(token.get("methods") instanceof List)) throw pc.child("methods").error("expected a list of methods");
            for (Object method : Cfg.list(token.get("methods")))
                if (!METHODS.contains(String.valueOf(method))) throw pc.child("methods").error("expected right, left, hands or anvil");
        }
    }

    private static Material material(Object value, Material fallback) {
        Material parsed = Material.matchMaterial(String.valueOf(value));
        return parsed != null && !parsed.isAir() && parsed.isItem() ? parsed : fallback;
    }

    void start() {
        final Configuration config = engine.plugin().getConfig();
        table = config.getBoolean(CONFIG + "table.enabled", false);
        villagers = config.getBoolean(CONFIG + "villagers.enabled", false);
        tableChance = clamp(config.getInt(CONFIG + "table.chance-percent", 20), 0, 100);
        tradeChance = clamp(config.getInt(CONFIG + "villagers.chance-percent", 20), 0, 100);
        inventoryEnabled = config.getBoolean(CONFIG + "inventory.enabled", true);
        handsEnabled = config.getBoolean(CONFIG + "hands.enabled", true);
        leftClick = config.getBoolean(CONFIG + "inventory.left-click", false);
        rightClick = config.getBoolean(CONFIG + "inventory.right-click", true);
        tokenMaterial = material(config.getString(CONFIG + "token-material"), Material.ENCHANTED_BOOK);
        powderMaterial = material(config.getString(CONFIG + "powder.material"), Material.GLOWSTONE_DUST);
        protectorMaterial = material(config.getString(CONFIG + "protector.material"), Material.PAPER);
        powderPoints = clamp(config.getInt(CONFIG + "powder.points", 10), 1, 100);
        protectorUses = clamp(config.getInt(CONFIG + "protector.uses", 1), 1, 64);
        anvilEnabled = config.getBoolean(CONFIG + "anvil.enabled", true);
        successChance = clamp(config.getInt(CONFIG + "inventory.success-percent", 70), 0, 100);
        destructionChance = clamp(config.getInt(CONFIG + "inventory.destruction-percent", 30), 0, 100);
        workshop = new Workshop(engine, catalog, this);
        final String mode = config.getString(CONFIG + "inventory.destruction-mode", "enchantment");
        destroyItem = "item".equalsIgnoreCase(mode.trim());
        if (!destroyItem && !"enchantment".equalsIgnoreCase(mode.trim())) {
            engine.plugin().getLogger().warning(CONFIG + "inventory.destruction-mode invalid; using enchantment");
        }
        for (EnchantRarity rarity : EnchantRarity.values()) {
            tableWeights[rarity.ordinal()] = clamp(config.getInt(CONFIG + "table.rarity-weights." + rarity.key(),
                    rarity.tableWeight), 0, 10_000);
            villagerWeights[rarity.ordinal()] = clamp(config.getInt(CONFIG + "villagers.rarity-weights." + rarity.key(),
                    rarity.villagerWeight), 0, 10_000);
        }
        anvilCost = clamp(config.getInt(CONFIG + "anvil.base-level-cost", 3), 1, 32);
        if (villagers) tradeEntries = catalog.publicEntries();
        if (table) {
            for (EnchantCatalog.Entry entry : catalog.publicEntries()) {
                for (Material material : entry.materials()) {
                    byMaterial.computeIfAbsent(material, key -> new ArrayList<>()).add(entry);
                }
            }
        }
        final PluginManager plugins = Bukkit.getPluginManager();
        plugins.registerEvents(this, engine.plugin());
        if (table && tableChance > 0) {
            plugins.registerEvent(EnchantItemEvent.class, this, EventPriority.MONITOR,
                    (listener, event) -> onEnchant((EnchantItemEvent) event), engine.plugin(), true);
        }
        if (villagers && tradeChance > 0) {
            plugins.registerEvent(VillagerAcquireTradeEvent.class, this, EventPriority.HIGHEST,
                    (listener, event) -> onAcquireTrade((VillagerAcquireTradeEvent) event), engine.plugin(), true);
        }
    }

    void stop() {
        if (workshop != null) workshop.close();
        workshop = null;
        HandlerList.unregisterAll(this);
        syncingAnvils.values().forEach(BukkitTask::cancel);
        syncingAnvils.clear();
        byMaterial.clear();
        tradeEntries = Collections.emptyList();
    }

    private void onEnchant(EnchantItemEvent event) {
        if (!table || tableChance == 0 || event.getEnchantsToAdd().isEmpty()) return;
        final ItemStack item = event.getItem();
        final List<EnchantCatalog.Entry> options = byMaterial.get(item.getType());
        if (options == null || !roll(tableChance)) return;

        final int offer = event.whichButton() + 1;
        final Player player = event.getEnchanter();
        if (player.getGameMode() != GameMode.CREATIVE) {
            final ItemStack lapis = ((EnchantingInventory) event.getInventory()).getSecondary();
            if (player.getLevel() < event.getExpLevelCost() || player.getLevel() < offer
                    || lapis == null || lapis.getType() != Material.LAPIS_LAZULI || lapis.getAmount() < offer) return;
        }

        final ItemTagData existing = engine.tags().read(item);
        final List<EnchantCatalog.Entry> eligible = new ArrayList<>();
        for (EnchantCatalog.Entry option : options) {
            if (catalog.allows(existing, option.id())) eligible.add(option);
        }
        final Book selected = draw(eligible, existing, offer, tableWeights,
                ThreadLocalRandom.current()::nextInt);
        if (selected != null && catalog.apply(item, selected.id, selected.level)) {
            player.sendMessage(ChatColor.LIGHT_PURPLE + catalog.get(selected.id).name() + ChatColor.WHITE + " " + selected.level);
        }
    }

    private void onAcquireTrade(VillagerAcquireTradeEvent event) {
        if (!villagers || tradeEntries.isEmpty() || !(event.getEntity() instanceof Villager)) return;
        final Villager villager = (Villager) event.getEntity();
        final MerchantRecipe original = event.getRecipe();
        if (!Villager.Profession.LIBRARIAN.equals(villager.getProfession())
                || original.getResult().getType() != Material.ENCHANTED_BOOK || !roll(tradeChance)) return;

        final Book selected = draw(tradeEntries, null, villager.getVillagerLevel(), villagerWeights,
                ThreadLocalRandom.current()::nextInt);
        if (selected == null) return;
        final MerchantRecipe replacement = new MerchantRecipe(createBook(catalog.get(selected.id), selected.level),
                original.getUses(), original.getMaxUses(), original.hasExperienceReward(), original.getVillagerExperience(),
                original.getPriceMultiplier(), original.getDemand(), original.getSpecialPrice());
        replacement.setIngredients(original.getIngredients());
        event.setRecipe(replacement);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        final AnvilInventory inventory = event.getInventory();
        final Book book = readBook(inventory.getItem(1));
        if (book == null) return;
        if (!method(book, "anvil")) {
            event.setResult(null);
            return;
        }
        final AnvilView view = event.getView();
        final ItemStack base = inventory.getItem(0);
        final int cost = cost(base, book);
        final ItemStack result = result(base, book);
        if (result == null || tooExpensive(view, cost)) {
            event.setResult(null);
            return;
        }
        setAnvilCost(view, cost);
        event.setResult(result);

        // Some CraftBukkit versions reset the cost after PrepareAnvilEvent for books with no stored vanilla enchants.
        // Reapply it after the native update, provided the same container and result are still current.
        final BukkitTask previous = syncingAnvils.remove(view);
        if (previous != null) previous.cancel();
        syncingAnvils.put(view, Bukkit.getScheduler().runTask(engine.plugin(), () -> {
            syncingAnvils.remove(view);
            if (view.getPlayer().getOpenInventory() != view) return;
            final Book current = readBook(inventory.getItem(1));
            if (current == null || !current.id.equals(book.id) || current.level != book.level
                    || !result.equals(inventory.getItem(2)) || cost(inventory.getItem(0), current) != cost) return;
            setAnvilCost(view, cost);
        }));
    }

    private static void setAnvilCost(AnvilView view, int cost) {
        view.setRepairCost(cost);
        view.setRepairItemCountCost(1);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTakeResult(InventoryClickEvent event) {
        String click = event.getClick() == ClickType.RIGHT ? "right" : event.getClick() == ClickType.LEFT ? "left" : "";
        if (!click.isEmpty() && event.getView().getType() == InventoryType.CRAFTING
                && event.getWhoClicked() instanceof Player && !(event instanceof org.bukkit.event.inventory.InventoryCreativeEvent)
                && event.getWhoClicked().getInventory().equals(event.getClickedInventory())) {
            ItemStack cursor = event.getCursor();
            ItemStack clicked = event.getCurrentItem();
            Book book = readBook(cursor);
            Player player = (Player) event.getWhoClicked();
            if (clicked != null && !clicked.getType().isAir()) {
                if (book != null && method(book, click)) {
                    event.setCancelled(true);
                    if (attempt(player, clicked, book, (result, success) -> event.setCurrentItem(result))) consumeBook(player, cursor);
                    return;
                }
                if (inventoryEnabled && (click.equals("right") ? rightClick : leftClick)) {
                    String supply = supply(cursor);
                    if (supply != null) {
                        event.setCancelled(true);
                        if (applySupply(player, clicked, supply, event::setCurrentItem)) consumeBook(player, cursor);
                        return;
                    }
                }
            }
        }
        if (event.getRawSlot() != 2) return;
        if (event.getInventory() instanceof MerchantInventory) {
            Book offered = readBook(event.getCurrentItem());
            if (offered != null && (!villagers || offered == Book.INVALID || catalog.restricted(offered.id)))
                event.setCancelled(true);
            return;
        }
        if (!(event.getInventory() instanceof AnvilInventory)) return;
        final Book book = readBook(event.getInventory().getItem(1));
        if (book == null) return;
        final AnvilView view = (AnvilView) event.getView();
        final ItemStack base = event.getInventory().getItem(0);
        final int cost = cost(base, book);
        final ItemStack expected = result(base, book);
        if (!method(book, "anvil") || expected == null || !expected.equals(event.getCurrentItem()) || view.getRepairCost() != cost
                || view.getRepairItemCountCost() != 1 || tooExpensive(view, cost)
                || (view.getPlayer() instanceof Player && view.getPlayer().getGameMode() != GameMode.CREATIVE
                    && ((Player) view.getPlayer()).getLevel() < cost)) {
            event.setCancelled(true);
            return;
        }
        // Cancel vanilla extraction before rolling. Only a normal click with an empty cursor can take the preview.
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player)
                || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)
                || (event.getCursor() != null && !event.getCursor().getType().isAir())) return;
        Player player = (Player) event.getWhoClicked();
        ItemStack token = event.getInventory().getItem(1).clone();
        if (!attempt(player, base, book, (result, success) -> {
            if (success) {
                ((AnvilInventory) event.getInventory()).setItem(0, null);
                player.setItemOnCursor(expected);
            } else {
                event.getInventory().setItem(0, result);
            }
        })) return;
        token.setAmount(token.getAmount() - 1);
        event.getInventory().setItem(1, token.getAmount() == 0 ? null : token);
        if (player.getGameMode() != GameMode.CREATIVE) player.giveExpLevels(-cost);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onUseInHands(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                || event.useItemInHand() == org.bukkit.event.Event.Result.DENY || !event.hasItem()) return;
        Player player = event.getPlayer();
        ItemStack token = player.getInventory().getItemInMainHand();
        String kind = supply(token);
        if (kind != null && workshop.reveal(player, kind, token)) {
            event.setCancelled(true);
            return;
        }
        if (!handsEnabled || !player.isSneaking()) return;
        ItemStack target = player.getInventory().getItemInOffHand();
        Book book = readBook(token);
        if (!method(book, "hands") || target.getType().isAir()) return;
        event.setCancelled(true);
        if (attempt(player, target, book, (result, success) -> player.getInventory().setItemInOffHand(result))) {
            ItemStack remaining = token.clone();
            remaining.setAmount(token.getAmount() - 1);
            player.getInventory().setItemInMainHand(remaining.getAmount() == 0 ? null : remaining);
        }
    }

    private boolean attempt(Player player, ItemStack base, Book book, java.util.function.BiConsumer<ItemStack, Boolean> replace) {
        LanguageManager lang = language();
        if (!canApply(base, book)) {
            player.sendMessage(lang.prefixed("catalog-book-incompatible"));
            return false;
        }
        var random = ThreadLocalRandom.current();
        Outcome result = outcome(random.nextInt(100), random.nextInt(100), book.success, book.destruction);
        if (result == Outcome.SUCCESS) {
            ItemStack enchanted = base.clone();
            if (!catalog.apply(enchanted, book.id, book.level)) return false;
            replace.accept(enchanted, true);
            player.sendMessage(lang.prefixed("catalog-book-success", "%enchant%", catalog.get(book.id).name(),
                    "%level%", String.valueOf(book.level)));
        } else if (result == Outcome.DESTROYED && destroyItem) {
            if (protection(base) > 0) {
                ItemStack protectedItem = base.clone();
                writeProtection(protectedItem, protection(base) - 1);
                replace.accept(protectedItem, false);
                player.sendMessage(lang.prefixed("enchant-saved"));
            } else {
                replace.accept(null, false);
                player.sendMessage(lang.prefixed("catalog-book-destroy-item"));
            }
        } else {
            player.sendMessage(lang.prefixed(result == Outcome.DESTROYED ? "catalog-book-destroy-book" : "catalog-book-failed"));
        }
        return true;
    }

    private LanguageManager language() {
        return engine.plugin() instanceof at.dumphey.itemeditor.UltimateItemsEditor
                ? ItemEditor.INSTANCE.getStyleService().getLang() : new LanguageManager(engine.plugin(), null);
    }

    private String supply(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(supplyTag, PersistentDataType.STRING);
    }

    ItemStack createSupply(String id) {
        if (!id.equals("powder") && !id.equals("protector"))
            return workshop == null ? null : workshop.supply(id, supplyTag);
        ItemStack stack = new ItemStack(id.equals("powder") ? powderMaterial : protectorMaterial);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(language().msg("enchant-" + id));
        meta.setLore(List.of(language().msg("enchant-" + id + "-hint",
                "%value%", String.valueOf(id.equals("powder") ? powderPoints : protectorUses))));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(supplyTag, PersistentDataType.STRING, id);
        stack.setItemMeta(meta);
        return stack;
    }

    private boolean applySupply(Player player, ItemStack clicked, String supply, java.util.function.Consumer<ItemStack> replace) {
        LanguageManager lang = language();
        if (clicked.getAmount() != 1) {
            player.sendMessage(lang.prefixed("enchant-single"));
            return false;
        }
        Book book = readBook(clicked);
        if (supply.equals("powder") && book != null && catalog.get(book.id) != null && book.success < 100
                && book.level >= 1 && book.level <= catalog.get(book.id).maxLevel()) {
            int success = Math.min(100, book.success + powderPoints);
            ItemStack improved = clicked.clone();
            writeBook(improved, catalog.get(book.id), book.level, success, book.destruction);
            replace.accept(improved);
            player.sendMessage(lang.prefixed("enchant-powder-applied", "%value%", String.valueOf(success)));
            return true;
        }
        if (supply.equals("protector") && book == null && supply(clicked) == null && protection(clicked) == 0
                && clicked.getItemMeta() != null
                && catalog.entries().stream().anyMatch(entry -> entry.accepts(clicked.getType()))) {
            ItemStack protectedItem = clicked.clone();
            writeProtection(protectedItem, protectorUses);
            replace.accept(protectedItem);
            player.sendMessage(lang.prefixed("enchant-protected"));
            return true;
        }
        if (supply(clicked) == null && workshop.modify(player, clicked, book, supply, replace)) return true;
        player.sendMessage(lang.prefixed("enchant-supply-invalid"));
        return false;
    }

    private int protection(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta == null ? 0 : meta.getPersistentDataContainer().getOrDefault(usesTag, PersistentDataType.INTEGER, 0);
    }

    private void writeProtection(ItemStack item, int uses) {
        ItemMeta meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.remove(data.get(protectionLineTag, PersistentDataType.STRING));
        data.remove(protectionLineTag);
        data.remove(usesTag);
        if (uses > 0) {
            String line = language().msg("enchant-protection-uses", "%value%", String.valueOf(uses));
            lore.add(line);
            data.set(usesTag, PersistentDataType.INTEGER, uses);
            data.set(protectionLineTag, PersistentDataType.STRING, line);
        }
        meta.setLore(lore.isEmpty() ? null : lore);
        item.setItemMeta(meta);
    }

    private static void consumeBook(Player player, ItemStack cursor) {
        if (cursor.getAmount() <= 1) {
            player.setItemOnCursor(null);
        } else {
            final ItemStack remaining = cursor.clone();
            remaining.setAmount(cursor.getAmount() - 1);
            player.setItemOnCursor(remaining);
        }
    }

    enum Outcome { SUCCESS, DESTROYED, FAILED }

    static Outcome outcome(int successRoll, int riskRoll, int successChance, int destructionChance) {
        if (successRoll < successChance) return Outcome.SUCCESS;
        return riskRoll < destructionChance ? Outcome.DESTROYED : Outcome.FAILED;
    }

    static Book draw(List<EnchantCatalog.Entry> options, ItemTagData tags, int levelCap, int[] weights,
                     IntUnaryOperator random) {
        EnchantCatalog.Entry selected = null;
        int minimum = 1;
        int total = 0;
        for (EnchantCatalog.Entry entry : options) {
            final int weight = weights[entry.rarity().ordinal()];
            if (weight == 0) continue;
            final int high = Math.min(entry.maxLevel(), levelCap);
            final int current = tags == null ? 0 : tags.level(entry.id());
            if (current >= high) continue;
            final int low = current + 1;
            for (int level = low; level <= high; level++) {
                if (weights[entry.rarity(level).ordinal()] > 0) {
                    total += weight;
                    if (random.applyAsInt(total) < weight) {
                        selected = entry;
                        minimum = low;
                    }
                    break;
                }
            }
        }
        if (selected == null) return null;

        int selectedLevel = minimum;
        total = 0;
        for (int level = minimum; level <= Math.min(selected.maxLevel(), levelCap); level++) {
            final int weight = weights[selected.rarity(level).ordinal()];
            if (weight > 0) {
                total += weight;
                if (random.applyAsInt(total) < weight) selectedLevel = level;
            }
        }
        return new Book(selected.id(), selectedLevel);
    }

    private boolean tooExpensive(AnvilView view, int cost) {
        return view.getPlayer().getGameMode() != GameMode.CREATIVE && cost >= view.getMaximumRepairCost();
    }

    private boolean canApply(ItemStack base, Book book) {
        if (base == null || base.getAmount() != 1 || book.level <= 0 || readBook(base) != null || supply(base) != null
                || base.getType() == Material.ENCHANTED_BOOK || base.getType() == Material.BOOK) return false;
        final EnchantCatalog.Entry entry = catalog.get(book.id);
        if (entry == null || book.level > entry.maxLevel() || !entry.accepts(base.getType())) return false;
        final ItemTagData tags = engine.tags().read(base);
        return catalog.allows(tags, book.id) && (tags == null || tags.level(book.id) < book.level);
    }

    private ItemStack result(ItemStack base, Book book) {
        if (!canApply(base, book)) return null;
        final ItemStack output = base.clone();
        if (!catalog.apply(output, book.id, book.level)) return null;
        final ItemMeta meta = output.getItemMeta();
        if (meta instanceof Repairable) {
            ((Repairable) meta).setRepairCost((int) Math.min(Integer.MAX_VALUE, 2L * repairPenalty(base) + 1));
            output.setItemMeta(meta);
        }
        return output;
    }

    private int cost(ItemStack base, Book book) {
        return (int) Math.min(Integer.MAX_VALUE, (long) anvilCost + Math.max(0, book.level - 1) + repairPenalty(base));
    }

    private static int repairPenalty(ItemStack base) {
        final ItemMeta meta = base == null ? null : base.getItemMeta();
        return meta instanceof Repairable ? Math.max(0, ((Repairable) meta).getRepairCost()) : 0;
    }

    ItemStack createBook(EnchantCatalog.Entry entry, int level) {
        ItemStack stack = new ItemStack(material(entry.token.get("material"), tokenMaterial));
        int success = percent(entry, "success-percent", successChance);
        writeBook(stack, entry, level, success, percent(entry, "destruction-percent", destructionChance));
        return stack;
    }

    private int percent(EnchantCatalog.Entry entry, String key, int fallback) {
        Object value = entry.token.get(key);
        return value == null ? fallback : (int) Double.parseDouble(value.toString());
    }

    void writeBook(ItemStack stack, EnchantCatalog.Entry entry, int level, int success, int destruction) {
        ItemMeta meta = stack.getItemMeta();
        boolean roman = engine.plugin().getConfig().getBoolean("custom-enchant-display.roman", true);
        meta.setDisplayName("§r" + entry.color(level) + entry.label(level, roman));
        meta.setEnchantmentGlintOverride(true);
        LanguageManager lang = language();
        List<String> lore = new ArrayList<>();
        lore.add(entry.rarity(level).color + lang.rawOr("catalog-rarity-" + entry.rarityKey(level), entry.rarity(level).name()));
        lore.add("");
        lore.add("§7" + (entry.description().isBlank() ? lang.msg("enchant-token-description") : entry.description()));
        lore.add("");
        lore.add("§a" + ChatColor.stripColor(lang.msg("enchant-success-rate", "%value%", String.valueOf(success))));
        lore.add("§c" + ChatColor.stripColor(lang.msg("enchant-failure-rate", "%value%", String.valueOf(100 - success))));
        if (destroyItem) {
            lore.add("§cDestrucción si falla · " + destruction + "%");
            lore.add("§7Riesgo total del objeto · " + java.math.BigDecimal.valueOf(
                    (long) (100 - success) * destruction, 2).stripTrailingZeros().toPlainString() + "%");
        } else lore.add("§7El equipo se conserva si falla.");
        lore.add("§8El libro se consume en cada intento.");
        if (entry.activation(level) < 100) lore.add("§bActivación en juego · " + entry.activation(level) + "%");
        lore.add("");
        Book book = new Book(entry.id(), level);
        if (method(book, "right")) lore.add(lang.msg("catalog-book-inventory-hint"));
        if (method(book, "left")) lore.add(lang.msg("enchant-left-hint"));
        if (method(book, "hands")) lore.add(lang.msg("enchant-hands-hint"));
        if (method(book, "anvil")) lore.add(lang.msg("catalog-book-anvil-hint"));
        meta.setLore(lore);
        var data = meta.getPersistentDataContainer();
        data.set(bookTag, PersistentDataType.STRING, entry.id() + ":" + level);
        data.set(successTag, PersistentDataType.INTEGER, success);
        data.set(destructionTag, PersistentDataType.INTEGER, destruction);
        stack.setItemMeta(meta);
    }

    private boolean method(Book book, String method) {
        if (book == null || book.level < 1) return false;
        EnchantCatalog.Entry entry = catalog.get(book.id);
        if (entry == null || book.level > entry.maxLevel()) return false;
        if (entry.token.containsKey("methods") && !Cfg.list(entry.token.get("methods")).contains(method)) return false;
        switch (method) {
            case "right": return inventoryEnabled && rightClick;
            case "left": return inventoryEnabled && leftClick;
            case "hands": return handsEnabled;
            case "anvil": return anvilEnabled;
            default: return false;
        }
    }

    Book readBook(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        String value = data.get(bookTag, PersistentDataType.STRING);
        if (value == null) return null;
        if (value.length() > 56) return Book.INVALID;
        int separator = value.lastIndexOf(':');
        if (separator <= 0 || (meta instanceof EnchantmentStorageMeta
                && ((EnchantmentStorageMeta) meta).hasStoredEnchants())) return Book.INVALID;
        String id = value.substring(0, separator);
        if (!ItemTags.isValidId(id)) return Book.INVALID;
        try {
            int level = Integer.parseInt(value.substring(separator + 1));
            EnchantCatalog.Entry entry = catalog.get(id);
            if (entry == null || level < 1 || level > entry.maxLevel()) return Book.INVALID;
            int success = clamp(data.getOrDefault(successTag, PersistentDataType.INTEGER,
                    percent(entry, "success-percent", successChance)), 0, 100);
            int destruction = clamp(data.getOrDefault(destructionTag, PersistentDataType.INTEGER,
                    percent(entry, "destruction-percent", destructionChance)), 0, 100);
            return new Book(id, level, success, destruction);
        } catch (NumberFormatException ex) {
            return Book.INVALID;
        }
    }

    private static boolean roll(int percentage) {
        return ThreadLocalRandom.current().nextInt(100) < percentage;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    static final class Book {
        static final Book INVALID = new Book("", 0);
        final String id;
        final int level;

        final int success, destruction;
        Book(String id, int level) { this(id, level, 0, 0); }
        Book(String id, int level, int success, int destruction) {
            this.id = id;
            this.level = level;
            this.success = success;
            this.destruction = destruction;
        }
    }
}
