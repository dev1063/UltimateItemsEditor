package at.dumphey.itemeditor.textures;

import at.dumphey.itemeditor.itemeditor.ItemEditor;
import at.dumphey.itemeditor.ui.design.PageBar;
import at.dumphey.itemeditor.ui.items.ActionUiItem;
import at.dumphey.itemeditor.ui.items.StaticUiItem;
import at.dumphey.itemeditor.ui.template.UiItem;
import at.dumphey.itemeditor.ui.template.UiScreen;
import at.dumphey.itemeditor.utils.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class TexturePicker extends UiScreen {
    private static final int PAGE_SIZE = 45;
    private final TextureModule module;
    private int page;

    TexturePicker(Player player, TextureModule module) {
        super(player, 54, "Texturas y modelos");
        this.module = module;
    }

    @Override protected void onUpdate() {
        ItemStack edited = getEditedItem();
        var models = module.compatible(edited);
        String selected = TextureModule.selected(edited == null ? null : edited.getItemMeta());
        boolean visible = module.hasPack(player);
        int pages = PageBar.pages(models.size(), PAGE_SIZE);
        page = Math.min(page, pages - 1);
        for (int i = page * PAGE_SIZE; i < Math.min(models.size(), (page + 1) * PAGE_SIZE); i++) {
            String id = models.get(i).id();
            ItemStack icon = ItemBuilder.uiItem(edited.getType(), id.equals(selected) ? "§a✓ " + id : "§b" + id,
                    id.equals(selected) ? "§aModelo actual" : "§7Clic para aplicar",
                    visible ? "§7Paquete cargado" : "§ePara verlo usa /uiepack");
            module.apply(icon, id);
            setItem(i % PAGE_SIZE, new ActionUiItem(this, player, icon, () -> {
                modifyItem(item -> {
                    if (!module.apply(item, id)) player.sendMessage("Modelo incompatible o reservado por otro plugin.");
                    else player.sendMessage("Modelo aplicado: " + id);
                    return item;
                });
                ItemEditor.INSTANCE.openHome(player);
            }));
        }
        if (models.isEmpty()) setItem(22, new StaticUiItem(this, player,
                ItemBuilder.uiItem(Material.PAPER, "No hay modelos compatibles", "Revisa /ie textures status")));
        setItem(45, new ActionUiItem(this, player, ItemBuilder.uiItem(Material.BARRIER, "Volver al aspecto base"), () -> {
            modifyItem(item -> {
                var meta = item.getItemMeta();
                if (TextureModule.reset(meta) && item.setItemMeta(meta)) player.sendMessage("Aspecto base recuperado.");
                return item;
            });
            ItemEditor.INSTANCE.openHome(player);
        }));
        setItem(46, new StaticUiItem(this, player, ItemBuilder.uiItem(Material.COMPASS,
                "§e" + models.size() + " modelos compatibles",
                selected.isEmpty() ? "§7Aspecto base" : "§7Selección guardada · " + selected,
                visible ? "§aPaquete cargado" : "§ePaquete sin cargar · /uiepack")));
        setItem(53, new ActionUiItem(this, player, ItemBuilder.uiItem(Material.ARROW, "Volver"),
                () -> ItemEditor.INSTANCE.openHome(player)));
        if (pages > 1) {
            UiItem[] controls = PageBar.create(this, player, page, pages, "", value -> { page = value; update(); });
            for (int i = 0; i < controls.length; i++) setItem(48 + i, controls[i]);
        }
        fillEmptyWithFiller();
    }
}
