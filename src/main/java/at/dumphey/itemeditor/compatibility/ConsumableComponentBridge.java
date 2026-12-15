package at.dumphey.itemeditor.compatibility;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;

/** Resolves the fork-specific consumption API only when editing food. */
public final class ConsumableComponentBridge {
    private ConsumableComponentBridge() {}

    public static void ensureConsumable(ItemStack item) {
        try {
            Api.INSTANCE.ensure(item);
        } catch (ReflectiveOperationException | LinkageError error) {
            throw new IllegalStateException("No se pudo aplicar el componente consumible", error);
        }
    }

    @FunctionalInterface
    private interface Access {
        void ensure(ItemStack item) throws ReflectiveOperationException;
    }

    private static final class Api {
        private static final Access INSTANCE = resolve();

        private static Access resolve() {
            try {
                Method get = ItemMeta.class.getMethod("getConsumable");
                Method has = ItemMeta.class.getMethod("hasConsumable");
                Method set = ItemMeta.class.getMethod("setConsumable", get.getReturnType());
                return item -> {
                    ItemMeta meta = item.getItemMeta();
                    if (!(boolean) has.invoke(meta)) {
                        set.invoke(meta, get.invoke(meta));
                        item.setItemMeta(meta);
                    }
                };
            } catch (NoSuchMethodException absentOnPaper) {
                try {
                    String root = "io.papermc.paper.datacomponent.";
                    Class<?> type = Class.forName(root + "DataComponentType");
                    Class<?> valued = Class.forName(root + "DataComponentType$Valued");
                    Class<?> builder = Class.forName(root + "DataComponentBuilder");
                    Method has = ItemStack.class.getMethod("hasData", type);
                    Method set = ItemStack.class.getMethod("setData", valued, builder);
                    Method create = Class.forName(root + "item.Consumable").getMethod("consumable");
                    Object component = Class.forName(root + "DataComponentTypes").getField("CONSUMABLE").get(null);
                    return item -> {
                        if (!(boolean) has.invoke(item, component)) set.invoke(item, component, create.invoke(null));
                    };
                } catch (ReflectiveOperationException | LinkageError unavailable) {
                    return item -> { throw new ReflectiveOperationException("No consumable API", unavailable); };
                }
            }
        }
    }
}
