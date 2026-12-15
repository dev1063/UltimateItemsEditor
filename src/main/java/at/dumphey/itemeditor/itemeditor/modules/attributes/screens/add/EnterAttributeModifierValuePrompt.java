package at.dumphey.itemeditor.itemeditor.modules.attributes.screens.add;

import at.dumphey.itemeditor.itemeditor.modules.attributes.screens.manage.ManageAttributesUiScreen;
import at.dumphey.itemeditor.ui.prompts.ChatPrompt;
import at.dumphey.itemeditor.utils.ItemBuilder;
import at.dumphey.itemeditor.utils.Messages;
import at.dumphey.itemeditor.utils.NameUtils;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;

import java.util.UUID;

public class EnterAttributeModifierValuePrompt extends ChatPrompt {

    private final Attribute attribute;
    private final AttributeModifier.Operation operation;
    private final EquipmentSlot equipmentSlot;

    public EnterAttributeModifierValuePrompt(Player player, Attribute attribute, AttributeModifier.Operation operation, EquipmentSlot equipmentSlot) {
        super(player, Messages.CHAT_PREFIX + "Enter a numeric attribute modifier value:", true);
        this.attribute = attribute;
        this.operation = operation;
        this.equipmentSlot = equipmentSlot;
    }

    @Override
    protected void onCancelled() {
        open(new AddAttributeChooseOperationUiScreen(player, attribute, equipmentSlot));
    }

    @Override
    protected void onFulfilled(String input) {
        double val = Double.parseDouble(input);

        NamespacedKey key = new NamespacedKey("ultimateitemseditor", "attribute/" + UUID.randomUUID());
        AttributeModifier modifier = new AttributeModifier(key, val, operation, equipmentSlot.getGroup());
        modifyItem(item -> ItemBuilder.of(item).withAttribute(attribute, modifier).build());
        Messages.send(player, "Added attribute §o" + NameUtils.enumToFriendlyName(attribute.getKey().getKey()) + "§f for slot §o" + NameUtils.enumToFriendlyName(equipmentSlot) + "§f with value §o" + val + " §fand operation §o" + NameUtils.enumToFriendlyName(operation) + "§f.");
        open(new ManageAttributesUiScreen(player));
    }

    @Override
    protected boolean validateInput(String input) {
        try {
            return Double.isFinite(Double.parseDouble(input));
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
