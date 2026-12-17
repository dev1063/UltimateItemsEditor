package at.dumphey.itemeditor.itemeditor.modules.components;

import at.dumphey.itemeditor.UltimateItemsEditor;
import at.dumphey.itemeditor.ui.design.PageBar;
import at.dumphey.itemeditor.ui.items.ActionUiItem;
import at.dumphey.itemeditor.ui.template.UiScreen;
import at.dumphey.itemeditor.utils.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import java.util.ArrayList;
import java.util.List;

import static at.dumphey.itemeditor.itemeditor.modules.components.ArmorLibrary.*;

final class ArmoryScreen extends UiScreen {
    private final ArmorSets armor;
    private final String set;
    private final int page;
    private Pending pending;
    private record Pending(Cost cost, org.bukkit.inventory.ItemStack output) {}

    ArmoryScreen(Player player, ArmorSets armor, String set, int page) {
        super(player, 54, set == null ? "Armería · Conjuntos" : "Armería · Progreso");
        this.armor = armor;
        this.set = set;
        this.page = page;
    }

    private void navigate(String id, int target) {
        if (UltimateItemsEditor.getInstance().armorSets() != armor || !player.hasPermission("ie.armory")) {
            player.sendMessage("§eVuelve a abrir la armería con /ie armor.");
            return;
        }
        open(new ArmoryScreen(player,armor,id,target));
    }

    private boolean mayCraft() {
        return UltimateItemsEditor.getInstance().armorSets() == armor && player.hasPermission("ie.armory")
                && player.hasPermission("ie.armory.craft");
    }

    private void offer(int slot, String key, org.bukkit.inventory.ItemStack icon, org.bukkit.inventory.ItemStack output) {
        Cost cost = armor.library.recipes.get(key);
        if (cost == null || !mayCraft()) { setStaticItem(slot,icon); return; }
        var shown = icon.clone();
        var meta = shown.getItemMeta();
        var lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<String>();
        lore.add("");
        lore.add("§6" + cost.label());
        lore.add("§ePulsa para fabricar");
        meta.setLore(lore);
        shown.setItemMeta(meta);
        setItem(slot,new ActionUiItem(this,player,shown,() -> {
            if (mayCraft()) { pending = new Pending(cost,output); update(); }
        }));
    }

    @Override protected void onUpdate() {
        if (pending != null) {
            var order = pending;
            setStaticItem(13,order.output());
            setItem(30,new ActionUiItem(this,player,ItemBuilder.uiItem(Material.RED_STAINED_GLASS_PANE,"§cCancelar"),
                    () -> { pending = null; update(); }));
            setItem(32,new ActionUiItem(this,player,ItemBuilder.uiItem(Material.LIME_STAINED_GLASS_PANE,
                    "§aFabricar una unidad","§6" + order.cost().label(),"§7Solo consume materiales sin personalizar."),() -> {
                if (pending != order || !mayCraft()) return;
                pending = null;
                boolean made = armor.craft(player,order.cost(),order.output());
                player.sendMessage(made ? "§aFabricación completada." : "§eComprueba materiales, niveles y espacio disponible.");
                update();
            }));
            fillEmptyWithFiller();
            return;
        }
        var worn = armor.read(player);
        int pageCount;
        if (set == null) {
            var suits = new ArrayList<>(armor.library.sets.values());
            pageCount = PageBar.pages(suits.size(), 45);
            for (int i = page*45; i < Math.min(suits.size(),(page+1)*45); i++) {
                var suit = suits.get(i);
                int count = count(worn,suit.id(),false);
                int ascended = count(worn,suit.id(),true);
                setItem(i%45, new ActionUiItem(this,player,ItemBuilder.uiItem(suit.pieces().get(2),suit.name(),
                        "§7" + suit.description(), "", "§bEquipadas " + count + "/4", "§dAscendidas " + ascended + "/4",
                        "", "§eVer piezas, poderes y cristales"), () -> navigate(suit.id(),0)));
            }
        } else {
            var suit = armor.library.sets.get(set);
            int count = count(worn,set,false);
            int ascended = count(worn,set,true);
            for (int i = 0; i < 4; i++) {
                var piece = worn.get(i);
                boolean equipped = piece != null && set.equals(piece.set());
                offer(10+(3-i),"piece/" + set, ItemBuilder.uiItem(suit.pieces().get(i),
                        (equipped ? "§a✓ " : "§7○ ") + LABELS.get(i),
                        equipped ? "§bRango · " + piece.tier() : "§7Sin equipar",
                        equipped && piece.advanced() ? "§dAscendida" : "§8Sin ascender"),armor.piece(set,i));
            }
            List<String> lore = new ArrayList<>();
            for (var bonus : suit.bonuses()) lore.add((bonus.eligible(count,ascended) ? "§a✓ " : "§7○ ")
                    + (bonus.advanced() ? "Ascenso" : bonus.pieces() + "/4") + " · " + bonus.label());
            for (var power : suit.powers()) {
                boolean ready = power.advanced() ? ascended == 4 : count == 4;
                lore.add((ready ? "§a✓ " : "§7○ ") + (power.advanced() ? "Ascenso" : "4/4") + " · " + power.label());
                lore.add("§8  Duración " + power.effect().getDuration()/20 + " s · Espera " + power.seconds() + " s");
            }
            setStaticItem(15, ItemBuilder.uiItem(Material.NETHER_STAR, suit.name(), lore.toArray(String[]::new)));
            var shard = armor.upgradeItem("shard",set);
            offer(16,"shard/" + set,shard,shard);
            var tiers = new ArrayList<>(armor.tiers());
            pageCount = PageBar.pages(tiers.size(),18);
            for (int i = page*18; i < Math.min(tiers.size(),(page+1)*18); i++) {
                var crystal = armor.upgradeItem("crystal",tiers.get(i));
                offer(27+i%18,"crystal/" + tiers.get(i),crystal,crystal);
            }
            setItem(45,new ActionUiItem(this,player,ItemBuilder.uiItem(Material.ARROW,"§eConjuntos"), () -> navigate(null,0)));
        }
        if (pageCount > 1) {
            var buttons = PageBar.create(this,player,page,pageCount,"",target -> navigate(set,target));
            for (int i = 0; i < buttons.length; i++) setItem(48+i,buttons[i]);
        }
        setItem(53,new ActionUiItem(this,player,ItemBuilder.uiItem(Material.COMPASS,"§bActualizar"), () -> navigate(set,page)));
        fillEmptyWithFiller();
    }

    private static int count(List<ArmorSets.Piece> pieces, String id, boolean advanced) {
        int count = 0;
        for (var p : pieces) if (p != null && id.equals(p.set()) && (!advanced || p.advanced())) count++;
        return count;
    }
}
