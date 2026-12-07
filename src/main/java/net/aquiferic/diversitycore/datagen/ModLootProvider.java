package net.aquiferic.diversitycore.datagen;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.api.loot.CropLootContext;
import net.aquiferic.diversitycore.api.loot.CropLootFactory;
import net.aquiferic.diversitycore.api.loot.CropLootTables;
import net.aquiferic.diversitycore.api.loot.FruitTreeHarvestLootContext;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.aquiferic.diversitycore.api.registry.CropDefinition;
import net.aquiferic.diversitycore.content.block.CropPlantBlock;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.ApplyExplosionDecay;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import net.minecraft.world.level.storage.loot.predicates.LootPredicates;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;

/** Generates basic loot tables with the current native codec. */
public final class ModLootProvider implements DataProvider {
    private final PackOutput.PathProvider paths;
    private final ContentRegistry content;
    private final CompletableFuture<HolderLookup.Provider> lookup;

    public ModLootProvider(PackOutput output, ContentRegistry content, CompletableFuture<HolderLookup.Provider> lookup) {
        paths = output.createPathProvider(PackOutput.Target.DATA_PACK, "loot_table");
        this.content = content;
        this.lookup = lookup;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        return lookup.thenCompose(registries -> {
            var writes = new ArrayList<CompletableFuture<?>>();
            for (var definition : content.blockDefinitions()) {
                var table = LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK);
                if (definition.item() != null) {
                    table.withPool(LootPool.lootPool()
                        .setRolls(ContextIntProviders.exactly(1))
                        .add(LootItem.lootTableItem(definition.item().get()))
                        .when(ExplosionCondition.survivesExplosion()));
                }
                var id = definition.holder().getId().withPath(path -> "blocks/" + path);
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC, table.build(), paths.json(id)));
            }
            for (var definition : content.cropDefinitions()) {
                saveCrop(writes, cache, registries, definition, definition.entry().block().get());
                definition.entry().upperBlock().ifPresent(top -> saveCrop(writes, cache, registries, definition, top.get()));
            }
            for (var definition : content.simpleCropDefinitions()) {
                saveCrop(writes, cache, registries, definition.entry().block().get(), false, false,
                        java.util.Optional.of(net.minecraft.world.level.block.CropBlock.AGE), 7,
                        definition.entry().seed(), definition.entry().produce(),
                        definition.loot().orElseGet(() -> CropLootTables.crop().build()));
            }
            for (var definition : content.berryBushDefinitions()) {
                var entry = definition.entry();
                var bush = entry.block().get();
                var breakKey = bush.getLootTable().orElseThrow().identifier();
                var harvestKey = bush.harvestLootTable().identifier();
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        berryLoot(registries, definition, false), paths.json(breakKey)));
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        berryLoot(registries, definition, true), paths.json(harvestKey)));
            }
            for (var definition : content.vineDefinitions()) {
                var entry = definition.entry();
                var vine = entry.block().get();
                var breaks = vineBreakLoot(registries, vine, entry.berry().get())
                        .withPool(LootPool.lootPool().when(registries.lookupOrThrow(Registries.PREDICATE)
                                .getOrThrow(LootPredicates.TOOL_CAN_SHEAR)).add(LootItem.lootTableItem(entry.item().get())));
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        breaks.build(), paths.json(vine.getLootTable().orElseThrow().identifier())));
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        vineHarvestLoot(entry.berry().get()), paths.json(vine.harvestLootTable().identifier())));
            }
            for (var definition : content.hangingVineDefinitions()) {
                var entry = definition.entry();
                var berry = entry.berry().get();
                var head = entry.head().get();
                for (var block : java.util.List.of(head, entry.body().get())) {
                    writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                            vineBreakLoot(registries, block, berry).build(), paths.json(block.getLootTable().orElseThrow().identifier())));
                }
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        vineHarvestLoot(berry), paths.json(head.harvestLootTable().identifier())));
            }
            for (var definition : content.fruitTreeDefinitions()) {
                var entry = definition.entry();
                var sapling = entry.sapling().get();
                var table = LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK)
                        .withPool(LootPool.lootPool().setRolls(ContextIntProviders.exactly(1))
                                .add(LootItem.lootTableItem(entry.saplingItem().get()))
                                .when(ExplosionCondition.survivesExplosion()));
                writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC,
                        table.build(), paths.json(sapling.getLootTable().orElseThrow().identifier())));
                definition.harvestLoot().ifPresent(factory -> {
                    var leaves = entry.fruitLeaves().get();
                    var harvest = factory.create(new FruitTreeHarvestLootContext(registries, leaves, entry.fruit().get()))
                            .setParamSet(LootContextParamSets.BLOCK_INTERACT).build();
                    writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC, harvest,
                            paths.json(leaves.harvestLootTable().orElseThrow().identifier())));
                });
            }
            return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
        });
    }

    private static LootTable.Builder vineBreakLoot(HolderLookup.Provider registries, Block block, Item berry) {
        return LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK)
                .withPool(LootPool.lootPool()
                        .when(MatchBlock.blockMatches(registries.lookupOrThrow(Registries.BLOCK), block,
                                StatePropertiesPredicate.Builder.properties().hasProperty(CaveVines.BERRIES, true)))
                        .add(LootItem.lootTableItem(berry)));
    }

    private static LootTable vineHarvestLoot(Item berry) {
        return LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK_INTERACT)
                .withPool(LootPool.lootPool().add(LootItem.lootTableItem(berry))).build();
    }

    private static LootTable berryLoot(HolderLookup.Provider registries,
            ContentRegistry.BerryBushDefinition definition, boolean harvest) {
        var table = LootTable.lootTable().setParamSet(
                harvest ? LootContextParamSets.BLOCK_INTERACT : LootContextParamSets.BLOCK);
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        var entry = definition.entry();
        var bush = entry.block().get();
        var berry = entry.berry().get();
        var produce = definition.produce().<Item>map(Supplier::get).orElse(berry);
        for (int age = 2; age <= SweetBerryBushBlock.MAX_AGE; age++) {
            var fruiting = MatchBlock.blockMatches(blocks, bush,
                    StatePropertiesPredicate.Builder.properties().hasProperty(SweetBerryBushBlock.AGE, age));
            var pool = LootPool.lootPool()
                    .when(fruiting)
                    .add(LootItem.lootTableItem(produce))
                    .apply(SetItemCountFunction.setCount(ContextIntProviders.between(age - 1, age)));
            if (!harvest) {
                pool.apply(ApplyBonusCount.addUniformBonusCount(
                        registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE)));
            }
            table.withPool(pool);
            if (definition.produce().isPresent()) {
                table.withPool(LootPool.lootPool().when(fruiting).add(LootItem.lootTableItem(berry)));
            }
        }
        if (!harvest) {
            table.apply(ApplyExplosionDecay.explosionDecay());
        }
        return table.build();
    }

    private void saveCrop(ArrayList<CompletableFuture<?>> writes, CachedOutput cache,
            HolderLookup.Provider registries, CropDefinition definition, CropPlantBlock block) {
        boolean tall = definition.entry().upperBlock().isPresent();
        saveCrop(writes, cache, registries, block, tall, block.isUpper(), block.ageProperty(), block.getMaxAge(),
                definition.entry().seed(), definition.entry().produce(), definition.loot().orElseGet(() ->
                        CropLootTables.crop().produce(definition.produceCount()).bonusSeeds(definition.bonusSeedTrials()).build()));
    }

    private void saveCrop(ArrayList<CompletableFuture<?>> writes, CachedOutput cache, HolderLookup.Provider registries,
            net.minecraft.world.level.block.Block block, boolean tall, boolean upper,
            java.util.Optional<net.minecraft.world.level.block.state.properties.IntegerProperty> ageProperty, int maxAge,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item> seed,
            java.util.function.Supplier<? extends net.minecraft.world.item.Item> produce, CropLootFactory factory) {
        var context = new CropLootContext(registries, block, seed.get(), produce.get(), ageProperty, maxAge, tall, upper);
        var table = java.util.Objects.requireNonNull(factory.create(context),
                "Crop loot factory returned null for " + block).setParamSet(LootContextParamSets.BLOCK);
        // Use the runtime loot table key; model IDs use a different "block/" prefix.
        Identifier id = block.getLootTable().orElseThrow().identifier();
        writes.add(DataProvider.saveStable(cache, registries, LootTable.DIRECT_CODEC, table.build(), paths.json(id)));
    }

    @Override
    public String getName() {
        return "Block Loot - " + content.namespace();
    }
}
