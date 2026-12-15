package at.dumphey.itemeditor.textures;

import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;

public final class TexturePackCheck {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("uie-model-check");
        try {
            Path valid = Files.createDirectory(root.resolve("martillo"));
            write(valid, "model-settings.json", "{\"materials\":[\"NETHERITE_PICKAXE\"]}");
            write(valid, "model.json", """
                    {"textures":{"layer0":"original:items/martillo"},"elements":[
                      {"from":[6,0,6],"to":[10,16,10],"faces":{"north":{"texture":"#layer0","uv":[0,0,4,16]}}}
                    ]}
                    """);
            ImageIO.write(new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB), "png",
                    valid.resolve("texture.png").toFile());
            write(valid, "texture.png.mcmeta", "{\"animation\":{\"frametime\":4,\"frames\":[0,1]}}");
            Path incomplete = Files.createDirectory(root.resolve("incomplete"));
            TexturePack.Build first = TexturePack.build(root);
            check(first.models().size() == 1 && first.rejected().size() == 1);
            check(first.digest().equals(TexturePack.build(root).digest()));
            var entries = unzip(first.zip());
            var pack = JsonParser.parseString(entries.get("pack.mcmeta")).getAsJsonObject().getAsJsonObject("pack");
            check(pack.get("pack_format").getAsInt() == 46);
            var definition = JsonParser.parseString(entries.get("assets/minecraft/items/netherite_pickaxe.json"))
                    .getAsJsonObject().getAsJsonObject("model");
            check(definition.getAsJsonObject("fallback").get("model").getAsString().equals("minecraft:item/netherite_pickaxe"));
            check(definition.getAsJsonArray("cases").get(0).getAsJsonObject().get("when").getAsString().equals("uie_model:martillo"));
            String texture = "assets/ultimateitemseditor_models/textures/item/martillo.png";
            check(entries.containsKey(texture) && entries.containsKey(texture + ".mcmeta"));
            write(valid, "texture.png.mcmeta", "{\"animation\":{\"frames\":[2]}}");
            TexturePack.Build broken = TexturePack.build(root);
            check(broken.models().isEmpty() && broken.rejected().size() == 2);
            check(!unzip(broken.zip()).containsKey("assets/minecraft/items/netherite_pickaxe.json"));
            write(valid, "texture.png.mcmeta", "{\"animation\":{\"frames\":[1,0]}}");
            check(!TexturePack.build(root).digest().equals(first.digest()));
            System.out.println("Pack determinism, animation, invalid-model isolation and vanilla fallback OK");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void write(Path path, String name, String content) throws Exception {
        Files.writeString(path.resolve(name), content);
    }

    private static Map<String, String> unzip(byte[] data) throws Exception {
        Map<String, String> found = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                found.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return found;
    }

    private static void check(boolean success) { if (!success) throw new AssertionError(); }
}
