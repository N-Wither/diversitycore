package net.aquiferic.diversitycore.api.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/** Fluid container transfers shared by tank blocks and menu controls. */
public final class FluidTankInteraction {
    public static final int BOTTLE_VOLUME = 250;

    private FluidTankInteraction() {}

    /**
     * Handles a tank block's item interaction on both sides, trying the supplied tanks in order.
     * Returns the vanilla empty-hand fallback for unrelated items and lets a container in the
     * off hand take priority over opening a menu with an empty main hand.
     */
    @SafeVarargs
    public static InteractionResult useHeldContainer(Player player, InteractionHand hand, BlockPos pos,
            boolean allowsFilling, ResourceHandler<FluidResource>... tanks) {
        if (player.isSpectator()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        var held = ItemAccess.forPlayerInteraction(player, hand).oneByOne();
        if (held.getAmount() == 0) {
            if (hand == InteractionHand.MAIN_HAND && isHeldContainer(player, InteractionHand.OFF_HAND)) {
                return InteractionResult.PASS;
            }
            return InteractionResult.TRY_WITH_EMPTY_HAND;
        }

        var container = held.getCapability(Capabilities.Fluid.ITEM);
        var direction = container == null ? bottleDirection(held.getResource())
            : allowsFilling && hasFluid(container) ? Direction.FILL_TANK : Direction.DRAIN_TANK;
        if (direction == Direction.UNRELATED) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!player.level().isClientSide() && (allowsFilling || direction == Direction.DRAIN_TANK)) {
            for (var tank : tanks) {
                if (moveItem(player, pos, tank, held, container, direction == Direction.FILL_TANK)) break;
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean isHeldContainer(Player player, InteractionHand hand) {
        var held = ItemAccess.forPlayerInteraction(player, hand).oneByOne();
        return held.getAmount() > 0 && (held.getCapability(Capabilities.Fluid.ITEM) != null
            || bottleDirection(held.getResource()) != Direction.UNRELATED);
    }

    private static Direction bottleDirection(ItemResource item) {
        if (FixedFluidContainers.forFilled(item) != null || !PotionFluidType.fromBottle(item.toStack()).isEmpty()) {
            return Direction.FILL_TANK;
        }
        return item.is(Items.GLASS_BOTTLE) || FixedFluidContainers.isEmptyContainer(item)
            ? Direction.DRAIN_TANK : Direction.UNRELATED;
    }

    private enum Direction { FILL_TANK, DRAIN_TANK, UNRELATED }

    /** Server-side interaction for an open menu. The caller validates that the player can use it. */
    public static boolean moveCursor(Player player, AbstractContainerMenu menu, BlockPos pos,
            ResourceHandler<FluidResource> tank, boolean fillTank) {
        var held = ItemAccess.forPlayerCursor(player, menu).oneByOne();
        return held.getAmount() > 0
            && moveItem(player, pos, tank, held, held.getCapability(Capabilities.Fluid.ITEM), fillTank);
    }

    private static boolean moveItem(Player player, BlockPos pos, ResourceHandler<FluidResource> tank,
            ItemAccess held, @Nullable ResourceHandler<FluidResource> container, boolean fillTank) {
        if (container != null) return moveContainer(player, pos, tank, container, fillTank);

        var heldResource = held.getResource();
        if (fillTank) {
            var mapping = FixedFluidContainers.forFilled(heldResource);
            if (mapping != null) {
                return exchangeFixedAmount(player, pos, tank, held, FluidResource.of(mapping.fluid()),
                    ItemResource.of(mapping.empty().getDefaultInstance()), mapping.amount(), true);
            }
            var fluid = PotionFluidType.fromBottle(heldResource.toStack());
            return !fluid.isEmpty() && exchangeFixedAmount(player, pos, tank, held, fluid,
                ItemResource.of(Items.GLASS_BOTTLE), BOTTLE_VOLUME, true);
        }
        for (int index = 0; index < tank.size(); index++) {
            var fluid = tank.getResource(index);
            if (fluid.isEmpty()) continue;
            var mapping = FixedFluidContainers.forRefill(heldResource, fluid);
            if (mapping != null) {
                if (exchangeFixedAmount(player, pos, tank, held, fluid,
                        ItemResource.of(mapping.filled().getDefaultInstance()), mapping.amount(), false)) return true;
            } else if (heldResource.is(Items.GLASS_BOTTLE)) {
                var bottle = PotionFluidType.toBottle(fluid);
                if (!bottle.isEmpty() && exchangeFixedAmount(player, pos, tank, held, fluid,
                        ItemResource.of(bottle), BOTTLE_VOLUME, false)) return true;
            }
        }
        return false;
    }

    public static boolean hasFluid(ResourceHandler<FluidResource> container) {
        for (int index = 0; index < container.size(); index++) {
            if (!container.getResource(index).isEmpty() && container.getAmountAsLong(index) > 0) return true;
        }
        return false;
    }

    public static boolean moveContainer(Player player, BlockPos pos, ResourceHandler<FluidResource> tank,
            ResourceHandler<FluidResource> container, boolean fillTank) {
        var source = fillTank ? container : tank;
        var target = fillTank ? tank : container;
        var transfer = ResourceHandlerUtil.moveFirst(source, target, resource -> true, Integer.MAX_VALUE, null);
        if (transfer == null) return false;
        playTransfer(player, pos, transfer.resource(), fillTank);
        return true;
    }

    private static boolean exchangeFixedAmount(Player player, BlockPos pos, ResourceHandler<FluidResource> tank,
            ItemAccess held, FluidResource fluid, ItemResource result, int amount, boolean fillTank) {
        try (var transaction = Transaction.openRoot()) {
            int moved = fillTank ? tank.insert(fluid, amount, transaction) : tank.extract(fluid, amount, transaction);
            if (moved != amount || held.exchange(result, 1, transaction) != 1) return false;
            transaction.commit();
        }
        playTransfer(player, pos, fluid, fillTank);
        return true;
    }

    private static void playTransfer(Player player, BlockPos pos, FluidResource fluid, boolean fillTank) {
        FluidUtil.triggerSoundAndGameEvent(fluid, player.level(), Vec3.atCenterOf(pos), player, !fillTank);
    }
}
