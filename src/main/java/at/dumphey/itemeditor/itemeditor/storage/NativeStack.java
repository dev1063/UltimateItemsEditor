package at.dumphey.itemeditor.itemeditor.storage;

import org.bukkit.inventory.ItemStack;
import java.io.*;
import java.lang.reflect.Method;
import java.util.Base64;

/** Paper's native data-versioned representation when supported. Keep Spigot and legacy records readable. */
public final class NativeStack {
    private NativeStack() {}

    public static String encodeDefinition(ItemStack item) throws IOException {
        return encode(new SerializedItem("definition",item));
    }

    public static ItemStack decodeDefinition(String data) throws IOException {
        if (data.length() > ItemFiles.MAX_PAYLOAD) throw new IOException("Oversized item definition");
        return decode(data).getItemStack();
    }

    private static final Method ENCODE = method("serializeAsBytes");
    private static final Method DECODE = method("deserializeBytes",byte[].class);

    private static Method method(String name,Class<?>... params) {
        try { return ItemStack.class.getMethod(name,params); }
        catch (NoSuchMethodException absent) { return null; }
    }

    static String encode(SerializedItem item) throws IOException {
        if (ENCODE == null || DECODE == null) return null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(item.getName());
            out.writeUTF(item.getCategory() == null ? "" : item.getCategory());
            byte[] data = (byte[]) ENCODE.invoke(item.getItemStack());
            if (data == null || data.length == 0) throw new IOException("Empty native item");
            out.write(data);
        } catch (ReflectiveOperationException e) {
            throw new IOException("Cannot encode native item " + item.getName(),e);
        }
        if (bytes.size() > (ItemFiles.MAX_PAYLOAD - 3) / 4 * 3) throw new IOException("Item exceeds size limit");
        return "U2:" + Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    static SerializedItem decode(String payload) throws IOException {
        if (DECODE == null) throw new IOException("This item needs Paper with native item support");
        try (var in = new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(payload.substring(3))))) {
            String name = in.readUTF(), category = in.readUTF();
            if (name.isBlank() || in.available() == 0) throw new IOException("Invalid native item");
            var stack = (ItemStack) DECODE.invoke(null,(Object)in.readAllBytes());
            if (stack == null || stack.getType().isAir() || stack.getAmount() < 1) throw new IOException("Empty native item");
            return new SerializedItem(name,stack,category.isEmpty() ? null : category);
        } catch (ReflectiveOperationException | IllegalArgumentException e) {
            throw new IOException("Could not read native item",e);
        }
    }
}
