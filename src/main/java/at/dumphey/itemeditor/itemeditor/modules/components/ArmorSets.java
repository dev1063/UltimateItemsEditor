package at.dumphey.itemeditor.itemeditor.modules.components;

import at.dumphey.itemeditor.engine.CooldownManager;
import at.dumphey.itemeditor.itemeditor.ItemEditor;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

import static at.dumphey.itemeditor.itemeditor.modules.components.ArmorLibrary.*;

public final class ArmorSets implements Listener {
    private static final String RESOURCE = "armory.yml";
    private final JavaPlugin plugin;
    private final NamespacedKey setTag, tierTag, awakenedTag, upgradeTag, linesTag;
    private final Map<UUID, State> active = new HashMap<>();
    private final CooldownManager cooldowns = new CooldownManager();
    private final List<Player> players = new ArrayList<>();
    private final Set<UUID> dirty = new HashSet<>();
    private BukkitTask task;
    private int phase, cursor;
    ArmorLibrary library;
    record Piece(String set, String tier, boolean advanced) {}
    record State(List<Piece> worn, List<Bonus> bonuses, List<Power> powers) {}

    public ArmorSets(JavaPlugin plugin) {
        this.plugin = plugin;
        setTag = new NamespacedKey(plugin, "armor_suit");
        tierTag = new NamespacedKey(plugin, "armor_tier");
        awakenedTag = new NamespacedKey(plugin, "armor_advanced");
        upgradeTag = new NamespacedKey(plugin, "armor_upgrade");
        linesTag = new NamespacedKey(plugin, "armor_lines");
    }

    public void start() { if (prepare()) activate(); }

    public boolean prepare() {
        try {
            var file = new File(plugin.getDataFolder(), RESOURCE);
            if (!file.exists()) plugin.saveResource(RESOURCE, false);
            var yaml = new YamlConfiguration();
            yaml.load(file);
            library = new ArmorLibrary(plugin, yaml);
            return true;
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "No se pudo cargar " + RESOURCE, ex);
            return false;
        }
    }

    public Set<String> ids() { return library == null ? Set.of() : Collections.unmodifiableSet(library.sets.keySet()); }
    public Set<String> tiers() { return library == null ? Set.of() : Collections.unmodifiableSet(library.tiers.keySet()); }
    public String id(ItemMeta meta) { return meta.getPersistentDataContainer().get(setTag, PersistentDataType.STRING); }
    public void open(Player player) {
        if (library == null || ids().isEmpty()) player.sendMessage("§eNo hay conjuntos disponibles. Revisa armory.yml.");
        else ItemEditor.INSTANCE.getUiManager().open(player, new ArmoryScreen(player, this, null, 0));
    }

    public boolean setId(ItemMeta meta, String id) {
        if (id != null && !ids().contains(id)) return false;
        var data = meta.getPersistentDataContainer();
        if (!Objects.equals(id, id(meta)) || id == null) {
            data.remove(tierTag);
            data.remove(awakenedTag);
        }
        if (id == null) data.remove(setTag);
        else data.set(setTag, PersistentDataType.STRING, id);
        render(meta);
        return true;
    }

    Piece inspect(ItemMeta meta) {
        if (meta == null || library == null) return null;
        String id = id(meta);
        if (id == null || !library.sets.containsKey(id)) return null;
        var data = meta.getPersistentDataContainer();
        return new Piece(id, data.getOrDefault(tierTag, PersistentDataType.STRING, "base"),
                data.getOrDefault(awakenedTag, PersistentDataType.BYTE, (byte)0) == 1);
    }

    private void render(ItemMeta meta) {
        var data = meta.getPersistentDataContainer();
        var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
        String old = data.get(linesTag,PersistentDataType.STRING);
        if (old != null) for (String line : old.split("\n")) lore.remove(line);
        data.remove(linesTag);
        var piece = inspect(meta);
        if (piece == null) {
            meta.setLore(lore.isEmpty() ? null : lore);
            return;
        }
        var suit = library.sets.get(piece.set);
        var tier = library.tiers.get(piece.tier);
        int start = lore.size();
        lore.add("§8◆ §7Conjunto · " + suit.name());
        lore.add("§7Rango · " + (tier == null ? "§fBase" : tier.name()));
        if (tier != null) for (var bonus : tier.stats().get(0)) lore.add("§b  " + bonus.label());
        lore.add(piece.advanced ? "§d✦ Pieza ascendida" : "§8◇ Admite un fragmento de ascenso");
        lore.add("§7Consulta los bonos con §f/ie armor");
        meta.setLore(lore);
        data.set(linesTag, PersistentDataType.STRING, String.join("\n",meta.getLore().subList(start,lore.size())));
    }

    public ItemStack piece(String id, int index) {
        if (library == null || index < 0 || index >= 4) return null;
        var suit = library.sets.get(id);
        if (suit == null) return null;
        var result = new ItemStack(suit.pieces().get(index));
        var meta = result.getItemMeta();
        meta.setDisplayName(suit.name() + " §8· §f" + LABELS.get(index));
        setId(meta, id);
        result.setItemMeta(meta);
        return result;
    }

    public ItemStack upgradeItem(String type,String id) {
        if (library == null) return null;
        var lore = new ArrayList<String>();
        String name;
        Material icon;
        if ("shard".equals(type)) {
            var suit = library.sets.get(id);
            if (suit == null) return null;
            name = "§dFragmento de ascenso §8· " + suit.name();
            icon = Material.ECHO_SHARD;
            lore.add("§7Asciende una pieza de este conjunto.");
            lore.add("§7Activa sus poderes con las cuatro ascendidas.");
        } else if ("crystal".equals(type)) {
            var tier = library.tiers.get(id);
            if (tier == null) return null;
            name = "§bCristal §8· " + tier.name();
            icon = Material.AMETHYST_SHARD;
            lore.add("§7Requiere rango §f" + tier.from());
            for (var bonus : tier.stats().get(0)) lore.add("§b" + bonus.label());
        } else return null;
        lore.add("§eClic derecho con el cursor sobre la pieza.");
        var result = new ItemStack(icon);
        var meta = result.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(upgradeTag,PersistentDataType.STRING,type + "/" + id);
        result.setItemMeta(meta);
        return result;
    }

    ItemStack improve(ItemStack base, String upgrade) {
        if (base == null || base.getAmount() != 1 || !base.hasItemMeta()) return null;
        boolean armor = false;
        for (int i = 0; i < 4; i++) armor |= matches(base.getType(),i);
        if (!armor) return null;
        var meta = base.getItemMeta();
        var piece = inspect(meta);
        if (piece == null) return null;
        var data = meta.getPersistentDataContainer();
        if (upgrade.equals("shard/" + piece.set) && !piece.advanced)
            data.set(awakenedTag, PersistentDataType.BYTE, (byte)1);
        else if (upgrade.startsWith("crystal/")) {
            Tier tier = library.tiers.get(upgrade.substring(8));
            if (tier == null || !tier.from().equals(piece.tier)) return null;
            data.set(tierTag,PersistentDataType.STRING,tier.id());
        } else return null;
        render(meta);
        var result = base.clone();
        return result.setItemMeta(meta) ? result : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void upgrade(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || event.getClick() != ClickType.RIGHT
                || event instanceof InventoryCreativeEvent || event.getView().getType() != InventoryType.CRAFTING
                || !player.getInventory().equals(event.getClickedInventory())) return;
        var cursor = event.getCursor();
        if (cursor == null || !cursor.hasItemMeta()) return;
        String key = cursor.getItemMeta().getPersistentDataContainer().get(upgradeTag, PersistentDataType.STRING);
        if (key == null || event.getCurrentItem() == null || event.getCurrentItem().getType().isAir()) return;
        event.setCancelled(true);
        var improved = improve(event.getCurrentItem(), key);
        if (improved == null) {
            player.sendMessage("§cComprueba el conjunto, el rango previo y si la pieza ya está ascendida.");
            return;
        }
        event.setCurrentItem(improved);
        var remaining = cursor.clone();
        remaining.setAmount(cursor.getAmount()-1);
        player.setItemOnCursor(remaining.getAmount() == 0 ? null : remaining);
        dirty.add(player.getUniqueId());
        player.sendMessage("§aPieza mejorada. Consulta el conjunto en /ie armor.");
    }

    // Build the payment on copies first. A full inventory or missing ingredient leaves every slot intact.
    boolean craft(Player player,Cost cost, ItemStack result) {
        var inv = player.getInventory();
        if (player.isDead() || result == null || cost == null || player.getLevel() < cost.levels()) return false;
        int remaining = cost.count(), output = -1;
        ItemStack[] storage = inv.getStorageContents();
        ItemStack ingredient = new ItemStack(cost.material());
        BitSet changed = new BitSet();
        for (int i=0; i<storage.length; i++) {
            ItemStack stack = storage[i];
            if (remaining > 0 && stack != null && stack.getType() == cost.material() && stack.isSimilar(ingredient)) {
                int taken = Math.min(stack.getAmount(),remaining);
                remaining -= taken;
                storage[i] = stack.getAmount() == taken ? null : stack.clone();
                if (storage[i] != null) storage[i].setAmount(stack.getAmount()-taken);
                changed.set(i);
            }
            if (output < 0 && (storage[i] == null || storage[i].getType().isAir())) output = i;
        }
        if (remaining > 0 || output < 0) return false;
        storage[output] = result.clone();
        changed.set(output);
        player.giveExpLevels(-cost.levels());
        for (int slot = changed.nextSetBit(0); slot >= 0; slot = changed.nextSetBit(slot+1)) inv.setItem(slot,storage[slot]);
        return true;
    }

    State resolve(List<Piece> equipped) {
        var bonuses = new ArrayList<Bonus>();
        var powers = new ArrayList<Power>();
        var counts = new LinkedHashMap<String,int[]>();
        for (int slot = 0; slot < equipped.size(); slot++) {
            var piece = equipped.get(slot);
            if (piece == null) continue;
            var count = counts.computeIfAbsent(piece.set, ignored -> new int[2]);
            count[0]++;
            if (piece.advanced) count[1]++;
            Tier tier = library.tiers.get(piece.tier);
            if (tier != null) bonuses.addAll(tier.stats().get(slot));
        }
        counts.forEach((id,count) -> {
            Suit suit = library.sets.get(id);
            for (var bonus : suit.bonuses()) if (bonus.eligible(count[0],count[1])) bonuses.add(bonus);
            if (count[0] == 4) for (var power : suit.powers())
                if (!power.advanced() || count[1] == 4) powers.add(power);
        });
        return new State(Collections.unmodifiableList(new ArrayList<>(equipped)), List.copyOf(bonuses), List.copyOf(powers));
    }

    List<Piece> read(Player player) {
        Piece[] pieces = new Piece[4];
        if (!player.isDead()) {
            var armor = player.getInventory().getArmorContents();
            for (int i = 0; i < 4; i++) {
                ItemStack stack = armor[i];
                if (stack != null && stack.hasItemMeta() && matches(stack.getType(),i)) pieces[i] = inspect(stack.getItemMeta());
            }
        }
        return Arrays.asList(pieces);
    }

    void update(Player player) {
        UUID uuid = player.getUniqueId();
        State previous = active.get(uuid);
        var worn = read(player);
        if (previous != null && previous.worn.equals(worn)) return;
        if (worn.stream().allMatch(Objects::isNull)) {
            if (previous != null) clear(player);
            return;
        }
        State next = resolve(worn);
        var old = previous == null ? List.<Bonus>of() : previous.bonuses;
        for (Bonus bonus : old) if (!next.bonuses.contains(bonus)) change(player, bonus, false);
        for (Bonus bonus : next.bonuses) if (!old.contains(bonus)) change(player, bonus, true);
        active.put(uuid,next);
        clampHealth(player);
    }

    public void activate() {
        if (library == null) return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) clean(player);
        if (library.sets.isEmpty()) return;
        try {
            var type = Class.forName("com.destroystokyo.paper.event.player.PlayerArmorChangeEvent",
                    false, plugin.getClass().getClassLoader()).asSubclass(Event.class);
            Bukkit.getPluginManager().registerEvent(type, this, EventPriority.MONITOR, (listener,event) -> {
                if (event instanceof PlayerEvent e) dirty.add(e.getPlayer().getUniqueId());
            }, plugin, true);
        } catch (ClassNotFoundException | LinkageError ignored) { /* Staggered scan on Spigot. */ }
        task = Bukkit.getScheduler().runTaskTimer(plugin,this::tick,1,1);
    }

    private void tick() {
        if (!dirty.isEmpty()) {
            var batch = dirty.toArray(UUID[]::new);
            dirty.clear();
            for (UUID uuid : batch) {
                var player = Bukkit.getPlayer(uuid);
                if (player != null) update(player);
            }
        }
        if (phase == 0) {
            players.clear();
            players.addAll(Bukkit.getOnlinePlayers());
            cursor = 0;
        }
        int end = (int)((players.size() * (long)(phase + 1) + 19) / 20);
        while (cursor < end) {
            var player = players.get(cursor++);
            if (player.isOnline()) update(player);
        }
        phase = (phase + 1) % 20;
    }

    private void trigger(Player player, Trigger trigger) {
        UUID uuid = player.getUniqueId();
        State state = active.get(uuid);
        if (state == null || state.powers.isEmpty() || player.isDead() || dirty.contains(uuid)) return;
        boolean checked = false;
        for (var power : state.powers) {
            if (power.trigger() != trigger || !cooldowns.isReady(uuid,power.key())
                    || ThreadLocalRandom.current().nextInt(100) >= power.chance()) continue;
            if (!checked && !state.worn.equals(read(player))) { dirty.add(uuid); return; }
            checked = true;
            if (cooldowns.tryUse(uuid,power.key(),power.seconds()*1000L)) player.addPotionEffect(power.effect());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (event.getFinalDamage() <= 0) return;
        if (event.getEntity() instanceof Player player) trigger(player,Trigger.HURT);
        if (event instanceof EntityDamageByEntityEvent hit && hit.getDamager() instanceof Player attacker
                && hit.getEntity() instanceof LivingEntity && hit.getEntity() != attacker) trigger(attacker,Trigger.HIT);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void mine(BlockBreakEvent event) {
        if (event.getPlayer().getGameMode() == GameMode.SURVIVAL) trigger(event.getPlayer(),Trigger.MINE);
    }

    private static void change(Player player, Bonus bonus, boolean add) {
        var attribute = player.getAttribute(bonus.attribute());
        if (attribute == null) return;
        attribute.removeModifier(bonus.modifier());
        if (add) attribute.addModifier(bonus.modifier());
    }

    private void clean(Player player) {
        for (Attribute key : Registry.ATTRIBUTE) {
            var attribute = player.getAttribute(key);
            if (attribute == null) continue;
            for (var modifier : new ArrayList<>(attribute.getModifiers())) {
                if (modifier.getKey().getNamespace().equals(setTag.getNamespace())
                        && modifier.getKey().getKey().startsWith(PREFIX)) attribute.removeModifier(modifier);
            }
        }
        update(player);
        clampHealth(player);
    }

    private static void clampHealth(Player player) {
        var max = player.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && !player.isDead() && player.getHealth() > max.getValue()) player.setHealth(max.getValue());
    }

    private void clear(Player player) {
        State state = active.remove(player.getUniqueId());
        if (state != null) for (var bonus : state.bonuses) change(player,bonus,false);
        clampHealth(player);
    }

    @EventHandler public void join(PlayerJoinEvent event) { clean(event.getPlayer()); }
    @EventHandler public void death(PlayerDeathEvent event) { clear(event.getEntity()); }
    @EventHandler public void respawn(PlayerRespawnEvent event) { dirty.add(event.getPlayer().getUniqueId()); }
    @EventHandler public void quit(PlayerQuitEvent event) {
        clear(event.getPlayer());
        dirty.remove(event.getPlayer().getUniqueId());
        cooldowns.clear(event.getPlayer().getUniqueId());
    }

    public void stop() {
        if (task != null) task.cancel();
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) clear(player);
        players.clear();
        active.clear();
        dirty.clear();
        cooldowns.clearAll();
    }
}
