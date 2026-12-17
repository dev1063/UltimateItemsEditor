package at.dumphey.itemeditor.textures;

import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Comparator;
import javax.imageio.ImageIO;

public final class FlatModelsCheck {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("uie-flat-check");
        try {
            Path models = Files.createDirectory(root.resolve("models"));
            Path textures = Files.createDirectory(root.resolve("textures"));
            Files.writeString(models.resolve("martillo.bbmodel"), """
                    {"resolution":{"width":16,"height":16},"elements":[
                      {"type":"cube","from":[6,0,6],"to":[10,16,10],"rotation":[0,0,22.5],
                       "origin":[8,8,8],"faces":{"north":{"texture":0,"uv":[0,0,4,16]}}}
                    ]}
                    """);
            Files.writeString(models.resolve("martillo.settings.json"), "{\"materials\":[\"NETHERITE_PICKAXE\"]}");
            Files.writeString(models.resolve("malla.obj"), """
                    v 0 0 0
                    v 2 0 0
                    v 0 2 0
                    vt 0 0
                    vt 1 0
                    vt 0 1
                    f 1/1 2/2 3/3
                    """);
            BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (String id : new String[]{"martillo","malla"}) ImageIO.write(image,"png",textures.resolve(id+".png").toFile());
            TexturePack.Build build = TexturePack.build(models);
            if (build.models().size() != 2 || !build.rejected().isEmpty()) throw new AssertionError(build.rejected());
            if (!build.digest().equals(TexturePack.build(models).digest())) throw new AssertionError("Non-deterministic pack");
            Files.delete(textures.resolve("malla.png"));
            build = TexturePack.build(models);
            if (build.models().size() != 1 || build.rejected().size() != 1) throw new AssertionError(build.rejected());
            Files.delete(models.resolve("malla.obj"));
            String project = Files.readString(models.resolve("martillo.bbmodel"));
            Files.writeString(models.resolve("martillo.bbmodel"), project.replace("\"north\":",
                    "\"south\":{\"texture\":1,\"uv\":[0,0,4,16]},\"north\":"));
            if (TexturePack.build(models).rejected().size() != 1) throw new AssertionError("Multiple atlases accepted");
            Files.writeString(models.resolve("martillo.bbmodel"), project);
            String icon = """
                    {"parent":"item/generated","textures":{"layer0":"example:item/icon"}}
                    """;
            for (int i = 1; i < 128; i++) {
                String id = "icon_" + i;
                Files.writeString(models.resolve(id+".json"), icon);
                Files.writeString(models.resolve(id+".settings.json"), "{\"materials\":[\"EMERALD\"]}");
                Files.copy(textures.resolve("martillo.png"), textures.resolve(id+".png"));
            }
            Files.writeString(models.resolve("notes.txt"), "not a model");
            build = TexturePack.build(models);
            if (build.models().size() != 128 || !build.rejected().isEmpty()) throw new AssertionError(build.rejected());
            if (build.byMaterial().get("emerald").size() != 127 || build.byId().size() != 128
                    || !build.byMaterial().get("netherite_pickaxe").equals(java.util.List.of(build.byId().get("martillo"))))
                throw new AssertionError("Wrong material index");
            Files.writeString(models.resolve("extra.obj"), "");
            try {
                TexturePack.build(models);
                throw new AssertionError("129 models accepted");
            } catch (java.io.IOException expected) {
                if (!expected.getMessage().contains("128")) throw expected;
            }
            Files.delete(models.resolve("extra.obj"));
            Files.writeString(models.resolve("icon_1.json"), "[".repeat(5000) + "]".repeat(5000));
            Files.writeString(models.resolve("icon_2.json"), icon.replace("layer0", "layer3"));
            build = TexturePack.build(models);
            if (build.models().size() != 126 || build.rejected().size() != 2) throw new AssertionError(build.rejected());
            System.out.println("Blockbench, OBJ, 128 models with settings, malformed JSON and isolation OK");
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
