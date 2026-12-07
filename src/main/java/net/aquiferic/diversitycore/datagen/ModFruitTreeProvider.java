package net.aquiferic.diversitycore.datagen;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.aquiferic.diversitycore.api.registry.FruitTreeShape;
import net.aquiferic.diversitycore.content.block.FruitLeavesBlock;
import net.aquiferic.diversitycore.worldgen.FruitLeavesDecorator;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;

/** Generates tree features for the saplings registered in a content registry. */
public final class ModFruitTreeProvider implements DataProvider {
    private final DatapackBuiltinEntriesProvider delegate;

    public ModFruitTreeProvider(PackOutput output, ContentRegistry content, CompletableFuture<HolderLookup.Provider> lookup) {
        var entries = new RegistrySetBuilder().add(Registries.FEATURE, context -> bootstrap(context, content, lookup.join()));
        delegate = DatapackBuiltinEntriesProvider.forWorldLayer(output, "Fruit trees - " + content.namespace(),
                lookup, entries, Set.of(content.namespace()));
    }

    private static void bootstrap(BootstrapContext<Feature> context, ContentRegistry content, HolderLookup.Provider base) {
        // The output feature registry is still being bootstrapped; templates come from the input world lookup.
        var features = base.lookupOrThrow(Registries.FEATURE);
        for (var definition : content.fruitTreeDefinitions()) {
            if (!(features.getOrThrow(definition.shape()).value() instanceof TreeFeature shape)) {
                throw new IllegalArgumentException("Fruit tree shape is not a tree feature: " + definition.shape().identifier());
            }
            var entry = definition.entry();
            var ripeLeaves = entry.fruitLeaves().get().defaultBlockState().setValue(FruitLeavesBlock.AGE, FruitLeavesBlock.RIPE_AGE);
            var foliage = new SimpleStateProvider(definition.leaves().defaultBlockState());
            var belowTrunk = shape.belowTrunkProvider().unwrapKey()
                    .<Holder<BlockStateProvider>>map(
                            key -> context.lookup(Registries.BLOCK_STATE_PROVIDER).getOrThrow(key))
                    .orElse(shape.belowTrunkProvider());
            var geometry = definition.customShape()
                    .orElseGet(() -> new FruitTreeShape(shape.trunkPlacer(), shape.foliagePlacer(), shape.minimumSize()));
            context.register(entry.feature(), new TreeFeature(
                    Holder.direct(new SimpleStateProvider(definition.trunk().defaultBlockState())), geometry.trunk(),
                    Holder.direct(foliage), geometry.foliage(), shape.rootPlacer(), geometry.space(),
                    List.of(new FruitLeavesDecorator(ripeLeaves, definition.placement())), shape.ignoreVines(), belowTrunk));
        }
    }

    @Override public CompletableFuture<?> run(CachedOutput cache) { return delegate.run(cache); }
    @Override public String getName() { return delegate.getName(); }
}
