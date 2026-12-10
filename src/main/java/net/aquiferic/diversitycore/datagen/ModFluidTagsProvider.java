package net.aquiferic.diversitycore.datagen;

import java.util.concurrent.CompletableFuture;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.FluidTagsProvider;

/** Generates additive fluid tags from the registered fluid declarations. */
public final class ModFluidTagsProvider extends FluidTagsProvider {
    private final ContentRegistry content;

    public ModFluidTagsProvider(PackOutput output, ContentRegistry content, CompletableFuture<HolderLookup.Provider> lookup) {
        super(output, lookup, content.namespace());
        this.content = content;
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void addTags(HolderLookup.Provider registries) {
        for (var definition : content.fluidDefinitions()) {
            var entry = definition.entry();
            definition.tags().forEach(key -> tag(key).add(entry.source().key(), entry.flowing().key()));
        }
    }
}
