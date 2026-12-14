package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** 只读取几何和数值关键帧。忽略工程内的纹理路径、脚本与编辑器设置。 */
final class BlockbenchImport {
    private final Map<String, JsonObject> cubes = new HashMap<>();
    private final Map<String, JsonObject> groups = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    private final JsonArray bones = new JsonArray();

    static void load(JsonObject source, JsonObject visual) {
        var reader = new BlockbenchImport();
        var mesh = new JsonObject();
        var resolution = source.getAsJsonObject("resolution");
        mesh.addProperty("schema", 1);
        mesh.add("texture_width", resolution.get("width"));
        mesh.add("texture_height", resolution.get("height"));
        index(source, "elements", reader.cubes);
        index(source, "groups", reader.groups);
        reader.visit(source.getAsJsonArray("outliner"), null, new double[]{0, 24, 0}, 0);
        if (!reader.cubes.isEmpty()) throw new IllegalArgumentException("Unreferenced elements");
        mesh.add("bones", reader.bones);
        visual.add("model", mesh);
        if (source.has("animations") && !source.getAsJsonArray("animations").isEmpty()) {
            var controller = visual.has("animations") ? visual.getAsJsonObject("animations") : new JsonObject();
            controller.addProperty("schema", 1);
            var states = new JsonObject();
            for (var item : source.getAsJsonArray("animations")) {
                var animation = item.getAsJsonObject();
                String name = animation.get("name").getAsString();
                name = name.substring(name.lastIndexOf('.') + 1);
                if (states.has(name)) throw new IllegalArgumentException("Duplicate clip " + name);
                states.add(name, reader.clip(animation));
            }
            controller.add("states", states);
            visual.add("animations", controller);
        }
    }

    private static void index(JsonObject source, String field, Map<String, JsonObject> target) {
        if (!source.has(field)) return;
        for (var item : source.getAsJsonArray(field)) {
            var entry = item.getAsJsonObject();
            String id = entry.get("uuid").getAsString();
            if (target.put(id, entry) != null) throw new IllegalArgumentException("Duplicate UUID " + id);
        }
    }

    private static double[] vector(JsonObject object, String key) {
        var array = object.getAsJsonArray(key);
        return new double[]{array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble()};
    }

    private static JsonArray xyz(double x, double y, double z) {
        var array = new JsonArray();
        array.add(x);
        array.add(y);
        array.add(z);
        return array;
    }

    private void visit(JsonArray children, String parent, double[] pivot, int depth) {
        if (depth > 32) throw new IllegalArgumentException("Outliner too deep");
        var parts = new JsonArray();
        for (var child : children) {
            if (child.isJsonPrimitive()) {
                var cube = cubes.remove(child.getAsString());
                if (cube == null || !cube.has("uv_offset") || cube.has("box_uv") && !cube.get("box_uv").getAsBoolean()) {
                    throw new IllegalArgumentException("Expected a box UV cube");
                }
                if (cube.has("rotation")) {
                    for (double angle : vector(cube, "rotation")) {
                        if (angle != 0) throw new IllegalArgumentException("Move cube rotation to a group");
                    }
                }
                var from = vector(cube, "from");
                var to = vector(cube, "to");
                var uv = cube.getAsJsonArray("uv_offset");
                var part = new JsonObject();
                part.add("origin", xyz(from[0] - pivot[0], pivot[1] - to[1], from[2] - pivot[2]));
                part.add("size", xyz(to[0] - from[0], to[1] - from[1], to[2] - from[2]));
                part.add("u", uv.get(0));
                part.add("v", uv.get(1));
                parts.add(part);
                continue;
            }
            var node = child.getAsJsonObject();
            String uuid = node.get("uuid").getAsString();
            var group = groups.getOrDefault(uuid, node);
            String name = group.get("name").getAsString();
            if (names.containsValue(name) || names.put(uuid, name) != null || names.size() > 128) {
                throw new IllegalArgumentException("Invalid group " + name);
            }
            var origin = vector(group, "origin");
            var bone = new JsonObject();
            bone.addProperty("name", name);
            if (parent != null) bone.addProperty("parent", parent);
            bone.add("pivot", xyz(origin[0] - pivot[0], pivot[1] - origin[1], origin[2] - pivot[2]));
            if (group.has("rotation")) {
                var r = vector(group, "rotation");
                bone.add("rotation", xyz(-r[0], -r[1], r[2]));
            }
            bones.add(bone);
            visit(node.getAsJsonArray("children"), name, origin, depth + 1);
        }
        if (!parts.isEmpty()) {
            if (parent == null) {
                var root = new JsonObject();
                root.addProperty("name", "__root");
                root.add("cubes", parts);
                bones.add(root);
            } else {
                for (var bone : bones) {
                    if (bone.getAsJsonObject().get("name").getAsString().equals(parent)) {
                        bone.getAsJsonObject().add("cubes", parts);
                        break;
                    }
                }
            }
        }
    }

    private JsonObject clip(JsonObject animation) {
        var clip = new JsonObject();
        clip.add("duration", animation.get("length"));
        clip.addProperty("loop", animation.has("loop") && animation.get("loop").getAsString().equals("loop"));
        var tracks = new JsonObject();
        for (var entry : animation.getAsJsonObject("animators").entrySet()) {
            var animator = entry.getValue().getAsJsonObject();
            String bone = names.get(entry.getKey());
            if (bone == null) throw new IllegalArgumentException("Unknown animator " + entry.getKey());
            var channels = new TreeMap<String, TreeMap<Double, double[]>>();
            var times = new TreeSet<Double>();
            for (var key : animator.getAsJsonArray("keyframes")) {
                var frame = key.getAsJsonObject();
                String channel = frame.get("channel").getAsString();
                if (frame.has("interpolation") && !frame.get("interpolation").getAsString().equals("linear")) {
                    throw new IllegalArgumentException("Expected linear interpolation");
                }
                var point = frame.getAsJsonArray("data_points").get(0).getAsJsonObject();
                double x = point.get("x").getAsDouble();
                double y = point.get("y").getAsDouble();
                double z = point.get("z").getAsDouble();
                double[] values = switch (channel) {
                    case "rotation" -> new double[]{-x, -y, z};
                    case "position" -> new double[]{x, -y, z};
                    case "scale" -> new double[]{x, y, z};
                    default -> throw new IllegalArgumentException("Unknown channel " + channel);
                };
                double time = frame.get("time").getAsDouble();
                times.add(time);
                channels.computeIfAbsent(channel, ignored -> new TreeMap<>()).put(time, values);
            }
            var frames = new JsonArray();
            for (double time : times) {
                var frame = new JsonObject();
                frame.addProperty("time", time);
                channels.forEach((channel, keys) ->
                    frame.add(channel.equals("position") ? "translation" : channel, sample(keys, time)));
                frames.add(frame);
            }
            if (!frames.isEmpty()) tracks.add(bone, frames);
        }
        clip.add("tracks", tracks);
        return clip;
    }

    private static JsonArray sample(TreeMap<Double, double[]> keys, double time) {
        var left = keys.floorEntry(time);
        var right = keys.ceilingEntry(time);
        if (left == null) left = right;
        if (right == null) right = left;
        double span = right.getKey() - left.getKey();
        double t = span == 0 ? 0 : (time - left.getKey()) / span;
        var point = new JsonArray();
        for (int i = 0; i < 3; i++) point.add(left.getValue()[i] * (1 - t) + right.getValue()[i] * t);
        return point;
    }
}
