package net.aquiferic.diversitycore.content.blockentity;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.aquiferic.diversitycore.api.energy.EnergyBarData;
import net.aquiferic.diversitycore.api.energy.EnergyBarProvider;
import net.aquiferic.diversitycore.api.machine.MachineContext;
import net.aquiferic.diversitycore.api.machine.MachineDefinition;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.api.machine.MachineLogic;
import net.aquiferic.diversitycore.api.machine.MachineStats;
import net.aquiferic.diversitycore.api.machine.MachineStatus;
import net.aquiferic.diversitycore.api.machine.RedstoneMode;
import net.aquiferic.diversitycore.content.block.MachineBlock;
import net.aquiferic.diversitycore.content.menu.MachineMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.serialization.Codec;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootContext;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandlerUtil;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

public final class MachineBlockEntity extends BaseContainerBlockEntity implements MachineContext, EnergyBarProvider {
    private static final Codec<java.util.Map<String, ItemStack>> SLOT_CODEC = Codec.unboundedMap(Codec.STRING, ItemStack.CODEC);
    private static final Codec<Map<String, FluidStack>> TANK_CODEC = Codec.unboundedMap(Codec.STRING, FluidStack.CODEC);
    private final MachineDefinition definition;
    private final Map<String, FluidStacksResourceHandler> tanks = new LinkedHashMap<>();
    private final MachineLogic logic;
    private NonNullList<ItemStack> items;
    private final MachineEnergy energy = new MachineEnergy();
    private final EnumMap<Direction, ResourceHandler<ItemResource>> sidedItems = new EnumMap<>(Direction.class);
    private final ResourceHandler<ItemResource> unsidedItems = new ItemPort(null);
    private final List<BlockCapabilityCache<EnergyHandler, Direction>> neighbors = new ArrayList<>(6);
    private MachineStats effectiveStats;
    private long statsTick = Long.MIN_VALUE;
    private boolean resolvingStats;
    private boolean manuallyEnabled = true;
    private RedstoneMode redstoneMode = RedstoneMode.LOW_SIGNAL;
    private final SnapshotJournal<List<ItemStack>> inventoryJournal = new SnapshotJournal<>() {
        @Override
        protected List<ItemStack> createSnapshot() { return items.stream().map(ItemStack::copy).toList(); }

        @Override
        protected void revertToSnapshot(List<ItemStack> snapshot) {
            for (int i = 0; i < snapshot.size(); i++) items.set(i, snapshot.get(i));
        }

        @Override
        protected void onRootCommit(List<ItemStack> original) { setChanged(); }
    };

    public MachineBlockEntity(MachineEntry entry, BlockPos pos, BlockState state) {
        super(entry.blockEntity().get(), pos, state);
        definition = entry.definition();
        logic = definition.logic().get();
        items = NonNullList.withSize(definition.slots().size(), ItemStack.EMPTY);
        for (var tank : definition.tanks()) {
            tanks.put(tank.name(), new FluidStacksResourceHandler(1, tank.capacity()) {
                @Override
                protected void onContentsChanged(int index, FluidStack previousContents) {
                    setChanged();
                }
            });
        }
        effectiveStats = definition.baseStats();
    }

    public MachineDefinition definition() { return definition; }
    public boolean manuallyEnabled() { return manuallyEnabled; }

    public void setManuallyEnabled(boolean enabled) {
        if (level instanceof ServerLevel && manuallyEnabled != enabled) {
            manuallyEnabled = enabled;
            setChanged();
        }
    }

    public RedstoneMode redstoneMode() { return redstoneMode; }

    public void setRedstoneMode(RedstoneMode mode) {
        if (definition.redstoneControl() && level instanceof ServerLevel && redstoneMode != mode) {
            redstoneMode = mode;
            setChanged();
        }
    }

    @Override
    public boolean isEnabled() {
        return manuallyEnabled && (!definition.redstoneControl() || redstoneMode.allowsOperation(
            level instanceof ServerLevel server ? server.getBestNeighborSignal(worldPosition) : 0));
    }
    public int progress() { return Math.clamp(logic.progress(), 0, 1000); }
    public boolean progressShowsFuel() { return logic.progressShowsFuel(); }
    public int remainingBurnTicks() { return logic.remainingBurnTicks(); }
    @Override public int getContainerSize() { return definition.slots().size(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return definition.slots().get(slot).accepts(stack); }

    @Override
    protected Component getDefaultName() { return getBlockState().getBlock().getName(); }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new MachineMenu(id, inventory, this);
    }

    @Override
    public void writeClientSideData(ServerPlayer player, AbstractContainerMenu menu, RegistryFriendlyByteBuf buffer) {
        buffer.writeIdentifier(definition.id());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        if (!tanks.isEmpty()) {
            var savedTanks = input.read("machine_tanks", TANK_CODEC).orElseGet(Map::of);
            tanks.forEach((name, tank) -> {
                var stack = savedTanks.getOrDefault(name, FluidStack.EMPTY);
                tank.set(0, FluidResource.of(stack), stack.getAmount());
            });
        }
        energy.amount = Math.max(0, input.getLongOr("energy", 0));
        manuallyEnabled = input.getBooleanOr("manually_enabled", true);
        redstoneMode = input.read("redstone_mode", RedstoneMode.CODEC).orElse(RedstoneMode.LOW_SIGNAL);
        input.child("machine_logic").ifPresent(logic::load);
        var savedSlots = new LinkedHashMap<>(input.read("machine_slots", SLOT_CODEC).orElseGet(Map::of));
        logic.migrateSlots(savedSlots);
        for (int i = 0; i < items.size(); i++) {
            items.set(i, savedSlots.getOrDefault(definition.slots().get(i).name(), ItemStack.EMPTY));
        }
        statsTick = Long.MIN_VALUE;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var saved = new java.util.LinkedHashMap<String, ItemStack>();
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) saved.put(definition.slots().get(i).name(), items.get(i));
        }
        output.store("machine_slots", SLOT_CODEC, saved);
        if (!tanks.isEmpty()) {
            var savedTanks = new LinkedHashMap<String, FluidStack>();
            tanks.forEach((name, tank) -> {
                var stack = FluidUtil.getStack(tank, 0);
                if (!stack.isEmpty()) savedTanks.put(name, stack);
            });
            output.store("machine_tanks", TANK_CODEC, savedTanks);
        }
        output.putLong("energy", energy.amount);
        if (!manuallyEnabled) output.putBoolean("manually_enabled", false);
        if (definition.redstoneControl()) output.store("redstone_mode", RedstoneMode.CODEC, redstoneMode);
        logic.save(output.child("machine_logic"));
    }

    @Override
    public void setChanged() {
        statsTick = Long.MIN_VALUE;
        super.setChanged();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void setBlockState(BlockState state) {
        Direction previous = getBlockState().getValue(MachineBlock.FACING);
        super.setBlockState(state);
        if (previous != state.getValue(MachineBlock.FACING) && level instanceof ServerLevel server) {
            statsTick = Long.MIN_VALUE;
            server.invalidateCapabilities(worldPosition);
        }
    }

    @Override public ServerLevel serverLevel() { return (ServerLevel) java.util.Objects.requireNonNull(level); }
    @Override public BlockPos position() { return worldPosition; }
    @Override public BlockState state() { return getBlockState(); }
    @Override public ItemStack item(String slot) { return items.get(definition.slotIndex(slot)).copy(); }
    @Override
    public ResourceHandler<FluidResource> tank(String name) {
        var tank = tanks.get(name);
        if (tank == null) return MachineContext.super.tank(name);
        return tank;
    }

    @Override public long storedEnergy() { return energy.amount; }
    @Override public LootContext lootContext(ItemStack queriedStack) { return getLootContext(serverLevel(), queriedStack); }
    @Override public void markChanged() { setChanged(); }

    @Override
    public MachineStats stats() {
        if (definition.modifiers().isEmpty() || !(level instanceof ServerLevel server)) return definition.baseStats();
        if (resolvingStats) return definition.baseStats();
        if (statsTick != server.getGameTime()) {
            var modifiers = new MachineStats.Modifiers(definition.baseStats());
            resolvingStats = true;
            try {
                definition.modifiers().forEach(source -> source.accept(this, modifiers));
                effectiveStats = modifiers.resolve();
                statsTick = server.getGameTime();
            } finally {
                resolvingStats = false;
            }
        }
        return effectiveStats;
    }

    @Override
    public void setItem(String slot, ItemStack stack, TransactionContext transaction) {
        if (stack.getCount() > stack.getMaxStackSize()) throw new IllegalArgumentException("Stack exceeds its slot size");
        replaceItem(definition.slotIndex(slot), stack.copy(), transaction);
    }

    private void replaceItem(int slot, ItemStack stack, TransactionContext transaction) {
        inventoryJournal.updateSnapshots(transaction);
        items.set(slot, stack);
    }

    @Override
    public boolean generateEnergy(long amount, TransactionContext transaction) {
        if (amount < 0) throw new IllegalArgumentException("Expected a non-negative energy amount");
        if (amount == 0) return true;
        if (amount > stats().get(MachineStats.CAPACITY) - energy.amount) return false;
        energy.resetBudget();
        energy.updateSnapshots(transaction);
        energy.amount += amount;
        return true;
    }

    @Override
    public boolean consumeEnergy(long amount, TransactionContext transaction) {
        if (amount < 0) throw new IllegalArgumentException("Expected a non-negative energy amount");
        if (amount == 0) return true;
        if (amount > energy.amount) return false;
        energy.resetBudget();
        energy.updateSnapshots(transaction);
        energy.amount -= amount;
        return true;
    }

    @Override
    public @Nullable EnergyBarData getEnergyBar(Level level, BlockPos pos, BlockState state) {
        long capacity = stats().get(MachineStats.CAPACITY);
        return capacity == 0 ? null : EnergyBarData.of(energy.amount, capacity);
    }

    public @Nullable EnergyHandler energyPort(@Nullable Direction side) {
        return definition.acceptsEnergy() || definition.suppliesEnergy() ? energy : null;
    }

    public @Nullable ResourceHandler<ItemResource> itemPort(@Nullable Direction side) {
        if (items.isEmpty()) return null;
        return side == null ? unsidedItems : sidedItems.computeIfAbsent(side, ItemPort::new);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MachineBlockEntity machine) {
        if (!(level instanceof ServerLevel server) || machine.isRemoved()) return;
        boolean enabled = machine.isEnabled();
        if (enabled) machine.logic.tick(machine);
        if (machine.isRemoved()) return;
        var status = enabled ? machine.logic.status() : MachineStatus.PAUSED;
        if (machine.getBlockState().getValue(MachineBlock.STATUS) != status) {
            server.setBlock(pos, machine.getBlockState().setValue(MachineBlock.STATUS, status), Block.UPDATE_CLIENTS);
        }
        if (machine.definition.pushEnergy() && machine.energy.amount > 0) machine.pushEnergy(server);
    }

    private void pushEnergy(ServerLevel server) {
        if (neighbors.isEmpty()) {
            for (Direction direction : Direction.values()) {
                neighbors.add(BlockCapabilityCache.create(Capabilities.Energy.BLOCK, server,
                    worldPosition.relative(direction), direction.getOpposite(), () -> !isRemoved(), () -> {}));
            }
        }
        for (var neighbor : neighbors) {
            int available = energy.availableOutput();
            if (available == 0) break;
            var receiver = neighbor.getCapability();
            if (receiver != energy) EnergyHandlerUtil.move(energy, receiver, available, null);
        }
    }

    private record EnergySnapshot(long amount, int inputUsed, int outputUsed) {}

    private final class MachineEnergy extends SnapshotJournal<EnergySnapshot> implements EnergyHandler {
        private long amount;
        private long budgetTick = Long.MIN_VALUE;
        private int inputUsed;
        private int outputUsed;

        private void resetBudget() {
            if (level != null && level.getGameTime() != budgetTick) {
                budgetTick = level.getGameTime();
                inputUsed = 0;
                outputUsed = 0;
            }
        }

        @Override public long getAmountAsLong() { return amount; }
        @Override public long getCapacityAsLong() { return stats().get(MachineStats.CAPACITY); }

        @Override
        public int insert(int requested, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(requested);
            if (!definition.acceptsEnergy() || !(level instanceof ServerLevel) || isRemoved()) return 0;
            resetBudget();
            long available = Math.min(getCapacityAsLong() - amount, stats().get(MachineStats.MAX_INPUT) - inputUsed);
            int transferred = (int) Math.clamp(available, 0, requested);
            if (transferred > 0) {
                updateSnapshots(transaction);
                amount += transferred;
                inputUsed += transferred;
            }
            return transferred;
        }

        private int availableOutput() {
            resetBudget();
            return (int) Math.clamp(stats().get(MachineStats.MAX_OUTPUT) - outputUsed, 0, amount);
        }

        @Override
        public int extract(int requested, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(requested);
            if (!definition.suppliesEnergy() || !(level instanceof ServerLevel) || isRemoved()) return 0;
            int transferred = Math.min(requested, availableOutput());
            if (transferred > 0) {
                updateSnapshots(transaction);
                amount -= transferred;
                outputUsed += transferred;
            }
            return transferred;
        }

        @Override
        protected EnergySnapshot createSnapshot() { return new EnergySnapshot(amount, inputUsed, outputUsed); }

        @Override
        protected void revertToSnapshot(EnergySnapshot snapshot) {
            amount = snapshot.amount();
            inputUsed = snapshot.inputUsed();
            outputUsed = snapshot.outputUsed();
        }

        @Override
        protected void onRootCommit(EnergySnapshot original) { setChanged(); }
    }

    private final class ItemPort implements ResourceHandler<ItemResource> {
        private final @Nullable Direction side;

        private ItemPort(@Nullable Direction side) { this.side = side; }

        private boolean allows(int index) {
            Direction relative = side;
            if (relative != null && relative.getAxis().isHorizontal()) {
                int turns = getBlockState().getValue(MachineBlock.FACING).get2DDataValue() - Direction.NORTH.get2DDataValue();
                for (int i = 0; i < Math.floorMod(turns, 4); i++) relative = relative.getCounterClockWise();
            }
            return definition.slots().get(index).automationSide().test(relative);
        }

        @Override public int size() { return items.size(); }
        @Override public ItemResource getResource(int index) { return ItemResource.of(items.get(index)); }
        @Override public long getAmountAsLong(int index) { return items.get(index).getCount(); }
        @Override public boolean isValid(int index, ItemResource resource) {
            return allows(index) && definition.slots().get(index).accepts(resource.toStack());
        }
        @Override public long getCapacityAsLong(int index, ItemResource resource) {
            return resource.isEmpty() ? (allows(index) ? getMaxStackSize() : 0)
                : isValid(index, resource) ? resource.getMaxStackSize() : 0;
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!(level instanceof ServerLevel) || isRemoved() || !isValid(index, resource)) return 0;
            ItemStack stored = items.get(index);
            if (!stored.isEmpty() && !resource.matches(stored)) return 0;
            int transferred = Math.clamp(resource.getMaxStackSize() - stored.getCount(), 0, amount);
            if (transferred > 0) replaceItem(index, resource.toStack(stored.getCount() + transferred), transaction);
            return transferred;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!(level instanceof ServerLevel) || isRemoved()) return 0;
            ItemStack stored = items.get(index);
            if (!resource.matches(stored)) return 0;
            var slot = definition.slots().get(index);
            if (slot.input() ? !logic.canExtractInput(slot.name(), stored, side) : !allows(index)) return 0;
            int transferred = Math.min(amount, stored.getCount());
            if (transferred > 0) replaceItem(index, stored.copyWithCount(stored.getCount() - transferred), transaction);
            return transferred;
        }
    }
}
