package at.dumphey.itemeditor.compatibility;

import at.dumphey.itemeditor.UltimateItemsEditor;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.inventory.meta.ItemMeta;

public class VersionUtils {
    private static final String MODERN_ITEM_API_ERROR = detectModernItemApiError();

    public static boolean hasModernItemApi() {
        return MODERN_ITEM_API_ERROR == null;
    }

    public static String modernItemApiError() {
        return MODERN_ITEM_API_ERROR;
    }

    private static String detectModernItemApiError() {
        try {
            Class.forName("org.bukkit.inventory.view.AnvilView", false, ItemMeta.class.getClassLoader());
            Attribute.class.getField("MAX_HEALTH");
            ItemMeta.class.getMethod("setEnchantmentGlintOverride", Boolean.class);
            ItemMeta.class.getMethod("getCustomModelDataComponent");
            ItemMeta.class.getMethod("getTool");
            ItemMeta.class.getMethod("getFood");
            org.bukkit.Registry.class.getField("ATTRIBUTE");
            return null;
        } catch (ReflectiveOperationException | LinkageError ex) {
            return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        }
    }

    public static void ensureCorrectMinecraftVersion() {
        UltimateItemsEditor.getInstance().getLogger().info(Bukkit.getName() + " " + Bukkit.getVersion()
                + (hasModernItemApi() ? " | modern item API" : " | missing modern API: " + modernItemApiError()));
    }

    public static Attribute maxHealthAttribute() {
        return HealthAttribute.VALUE;
    }

    private static final class HealthAttribute {
        private static final Attribute VALUE = find();

        private static Attribute find() {
            for (String name : new String[]{"MAX_HEALTH", "GENERIC_MAX_HEALTH"}) {
                try {
                    return (Attribute) Attribute.class.getField(name).get(null);
                } catch (ReflectiveOperationException ignored) {
                    // Bukkit renamed the field when attributes became registry-backed.
                }
            }
            return null;
        }
    }
}
