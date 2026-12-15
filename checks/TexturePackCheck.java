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
            check(pack.getAsJsonArray("min_format").toString().equals("[84,0]"));
            check(pack.getAsJsonArray("max_format").toString().equals("[104,0]"));
            check(!pack.has("supported_formats"));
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
            checkTextureResolutions(root, valid, texture);
            System.out.println("Pack determinism, animation, invalid-model isolation and vanilla fallback OK");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void checkTextureResolutions(Path root, Path model, String texture) throws Exception {
        Path png = model.resolve("texture.png");
        Path frameSettings = model.resolve("texture.png.mcmeta");
        for (int resolution : List.of(8, 16, 32, 64, 128)) {
            for (int frames : List.of(1, 2)) {
                BufferedImage image = new BufferedImage(resolution, resolution * frames, BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, 0xffaa5500);
                if (frames == 2) image.setRGB(0, resolution, 0xff0055aa);
                check(ImageIO.write(image, "png", png.toFile()));
                if (frames == 2)
                    write(model, "texture.png.mcmeta", "{\"animation\":{\"frametime\":4,\"frames\":[0,1]}}");
                else Files.deleteIfExists(frameSettings);

                TexturePack.Build build = TexturePack.build(root);
                check(build.models().size() == 1 && build.rejected().size() == 1);
                boolean pngFound = false, settingsFound = false;
                try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(build.zip()))) {
                    for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                        if (entry.getName().equals(texture)) {
                            pngFound = true;
                            check(Arrays.equals(Files.readAllBytes(png), zip.readAllBytes()));
                        }
                        if (entry.getName().equals(texture + ".mcmeta")) {
                            settingsFound = true;
                            check(Arrays.equals(Files.readAllBytes(frameSettings), zip.readAllBytes()));
                        }
                    }
                }
                check(pngFound && settingsFound == (frames == 2));
            }
        }
        System.out.println("x8, x16, x32, x64, x128: static and animated PNGs retained byte-for-byte");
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
