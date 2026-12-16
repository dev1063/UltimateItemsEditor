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

    @Override protected void onUpdate() {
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
                setStaticItem(10+(3-i), ItemBuilder.uiItem(suit.pieces().get(i),
                        (equipped ? "§a✓ " : "§7○ ") + LABELS.get(i),
                        equipped ? "§bRango · " + piece.tier() : "§7Sin equipar",
                        equipped && piece.advanced() ? "§dAscendida" : "§8Sin ascender"));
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
            setStaticItem(16,armor.upgradeItem("shard",set));
            var tiers = new ArrayList<>(armor.tiers());
            pageCount = PageBar.pages(tiers.size(),18);
            for (int i = page*18; i < Math.min(tiers.size(),(page+1)*18); i++)
                setStaticItem(27+i%18, armor.upgradeItem("crystal",tiers.get(i)));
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
