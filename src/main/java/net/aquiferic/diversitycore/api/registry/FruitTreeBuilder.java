package net.aquiferic.diversitycore.api.registry;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.api.loot.FruitTreeHarvestLootFactory;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.featuresize.FeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;

/** Declares a sapling, fruit, and four-stage fruiting leaves. */
public final class FruitTreeBuilder extends ContentBuilder<FruitTreeBuilder> {
    final ItemBuilder<Item> fruit;
    Supplier<? extends Block> trunk;
    Supplier<? extends LeavesBlock> leaves;
    Identifier overlay;
    ResourceKey<Feature> shape = TreeFeatures.OAK;
    FruitTreeShape customShape;
    FruitPlacement placement = FruitPlacement.SURFACE_RANDOM;
    FruitTreeHarvestLootFactory harvestLoot;
    Supplier<? extends Item> existingFruit;
    private boolean fruitConfigured;

    FruitTreeBuilder(ContentRegistry registry, Identifier id) {
        super(registry, id.withSuffix("_sapling"), "block");
        fruit = new ItemBuilder<>(registry, id, Item::new, true);
        overlay = id.withPrefix("block/overlay/");
    }

    @Override
    protected FruitTreeBuilder self() {
        return this;
    }

    public FruitTreeBuilder trunk(Block block) {
        Objects.requireNonNull(block);
        return trunk(() -> block);
    }

    public FruitTreeBuilder trunk(Supplier<? extends Block> block) {
        ensureMutable();
        trunk = Objects.requireNonNull(block);
        return this;
    }

    public FruitTreeBuilder leaves(Block block) {
        ensureMutable();
        if (!(block instanceof LeavesBlock leafBlock)) {
            throw new IllegalArgumentException("Fruit tree leaves must be a LeavesBlock: " + block);
        }
        return leaves(() -> leafBlock);
    }

    public FruitTreeBuilder leaves(Supplier<? extends LeavesBlock> block) {
        ensureMutable();
        leaves = Objects.requireNonNull(block);
        return this;
    }

    /** Overrides the default block/overlay/<fruit path> texture, before the stage suffix. */
    public FruitTreeBuilder overlay(String texture) {
        ensureMutable();
        var id = Identifier.parse(texture);
        if (!id.getPath().startsWith("block/overlay/") || id.getPath().endsWith("/")) {
            throw new IllegalArgumentException("Expected a fruit tree texture under block/overlay: " + id);
        }
        overlay = id;
        return this;
    }

    public FruitTreeBuilder shapeFrom(ResourceKey<Feature> feature) {
        ensureMutable();
        shape = Objects.requireNonNull(feature);
        customShape = null;
        return this;
    }

    /** Specifies a shape directly, using the standard oak soil and vine rules. */
    public FruitTreeBuilder shape(TrunkPlacer trunk, FoliagePlacer foliage, FeatureSize space) {
        ensureMutable();
        customShape = new FruitTreeShape(trunk, foliage, space);
        shape = TreeFeatures.OAK;
        return this;
    }

    public FruitTreeBuilder fruitPlacement(FruitPlacement placement) {
        ensureMutable();
        this.placement = Objects.requireNonNull(placement);
        return this;
    }

    /** Overrides the drops from right-clicking ripe leaves. */
    public FruitTreeBuilder harvestLoot(FruitTreeHarvestLootFactory factory) {
        ensureMutable();
        harvestLoot = Objects.requireNonNull(factory);
        return this;
    }

    public FruitTreeBuilder fruit(Consumer<ItemBuilder<Item>> configure) {
        ensureMutable();
        if (existingFruit != null) throw new IllegalStateException("Fruit already referenced: " + fruit.id);
        Objects.requireNonNull(configure).accept(fruit);
        fruitConfigured = true;
        return this;
    }

    /** Uses an existing item for harvests without registering a fruit item for this tree. */
    public FruitTreeBuilder fruit(Supplier<? extends Item> item) {
        ensureMutable();
        if (fruitConfigured) throw new IllegalStateException("Fruit already configured: " + fruit.id);
        existingFruit = Objects.requireNonNull(item);
        return this;
    }

    public FruitTreeEntry register() {
        ensureMutable();
        var entry = registry.addFruitTree(this);
        fruit.markSubmitted();
        markSubmitted();
        return entry;
    }
}
