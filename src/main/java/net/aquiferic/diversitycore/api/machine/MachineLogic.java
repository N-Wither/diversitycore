package net.aquiferic.diversitycore.api.machine;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A factory supplied to the machine builder creates a separate logic object per placed machine. */
public interface MachineLogic {
    void tick(MachineContext machine);

    default void load(ValueInput input) {}
    default void save(ValueOutput output) {}
    /** Progress in the inclusive range 0 to 1000, for menus and Jade. */
    default int progress() { return 0; }
    /** Remaining burn time in ticks, or -1 when this machine has no burn time to show. */
    default int remainingBurnTicks() { return -1; }
    default MachineStatus status() { return MachineStatus.IDLE; }
}
