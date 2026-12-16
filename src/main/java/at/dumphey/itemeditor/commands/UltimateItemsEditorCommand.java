package at.dumphey.itemeditor.commands;

import at.dumphey.itemeditor.UltimateItemsEditor;
import at.dumphey.itemeditor.ModuleConfig;
import at.dumphey.itemeditor.PluginModules;
import at.dumphey.itemeditor.itemeditor.modules.list.ItemGiveUiScreen;
import at.dumphey.itemeditor.itemeditor.modules.list.SavedCategoryUiScreen;
import at.dumphey.itemeditor.itemeditor.storage.SerializedItem;
import at.dumphey.itemeditor.itemeditor.storage.ItemStorage;
import at.dumphey.itemeditor.utils.Messages;
import at.dumphey.itemeditor.utils.Permissions;
import net.md_5.bungee.api.chat.*;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class UltimateItemsEditorCommand implements CommandExecutor, TabCompleter {

    private static final java.util.Set<String> RELOAD_IDS = java.util.Set.of(
            "config", "language", "vanilla", "templates", "components", "memory", "saved-items",
            "armor-sets", "textures", "triggers", "rule-files", "custom-commands",
            "custom-items", "custom-enchantments", "consumables", "mythicmobs", "placeholderapi");

    private final at.dumphey.itemeditor.itemeditor.ItemEditor itemEditor;
    private final TemplateCommands templateCommands = new TemplateCommands();
    private final RuleCommands ruleCommands = new RuleCommands();
    private final ConsumableCommands consumableCommands = new ConsumableCommands();
    private final CustomItemCommands customItemCommands = new CustomItemCommands();

    public UltimateItemsEditorCommand() {
        this.itemEditor = at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE;
    }


    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        final boolean isPlayer = sender instanceof Player;
        if (args.length == 1 && args[0].equalsIgnoreCase("armor")) {
            var armor = UltimateItemsEditor.getInstance().armorSets();
            if (!(sender instanceof Player player)) sender.sendMessage(ARMOR_USAGE);
            else if (!sender.hasPermission("ie.armory")) sender.sendMessage(lang().prefixed("uie-denied"));
            else if (armor == null || !itemEditor.modules().active("armor-sets"))
                sender.sendMessage(lang().prefixed("module-disabled-live", "%module%", "armor-sets"));
            else armor.open(player);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("enchant")) {
            if (!(sender instanceof Player player)) sender.sendMessage(lang().prefixed("player-only"));
            else if (!sender.hasPermission("ie.workshop")) sender.sendMessage(lang().prefixed("uie-denied"));
            else if (!itemEditor.modules().customEnchantments())
                sender.sendMessage(lang().prefixed("module-disabled-live", "%module%", "custom-enchantments"));
            else itemEditor.getTriggerEngine().enchantCatalog().openWorkshop(player);
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("enchant") && args[1].equalsIgnoreCase("help")) {
            if (!(sender instanceof Player player)) sender.sendMessage(lang().prefixed("player-only"));
            else if (!itemEditor.modules().customEnchantments())
                sender.sendMessage(lang().prefixed("module-disabled-live", "%module%", "custom-enchantments"));
            else itemEditor.getUiManager().open(player,
                    new at.dumphey.itemeditor.itemeditor.modules.enchantments.EnchantHelpScreen(player,
                            itemEditor.getTriggerEngine().enchantCatalog()));
            return true;
        }
        if (!sender.hasPermission(Permissions.WILDCARD)) {
            sender.sendMessage(lang().prefixed("uie-denied"));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help") || args[0].equals("?")) {
            printHelp(sender);
            return true;
        }
        final String disabled = itemEditor.modules().disabledCommand(args[0], args.length > 1 ? args[1] : null);
        if (disabled != null) {
            sender.sendMessage(itemEditor.getStyleService().getLang().prefixed("module-disabled-live", "%module%", disabled));
            return true;
        }
        if (args[0].equalsIgnoreCase("reload") || args[0].equalsIgnoreCase("per-reload")) {
            reload(sender, args);
        } else if (args[0].equalsIgnoreCase("status")) {
            showStatus(sender);
        } else if (args[0].equalsIgnoreCase("textures")) {
            UltimateItemsEditor.getInstance().textures().command(sender, args, true);
        } else if (args[0].equalsIgnoreCase("backup") || args[0].equalsIgnoreCase("restore")) {
            archive(sender, args);
        } else if (args[0].equalsIgnoreCase("enchant")) {
            giveEnchantSupply(sender, args);
        } else if (args[0].equalsIgnoreCase("armor")) {
            giveArmor(sender,args);
        } else if (args[0].equalsIgnoreCase("version")) {
            showVersion(sender);
        } else if (args[0].equalsIgnoreCase("modules")) {
            showModules(sender, args);
        } else if (!isPlayer && java.util.Arrays.asList("edit","reopen","save","get","manage","tag")
                .contains(args[0].toLowerCase(java.util.Locale.ROOT))) {
            sender.sendMessage(lang().prefixed("player-only"));
        } else if (isPlayer && args[0].equalsIgnoreCase("edit")) {
            handleEdit((Player) sender);
        } else if (isPlayer && args[0].equalsIgnoreCase("reopen")) {
            handleReopen((Player) sender);
        } else if (isPlayer && args[0].equalsIgnoreCase("save")) {
            handleSave((Player) sender, args);
        } else if (isPlayer && args[0].equalsIgnoreCase("get")) {
            handleGet((Player) sender, args);
        } else if (isPlayer && args[0].equalsIgnoreCase("manage")) {
            itemEditor.getUiManager().open((Player) sender, new SavedCategoryUiScreen((Player) sender));
        } else if (args[0].equalsIgnoreCase("template")) {
            templateCommands.handleTemplate(sender, args);
        } else if (args[0].equalsIgnoreCase("language")) {
            templateCommands.handleLanguage(sender, args);
        } else if (args[0].equalsIgnoreCase("rules")) {
            ruleCommands.handleRules(sender, args);
        } else if (args[0].equalsIgnoreCase("tag")) {
            ruleCommands.handleTag(sender, args);
        } else if (args[0].equalsIgnoreCase("consumable")) {
            consumableCommands.handle(sender, args);
        } else if (args[0].equalsIgnoreCase("customitem") || args[0].equalsIgnoreCase("citem")) {
            customItemCommands.handle(sender, args);
        } else if (args[0].equalsIgnoreCase("list")) {
            handleList(sender, args);
        } else if (args[0].equalsIgnoreCase("delete")) {
            handleDelete(sender, args);
        } else if (args[0].equalsIgnoreCase("give")) {
            handleGive(sender, args);
        } else {
            sender.sendMessage(lang().prefixed("uie-unknown"));
        }
        return true;
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length != 4) {
            Messages.send(sender, "§cWrong usage. Please use §o/ie give <player> <item> <amount>");
            return;
        }

        String playerName = args[1];
        String itemName = args[2];
        String amountString = args[3];

        final Player player = Bukkit.getPlayer(playerName);
        if (player == null || !player.isOnline()) {
            Messages.send(sender, "§cThe player §o" + playerName + " §cis not online.");
            return;
        }

        final SerializedItem item = at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.getItemStorage().getItem(itemName);
        if (item == null) {
            Messages.send(sender, "§cAn item called §o" + itemName + " §ccould not be found.");
            return;
        }

        int amount;
        try {
            amount = Integer.parseInt(amountString);
        } catch (NumberFormatException ex) {
            Messages.send(sender, "§cInvalid amount stated: §o" + amountString);
            return;
        }

        if (amount <= 0 || amount > ItemGiveUiScreen.MAX_AMOUNT) {
            Messages.send(sender, "§cInvalid amount stated: §o" + amount);
            return;
        }

        final int dropped = itemEditor.giveItem(player, item, amount);
        Messages.send(sender, "Gave §7" + amount + "x §fitem §7" + itemName + " §fto player §7" + playerName
                + (dropped > 0 ? " §c(" + dropped + " dropped on the ground: inventory full)" : ""));
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Messages.send(sender, "§cPlease include the name of the item, e.g. §o/ie delete <name>");
            return;
        }

        final ItemStorage storage = itemEditor.getItemStorage();
        storage.deleteItem(args[1]).whenCompleteAsync((deleted, error) -> {
            if (error != null) Messages.send(sender, "§cNo se pudo borrar el ítem. Revisa la consola.");
            else if (deleted) Messages.send(sender, "§aSe borró el ítem.");
            else Messages.send(sender, "§cNo hay un ítem guardado con ese nombre.");
        }, storage.mainThreadExecutor());
    }

    private void handleList(CommandSender sender, String[] args) {
        if (args.length > 1 || !(sender instanceof Player)) {
            if (!(sender instanceof Player) || args[1].equalsIgnoreCase("plain")) {
                List<String> itemNames = at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.getItemStorage()
                        .getItems()
                        .stream()
                        .map(SerializedItem::getName)
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(
                                Collectors.toList());

                if (!(sender instanceof Player)) {
                    String itemsString = itemNames.stream().map(n -> "§e" + n).collect(Collectors.joining("§f, "));
                    Messages.send(sender, "Found §7" + itemNames.size() + "§f items: " + itemsString);
                } else {
                    Player player = (Player) sender;
                    ComponentBuilder builder = new ComponentBuilder(
                            Messages.CHAT_PREFIX + "Found §7" + itemNames.size() + " §fitems: ");

                    boolean first = true;
                    for (String name : itemNames) {
                        if (!first) {
                            builder = builder.append("§8, ");
                        }
                        first = false;
                        TextComponent comp = new TextComponent("§e" + name);
                        comp.setHoverEvent(
                                new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                        new BaseComponent[]{new TextComponent("§aClick to get item")}));
                        comp.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/ie get " + name));
                        builder = builder.append(comp);
                    }

                    player.spigot().sendMessage(builder.create());
                    player.sendMessage("§7§oTip: Click on item names to get them.");
                }
            } else {
                Messages.send(sender, "Unknown argument for /ie list [§o" + args[1] + "§c].");
            }
            return;
        }

        at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.getUiManager().open(((Player) sender), new SavedCategoryUiScreen(((Player) sender)));
    }

    private void handleGet(Player player, String[] args) {
        if (args.length < 2) {
            Messages.send(player, "§cPlease include the name of the item, e.g. §o/ie get <name>");
            return;
        }

        String name = args[1];
        SerializedItem item = at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.getItemStorage().getItem(name);

        if (item == null) {
            Messages.send(player, "§cNo item called §o" + name + " §cwas found.");
            return;
        }

        player.getInventory().setItemInMainHand(at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.personalizeItem(item.getItemStack(), player));
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 1);
    }

    private void handleSave(Player player, String[] args) {
        if (args.length < 2) {
            Messages.send(player, "§cIndica un nombre con §o/ie save <nombre>");
            return;
        }

        final ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            Messages.send(player, "§cSujeta el ítem en la mano principal.");
            return;
        }

        itemEditor.getUiManager().open(player, SavedCategoryUiScreen.forSave(player, args[1], hand));
    }

    private void handleReopen(Player player) {
        if (!itemEditor.isEditing(player)) {
            player.sendMessage(Messages.CHAT_PREFIX + "§cNo open editor was found for you.");
            return;
        }

        itemEditor.getUiManager().reopen(player);
    }

    private void handleEdit(Player player) {
        final ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR && itemEditor.modules().itemEditor()) {
            player.sendMessage(lang().prefixed("no-item-in-hand"));
            return;
        }

        itemEditor.edit(player, hand);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(Permissions.WILDCARD)) {
            if (args.length == 1) return filterByString(java.util.List.of("enchant","armor"), args[0]);
            if (args.length == 2 && args[0].equalsIgnoreCase("enchant"))
                return filterByString(java.util.List.of("help"), args[1]);
            return java.util.Collections.emptyList();
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("per-reload")) {
            java.util.Set<String> used = new java.util.HashSet<>();
            for (int i = 1; i < args.length - 1; i++) used.add(args[i].toLowerCase(java.util.Locale.ROOT));
            return RELOAD_IDS.stream().filter(id -> !used.contains(id)
                    && id.startsWith(args[args.length - 1].toLowerCase(java.util.Locale.ROOT))).sorted().toList();
        }
        if (args.length == 2 && itemEditor.modules().savedItems() && args[0].equalsIgnoreCase("backup"))
            return filterByString(java.util.Arrays.asList("create", "list", "items", "verify", "extract"), args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("restore") && itemEditor.modules().savedItems())
            return filterByString(List.of("full"),args[2]);
        if (args.length == 2 && args[0].equalsIgnoreCase("textures") && itemEditor.modules().active("textures"))
            return filterByString(java.util.List.of("reload", "status", "pack", "off"), args[1]);
        if (args.length >= 2 && args[0].equalsIgnoreCase("armor")) {
            var armor = UltimateItemsEditor.getInstance().armorSets();
            if (armor == null) return List.of();
            if (args.length == 2) return filterByString(List.of("give"),args[1]);
            if (args.length == 3) return null;
            if (args.length == 4) return filterByString(List.of("set","crystal","shard"),args[3]);
            if (args.length == 5) return filterByString(new ArrayList<>(args[3].equalsIgnoreCase("crystal")
                    ? armor.tiers() : armor.ids()),args[4]);
            if (args.length == 6) return filterByString(args[3].equalsIgnoreCase("set") ? ARMOR_PARTS : List.of("1","4"),args[5]);
            return List.of();
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("enchant") && itemEditor.modules().customEnchantments()) {
            boolean give = args[1].equalsIgnoreCase("give");
            if (give && args.length == 3) return null;
            int index = give && args.length > 3 ? 3 : 1;
            if (args.length == index + 1) {
                var supplies = new ArrayList<>(List.of("book", "powder", "protector", "safety", "extract", "slot", "mystery", "reroll",
                        "sealed_common", "sealed_uncommon", "sealed_rare", "sealed_epic", "sealed_legendary"));
                if (index == 1) supplies.addAll(List.of("help","give"));
                return filterByString(supplies,args[index]);
            }
            if (args.length == index + 2 && args[index].equalsIgnoreCase("book"))
                return filterByString(itemEditor.getTriggerEngine().enchantCatalog().entries().stream()
                        .map(at.dumphey.itemeditor.engine.EnchantCatalog.Entry::id).collect(Collectors.toList()), args[index+1]);
            return java.util.Collections.emptyList();
        }
        if (args.length >= 2 && args[0].equalsIgnoreCase("modules")) {
            if (args.length == 2) return filterByString(ModuleConfig.KEYS, args[1]);
            if (args.length == 3 && ModuleConfig.KEYS.contains(args[1]))
                return filterByString(java.util.Arrays.asList("on", "off"), args[2]);
            return java.util.Collections.emptyList();
        }
        if (args.length > 0 && itemEditor.modules().disabledCommand(args[0], args.length > 2 ? args[1] : null) != null) {
            return java.util.Collections.emptyList();
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("template") && args.length > 1) {
            return templateCommands.tabTemplate(args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("language") && args.length > 1) {
            return templateCommands.tabLanguage(args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("rules") && args.length > 1) {
            return ruleCommands.tabRules(args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("tag") && args.length > 1) {
            return ruleCommands.tabTag(args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("consumable") && args.length > 1) {
            return consumableCommands.tab(args);
        }
        if (args.length >= 1 && (args[0].equalsIgnoreCase("customitem") || args[0].equalsIgnoreCase("citem")) && args.length > 1) {
            return customItemCommands.tab(args);
        }
        List<String> possibilities = new ArrayList<>();
        if (args.length == 1) {
            java.util.Collections.addAll(possibilities, "help", "version", "status", "modules", "list", "backup", "restore", "enchant", "armor", "textures", "reload", "per-reload");
            possibilities.add("give");
            possibilities.add("delete");
            possibilities.add("template");
            possibilities.add("language");
            possibilities.add("rules");
            possibilities.add("tag");
            possibilities.add("consumable");
            possibilities.add("customitem");
            if (sender instanceof Player) {
                possibilities.add("edit");
                possibilities.add("reopen");
                possibilities.add("save");
                possibilities.add("get");
                possibilities.add("manage");
            }
            possibilities.removeIf(option -> itemEditor.modules().disabledCommand(option, null) != null);
            possibilities = filterByString(possibilities, args[0]);
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("delete") || args[0].equalsIgnoreCase("get")) {
                possibilities.addAll(getItemNames());
                possibilities = filterByString(possibilities, args[1]);
            } else if (args[0].equalsIgnoreCase("list")) {
                possibilities.add("plain");
            }
        }

        if (args.length >= 2) {
            if (args[0].equalsIgnoreCase("give")) {
                if (args.length == 2) {
                    possibilities.addAll(
                            Bukkit.getOnlinePlayers().stream().map(HumanEntity::getName).collect(Collectors.toList()));
                    possibilities = filterByString(possibilities, args[1]);
                } else if (args.length == 3) {
                    possibilities.addAll(getItemNames());
                    possibilities = filterByString(possibilities, args[2]);
                }
            }
        }

        return possibilities;
    }

    private List<String> filterByString(List<String> ls, String filter) {
        return ls.stream().filter(l -> l.toLowerCase().contains(filter.toLowerCase())).collect(Collectors.toList());
    }

    private List<String> getItemNames() {
        return at.dumphey.itemeditor.itemeditor.ItemEditor.INSTANCE.getItemStorage()
                .getItems()
                .stream()
                .map(SerializedItem::getName)
                .collect(Collectors.toList());
    }

    private at.dumphey.itemeditor.styler.LanguageManager lang() {
        return itemEditor.getStyleService().getLang();
    }

    private static final List<String> ARMOR_PARTS = List.of("boots","leggings","chestplate","helmet");
    private static final String ARMOR_USAGE = "§7/ie armor give <jugador> set <conjunto> [pieza]"
            + "\n§7/ie armor give <jugador> <crystal|shard> <rango|conjunto> [1-64]";

    private void giveArmor(CommandSender sender,String[] args) {
        var armor = UltimateItemsEditor.getInstance().armorSets();
        if (armor == null || args.length < 5 || args.length > 6 || !args[1].equalsIgnoreCase("give")) {
            sender.sendMessage(ARMOR_USAGE);
            return;
        }
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            sender.sendMessage("§cEl jugador debe estar conectado.");
            return;
        }
        String type = args[3].toLowerCase(java.util.Locale.ROOT);
        String id = args[4].toLowerCase(java.util.Locale.ROOT);
        var items = new ArrayList<ItemStack>();
        if ("set".equals(type)) {
            if (args.length == 5) for (int i = 0; i < 4; i++) items.add(armor.piece(id,i));
            else items.add(armor.piece(id,ARMOR_PARTS.indexOf(args[5].toLowerCase(java.util.Locale.ROOT))));
        } else {
            var item = armor.upgradeItem(type,id);
            int amount = 1;
            if (args.length == 6) {
                try { amount = Integer.parseInt(args[5]); }
                catch (NumberFormatException ex) { amount = 0; }
            }
            if (item != null && amount > 0 && amount <= item.getMaxStackSize()) {
                item.setAmount(amount);
                items.add(item);
            }
        }
        if (items.isEmpty() || items.contains(null)) {
            sender.sendMessage(ARMOR_USAGE);
            return;
        }
        var inventory = target.getInventory();
        var storage = inventory.getStorageContents();
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < storage.length; i++) if (storage[i] == null || storage[i].getType().isAir()) free.add(i);
        if (free.size() < items.size()) {
            sender.sendMessage("§cSe necesitan " + items.size() + " huecos libres en el inventario de " + target.getName());
            return;
        }
        for (int i = 0; i < items.size(); i++) inventory.setItem(free.get(i),items.get(i));
        target.sendMessage("§aHas recibido material de la armería. Consulta /ie armor.");
        if (target != sender) sender.sendMessage("§aEntrega completada para " + target.getName());
    }

    private void giveEnchantSupply(CommandSender sender, String[] args) {
        Player player;
        if (args.length >= 3 && args[1].equalsIgnoreCase("give")) {
            player = Bukkit.getPlayerExact(args[2]);
            args = java.util.Arrays.copyOfRange(args,2,args.length);
            if (player == null) {
                sender.sendMessage("§cEl jugador debe estar conectado.");
                return;
            }
        } else if (sender instanceof Player self) player = self;
        else {
            sender.sendMessage(lang().prefixed("enchant-command"));
            return;
        }
        var catalog = itemEditor.getTriggerEngine().enchantCatalog();
        ItemStack item = null;
        if (args.length == 2) item = catalog.createSupply(args[1].toLowerCase(java.util.Locale.ROOT));
        if (args.length == 4 && args[1].equalsIgnoreCase("book")) {
            try {
                item = catalog.createToken(args[2].toLowerCase(java.util.Locale.ROOT), Integer.parseInt(args[3]));
            } catch (NumberFormatException ignored) {
                // Invalid level is reported with the command usage.
            }
        }
        if (item == null) {
            sender.sendMessage(lang().prefixed("enchant-command"));
            return;
        }
        if (!player.getInventory().addItem(item).isEmpty()) {
            sender.sendMessage(lang().prefixed("enchant-inventory-full"));
            return;
        }
        player.sendMessage(lang().prefixed("enchant-received"));
        if (player != sender) sender.sendMessage("§aEntrega completada para " + player.getName());
    }

    private void archive(CommandSender sender, String[] args) {
        ItemStorage storage = itemEditor.getItemStorage();
        boolean restore = args[0].equalsIgnoreCase("restore");
        boolean list = !restore && args.length == 2 && args[1].equalsIgnoreCase("list");
        boolean extract = !restore && args.length == 3 && args[1].equalsIgnoreCase("extract");
        boolean verify = extract || !restore && args.length == 3 && args[1].equalsIgnoreCase("verify");
        boolean items = !restore && args.length == 2 && args[1].equalsIgnoreCase("items");
        boolean full = restore && args.length == 3 && args[2].equalsIgnoreCase("full");
        boolean create = !restore && (args.length == 1 || args.length == 2 && args[1].equalsIgnoreCase("create"));
        if (!verify && !items && !full && !list && !create && !(restore && args.length == 2)) {
            sender.sendMessage(lang().msg("archive-help"));
            sender.sendMessage(lang().msg("restore-help"));
            return;
        }
        if (storage.archiveBusy()) { sender.sendMessage(lang().prefixed("archive-busy")); return; }
        if (items && storage.size() == 0) {
            sender.sendMessage(lang().prefixed("archive-empty"));
            return;
        }
        String id = restore || verify ? args[verify ? 2 : 1].replaceFirst("[.]uie$", "")
                : java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                + "-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        if (!id.matches("[A-Za-z0-9_-]{1,80}")) {
            sender.sendMessage(lang().msg("restore-help"));
            return;
        }
        storage.archiveBusy(true);
        sender.sendMessage(lang().prefixed("archive-start"));
        java.util.concurrent.CompletableFuture<String> task;
        if (list) {
            task = storage.backupList().thenApplyAsync(ids -> lang().prefixed("archive-list",
                    "%count%", String.valueOf(ids.size()), "%ids%", String.join(", ", ids)), storage.mainThreadExecutor());
        } else if (extract) {
            task = storage.extract(id).thenApply(count -> "§aArchivos nuevos para revisión · " + count
                    + " §7· backups/" + id + "-files/");
        } else if (verify) {
            task = storage.verify(id).thenApply(info -> "§aIntegridad verificada · .uie v" + info.version()
                    + " · " + info.items() + " objetos · " + info.assets() + " archivos");
        } else if (restore) {
            task = storage.restore(id,full).thenApplyAsync(result -> lang().prefixed("restore-done",
                    "%count%", String.valueOf(result.restored), "%skip%", String.valueOf(result.skipped),
                    "%failed%", String.valueOf(result.failed)) + (full ? result.failed > 0
                    ? "§c No se importaron archivos por errores al guardar objetos."
                    : "§7 Archivos nuevos " + result.addedFiles + " · Existentes " + result.skippedFiles
                    + " · Revisa antes de /ie reload." : ""), storage.mainThreadExecutor());
        } else {
            task = storage.backup(id,!items).thenApplyAsync(info -> lang().prefixed("archive-done",
                    "%count%", String.valueOf(info.items()), "%id%", id) + " §7· " + info.assets() + " archivos",
                    storage.mainThreadExecutor());
        }
        task.whenCompleteAsync((message, error) -> {
            storage.archiveBusy(false);
            if (error == null) sender.sendMessage(message);
            else {
                UltimateItemsEditor.getInstance().getLogger().log(java.util.logging.Level.WARNING, "Item archive: " + id, error);
                sender.sendMessage(lang().prefixed("archive-error"));
            }
        }, storage.mainThreadExecutor());
    }

    private void reload(CommandSender sender, String[] args) {
        boolean all = args[0].equalsIgnoreCase("reload");
        if ((all && args.length != 1) || (!all && args.length < 2)) {
            sender.sendMessage(lang().msg("uie-reload-usage"));
            return;
        }
        java.util.Set<String> selected = new java.util.LinkedHashSet<>();
        for (int i = 1; i < args.length; i++) {
            for (String part : args[i].split(",", -1)) {
                String id = part.toLowerCase(java.util.Locale.ROOT);
                if (!RELOAD_IDS.contains(id)) {
                    sender.sendMessage(lang().prefixed("uie-reload-invalid", "%id%", id));
                    return;
                }
                selected.add(id);
            }
        }
        UltimateItemsEditor.getInstance().reloadModules(sender, selected, all);
    }

    private void showVersion(CommandSender sender) {
        sender.sendMessage(lang().prefixed("uie-runtime-version",
                "%version%", UltimateItemsEditor.getInstance().getDescription().getVersion(),
                "%software%", Bukkit.getName(), "%build%", Bukkit.getVersion(),
                "%api%", Bukkit.getBukkitVersion(), "%java%", System.getProperty("java.version")));
    }

    private void showModules(CommandSender sender, String[] args) {
        UltimateItemsEditor plugin = UltimateItemsEditor.getInstance();
        PluginModules current = itemEditor.modules();
        String id = args.length > 1 ? args[1].toLowerCase(java.util.Locale.ROOT) : null;
        if ((id != null && !ModuleConfig.KEYS.contains(id)) || args.length > 3
                || (args.length == 3 && !args[2].matches("(?i)on|off|true|false"))) {
            sender.sendMessage(lang().prefixed("modules-usage"));
            return;
        }
        try {
            if (args.length == 3) {
                ModuleConfig.set(plugin.moduleFile(), id, args[2].matches("(?i)on|true"));
                plugin.reloadConfig();
                sender.sendMessage(lang().prefixed("modules-saved-live"));
            }
            PluginModules next = new PluginModules(ModuleConfig.read(plugin.moduleFile()),
                    at.dumphey.itemeditor.compatibility.VersionUtils.hasModernItemApi());
            sender.sendMessage(lang().prefixed("uie-modules-live"));
            for (String key : ModuleConfig.KEYS) {
                if (id != null && !id.equals(key)) continue;
                boolean running = current.active(key);
                String reason = current.dependency(key);
                if (key.equals("triggers") && running && !current.customCommands() && !current.customEnchantments()) {
                    running = false;
                    reason = "custom-commands / custom-enchantments";
                }
                if (key.equals("placeholderapi") && !plugin.isPlaceholderApiEnabled()) {
                    running = false;
                    reason = "PlaceholderAPI";
                }
                if (key.equals("mythicmobs") && running && !itemEditor.getTriggerEngine().hasMythicMobs()) {
                    running = false;
                    reason = "MythicMobs";
                }
                String line = (running ? "§aON  " : "§cOFF ") + "§f" + key;
                if (!running && current.requested(key) && reason != null) line += " §7(" + reason + ")";
                if ("API moderna".equals(reason) && next.requested(key)
                        && at.dumphey.itemeditor.compatibility.VersionUtils.modernItemApiError() != null)
                    line += " §7[" + at.dumphey.itemeditor.compatibility.VersionUtils.modernItemApiError() + "]";
                if (current.requested(key) != next.requested(key) || current.active(key) != next.active(key))
                    line += " §e→ " + (next.active(key) ? "ON" : "OFF") + " *";
                if (next.requested(key) && next.dependency(key) != null && !next.active(key)
                        && (!current.requested(key) || current.active(key)))
                    line += " §7(" + next.dependency(key) + ")";
                sender.sendMessage(line);
            }
            if (id == null) sender.sendMessage(lang().msg("modules-usage"));
        } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException failure) {
            sender.sendMessage(lang().prefixed("modules-error") + " " + failure.getMessage());
        }
    }

    private void help(CommandSender sender, String command, String sub, String key, boolean playerOnly) {
        if ((!playerOnly || sender instanceof Player) && itemEditor.modules().disabledCommand(command, sub) == null)
            sender.sendMessage(lang().msg(key));
    }

    private void showStatus(CommandSender sender) {
        sender.sendMessage("§6§lUltimateItemsEditor §7· Estado de los núcleos");
        var engine = itemEditor.getTriggerEngine();
        if (engine != null && itemEditor.modules().triggerEngine()) {
            var catalog = engine.enchantCatalog();
            sender.sendMessage(catalog == null ? "§7Encantamientos desactivados"
                    : "§bEncantamientos §f" + catalog.entries().size() + " §7· " + catalog.workload());
            long disabled = engine.getRules().stream().filter(rule -> rule.isDisabled()).count();
            sender.sendMessage("§bReglas activas §f" + (engine.getRules().size() - disabled)
                    + " §7· Listeners " + engine.getListenerCount() + " · Activaciones " + engine.getRulesFired());
            if (!engine.getErrors().isEmpty() || engine.getRuleErrors() > 0) {
                sender.sendMessage("§eErrores de carga " + engine.getErrors().size() + " · En ejecución "
                        + engine.getRuleErrors() + " · Reglas suspendidas " + disabled);
                engine.getErrors().stream().limit(2).forEach(error -> sender.sendMessage("§c" + error));
                engine.getRules().stream().filter(rule -> rule.isDisabled()).limit(3)
                        .forEach(rule -> sender.sendMessage("§cSuspendida · " + rule.getId()));
            }
        } else sender.sendMessage("§7Motor de eventos desactivado");
        var armor = UltimateItemsEditor.getInstance().armorSets();
        sender.sendMessage(armor == null ? "§7Armería desactivada" : "§bArmería §f" + armor.ids().size()
                + " conjuntos · " + armor.tiers().size() + " rangos");
        var textures = UltimateItemsEditor.getInstance().textures();
        sender.sendMessage(textures == null ? "§7Texturas desactivadas" : "§bTexturas §f" + textures.summary());
        if (itemEditor.modules().savedItems()) sender.sendMessage("§bObjetos guardados §f"
                + itemEditor.getItemStorage().size() + (itemEditor.getItemStorage().busy() ? " §e· Operación pendiente" : ""));
    }

    private void printHelp(CommandSender sender) {
        showVersion(sender);
        help(sender, "help", "", "uie-help-0", false);
        help(sender, "version", "", "uie-help-1", false);
        sender.sendMessage("§e/ie status §7· Encantamientos, carga, errores y texturas");
        help(sender, "modules", "", "uie-help-2", false);
        sender.sendMessage(lang().msg("uie-reload-usage"));
        help(sender, "edit", "", "uie-help-3", true);
        help(sender, "reopen", "", "uie-help-4", true);
        help(sender, "enchant", "", "enchant-command", false);
        if (itemEditor.modules().active("armor-sets")) {
            sender.sendMessage("§7/ie armor §8· §fConjuntos y mejoras");
            sender.sendMessage(ARMOR_USAGE);
        }
        help(sender, "backup", "", "archive-help", false);
        help(sender, "restore", "", "restore-help", false);
        help(sender, "save", "", "uie-help-5", true);
        help(sender, "manage", "", "uie-help-6", true);
        help(sender, "get", "", "uie-help-7", true);
        help(sender, "list", "", "uie-help-8", false);
        help(sender, "give", "", "uie-help-9", false);
        help(sender, "delete", "", "uie-help-10", false);
        help(sender, "template", "", "uie-help-11", false);
        help(sender, "language", "", "uie-help-12", false);
        help(sender, "rules", "", "uie-help-13", false);
        help(sender, "tag", "item", "uie-help-14", true);
        help(sender, "tag", "enchant", "uie-help-15", true);
        help(sender, "tag", "refresh", "uie-help-16", true);
        help(sender, "tag", "info", "uie-help-17", true);
        help(sender, "customitem", "", "uie-help-18", false);
        help(sender, "consumable", "", "uie-help-19", false);
    }
}
