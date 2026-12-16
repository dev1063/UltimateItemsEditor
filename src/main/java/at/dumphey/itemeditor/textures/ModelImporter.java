package at.dumphey.itemeditor.textures;

import com.google.gson.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ModelImporter {
    private static final String[] FACES = {"north", "south", "east", "west", "up", "down"};

    private ModelImporter() {}

    static JsonObject blockbench(JsonObject project, double width, double height) throws IOException {
        JsonArray elements = project.getAsJsonArray("elements");
        if (elements == null || elements.isEmpty() || elements.size() > 256)
            throw new IOException("El proyecto debe contener entre 1 y 256 cubos");
        JsonObject resolution = project.getAsJsonObject("resolution");
        if (resolution != null) {
            width = resolution.get("width").getAsDouble();
            height = resolution.get("height").getAsDouble();
        }
        if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0 || height <= 0)
            throw new IOException("Resolución UV inválida");
        JsonArray output = new JsonArray();
        String atlas = null;
        for (JsonElement value : elements) {
            JsonObject source = value.getAsJsonObject();
            if (source.has("export") && !source.get("export").getAsBoolean()) continue;
            if (source.has("type") && !source.get("type").getAsString().equals("cube"))
                throw new IOException("Para proyectos con mallas, exporta a OBJ");
            double inflate = source.has("inflate") ? source.get("inflate").getAsDouble() : 0;
            JsonObject cube = cube(offset(source.getAsJsonArray("from"), -inflate),
                    offset(source.getAsJsonArray("to"), inflate));
            if (source.has("rotation")) {
                JsonArray angles = source.getAsJsonArray("rotation");
                if (angles.size() != 3) throw new IOException("Rotación de cubo inválida");
                JsonObject rotation = null;
                for (int i = 0; i < 3; i++) {
                    double angle = angles.get(i).getAsDouble();
                    if (angle == 0) continue;
                    if (rotation != null) throw new IOException("Java solo admite un eje de rotación por cubo");
                    rotation = new JsonObject();
                    rotation.addProperty("axis", String.valueOf("xyz".charAt(i)));
                    rotation.addProperty("angle", angle);
                    rotation.add("origin", offset(source.getAsJsonArray("origin"), 0));
                }
                if (rotation != null) cube.add("rotation", rotation);
            }
            JsonObject faces = cube.getAsJsonObject("faces");
            JsonObject originals = source.getAsJsonObject("faces");
            for (String direction : FACES) {
                if (originals == null || !originals.has(direction)) continue;
                JsonObject original = originals.getAsJsonObject(direction);
                if (original.has("texture") && original.get("texture").isJsonNull()) continue;
                if (original.has("texture")) {
                    String index = original.get("texture").getAsString();
                    if (atlas != null && !atlas.equals(index))
                        throw new IOException("El modelo usa varias texturas. Combínalas en un atlas PNG antes de exportar.");
                    atlas = index;
                }
                JsonArray uv = original.getAsJsonArray("uv");
                if (uv == null || uv.size() != 4) throw new IOException("Cara sin cuatro coordenadas UV");
                JsonObject face = face(uv.get(0).getAsDouble()*16/width, uv.get(1).getAsDouble()*16/height,
                        uv.get(2).getAsDouble()*16/width, uv.get(3).getAsDouble()*16/height);
                if (original.has("rotation")) face.add("rotation", original.get("rotation"));
                faces.add(direction, face);
            }
            if (!faces.isEmpty()) output.add(cube);
        }
        JsonObject model = model(output);
        if (project.has("display")) {
            project.getAsJsonObject("display").entrySet().forEach(entry ->
                    model.getAsJsonObject("display").add(entry.getKey(), entry.getValue().deepCopy()));
        }
        return model;
    }

    private record Point(double x, double y, double z, double u, double v) {}
    private record Triangle(Point a, Point b, Point c) {}
    private record Cell(int x, int y, int z) {}

    /** Samples an OBJ surface on a bounded grid because Java item models only render cubes. */
    static JsonObject obj(byte[] bytes, int width, int height) throws IOException {
        List<double[]> vertices = new ArrayList<>();
        List<double[]> uv = new ArrayList<>();
        List<Triangle> triangles = new ArrayList<>();
        for (String line : new String(bytes, StandardCharsets.UTF_8).split("\\R")) {
            int comment = line.indexOf('#');
            String content = (comment < 0 ? line : line.substring(0, comment)).strip();
            if (content.isEmpty()) continue;
            String[] fields = content.split("\\s+");
            switch (fields[0]) {
                case "v" -> vertices.add(numbers(fields, 3));
                case "vt" -> uv.add(numbers(fields, 2));
                case "f" -> {
                    if (fields.length < 4 || fields.length > 17) throw new IOException("Cara OBJ fuera del límite");
                    Point first = point(fields[1], vertices, uv);
                    Point previous = point(fields[2], vertices, uv);
                    for (int i = 3; i < fields.length; i++) {
                        Point next = point(fields[i], vertices, uv);
                        triangles.add(new Triangle(first, previous, next));
                        previous = next;
                    }
                }
                default -> { /* Do not resolve external MTL or textures. */ }
            }
            if (vertices.size() > 4096 || uv.size() > 4096 || triangles.size() > 512)
                throw new IOException("OBJ demasiado complejo: máximo 4096 vértices y 512 triángulos");
        }
        if (triangles.isEmpty()) throw new IOException("OBJ sin caras");
        double[] min = {Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY};
        double[] max = {Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (Triangle triangle : triangles) for (Point point : List.of(triangle.a, triangle.b, triangle.c)) {
            double[] p = {point.x, point.y, point.z};
            for (int i = 0; i < 3; i++) {
                min[i] = Math.min(min[i], p[i]);
                max[i] = Math.max(max[i], p[i]);
            }
        }
        double span = Math.max(max[0]-min[0], Math.max(max[1]-min[1], max[2]-min[2]));
        if (span <= 0) throw new IOException("OBJ sin dimensiones");
        int grid = 8;
        Map<Cell, Point> cells = sample(triangles, min, max, span, grid);
        if (cells.size() > 256) {
            grid = 6;
            cells = sample(triangles, min, max, span, grid);
        }
        double size = 16.0 / grid;
        JsonArray elements = new JsonArray();
        int[][] offsets = {{0,0,-1},{0,0,1},{1,0,0},{-1,0,0},{0,1,0},{0,-1,0}};
        for (var entry : cells.entrySet()) {
            Cell c = entry.getKey();
            Point texture = entry.getValue();
            double u = pixelStart(texture.u, width), v = pixelStart(1 - texture.v, height);
            JsonObject cube = cube(array(size*c.x, size*c.y, size*c.z), array(size*(c.x+1), size*(c.y+1), size*(c.z+1)));
            JsonObject faces = cube.getAsJsonObject("faces");
            for (int i = 0; i < FACES.length; i++) {
                int[] o = offsets[i];
                if (!cells.containsKey(new Cell(c.x+o[0], c.y+o[1], c.z+o[2])))
                    faces.add(FACES[i], face(u,v,u+16.0/width,v+16.0/height));
            }
            if (!faces.isEmpty()) elements.add(cube);
        }
        return model(elements);
    }

    private static Map<Cell, Point> sample(List<Triangle> triangles, double[] min, double[] max, double span, int grid) {
        Map<Cell, Point> cells = new LinkedHashMap<>();
        int steps = grid * 2;
        for (Triangle t : triangles) {
            for (int i = 0; i <= steps; i++) for (int j = 0; j <= steps-i; j++) {
                double b = i/(double)steps, c = j/(double)steps, a = 1-b-c;
                double x = a*t.a.x+b*t.b.x+c*t.c.x;
                double y = a*t.a.y+b*t.b.y+c*t.c.y;
                double z = a*t.a.z+b*t.b.z+c*t.c.z;
                double u = a*t.a.u+b*t.b.u+c*t.c.u;
                double v = a*t.a.v+b*t.b.v+c*t.c.v;
                cells.putIfAbsent(new Cell(cell(x,min[0],max[0],span,grid), cell(y,min[1],max[1],span,grid),
                        cell(z,min[2],max[2],span,grid)), new Point(x,y,z,u,v));
            }
        }
        return cells;
    }

    private static int cell(double value, double min, double max, double span, int grid) {
        return Math.max(0, Math.min(grid-1, (int)Math.floor((0.5+(value-(min+max)/2)/span)*grid)));
    }

    private static Point point(String token, List<double[]> vertices, List<double[]> uv) throws IOException {
        String[] parts = token.split("/", -1);
        double[] p = vertices.get(index(parts[0], vertices.size()));
        double[] t = parts.length > 1 && !parts[1].isEmpty() ? uv.get(index(parts[1], uv.size())) : new double[]{0.5, 0.5};
        return new Point(p[0],p[1],p[2],t[0],t[1]);
    }

    private static int index(String token, int size) throws IOException {
        int raw = Integer.parseInt(token);
        int index = raw < 0 ? size+raw : raw-1;
        if (index < 0 || index >= size) throw new IOException("Índice OBJ inválido");
        return index;
    }

    private static double[] numbers(String[] fields, int count) throws IOException {
        if (fields.length <= count) throw new IOException("Coordenadas OBJ incompletas");
        double[] result = new double[count];
        for (int i = 0; i < count; i++) {
            double value = Double.parseDouble(fields[i+1]);
            if (!Double.isFinite(value) || Math.abs(value) > 1_000_000) throw new IOException("Coordenada OBJ inválida");
            result[i] = value;
        }
        return result;
    }

    private static double pixelStart(double uv, int pixels) {
        return Math.min(pixels-1, Math.max(0, Math.floor(uv*pixels)))*16/pixels;
    }

    private static JsonArray offset(JsonArray source, double delta) throws IOException {
        if (source == null || source.size() != 3) throw new IOException("Coordenadas del cubo incompletas");
        return array(source.get(0).getAsDouble()+delta, source.get(1).getAsDouble()+delta, source.get(2).getAsDouble()+delta);
    }

    private static JsonObject cube(JsonArray from, JsonArray to) {
        JsonObject cube = new JsonObject();
        cube.add("from", from);
        cube.add("to", to);
        cube.add("faces", new JsonObject());
        return cube;
    }

    private static JsonObject model(JsonArray elements) {
        JsonObject model = new JsonObject();
        model.add("display", JsonParser.parseString("""
                {"gui":{"rotation":[25,35,0],"scale":[0.85,0.85,0.85]},
                 "ground":{"translation":[0,3,0],"scale":[0.5,0.5,0.5]},
                 "thirdperson_righthand":{"rotation":[0,-90,45],"translation":[0,2,1],"scale":[0.8,0.8,0.8]},
                 "thirdperson_lefthand":{"rotation":[0,90,-45],"translation":[0,2,1],"scale":[0.8,0.8,0.8]},
                 "firstperson_righthand":{"rotation":[0,-90,25],"translation":[1,2,1],"scale":[0.7,0.7,0.7]},
                 "firstperson_lefthand":{"rotation":[0,90,-25],"translation":[1,2,1],"scale":[0.7,0.7,0.7]}}
                """));
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", "source");
        model.add("textures", textures);
        model.add("elements", elements);
        return model;
    }

    private static JsonObject face(double u1, double v1, double u2, double v2) {
        JsonObject face = new JsonObject();
        face.addProperty("texture", "#layer0");
        face.add("uv", array(u1,v1,u2,v2));
        return face;
    }

    private static JsonArray array(double... values) {
        JsonArray array = new JsonArray();
        for (double value : values) array.add(value);
        return array;
    }
}
