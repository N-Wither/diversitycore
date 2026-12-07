package net.aquiferic.diversitycore.api.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only inputs for resolving machine modifiers, available on the logical server. */
public interface MachineContextView {
    ServerLevel serverLevel();
    BlockPos position();
    BlockState state();
    /** Whether redstone settings allow the machine's processing logic to tick. */
    default boolean isEnabled() { return true; }
    /** Returns a copy of the current stack. */
    ItemStack item(String slot);
    long storedEnergy();
    MachineStats stats();
}
