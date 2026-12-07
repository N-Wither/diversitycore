package net.aquiferic.diversitycore.verification;

import java.util.Map;
import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.aquiferic.diversitycore.api.registry.FruitTreeEntry;
import net.aquiferic.diversitycore.content.block.FruitLeavesBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetItemCountFunction;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class FruitTreeVerification {
    private FruitTreeVerification() {}

    static void register(ContentRegistry content, Map<String, Consumer<GameTestHelper>> tests) {
        var tree = content.crops().createFruitTree("orchard_apple")
                .trunk(Blocks.OAK_LOG).leaves(Blocks.OAK_LEAVES)
                .texture("minecraft:block/oak_sapling")
                .fruit(() -> Items.APPLE)
                .register();
        tests.put("fruit_tree_sapling", test -> sapling(test, tree));
        tests.put("fruit_tree_leaf_cycle", test -> leafCycle(test, tree));
        var customHarvest = content.crops().createFruitTree("orchard_custom_harvest")
                .trunk(() -> Blocks.OAK_LOG).leaves(Blocks.OAK_LEAVES)
                .fruit(() -> Items.MELON_SLICE)
                .harvestLoot(context -> LootTable.lootTable()
                        .withPool(LootPool.lootPool().setRolls(ContextIntProviders.exactly(1))
                                .add(LootItem.lootTableItem(context.fruit())
                                        .apply(SetItemCountFunction.setCount(ContextIntProviders.between(2, 4))))))
                .register();
        tests.put("fruit_tree_custom_harvest", test -> customHarvest(test, customHarvest));
    }

    private static void customHarvest(GameTestHelper test, FruitTreeEntry tree) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos.below(), Blocks.OAK_LOG.defaultBlockState());
        var ripe = tree.fruitLeaves().get().defaultBlockState().setValue(FruitLeavesBlock.AGE, FruitLeavesBlock.RIPE_AGE)
                .setValue(FruitLeavesBlock.DISTANCE, 1);
        var player = test.makeMockServerPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        for (int attempt = 0; attempt < 12; attempt++) {
            level.setBlockAndUpdate(pos, ripe);
            test.assertTrue(ripe.useWithoutItem(level, player, hit).consumesAction(), "Custom harvest handles ripe leaves");
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
            int count = drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(Items.MELON_SLICE))
                    .mapToInt(ItemStack::getCount).sum();
            test.assertTrue(count >= 2 && count <= 4, "Configured fruit count is between two and four");
            test.assertTrue(drops.stream().allMatch(drop -> drop.getItem().is(Items.MELON_SLICE)), "Only configured fruit drops");
            drops.forEach(ItemEntity::discard);
            test.assertValueEqual(level.getBlockState(pos), ripe.setValue(FruitLeavesBlock.AGE, 0), "Custom harvest only resets age");
        }
        test.assertTrue(Block.getDrops(ripe, level, pos, null).stream().noneMatch(stack -> stack.is(Items.MELON_SLICE)),
                "Breaking a fruit leaf does not run its harvest table");
        test.succeed();
    }

    private static void sapling(GameTestHelper test, FruitTreeEntry tree) {
        var level = test.getLevel();
        test.assertTrue(level.registryAccess().lookupOrThrow(Registries.FEATURE).get(tree.feature()).isPresent(),
                "The sapling's tree feature loaded from generated data");
        var pos = test.absolutePos(new BlockPos(8, 2, 8));
        level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
        var player = test.makeMockServerPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tree.saplingItem().get()));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false);
        tree.saplingItem().get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var sapling = tree.sapling().get();
        test.assertTrue(level.getBlockState(pos).is(sapling), "The fruit sapling item plants its block");
        var random = RandomSource.create(42);
        for (int i = 0; i < 2; i++) {
            sapling.performBonemeal(level, random, pos, level.getBlockState(pos), BonemealSource.INTERACTION);
        }
        test.assertTrue(level.getBlockState(pos).is(Blocks.OAK_LOG), "The configured trunk replaced the sapling");
        var canopy = BlockPos.betweenClosed(pos.offset(-3, 1, -3), pos.offset(3, 10, 3));
        int fruitLeaves = 0;
        int plainLeaves = 0;
        int interiorLeaves = 0;
        for (var leafPos : canopy) {
            var state = level.getBlockState(leafPos);
            if (!state.is(BlockTags.LEAVES)) continue;
            boolean exposed = java.util.Arrays.stream(Direction.values())
                    .anyMatch(direction -> level.getBlockState(leafPos.relative(direction)).isAir());
            if (state.is(tree.fruitLeaves().get())) {
                fruitLeaves++;
                test.assertTrue(exposed, "Each fruit leaf has an exposed face");
                test.assertTrue(state.is(BlockTags.LEAVES) && state.getValue(FruitLeavesBlock.AGE) == FruitLeavesBlock.RIPE_AGE,
                        "Generated fruit leaves are recognizable by the tree generator and start ripe");
                test.assertTrue(state.getValue(FruitLeavesBlock.DISTANCE) < FruitLeavesBlock.DECAY_DISTANCE,
                        "The tree generator initializes the distance to the trunk");
            } else if (state.is(Blocks.OAK_LEAVES)) {
                plainLeaves++;
                if (!exposed) interiorLeaves++;
            }
        }
        test.assertTrue(fruitLeaves > 0 && plainLeaves > 0, "The canopy contains ordinary and fruiting leaves");
        test.assertTrue(interiorLeaves > 0, "The fixture has enclosed leaves and they stay ordinary");
        test.succeed();
    }

    private static void leafCycle(GameTestHelper test, FruitTreeEntry tree) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 2, 3));
        var block = tree.fruitLeaves().get();
        level.setBlockAndUpdate(pos.below(), Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(FruitLeavesBlock.DISTANCE, 1)
                .setValue(FruitLeavesBlock.WATERLOGGED, true));
        var player = test.makeMockServerPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        for (int age = 0; age < FruitLeavesBlock.RIPE_AGE; age++) {
            var state = level.getBlockState(pos);
            test.assertValueEqual(state.getValue(FruitLeavesBlock.AGE), age, "Bonemeal advances one stage");
            test.assertTrue(!state.useWithoutItem(level, player, hit).consumesAction(), "Unripe leaves cannot be harvested");
            block.performBonemeal(level, level.getRandom(), pos, state, BonemealSource.INTERACTION);
        }
        var ripe = level.getBlockState(pos);
        test.assertTrue(ripe.useWithoutItem(level, player, hit).consumesAction(), "Ripe leaves can be harvested");
        test.assertValueEqual(level.getBlockState(pos), ripe.setValue(FruitLeavesBlock.AGE, 0), "Harvest only resets age");
        int fruit = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(Items.APPLE)).mapToInt(ItemStack::getCount).sum();
        test.assertValueEqual(fruit, 1, "One harvest yields exactly one vanilla apple");
        level.removeBlock(pos.below(), false);
        test.runAfterDelay(2, () -> {
            var unsupported = level.getBlockState(pos);
            test.assertValueEqual(unsupported.getValue(FruitLeavesBlock.DISTANCE), FruitLeavesBlock.DECAY_DISTANCE,
                    "Removing the trunk updates the distance");
            unsupported.randomTick(level, pos, level.getRandom());
            test.assertTrue(!level.getBlockState(pos).is(block), "Unsupported leaves decay");
            test.succeed();
        });
    }
}
