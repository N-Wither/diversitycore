package net.aquiferic.diversitycore.api.machine;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public record MachineDefinition(Identifier id, List<Slot> slots, MachineStats baseStats,
        boolean acceptsEnergy, boolean suppliesEnergy, boolean pushEnergy,
        Supplier<? extends MachineLogic> logic, List<BiConsumer<MachineContextView, MachineStats.Modifiers>> modifiers,
        List<Tank> tanks, @Nullable Supplier<ItemStack> mainTabIcon) {
    public MachineDefinition(Identifier id, List<Slot> slots, MachineStats baseStats,
            boolean acceptsEnergy, boolean suppliesEnergy, boolean pushEnergy, Supplier<? extends MachineLogic> logic,
            List<BiConsumer<MachineContextView, MachineStats.Modifiers>> modifiers, List<Tank> tanks) {
        this(id, slots, baseStats, acceptsEnergy, suppliesEnergy, pushEnergy, logic, modifiers, tanks, null);
    }

    public boolean redstoneControl() { return mainTabIcon != null; }

    public MachineDefinition(Identifier id, List<Slot> slots, MachineStats baseStats,
            boolean acceptsEnergy, boolean suppliesEnergy, boolean pushEnergy, Supplier<? extends MachineLogic> logic,
            List<BiConsumer<MachineContextView, MachineStats.Modifiers>> modifiers) {
        this(id, slots, baseStats, acceptsEnergy, suppliesEnergy, pushEnergy, logic, modifiers, List.of());
    }
    public MachineDefinition {
        slots = List.copyOf(slots);
        modifiers = List.copyOf(modifiers);
        tanks = List.copyOf(tanks);
    }

    public int slotIndex(String name) {
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).name().equals(name)) return i;
        }
        throw new IllegalArgumentException("Unknown slot " + name + " in " + id);
    }

    public record Tank(String name, int capacity) {
        public Tank {
            if (!name.matches("[a-z0-9_]+") || capacity <= 0) {
                throw new IllegalArgumentException("Invalid tank " + name + " with capacity " + capacity);
            }
        }
    }

    /** Directions are relative to a north-facing machine. A null side denotes an unsided request. */
    public record Slot(String name, boolean input, Predicate<ItemStack> filter,
            Predicate<@Nullable Direction> automationSide) {
        public boolean accepts(ItemStack stack) {
            return input && filter.test(stack);
        }
    }
}
