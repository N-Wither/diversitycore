package net.aquiferic.diversitycore.content.menu;

import java.util.function.LongSupplier;
import net.aquiferic.diversitycore.api.machine.MachineDefinition;
import net.aquiferic.diversitycore.api.machine.MachineStats;
import net.aquiferic.diversitycore.api.machine.RedstoneMode;
import net.aquiferic.diversitycore.content.block.MachineBlock;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.aquiferic.diversitycore.registry.ModMenus;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public final class MachineMenu extends AbstractContainerMenu {
    private final Container container;
    private final int machineSlots;
    private final SyncedLong stored;
    private final SyncedLong capacity;
    private final SyncedLong burnTicks;
    private final DataSlot progress;
    private final boolean energyEnabled;
    private final MachineDefinition definition;
    private final @Nullable MachineBlockEntity machine;
    private final DataSlot redstoneMode;
    private final DataSlot enabled;
    private boolean redstoneTab;

    public MachineMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, definitionFrom(buffer), null);
    }

    public MachineMenu(int id, Inventory inventory, MachineBlockEntity machine) {
        this(id, inventory, machine.definition(), machine);
    }

    private MachineMenu(int id, Inventory inventory, MachineDefinition definition, @Nullable MachineBlockEntity machine) {
        super(ModMenus.MACHINE.get(), id);
        this.definition = definition;
        this.machine = machine;
        machineSlots = definition.slots().size();
        energyEnabled = definition.acceptsEnergy() || definition.suppliesEnergy()
            || definition.baseStats().get(MachineStats.CAPACITY) > 0;
        container = machine == null ? new SimpleContainer(machineSlots) : machine;
        container.startOpen(inventory.player);
        for (int i = 0; i < machineSlots; i++) {
            int row = i / 7;
            int index = i % 7;
            int rowSize = Math.min(7, machineSlots - row * 7);
            int spacing = rowSize == 2 ? 54 : 18;
            int x = 80 + index * spacing - (rowSize - 1) * spacing / 2;
            int y = machineSlots <= 7 ? 33 : 18 + row * 18;
            var slot = definition.slots().get(i);
            addSlot(new Slot(container, i, x, y) {
                @Override public boolean mayPlace(ItemStack stack) { return slot.accepts(stack); }
                @Override public boolean isActive() { return !redstoneTab; }
            });
        }
        addStandardInventorySlots(inventory, 8, 84);
        stored = new SyncedLong(machine == null ? null : machine::storedEnergy, Long.SIZE, 0);
        capacity = new SyncedLong(machine == null ? null : () -> machine.stats().get(MachineStats.CAPACITY), Long.SIZE, 0);
        burnTicks = new SyncedLong(machine == null ? null : machine::remainingBurnTicks, Integer.SIZE, -1);
        progress = addDataSlot(new DataSlot() {
            private int value;
            @Override public int get() { return machine == null ? value : machine.progress(); }
            @Override public void set(int next) { value = next; }
        });
        redstoneMode = addDataSlot(new DataSlot() {
            private int value = RedstoneMode.LOW_SIGNAL.ordinal();
            @Override public int get() { return machine == null ? value : machine.redstoneMode().ordinal(); }
            @Override public void set(int next) { value = next; }
        });
        enabled = addDataSlot(new DataSlot() {
            private int value = 1;
            @Override public int get() { return machine == null ? value : machine.isEnabled() ? 1 : 0; }
            @Override public void set(int next) { value = next; }
        });
    }

    private static MachineDefinition definitionFrom(RegistryFriendlyByteBuf buffer) {
        var id = buffer.readIdentifier();
        if (BuiltInRegistries.BLOCK.getValue(id) instanceof MachineBlock machine) return machine.entry().definition();
        throw new IllegalArgumentException("Unknown machine " + id);
    }

    public int machineSlots() { return machineSlots; }
    public boolean energyEnabled() { return energyEnabled; }
    public long storedEnergy() { return stored.get(); }
    public long energyCapacity() { return capacity.get(); }
    public int progress() { return progress.get(); }
    public int remainingBurnTicks() { return (int) burnTicks.get(); }
    public boolean isEnabled() { return enabled.get() != 0; }
    public boolean redstoneControl() { return definition.redstoneControl(); }
    public RedstoneMode redstoneMode() { return RedstoneMode.values()[redstoneMode.get()]; }
    public ItemStack mainTabIcon() {
        var icon = definition.mainTabIcon();
        return icon == null ? ItemStack.EMPTY : icon.get();
    }

    public boolean redstoneTab() { return redstoneTab; }
    public void setRedstoneTab(boolean open) { redstoneTab = open && redstoneControl(); }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        var modes = RedstoneMode.values();
        if (machine == null || !redstoneControl() || !stillValid(player) || buttonId < 0 || buttonId >= modes.length) {
            return false;
        }
        machine.setRedstoneMode(modes[buttonId]);
        return true;
    }

    @Override public boolean stillValid(Player player) { return container.stillValid(player); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < machineSlots) {
            if (!moveItemStackTo(stack, machineSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveIntoMachine(stack)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private boolean moveIntoMachine(ItemStack stack) {
        boolean moved = false;
        for (int i = 0; i < machineSlots && !stack.isEmpty(); i++) {
            if (slots.get(i).mayPlace(stack)) {
                moved |= moveItemStackTo(stack, i, i + 1, false);
            }
        }
        return moved;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    /** Vanilla menu data packets carry signed shorts. Split wider values into unsigned chunks. */
    private final class SyncedLong {
        private long value;
        private final @Nullable LongSupplier source;

        private SyncedLong(@Nullable LongSupplier source, int bits, long initialValue) {
            this.source = source;
            value = initialValue;
            for (int shift = 0; shift < bits; shift += Short.SIZE) {
                int offset = shift;
                addDataSlot(new DataSlot() {
                    @Override public int get() { return (short) (SyncedLong.this.get() >>> offset); }
                    @Override public void set(int next) {
                        long mask = 0xFFFFL << offset;
                        value = (value & ~mask) | ((next & 0xFFFFL) << offset);
                    }
                });
            }
        }

        private long get() { return source == null ? value : source.getAsLong(); }
    }
}
