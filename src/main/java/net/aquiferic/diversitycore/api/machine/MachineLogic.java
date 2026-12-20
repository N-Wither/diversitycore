package net.aquiferic.diversitycore.api.machine;

import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A factory supplied to the machine builder creates a separate logic object per placed machine. */
public interface MachineLogic {
    void tick(MachineContext machine);

    default void load(ValueInput input) {}
    /** Migrate named inventory entries after loading logic and before restoring live slots. */
    default void migrateSlots(Map<String, ItemStack> slots) {}
    /** Allow automation to retrieve spent containers from an otherwise input-only slot. */
    default boolean canExtractInput(String name, ItemStack stack, @Nullable Direction side) { return false; }
    default void save(ValueOutput output) {}
    /** Progress in the inclusive range 0 to 1000, for menus and Jade. */
    default int progress() { return 0; }
    /** True only when progress() measures remaining fuel rather than completed work. */
    default boolean progressShowsFuel() { return false; }
    /** Remaining burn time in ticks, or -1 when this machine has no burn time to show. */
    default int remainingBurnTicks() { return -1; }
    default MachineStatus status() { return MachineStatus.IDLE; }
}
