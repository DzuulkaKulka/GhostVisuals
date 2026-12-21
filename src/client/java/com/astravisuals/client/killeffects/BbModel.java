package com.astravisuals.client.killeffects;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A cube model with bone animations, read straight from a Blockbench .bbmodel file. */
public final class BbModel {

    /** Four corners as x, y, z, u, v (seen from outside: top left, bottom left, bottom right, top right), then the normal. */
    public static final int QUAD = 24;

    private static final String[] SIDES = {"north", "south", "east", "west", "up", "down"};
    // per side, per corner: which end of the cube on x, y, z (0 = from, 1 = to)
    private static final int[][][] CORNERS = {
            {{1, 1, 0}, {1, 0, 0}, {0, 0, 0}, {0, 1, 0}},
            {{0, 1, 1}, {0, 0, 1}, {1, 0, 1}, {1, 1, 1}},
            {{1, 1, 1}, {1, 0, 1}, {1, 0, 0}, {1, 1, 0}},
            {{0, 1, 0}, {0, 0, 0}, {0, 0, 1}, {0, 1, 1}},
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}}};

    private record Face(int side, int texture, int turn, float u1, float v1, float u2, float v2) {}
    private record Cube(float[] from, float[] to, float[] origin, float[] rotation, List<Face> faces) {}
    private record Bone(String id, float[] origin, float[] rotation, List<Bone> bones, List<Cube> cubes) {}
    private record Key(float time, float x, float y, float z) {}
    private record Animation(float length, Map<String, List<Key>> rotations, Map<String, List<Key>> positions) {}

    private final Bone root;
    private final Map<String, Animation> animations = new HashMap<>();
    private final List<Identifier> textures;

    private BbModel(Bone root, List<Identifier> textures) {
        this.root = root;
        this.textures = textures;
    }

    /** One entry per texture of the file; a quad names its texture in its last value. */
    public List<Identifier> textures() {
        return textures;
    }

    public static BbModel parse(String text, String name) throws IOException {
        JsonObject json = JsonParser.parseString(text).getAsJsonObject();
        JsonObject resolution = json.getAsJsonObject("resolution");
        float width = resolution == null ? 16 : resolution.get("width").getAsFloat();
        float height = resolution == null ? 16 : resolution.get("height").getAsFloat();

        // every texture has its own UV size and must be embedded in the file
        JsonArray images = json.getAsJsonArray("textures");
        if (images == null || images.isEmpty()) throw new IOException("the model has no texture");
        List<float[]> sizes = new ArrayList<>();
        List<byte[]> pictures = new ArrayList<>();
        for (JsonElement element : images) {
            JsonObject o = element.getAsJsonObject();
            String source = o.has("source") ? o.get("source").getAsString() : "";
            if (!source.startsWith("data:image/png;base64,")) throw new IOException("a texture is not saved inside the model");
            pictures.add(Base64.getDecoder().decode(source.substring(source.indexOf(',') + 1)));
            sizes.add(new float[]{o.has("uv_width") ? o.get("uv_width").getAsFloat() : width,
                    o.has("uv_height") ? o.get("uv_height").getAsFloat() : height});
        }

        Map<String, Cube> cubes = new HashMap<>();
        for (JsonElement element : json.getAsJsonArray("elements")) {
            JsonObject o = element.getAsJsonObject();
            if (!o.has("from") || !o.has("faces")) continue; // only cubes are supported
            List<Face> faces = new ArrayList<>();
            JsonObject sides = o.getAsJsonObject("faces");
            for (int i = 0; i < SIDES.length; i++) {
                JsonObject face = sides.getAsJsonObject(SIDES[i]);
                if (face == null || !face.has("texture") || face.get("texture").isJsonNull()) continue;
                int index = face.get("texture").getAsInt();
                if (index < 0 || index >= sizes.size()) continue;
                JsonArray uv = face.getAsJsonArray("uv");
                float w = sizes.get(index)[0], h = sizes.get(index)[1];
                int turn = face.has("rotation") ? Math.floorMod(face.get("rotation").getAsInt() / 90, 4) : 0;
                faces.add(new Face(i, index, turn, uv.get(0).getAsFloat() / w, uv.get(1).getAsFloat() / h,
                        uv.get(2).getAsFloat() / w, uv.get(3).getAsFloat() / h));
            }
            float[] from = vector(o, "from"), to = vector(o, "to");
            float inflate = o.has("inflate") ? o.get("inflate").getAsFloat() : 0f;
            for (int i = 0; i < 3; i++) {
                from[i] -= inflate;
                to[i] += inflate;
            }
            cubes.put(o.get("uuid").getAsString(), new Cube(from, to, vector(o, "origin"), vector(o, "rotation"), faces));
        }
        if (cubes.isEmpty()) throw new IOException("the model has no cubes (meshes are not supported)");

        // newer Blockbench keeps the group data beside the outliner
        Map<String, JsonObject> groups = new HashMap<>();
        if (json.has("groups")) {
            for (JsonElement element : json.getAsJsonArray("groups")) {
                if (element.isJsonObject()) groups.put(element.getAsJsonObject().get("uuid").getAsString(), element.getAsJsonObject());
            }
        }
        Bone root = new Bone("", new float[3], new float[3], new ArrayList<>(), new ArrayList<>());
        for (JsonElement child : json.getAsJsonArray("outliner")) attach(root, child, cubes, groups);

        List<Identifier> ids = new ArrayList<>();
        for (int i = 0; i < pictures.size(); i++) {
            NativeImage image = NativeImage.read(pictures.get(i));
            Identifier id = Identifier.fromNamespaceAndPath("astravisuals", "killeffects/" + name + "_" + i);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
            ids.add(id);
        }

        BbModel model = new BbModel(root, ids);
        if (json.has("animations")) {
            for (JsonElement element : json.getAsJsonArray("animations")) model.readAnimation(element.getAsJsonObject());
        }
        return model;
    }

    private static void attach(Bone parent, JsonElement node, Map<String, Cube> cubes, Map<String, JsonObject> groups) {
        if (node.isJsonPrimitive()) {
            Cube cube = cubes.get(node.getAsString());
            if (cube != null) parent.cubes.add(cube);
            return;
        }
        JsonObject o = node.getAsJsonObject();
        String uuid = o.get("uuid").getAsString();
        JsonObject data = groups.getOrDefault(uuid, o);
        Bone bone = new Bone(uuid, vector(data, "origin"), vector(data, "rotation"), new ArrayList<>(), new ArrayList<>());
        parent.bones.add(bone);
        if (o.has("children")) {
            for (JsonElement child : o.getAsJsonArray("children")) attach(bone, child, cubes, groups);
        }
    }

    private static float[] vector(JsonObject o, String key) {
        float[] out = new float[3];
        JsonArray array = o.getAsJsonArray(key);
        if (array != null) {
            for (int i = 0; i < 3; i++) out[i] = array.get(i).getAsFloat();
        }
        return out;
    }

    private void readAnimation(JsonObject json) {
        Animation animation = new Animation(json.get("length").getAsFloat(), new HashMap<>(), new HashMap<>());
        JsonObject animators = json.getAsJsonObject("animators");
        if (animators != null) {
            for (var entry : animators.entrySet()) {
                for (JsonElement element : entry.getValue().getAsJsonObject().getAsJsonArray("keyframes")) {
                    JsonObject key = element.getAsJsonObject();
                    String channel = key.get("channel").getAsString();
                    boolean rotation = channel.equals("rotation");
                    if (!rotation && !channel.equals("position")) continue;
                    JsonObject point = key.getAsJsonArray("data_points").get(0).getAsJsonObject();
                    float x = number(point, "x"), y = number(point, "y"), z = number(point, "z");
                    // Blockbench stores X (and Y for rotations) mirrored
                    (rotation ? animation.rotations : animation.positions)
                            .computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
                            .add(new Key(key.get("time").getAsFloat(), -x, rotation ? -y : y, z));
                }
            }
        }
        animation.rotations.values().forEach(list -> list.sort(Comparator.comparingDouble(Key::time)));
        animation.positions.values().forEach(list -> list.sort(Comparator.comparingDouble(Key::time)));
        animations.put(json.get("name").getAsString(), animation);
    }

    /** Keyframe values may be written as text; anything that is not a plain number counts as zero. */
    private static float number(JsonObject point, String key) {
        try {
            return point.has(key) ? Float.parseFloat(point.get(key).getAsString().trim()) : 0f;
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    private static float[] sample(List<Key> keys, float time) {
        if (keys == null || keys.isEmpty()) return new float[3];
        Key before = keys.get(0), after = keys.get(keys.size() - 1);
        for (Key key : keys) {
            if (key.time <= time) before = key;
            if (key.time >= time) {
                after = key;
                break;
            }
        }
        float f = after.time <= before.time ? 0f : Math.max(0f, Math.min(1f, (time - before.time) / (after.time - before.time)));
        return new float[]{before.x + (after.x - before.x) * f, before.y + (after.y - before.y) * f, before.z + (after.z - before.z) * f};
    }

    /** "run" or "swing", or whatever a downloaded model calls them. */
    public String animation(String name) {
        if (animations.containsKey(name)) return name;
        String[] also = name.equals("run") ? new String[]{"run", "walk"} : new String[]{"swing", "attack", "hit", "bonk"};
        for (String word : also) {
            for (String key : animations.keySet()) {
                if (key.toLowerCase(java.util.Locale.ROOT).contains(word)) return key;
            }
        }
        return null;
    }

    /** The posed model in blocks, feet at the origin, front towards -Z. Time is in seconds and loops. */
    public List<float[]> pose(String name, float time) {
        Animation animation = name == null ? null : animations.get(name);
        float t = animation == null || animation.length <= 0 ? 0f : time % animation.length;
        List<float[]> out = new ArrayList<>();
        walk(root, new Matrix4f().scaling(1f / 16f), animation, t, out);
        return out;
    }

    private void walk(Bone bone, Matrix4f parent, Animation animation, float time, List<float[]> out) {
        float[] turn = animation == null ? new float[3] : sample(animation.rotations.get(bone.id), time);
        float[] move = animation == null ? new float[3] : sample(animation.positions.get(bone.id), time);
        Matrix4f matrix = new Matrix4f(parent).translate(move[0], move[1], move[2]);
        rotate(matrix, bone.origin, bone.rotation[0] + turn[0], bone.rotation[1] + turn[1], bone.rotation[2] + turn[2]);
        for (Cube cube : bone.cubes) {
            Matrix4f own = new Matrix4f(matrix);
            rotate(own, cube.origin, cube.rotation[0], cube.rotation[1], cube.rotation[2]);
            for (Face face : cube.faces) out.add(quad(cube, face, own));
        }
        for (Bone child : bone.bones) walk(child, matrix, animation, time, out);
    }

    private static void rotate(Matrix4f matrix, float[] origin, float x, float y, float z) {
        matrix.translate(origin[0], origin[1], origin[2])
                .rotateZYX((float) Math.toRadians(z), (float) Math.toRadians(y), (float) Math.toRadians(x))
                .translate(-origin[0], -origin[1], -origin[2]);
    }

    private static float[] quad(Cube cube, Face face, Matrix4f matrix) {
        float[] q = new float[QUAD];
        Vector3f[] p = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            int[] c = CORNERS[face.side][i];
            p[i] = matrix.transformPosition(new Vector3f(c[0] == 0 ? cube.from[0] : cube.to[0],
                    c[1] == 0 ? cube.from[1] : cube.to[1], c[2] == 0 ? cube.from[2] : cube.to[2]));
            q[i * 5] = p[i].x;
            q[i * 5 + 1] = p[i].y;
            q[i * 5 + 2] = p[i].z;
            int corner = (i + face.turn) % 4; // a turned face takes its picture corners one step on
            q[i * 5 + 3] = corner < 2 ? face.u1 : face.u2;
            q[i * 5 + 4] = corner == 0 || corner == 3 ? face.v1 : face.v2;
        }
        Vector3f normal = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
        if (normal.lengthSquared() > 1e-12f) normal.normalize();
        q[20] = normal.x;
        q[21] = normal.y;
        q[22] = normal.z;
        q[23] = face.texture;
        return q;
    }
}
