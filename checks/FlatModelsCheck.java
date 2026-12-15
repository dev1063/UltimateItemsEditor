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
            System.out.println("Blockbench, OBJ, matching textures and invalid import fallback OK");
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }
}
