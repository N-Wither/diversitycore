package net.aquiferic.diversitycore.client.renderer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.datapack.DefinitionJson;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public final class DatapackModels extends SimplePreparableReloadListener<Map<Identifier, DatapackMobRenderer.Geometry>> {
    private static final FileToIdConverter FILES = FileToIdConverter.json("diversitycore/entity_models");
    public static final DatapackModels INSTANCE = new DatapackModels();
    private Map<Identifier, DatapackMobRenderer.Geometry> models = Map.of();
    private long generation;

    record Vector(float x, float y, float z) {
        static final Vector ZERO = new Vector(0, 0, 0);
        static final Vector ONE = new Vector(1, 1, 1);
        static final Codec<Vector> CODEC = Codec.floatRange(-4096, 4096).listOf(3, 3)
            .xmap(values -> new Vector(values.get(0), values.get(1), values.get(2)),
                vector -> List.of(vector.x, vector.y, vector.z));
    }

    record Cube(Vector origin, Vector size, int u, int v) {
        static final Codec<Cube> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Vector.CODEC.fieldOf("origin").forGetter(Cube::origin),
            Vector.CODEC.fieldOf("size").forGetter(Cube::size),
            Codec.intRange(0, 4096).fieldOf("u").forGetter(Cube::u),
            Codec.intRange(0, 4096).fieldOf("v").forGetter(Cube::v)
        ).apply(builder, Cube::new));
    }

    record Bone(String name, Optional<String> parent, Vector pivot, Vector rotation, Vector scale, List<Cube> cubes) {
        static final Codec<Bone> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.STRING.fieldOf("name").forGetter(Bone::name),
            Codec.STRING.optionalFieldOf("parent").forGetter(Bone::parent),
            Vector.CODEC.optionalFieldOf("pivot", Vector.ZERO).forGetter(Bone::pivot),
            Vector.CODEC.optionalFieldOf("rotation", Vector.ZERO).forGetter(Bone::rotation),
            Vector.CODEC.optionalFieldOf("scale", Vector.ONE).forGetter(Bone::scale),
            Cube.CODEC.listOf(0, 64).optionalFieldOf("cubes", List.of()).forGetter(Bone::cubes)
        ).apply(builder, Bone::new));
    }

    record Mesh(int width, int height, List<Bone> bones) {
        static final Codec<Mesh> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(1, 1).fieldOf("schema").forGetter(mesh -> 1),
            Codec.intRange(1, 4096).fieldOf("texture_width").forGetter(Mesh::width),
            Codec.intRange(1, 4096).fieldOf("texture_height").forGetter(Mesh::height),
            Bone.CODEC.listOf(1, 128).fieldOf("bones").forGetter(Mesh::bones)
        ).apply(builder, (schema, width, height, bones) -> new Mesh(width, height, bones)));

        DatapackMobRenderer.Geometry bake() {
            var definition = new MeshDefinition();
            var pending = new java.util.LinkedHashMap<String, Bone>();
            var built = new HashMap<String, PartDefinition>();
            for (var bone : bones) {
                if (!bone.name.matches("[a-zA-Z0-9_.-]{1,64}") || pending.putIfAbsent(bone.name, bone) != null) {
                    throw new IllegalArgumentException("Invalid or duplicate bone name: " + bone.name);
                }
            }
            while (!pending.isEmpty()) {
                int count = pending.size();
                for (var iterator = pending.values().iterator(); iterator.hasNext();) {
                    var bone = iterator.next();
                    var parent = bone.parent.map(built::get).orElse(null);
                    if (bone.parent.isPresent() && parent == null) continue;
                    var cubes = CubeListBuilder.create();
                    for (var cube : bone.cubes) {
                        var size = cube.size;
                        if (size.x <= 0 || size.y <= 0 || size.z <= 0 ||
                            cube.u + 2 * (size.x + size.z) > width || cube.v + size.y + size.z > height) {
                            throw new IllegalArgumentException("Invalid cube size or UV in bone " + bone.name);
                        }
                        var origin = cube.origin;
                        cubes.texOffs(cube.u, cube.v).addBox(origin.x, origin.y, origin.z, size.x, size.y, size.z);
                    }
                    var pivot = bone.pivot;
                    var rotation = bone.rotation;
                    var scale = bone.scale;
                    if (scale.x <= 0 || scale.y <= 0 || scale.z <= 0) {
                        throw new IllegalArgumentException("Nonpositive scale in bone " + bone.name);
                    }
                    var pose = new PartPose(pivot.x, pivot.y, pivot.z, radians(rotation.x), radians(rotation.y),
                        radians(rotation.z), scale.x, scale.y, scale.z);
                    var owner = parent == null ? definition.getRoot() : parent;
                    built.put(bone.name, owner.addOrReplaceChild(bone.name, cubes, pose));
                    iterator.remove();
                }
                if (pending.size() == count) throw new IllegalArgumentException("Missing parent or cycle in " + pending.keySet());
            }
            var root = LayerDefinition.create(definition, width, height).bakeRoot();
            var parts = new HashMap<String, ModelPart>();
            for (var bone : bones) collect(root, parts, bone);
            return new DatapackMobRenderer.Geometry(root, Map.copyOf(parts));
        }
        private ModelPart collect(ModelPart root, Map<String, ModelPart> parts, Bone bone) {
            var existing = parts.get(bone.name);
            if (existing != null) return existing;
            var parent = bone.parent.map(name -> bones.stream().filter(other -> other.name.equals(name))
                .findFirst().orElseThrow()).map(value -> collect(root, parts, value)).orElse(root);
            var part = parent.getChild(bone.name);
            parts.put(bone.name, part);
            return part;
        }

    }

    static float radians(float degrees) {
        return degrees * ((float) Math.PI / 180);
    }

    @Override
    protected Map<Identifier, DatapackMobRenderer.Geometry> prepare(ResourceManager manager, ProfilerFiller profiler) {
        var loaded = new HashMap<Identifier, DatapackMobRenderer.Geometry>();
        FILES.listMatchingResources(manager).forEach((file, resource) -> {
            try {
                var definition = Mesh.CODEC.parse(JsonOps.INSTANCE, DefinitionJson.read(resource)).getOrThrow();
                loaded.put(FILES.fileToId(file), definition.bake());
            } catch (java.io.IOException | RuntimeException error) {
                DiversityCore.LOGGER.warn("Could not load entity model {} from {}: {}", file,
                    resource.sourcePackId(), error.getMessage());
            }
        });
        return Map.copyOf(loaded);
    }

    @Override
    protected void apply(Map<Identifier, DatapackMobRenderer.Geometry> loaded, ResourceManager manager, ProfilerFiller profiler) {
        models = loaded;
        generation++;
    }

    long generation() {
        return generation;
    }

    private static final Map<Identifier, DatapackMobRenderer.Geometry> SERVER = new HashMap<>();

    private static final Map<Identifier, Identifier> FALLBACKS = new HashMap<>();

    static Identifier fallbackTexture(Identifier model) {
        return FALLBACKS.get(model);
    }

    public static void clearServer() {
        FALLBACKS.clear();
        SERVER.clear();
        DatapackAnimations.SERVER.clear();
    }

    public static void accept(net.aquiferic.diversitycore.network.EntityVisualPayload payload) {
        if (payload.definition().isEmpty()) {
            clearServer();
            return;
        }
        try {
            var json = com.google.gson.JsonParser.parseString(payload.definition()).getAsJsonObject();
            var model = json.has("model") ? Mesh.CODEC.parse(JsonOps.INSTANCE, json.get("model")).getOrThrow().bake() : null;
            var animations = json.has("animations") ? DatapackAnimations.decode(json.get("animations")) : null;
            if (json.has("fallback_texture")) {
                var fallback = Identifier.tryParse(json.get("fallback_texture").getAsString());
                if (fallback != null) FALLBACKS.put(payload.id(), fallback);
            }
            if (model != null) SERVER.put(payload.id(), model);
            if (animations != null) DatapackAnimations.SERVER.put(payload.id(), animations);
        } catch (RuntimeException error) {
            DiversityCore.LOGGER.warn("Invalid entity visual {}, using resource pack fallback", payload.id(), error);
        }
    }

    public DatapackMobRenderer.Geometry find(Identifier id) {
        return id == null ? null : SERVER.getOrDefault(id, models.get(id));
    }
}
