package net.aquiferic.diversitycore.api.registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.api.machine.EnergySpec;
import net.aquiferic.diversitycore.api.machine.MachineContextView;
import net.aquiferic.diversitycore.api.machine.MachineDefinition;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.api.machine.MachineLogic;
import net.aquiferic.diversitycore.api.machine.MachineStats;
import net.aquiferic.diversitycore.content.block.MachineBlock;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jspecify.annotations.Nullable;

public final class MachineBuilder extends ContentBuilder<MachineBuilder> {
    private final List<MachineDefinition.Slot> slots = new ArrayList<>();
    private final List<MachineDefinition.Tank> tanks = new ArrayList<>();
    private BiFunction<BlockBehaviour.Properties, Supplier<MachineEntry>, MachineBlock> blockFactory = MachineBlock::new;
    private final Map<Identifier, Long> stats = new LinkedHashMap<>();
    private final List<BiConsumer<MachineContextView, MachineStats.Modifiers>> modifiers = new ArrayList<>();
    private EnergySpec energy = new EnergySpec(0, 0, 0);
    private boolean acceptsEnergy;
    private boolean suppliesEnergy;
    private boolean pushEnergy;
    private @Nullable Supplier<? extends MachineLogic> logic;
    private Consumer<BlockBehaviour.Properties> properties = p -> {};
    private boolean customModel;
    private boolean wrenchSupport = true;
    private @Nullable Supplier<ItemStack> mainTabIcon;

    MachineBuilder(ContentRegistry registry, Identifier id) { super(registry, id, "block"); }

    @Override
    protected MachineBuilder self() { return this; }

    public MachineBuilder input(String name) { return input(name, stack -> true); }
    public MachineBuilder input(String name, Predicate<ItemStack> filter) {
        return input(name, filter, side -> true);
    }

    public MachineBuilder input(String name, Predicate<ItemStack> filter, Predicate<@Nullable Direction> automationSide) {
        return slot(new MachineDefinition.Slot(name, true, Objects.requireNonNull(filter), Objects.requireNonNull(automationSide)));
    }

    public MachineBuilder output(String name) { return output(name, side -> true); }
    public MachineBuilder output(String name, Predicate<@Nullable Direction> automationSide) {
        return slot(new MachineDefinition.Slot(name, false, stack -> false, Objects.requireNonNull(automationSide)));
    }

    private MachineBuilder slot(MachineDefinition.Slot slot) {
        ensureMutable();
        if (slots.size() == 21) throw new IllegalStateException("The standard machine menu supports 21 slots");
        if (!slot.name().matches("[a-z0-9_]+") || slots.stream().anyMatch(existing -> existing.name().equals(slot.name()))) {
            throw new IllegalArgumentException("Invalid or duplicate slot " + slot.name() + " in " + id);
        }
        slots.add(slot);
        return this;
    }

    public MachineBuilder tank(String name, int capacity) {
        ensureMutable();
        var tank = new MachineDefinition.Tank(name, capacity);
        if (tanks.stream().anyMatch(existing -> existing.name().equals(name))) {
            throw new IllegalArgumentException("Duplicate tank " + name + " in " + id);
        }
        tanks.add(tank);
        return this;
    }

    public MachineBuilder block(BiFunction<BlockBehaviour.Properties, Supplier<MachineEntry>, MachineBlock> factory) {
        ensureMutable();
        blockFactory = Objects.requireNonNull(factory);
        return this;
    }

    public MachineBuilder energy(Consumer<EnergySpec.Builder> configure) {
        ensureMutable();
        var builder = new EnergySpec.Builder();
        configure.accept(builder);
        energy = builder.build();
        acceptsEnergy = builder.acceptsEnergy();
        suppliesEnergy = builder.suppliesEnergy();
        return this;
    }

    public MachineBuilder pushEnergy() {
        ensureMutable();
        pushEnergy = true;
        return this;
    }

    /** Enables redstone control and supplies the icon for the machine's main tab. */
    public MachineBuilder redstoneControl(Supplier<ItemStack> mainTabIcon) {
        ensureMutable();
        this.mainTabIcon = Objects.requireNonNull(mainTabIcon);
        return this;
    }

    public MachineBuilder stat(Identifier key, long baseValue) {
        ensureMutable();
        if (baseValue < 0 || key.equals(MachineStats.CAPACITY) || key.equals(MachineStats.MAX_INPUT)
                || key.equals(MachineStats.MAX_OUTPUT) || stats.putIfAbsent(key, baseValue) != null) {
            throw new IllegalArgumentException("Invalid or duplicate machine stat " + key);
        }
        return this;
    }

    /** Runs on the logical server. Use the container's current slots or consult a live config. */
    public MachineBuilder modifiers(BiConsumer<MachineContextView, MachineStats.Modifiers> source) {
        ensureMutable();
        modifiers.add(Objects.requireNonNull(source));
        return this;
    }

    public MachineBuilder logic(Supplier<? extends MachineLogic> factory) {
        ensureMutable();
        logic = Objects.requireNonNull(factory);
        return this;
    }

    public MachineBuilder properties(Consumer<BlockBehaviour.Properties> configure) {
        ensureMutable();
        properties = properties.andThen(Objects.requireNonNull(configure));
        return this;
    }

    public MachineBuilder customModel() {
        ensureMutable();
        customModel = true;
        return this;
    }

    public MachineBuilder wrenchSupport(boolean enabled) {
        ensureMutable();
        wrenchSupport = enabled;
        return this;
    }

    public MachineEntry register() {
        ensureMutable();
        if (logic == null) throw new IllegalStateException("Machine logic is required for " + id);
        if (pushEnergy && !suppliesEnergy) throw new IllegalStateException("Energy output is disabled for " + id);
        var values = new LinkedHashMap<>(stats);
        values.put(MachineStats.CAPACITY, energy.capacity());
        values.put(MachineStats.MAX_INPUT, (long) energy.maxInput());
        values.put(MachineStats.MAX_OUTPUT, (long) energy.maxOutput());
        var definition = new MachineDefinition(id, slots, new MachineStats(values), acceptsEnergy,
            suppliesEnergy, pushEnergy, logic, modifiers, tanks, mainTabIcon);
        var entry = registry.addMachine(this, definition, properties, blockFactory, customModel, wrenchSupport);
        markSubmitted();
        return entry;
    }
}
