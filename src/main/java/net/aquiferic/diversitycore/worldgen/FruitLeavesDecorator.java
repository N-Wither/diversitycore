package net.aquiferic.diversitycore.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.registry.FruitPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Replaces selected foliage after the canopy has formed. */
public final class FruitLeavesDecorator extends TreeDecorator {
    private static final MapCodec<FruitLeavesDecorator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BlockState.CODEC.fieldOf("state").forGetter(decorator -> decorator.fruitLeaves),
            StringRepresentable.fromEnum(FruitPlacement::values).optionalFieldOf("placement", FruitPlacement.SURFACE_RANDOM)
                    .forGetter(decorator -> decorator.placement)
    ).apply(instance, FruitLeavesDecorator::new));
    private static final DeferredRegister<TreeDecoratorType<?>> TYPES =
            DeferredRegister.create(Registries.TREE_DECORATOR_TYPE, DiversityCore.MODID);
    private static final DeferredHolder<TreeDecoratorType<?>, TreeDecoratorType<FruitLeavesDecorator>> TYPE =
            TYPES.register("fruit_leaves", () -> new TreeDecoratorType<>(CODEC));

    private final BlockState fruitLeaves;
    private final FruitPlacement placement;

    public FruitLeavesDecorator(BlockState fruitLeaves) {
        this(fruitLeaves, FruitPlacement.SURFACE_RANDOM);
    }

    public FruitLeavesDecorator(BlockState fruitLeaves, FruitPlacement placement) {
        this.fruitLeaves = fruitLeaves;
        this.placement = placement;
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    @Override
    protected TreeDecoratorType<?> type() {
        return TYPE.get();
    }

    @Override
    public void place(Context context) {
        if (placement == FruitPlacement.UNDER_CROWN) {
            context.logs().stream().max(Comparator.comparingInt(BlockPos::getY)).ifPresent(top -> {
                for (var direction : Direction.Plane.HORIZONTAL) {
                    var pos = top.relative(direction);
                    if (context.leaves().contains(pos)) replaceLeaf(context, pos);
                }
            });
            return;
        }
        var directions = Direction.values();
        for (var pos : context.leaves()) {
            // Keep the previous 20:90 odds, applied only to leaves on the surface.
            if (context.random().nextInt(11) >= 2) continue;
            for (var direction : directions) {
                if (context.isAir(pos.relative(direction))) {
                    replaceLeaf(context, pos);
                    break;
                }
            }
        }
    }

    private void replaceLeaf(Context context, BlockPos pos) {
        var original = context.level().getBlockState(pos);
        // Keep this position as foliage so vanilla still computes its distance from the trunk.
        var replacement = fruitLeaves.trySetValue(LeavesBlock.WATERLOGGED, original.getValueOrElse(LeavesBlock.WATERLOGGED, false));
        context.level().setBlock(pos, replacement, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE);
    }
}
