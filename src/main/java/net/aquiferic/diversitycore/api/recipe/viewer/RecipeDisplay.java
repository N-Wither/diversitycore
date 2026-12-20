package net.aquiferic.diversitycore.api.recipe.viewer;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** One viewer entry. The standard layout supports eight item slots and six lines of text. */
public record RecipeDisplay(Identifier id, List<Slot> slots, List<Component> lines, Optional<Fluid> fluid) {
    public static final int MAX_SLOTS = 8;
    public static final int MAX_LINES = 6;

    public RecipeDisplay(Identifier id, List<Slot> slots, List<Component> lines) {
        this(id, slots, lines, Optional.empty());
    }

    public RecipeDisplay {
        Objects.requireNonNull(id);
        Objects.requireNonNull(fluid);
        slots = List.copyOf(slots);
        lines = lines.stream().map(line -> (Component) line.copy()).toList();
        if (slots.size() > MAX_SLOTS || lines.size() > MAX_LINES) {
            throw new IllegalArgumentException("Recipe exceeds the standard viewer layout: " + id);
        }
    }

    public enum Role { INPUT, OUTPUT, CATALYST }

    public record Slot(Role role, ItemStack stack) {
        public Slot {
            Objects.requireNonNull(role);
            if (stack.isEmpty()) throw new IllegalArgumentException("Display slot requires an item");
            stack = stack.copy();
        }

        @Override public ItemStack stack() { return stack.copy(); }

        @Override
        public boolean equals(Object other) {
            return other instanceof Slot slot && role == slot.role && ItemStack.matches(stack, slot.stack);
        }

        @Override
        public int hashCode() {
            return Objects.hash(role, ItemStack.hashItemAndComponents(stack), stack.getCount());
        }
    }
}
