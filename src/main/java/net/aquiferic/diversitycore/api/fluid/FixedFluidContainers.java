package net.aquiferic.diversitycore.api.fluid;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jspecify.annotations.Nullable;

/** Associates ordinary items with fixed amounts of fluid for Core's tank interactions. */
public final class FixedFluidContainers {
    private static final Map<Item, Mapping> BY_FILLED = new HashMap<>();
    private static final Map<Item, Map<Fluid, Mapping>> BY_REFILL = new HashMap<>();

    private FixedFluidContainers() {}

    /**
     * Associates the default stacks of two items with the default fluid resource.
     * Call during common setup, after the items and fluid have been registered.
     * An empty item may be shared by different fluids. Each filled item and
     * each pair of empty item and fluid can have only one mapping.
     */
    public static synchronized void register(ItemLike empty, ItemLike filled, Fluid fluid, int amount) {
        var emptyItem = empty.asItem();
        var filledItem = filled.asItem();
        Objects.requireNonNull(fluid, "fluid");
        if (emptyItem == Items.AIR || filledItem == Items.AIR || emptyItem == filledItem
                || fluid == Fluids.EMPTY || amount <= 0) {
            throw new IllegalArgumentException("A fixed fluid container requires distinct items, a fluid and a positive amount");
        }
        var refills = BY_REFILL.get(emptyItem);
        if (BY_FILLED.containsKey(filledItem) || (refills != null && refills.containsKey(fluid))) {
            throw new IllegalArgumentException("Conflicting fixed fluid container mapping for " + filled + " and " + empty + " with " + fluid);
        }
        var mapping = new Mapping(emptyItem, filledItem, fluid, amount);
        BY_FILLED.put(filledItem, mapping);
        BY_REFILL.computeIfAbsent(emptyItem, item -> new HashMap<>()).put(fluid, mapping);
    }

    static synchronized @Nullable Mapping forFilled(ItemResource item) {
        var mapping = BY_FILLED.get(item.getItem());
        return mapping != null && item.equals(ItemResource.of(mapping.filled().getDefaultInstance())) ? mapping : null;
    }

    static synchronized boolean isEmptyContainer(ItemResource item) {
        return BY_REFILL.containsKey(item.getItem())
            && item.equals(ItemResource.of(item.getItem().getDefaultInstance()));
    }

    static synchronized @Nullable Mapping forRefill(ItemResource item, FluidResource fluid) {
        var refills = BY_REFILL.get(item.getItem());
        var mapping = refills == null ? null : refills.get(fluid.getFluid());
        return mapping != null && fluid.equals(FluidResource.of(mapping.fluid()))
            && item.equals(ItemResource.of(mapping.empty().getDefaultInstance())) ? mapping : null;
    }

    record Mapping(Item empty, Item filled, Fluid fluid, int amount) {}
}
