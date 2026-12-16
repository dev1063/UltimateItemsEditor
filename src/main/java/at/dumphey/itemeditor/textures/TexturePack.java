package at.dumphey.itemeditor.textures;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

/** Builds a pack exclusively from the documented, bounded import format. */
final class TexturePack {
    static final String PREFIX = "uie_model:";
    static final String NAMESPACE = "ultimateitemseditor_models";
    private static final long FILE_LIMIT = 1024 * 1024;
    private static final long TOTAL_LIMIT = 24 * FILE_LIMIT;
    static final Set<String> MATERIALS = materials();

    record Model(String id, Set<String> materials) {}
    record Build(List<Model> models, byte[] zip, byte[] hash, List<String> rejected,
                 Map<String, List<Model>> byMaterial, Map<String, Model> byId) {
        Build(List<Model> models, byte[] zip, byte[] hash, List<String> rejected) {
            this(models, zip, hash, rejected, index(models),
                    models.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Model::id, model -> model)));
        }

        private static Map<String, List<Model>> index(List<Model> models) {
            Map<String, List<Model>> index = new HashMap<>();
            for (Model model : models) for (String material : model.materials())
                index.computeIfAbsent(material, ignored -> new ArrayList<>()).add(model);
            index.replaceAll((key, list) -> List.copyOf(list));
            return Map.copyOf(index);
        }

        String digest() { return HexFormat.of().formatHex(hash); }
    }

    private static Set<String> materials() {
        Set<String> result = new TreeSet<>();
        for (String grade : List.of("wooden", "stone", "iron", "golden", "diamond", "netherite", "copper"))
            for (String tool : List.of("pickaxe", "axe", "shovel", "hoe", "sword")) result.add(grade + "_" + tool);
        result.addAll(List.of("stick", "paper", "emerald", "diamond", "nether_star", "mace"));
        return Collections.unmodifiableSet(result);
    }

    /** The watcher and compiler must agree on exactly which entries are models. */
    static List<Path> sources(Path directory) throws IOException {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Carpeta models inválida");
        try (var stream = Files.list(directory)) {
            List<Path> paths = stream.filter(path -> {
                String name = path.getFileName().toString();
                return Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
                        || name.endsWith(".bbmodel") || name.endsWith(".obj")
                        || (name.endsWith(".json") && !name.endsWith(".settings.json"));
            }).limit(129).sorted().toList();
            if (paths.size() > 128) throw new IOException("Máximo de 128 modelos, sin contar sus ajustes");
            return paths;
        }
    }

    static Build build(Path sources) throws IOException {
        Files.createDirectories(sources);
        List<Path> folders = sources(sources);
        List<Model> models = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
        Map<String, byte[]> files = new TreeMap<>();
        long size = 0;
        Path textures = sources.resolveSibling("textures");
        Set<String> imported = new HashSet<>();
        for (Path folder : folders) {
            String filename = folder.getFileName().toString();
            boolean legacy = Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Compilación cancelada");
            String id = legacy ? filename : filename.substring(0, filename.lastIndexOf('.'));
            try {
                if (!id.matches("[a-z0-9_-]{1,48}")) throw new IOException("Invalid model ID");
                if (imported.contains(id)) throw new IOException("ID de modelo repetido");
                Map<String, byte[]> assets = new TreeMap<>();
                Model model = legacy ? read(folder, id, assets) : readFlat(folder, textures, id, assets);
                long next = assets.values().stream().mapToLong(bytes -> bytes.length).sum();
                if (size + next > TOTAL_LIMIT) throw new IOException("Pack asset limit reached");
                size += next;
                files.putAll(assets);
                models.add(model);
                imported.add(id);
            } catch (IOException | RuntimeException error) {
                rejected.add(id + ": " + error.getMessage());
            }
        }
        for (String material : MATERIALS) {
            JsonArray cases = new JsonArray();
            for (Model model : models) {
                if (!model.materials.contains(material)) continue;
                JsonObject entry = new JsonObject();
                entry.addProperty("when", PREFIX + model.id);
                entry.add("model", reference(NAMESPACE + ":item/" + model.id));
                cases.add(entry);
            }
            if (cases.isEmpty()) continue;
            JsonObject selector = new JsonObject();
            selector.addProperty("type", "minecraft:select");
            selector.addProperty("property", "minecraft:custom_model_data");
            selector.addProperty("index", 0);
            selector.add("cases", cases);
            selector.add("fallback", reference("minecraft:item/" + material));
            JsonObject definition = new JsonObject();
            definition.add("model", selector);
            files.put("assets/minecraft/items/" + material + ".json", json(definition));
        }
        files.put("pack.mcmeta", """
                {"pack":{"description":"UltimateItemsEditor models","pack_format":46,
                "supported_formats":[46,75],"min_format":[46,0],"max_format":[75,0]}}
                """.getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (var entry : files.entrySet()) {
                ZipEntry file = new ZipEntry(entry.getKey());
                file.setTime(0);
                zip.putNextEntry(file);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        byte[] zip = bytes.toByteArray();
        try {
            return new Build(List.copyOf(models), zip, MessageDigest.getInstance("SHA-1").digest(zip), List.copyOf(rejected));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static Model read(Path folder, String id, Map<String, byte[]> files) throws IOException {
        byte[] png = file(folder, "texture.png");
        return assemble(id, object(file(folder, "model.json")), object(file(folder, "model-settings.json")),
                png, dimensions(png), folder.resolve("texture.png.mcmeta"), files);
    }

    private static Model readFlat(Path source, Path textures, String id, Map<String, byte[]> files) throws IOException {
        if (!Files.isDirectory(textures, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Falta la carpeta textures/textures");
        byte[] png = file(textures, id + ".png");
        int[] dimensions = dimensions(png);
        Path animation = textures.resolve(id + ".png.mcmeta");
        int atlasHeight = Files.exists(animation, LinkOption.NOFOLLOW_LINKS) ? dimensions[0] : dimensions[1];
        byte[] data = file(source.getParent(), source.getFileName().toString());
        String name = source.getFileName().toString();
        JsonObject model = name.endsWith(".json") ? object(data)
                : name.endsWith(".bbmodel") ? ModelImporter.blockbench(object(data), dimensions[0], atlasHeight)
                : ModelImporter.obj(data, dimensions[0], atlasHeight);
        Path settingsFile = source.resolveSibling(id + ".settings.json");
        JsonObject settings;
        if (Files.exists(settingsFile, LinkOption.NOFOLLOW_LINKS)) {
            settings = object(file(settingsFile.getParent(), settingsFile.getFileName().toString()));
        } else {
            settings = new JsonObject();
            JsonArray defaults = new JsonArray();
            MATERIALS.stream().filter(material -> !material.startsWith("copper_")).forEach(defaults::add);
            settings.add("materials", defaults);
        }
        return assemble(id, model, settings, png, dimensions, animation, files);
    }

    private static Model assemble(String id, JsonObject model, JsonObject settings, byte[] png,
                                  int[] dimensions, Path animation, Map<String, byte[]> files) throws IOException {
        if (!settings.has("materials") || !settings.get("materials").isJsonArray())
            throw new IOException("Falta la lista materials en los ajustes");
        Set<String> materials = new TreeSet<>();
        for (JsonElement value : settings.getAsJsonArray("materials")) {
            String material = value.getAsString().toLowerCase(Locale.ROOT);
            if (!MATERIALS.contains(material)) throw new IOException("Unsupported base material " + material);
            materials.add(material);
        }
        if (materials.isEmpty()) throw new IOException("At least one base material is required");
        JsonObject textures = model.getAsJsonObject("textures");
        if (textures == null || textures.size() == 0 || textures.size() > 32) throw new IOException("Expected texture references");
        Set<String> images = new HashSet<>();
        for (var entry : textures.entrySet()) {
            String path = entry.getValue().getAsString();
            if (!path.startsWith("#")) images.add(path);
        }
        if (images.size() != 1) throw new IOException("Export with exactly one PNG atlas");
        for (var entry : textures.entrySet()) {
            String path = entry.getValue().getAsString();
            if (path.startsWith("#")) {
                if (!textures.has(path.substring(1)) || textures.get(path.substring(1)).getAsString().startsWith("#"))
                    throw new IOException("Unresolved texture alias " + path);
            } else {
                entry.setValue(new JsonPrimitive(NAMESPACE + ":item/" + id));
            }
        }
        if (model.has("parent") && !Set.of("item/generated", "item/handheld", "minecraft:item/generated",
                "minecraft:item/handheld").contains(model.get("parent").getAsString()))
            throw new IOException("Unsupported parent model");
        JsonArray elements = model.getAsJsonArray("elements");
        if (elements == null && !model.has("parent")) throw new IOException("Missing geometry or parent");
        if (elements == null && !textures.has("layer0")) throw new IOException("Falta la textura layer0 del icono");
        if (elements != null) {
            // Generated item parents derive geometry from the PNG. Keep explicit cubes independent.
            model.remove("parent");
            if (elements.isEmpty() || elements.size() > 256) throw new IOException("Expected 1 to 256 elements");
            for (JsonElement element : elements) {
                JsonObject cube = element.getAsJsonObject();
                vector(cube.getAsJsonArray("from"), 3, -16, 32);
                vector(cube.getAsJsonArray("to"), 3, -16, 32);
                JsonObject faces = cube.getAsJsonObject("faces");
                if (faces == null || faces.isEmpty()) throw new IOException("Missing cube faces");
                for (var face : faces.entrySet()) {
                    if (!Set.of("north", "south", "east", "west", "up", "down").contains(face.getKey()))
                        throw new IOException("Invalid face direction");
                    JsonObject data = face.getValue().getAsJsonObject();
                    String key = data.get("texture").getAsString();
                    if (!key.startsWith("#") || !textures.has(key.substring(1))) throw new IOException("Unresolved face texture");
                    if (data.has("rotation")) {
                        integer(data.get("rotation"), 0, 270);
                        if (data.get("rotation").getAsInt() % 90 != 0) throw new IOException("Rotación UV inválida");
                    }
                    if (data.has("uv")) vector(data.getAsJsonArray("uv"), 4, 0, 16);
                }
                if (cube.has("rotation")) {
                    JsonObject rotation = cube.getAsJsonObject("rotation");
                    vector(rotation.getAsJsonArray("origin"), 3, -16, 32);
                    if (!Set.of("x", "y", "z").contains(rotation.get("axis").getAsString())
                            || !Set.of(-45d,-22.5d,0d,22.5d,45d).contains(rotation.get("angle").getAsDouble()))
                        throw new IOException("Use Java 1.21.4 cube rotations");
                }
            }
        }
        if (model.has("display")) {
            for (var entry : model.getAsJsonObject("display").entrySet()) {
                JsonObject transform = entry.getValue().getAsJsonObject();
                if (transform.has("rotation")) vector(transform.getAsJsonArray("rotation"), 3, -360, 360);
                if (transform.has("translation")) vector(transform.getAsJsonArray("translation"), 3, -80, 80);
                if (transform.has("scale")) vector(transform.getAsJsonArray("scale"), 3, -4, 4);
            }
        }
        if (model.has("overrides")) throw new IOException("Legacy overrides are not supported");
        String prefix = "assets/" + NAMESPACE + "/";
        if (Files.exists(animation, LinkOption.NOFOLLOW_LINKS)) {
            JsonObject info = object(file(animation.getParent(), animation.getFileName().toString()));
            validateAnimation(info.getAsJsonObject("animation"), dimensions[0], dimensions[1]);
            files.put(prefix + "textures/item/" + id + ".png.mcmeta", json(info));
        }
        files.put(prefix + "textures/item/" + id + ".png", png);
        files.put(prefix + "models/item/" + id + ".json", json(model));
        return new Model(id, Collections.unmodifiableSet(materials));
    }

    private static void vector(JsonArray values, int length, double min, double max) throws IOException {
        if (values == null || values.size() != length) throw new IOException("Invalid coordinate array");
        for (JsonElement value : values) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
                throw new IOException("Coordenada no numérica");
            double n = value.getAsDouble();
            if (!Double.isFinite(n) || n < min || n > max) throw new IOException("Coordinate outside supported range");
        }
    }

    private static int[] dimensions(byte[] png) throws IOException {
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Invalid PNG");
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase("png")) throw new IOException("Expected PNG");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 1024 || height > 4096 || (long) width * height > 4194304)
                    throw new IOException("PNG dimensions exceed limits");
                reader.read(0).flush();
                return new int[]{width, height};
            } finally { reader.dispose(); }
        }
    }

    private static void validateAnimation(JsonObject animation, int width, int height) throws IOException {
        if (animation == null || animation.has("width") || animation.has("height") || height % width != 0)
            throw new IOException("Use square frames in a vertical strip");
        int count = height / width;
        if (count > 128) throw new IOException("Too many frames");
        if (animation.has("frametime")) integer(animation.get("frametime"), 1, 1200);
        if (animation.has("interpolate") && (!animation.get("interpolate").isJsonPrimitive()
                || !animation.getAsJsonPrimitive("interpolate").isBoolean())) throw new IOException("Invalid interpolate option");
        if (!animation.has("frames")) return;
        JsonArray frames = animation.getAsJsonArray("frames");
        if (frames.isEmpty() || frames.size() > 256) throw new IOException("Invalid frame list");
        for (JsonElement frame : frames) {
            if (frame.isJsonObject()) {
                JsonObject object = frame.getAsJsonObject();
                integer(object.get("index"), 0, count - 1);
                if (object.has("time")) integer(object.get("time"), 1, 1200);
            } else integer(frame, 0, count - 1);
        }
    }

    private static void integer(JsonElement value, int lower, int upper) throws IOException {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IOException("Expected integer");
        double n = value.getAsDouble();
        if (n != Math.rint(n) || n < lower || n > upper) throw new IOException("Frame value outside supported range");
    }

    private static byte[] file(Path folder, String name) throws IOException {
        Path path = folder.resolve(name);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Missing " + name);
        try (InputStream input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = input.readNBytes((int) FILE_LIMIT + 1);
            if (data.length > FILE_LIMIT) throw new IOException(name + " exceeds 1 MiB");
            return data;
        }
    }

    private static JsonObject object(byte[] data) throws IOException {
        String json = new String(data, StandardCharsets.UTF_8);
        // Keep recursive Gson operations (deepCopy and serialization) bounded even on malformed projects.
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
                continue;
            }
            if (c == '"' || c == 39) { quote = c; continue; }
            if ((c == '{' || c == '[') && ++depth > 64) throw new IOException("JSON con demasiados niveles");
            if (c == '}' || c == ']') depth--;
        }
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static JsonObject reference(String model) {
        JsonObject result = new JsonObject();
        result.addProperty("type", "minecraft:model");
        result.addProperty("model", model);
        return result;
    }

    private static byte[] json(JsonObject value) { return value.toString().getBytes(StandardCharsets.UTF_8); }
}
