package net.aquiferic.diversitycore.datapack;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;

final class DefinitionReloadListener<T> extends SimplePreparableReloadListener<Map<Identifier, T>> {
    @FunctionalInterface
    interface Assembler {
        JsonElement assemble(ResourceManager manager, Identifier id, JsonElement json) throws IOException;
    }

    private final FileToIdConverter files;
    private final Codec<T> codec;
    private final @Nullable Map<Identifier, T> previous;
    private final Assembler assembler;
    private final BiConsumer<ResourceManager, Map<Identifier, T>> extend;
    private Map<Identifier, T> definitions = Map.of();

    DefinitionReloadListener(String directory, Codec<T> codec, @Nullable Map<Identifier, T> previous) {
        this(directory, codec, previous, (manager, id, json) -> json, (manager, definitions) -> {});
    }

    DefinitionReloadListener(String directory, Codec<T> codec, @Nullable Map<Identifier, T> previous, Assembler assembler,
                             BiConsumer<ResourceManager, Map<Identifier, T>> extend) {
        this.files = FileToIdConverter.json(directory);
        this.codec = codec;
        this.previous = previous;
        this.assembler = assembler;
        this.extend = extend;
    }

    @Override
    protected Map<Identifier, T> prepare(ResourceManager manager, ProfilerFiller profiler) {
        var result = new LinkedHashMap<Identifier, T>();
        boolean invalid = false;
        for (var entry : files.listMatchingResources(manager).entrySet()) {
            var source = entry.getValue();
            try {
                var id = files.fileToId(entry.getKey());
                var decoded = codec.parse(JsonOps.INSTANCE, assembler.assemble(manager, id, DefinitionJson.read(source)));
                var value = decoded.result();
                if (value.isEmpty()) {
                    invalid = true;
                    DiversityCore.LOGGER.error("Invalid definition {} in pack {}: {}", entry.getKey(),
                        source.sourcePackId(), decoded.error().orElseThrow().message());
                } else {
                    result.put(id, value.orElseThrow());
                }
            } catch (IOException | RuntimeException error) {
                invalid = true;
                DiversityCore.LOGGER.error("Could not read definition {} in pack {}", entry.getKey(),
                    source.sourcePackId(), error);
            }
        }
        if (invalid && previous != null) return previous;
        extend.accept(manager, result);
        return java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(result));
    }

    @Override
    protected void apply(Map<Identifier, T> prepared, ResourceManager manager, ProfilerFiller profiler) {
        definitions = prepared;
    }

    Map<Identifier, T> definitions() {
        return definitions;
    }
}
