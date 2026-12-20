package net.aquiferic.diversitycore.datapack.content;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

/** 低优先级的内存资源包，作者提供的同路径文件可以覆盖默认值。 */
final class ContentDefaults extends AbstractPackMetadataResources implements PackResources, Pack.ResourcesSupplier {
    private static final Gson GSON = new Gson();
    private final PackType side;
    private final Map<Identifier, byte[]> files = new HashMap<>();

    ContentDefaults(PackType side, Iterable<ContentSpec> specs) {
        super(new PackLocationInfo("diversitycore/generated", Component.literal("DiversityCore defaults"),
            PackSource.DEFAULT, Optional.empty()));
        this.side = side;
        for (var spec : specs) {
            var id = spec.id();
            String model = spec.model().toString();
            if (side == PackType.CLIENT_RESOURCES) {
                put(id.withPrefix("items/"), Map.of("model", Map.of("type", "minecraft:model", "model", spec.itemModel().toString())));
                spec.texture().ifPresent(texture -> {
                    boolean block = spec.block().isPresent();
                    var out = spec.model().withPrefix("models/");
                    if (block && !spec.block().orElseThrow().boxes().isEmpty()) {
                        Map<String, Object> faces = new HashMap<>();
                        for (var face : List.of("up", "down", "east", "west", "north", "south")) {
                            faces.put(face, Map.of("texture", "#all"));
                        }
                        var parts = spec.block().orElseThrow().boxes().stream().map(box ->
                            Map.of("from", box.subList(0, 3), "to", box.subList(3, 6), "faces", faces)).toList();
                        put(out, Map.of("textures", Map.of("all", texture.toString(), "particle", "#all"), "elements", parts));
                    } else {
                        String parent = spec.handheld() ? "minecraft:item/handheld" : "minecraft:item/generated";
                        put(out, Map.of("parent", block ? "minecraft:block/cube_all" : parent,
                            "textures", Map.of(block ? "all" : "layer0", texture.toString())));
                    }
                });
                spec.block().ifPresent(block -> {
                    Map<String, Object> variants = new HashMap<>();
                    if (block.facing()) {
                        int rotation = 0;
                        for (String direction : List.of("north", "east", "south", "west")) {
                            variants.put("facing=" + direction, Map.of("model", model, "y", rotation));
                            rotation += 90;
                        }
                    } else variants.put("", Map.of("model", model));
                    put(id.withPrefix("blockstates/"), Map.of("variants", variants));
                });
            } else if (spec.block().isPresent()) {
                var entry = Map.of("type", "minecraft:item", "name", id.toString());
                var pool = Map.of("rolls", 1, "entries", List.of(entry),
                    "condition", Map.of("type", "minecraft:survives_explosion"));
                put(id.withPrefix("loot_table/blocks/"), Map.of("type", "minecraft:block",
                    "pools", spec.block().get().drops() ? List.of(pool) : List.of()));
            }
        }
    }

    private void put(Identifier id, Object json) {
        files.put(id.withPath(id.getPath() + ".json"), GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
    }

    Pack pack() {
        return Pack.readMetaAndCreate(location(), this, side, new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
    }

    @Override public PackMetadataResources openMetadata(PackLocationInfo info) { return this; }
    @Override public Stream<PackResources> openResources(PackLocationInfo info, Pack.Metadata metadata) { return Stream.of(this); }
    @Override public void close() {}

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        if (path.length != 1 || !path[0].equals("pack.mcmeta")) return null;
        return () -> new ByteArrayInputStream("""
            {"pack":{"description":"DiversityCore defaults","min_format":[97,1],"max_format":[121,0]}}
            """.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        byte[] data = files.get(id);
        return type == side && data != null ? () -> new ByteArrayInputStream(data) : null;
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == side ? files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet()) : Set.of();
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != side) return;
        files.forEach((id, bytes) -> {
            if (namespace.equals(id.getNamespace()) && (path.isEmpty() || id.getPath().startsWith(path + "/"))) {
                output.accept(id, () -> new ByteArrayInputStream(bytes));
            }
        });
    }
}
