package net.aquiferic.diversitycore.content.block;

import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public final class FruitLeavesBlock extends LeavesBlock implements BonemealableBlock {
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    public static final int RIPE_AGE = 3;
    private final LeavesBlock baseLeaves;
    private final Supplier<? extends Item> fruit;
    @Nullable private final ResourceKey<LootTable> harvestLootTable;

    public FruitLeavesBlock(Properties properties, LeavesBlock baseLeaves, Supplier<? extends Item> fruit) {
        this(properties, baseLeaves, fruit, null);
    }

    public FruitLeavesBlock(Properties properties, LeavesBlock baseLeaves, Supplier<? extends Item> fruit,
            @Nullable ResourceKey<LootTable> harvestLootTable) {
        super(AmbientLeavesBlockSoundPlayer.noAmbientSound(), properties);
        this.baseLeaves = baseLeaves;
        this.fruit = fruit;
        this.harvestLootTable = harvestLootTable;
        registerDefaultState(defaultBlockState().setValue(AGE, 0));
    }

    public LeavesBlock baseLeaves() {
        return baseLeaves;
    }

    public Optional<ResourceKey<LootTable>> harvestLootTable() {
        return Optional.ofNullable(harvestLootTable);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AGE);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return super.isRandomlyTicking(state) || canGrowFruit(state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (decaying(state)) {
            super.randomTick(state, level, pos, random);
        } else if (canGrowFruit(state) && level.getRawBrightness(pos, 0) >= 9 && random.nextInt(20) == 0) {
            advanceFruit(state, level, pos);
        }
    }

    private boolean canGrowFruit(BlockState state) {
        return !state.getValue(PERSISTENT) && !decaying(state) && state.getValue(AGE) < RIPE_AGE;
    }

    private void advanceFruit(BlockState state, ServerLevel level, BlockPos pos) {
        level.setBlock(pos, state.setValue(AGE, state.getValue(AGE) + 1), UPDATE_CLIENTS);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, BonemealSource source) {
        return canGrowFruit(state);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state, BonemealSource source) {
        if (canGrowFruit(state)) {
            advanceFruit(state, level, pos);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(AGE) != RIPE_AGE || state.getValue(PERSISTENT)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel) {
            if (harvestLootTable == null) {
                popResourceFromFace(serverLevel, pos, hit.getDirection(), new ItemStack(fruit.get()));
            } else {
                dropFromBlockInteractLootTable(serverLevel, harvestLootTable, pos, state, level.getBlockEntity(pos),
                        null, player, (world, stack) -> popResourceFromFace(world, pos, hit.getDirection(), stack));
            }
            var harvested = state.setValue(AGE, 0);
            serverLevel.setBlock(pos, harvested, UPDATE_CLIENTS);
            serverLevel.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, harvested));
        }
        return InteractionResult.SUCCESS_SERVER;
    }
}
