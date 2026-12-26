package net.aquiferic.diversitycore.datapack.content;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.aquiferic.diversitycore.datapack.GeneratedJsonPack;
import net.minecraft.server.packs.PackType;

final class ContentDefaults extends GeneratedJsonPack {
    ContentDefaults(PackType side, Iterable<ContentSpec> specs) {
        super(side, "diversitycore/generated", "DiversityCore defaults");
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
}
