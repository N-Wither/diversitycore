package net.aquiferic.diversitycore.content.machine;

import java.util.ArrayList;
import java.util.List;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.machine.MachineContext;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.api.machine.MachineLogic;
import net.aquiferic.diversitycore.api.machine.MachineStatus;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class FuelGenerator implements MachineLogic {
    public static final Identifier POWER = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "generation_rate");
    public static final Identifier CATEGORY = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "fuel_generator");
    public static final int BASE_POWER = 20;
    public static final String FUEL_SLOT = "fuel";
    public static final String REMAINDER_SLOT = "remainder";

    private int duration;
    private int remaining;
    private long power;
    private MachineStatus status = MachineStatus.IDLE;

    public static boolean hasFuelComponent(ItemStack stack) {
        return stack.has(DataComponents.COOKING_FUEL);
    }

    private static int burnTime(ItemStack fuel, LootContext context) {
        return ResolvableInt.getFromItem(fuel, DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
    }

    @Override
    public void tick(MachineContext machine) {
        if (remaining == 0) {
            status = start(machine);
        } else {
            status = burn(machine);
        }
    }

    private MachineStatus start(MachineContext machine) {
        ItemStack slotStack = machine.item(FUEL_SLOT);
        if (!hasFuelComponent(slotStack)) return MachineStatus.IDLE;
        long nextPower = machine.stats().get(POWER);
        if (nextPower == 0 || nextPower > machine.stats().energy().capacity() - machine.storedEnergy()) {
            return MachineStatus.PAUSED;
        }
        ItemStack fuel = slotStack.copyWithCount(1);
        int nextDuration = burnTime(slotStack, machine.lootContext(slotStack));
        if (nextDuration <= 0) return MachineStatus.IDLE;
        ItemStack remainder = remainder(fuel);
        ItemStack previous = machine.item(REMAINDER_SLOT);
        if (!remainder.isEmpty() && !previous.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(remainder, previous)
                    || remainder.getCount() > previous.getMaxStackSize() - previous.getCount()) {
                return MachineStatus.PAUSED;
            }
            remainder.grow(previous.getCount());
        }
        try (Transaction tx = Transaction.openRoot()) {
            if (!machine.generateEnergy(nextPower, tx)) return MachineStatus.PAUSED;
            machine.setItem(FUEL_SLOT, slotStack.copyWithCount(slotStack.getCount() - 1), tx);
            if (!remainder.isEmpty()) machine.setItem(REMAINDER_SLOT, remainder, tx);
            duration = nextDuration;
            remaining = nextDuration - 1;
            power = nextPower;
            tx.commit();
        }
        return MachineStatus.RUNNING;
    }

    private MachineStatus burn(MachineContext machine) {
        try (Transaction tx = Transaction.openRoot()) {
            if (!machine.generateEnergy(power, tx)) return MachineStatus.PAUSED;
            remaining--;
            tx.commit();
        }
        return MachineStatus.RUNNING;
    }

    private static ItemStack remainder(ItemStack fuel) {
        var template = fuel.getCraftingRemainder();
        return template == null ? ItemStack.EMPTY : template.create();
    }

    @Override public MachineStatus status() { return status; }
    @Override public int progress() { return duration == 0 ? 0 : (int) Math.ceil(1000.0 * remaining / duration); }
    @Override public boolean progressShowsFuel() { return true; }
    @Override public int remainingBurnTicks() { return remaining; }

    @Override
    public void save(ValueOutput output) {
        output.putInt("duration", duration);
        output.putInt("remaining", remaining);
        output.putLong("power", power);
    }

    @Override
    public void load(ValueInput input) {
        duration = Math.max(0, input.getIntOr("duration", 0));
        power = Math.max(0, input.getLongOr("power", 0));
        remaining = power == 0 ? 0 : Math.clamp(input.getIntOr("remaining", 0), 0, duration);
    }

    /** Uses a default generator at the overworld's shared spawn as the preview context. */
    public static List<RecipeDisplay> displays(ServerLevel level, MachineEntry entry) {
        var block = entry.block().get();
        var reference = block.newBlockEntity(level.getRespawnData().pos(), block.defaultBlockState());
        reference.setLevel(level);
        long basePower = entry.definition().baseStats().get(POWER);
        var result = new ArrayList<RecipeDisplay>();
        for (var item : BuiltInRegistries.ITEM) {
            if (!item.isEnabled(level.enabledFeatures())) continue;
            ItemStack fuel = item.getDefaultInstance().copyWithCount(1);
            var component = fuel.get(DataComponents.COOKING_FUEL);
            if (component == null) continue;
            int ticks = burnTime(fuel, reference.lootContext(fuel));
            boolean contextual = component.burnTime() instanceof ResolvableInt.Reference;
            if (ticks <= 0 && !contextual) continue;

            var slots = new ArrayList<RecipeDisplay.Slot>();
            slots.add(new RecipeDisplay.Slot(RecipeDisplay.Role.INPUT, fuel));
            ItemStack remainder = remainder(fuel);
            if (!remainder.isEmpty()) slots.add(new RecipeDisplay.Slot(RecipeDisplay.Role.OUTPUT, remainder));

            var lines = new ArrayList<Component>();
            if (ticks > 0) {
                lines.add(Component.translatable("recipe.diversitycore.fuel_generator.duration", ticks));
            }
            lines.add(Component.translatable("recipe.diversitycore.fuel_generator.power", basePower));
            if (ticks > 0) lines.add(Component.translatable("recipe.diversitycore.fuel_generator.total", ticks * basePower));
            // if (contextual) lines.add(Component.translatable("recipe.diversitycore.fuel_generator.reference"));
            var itemId = BuiltInRegistries.ITEM.getKey(item);
            var id = CATEGORY.withPath("/fuel_generator/" + itemId.getNamespace() + "/" + itemId.getPath());
            result.add(new RecipeDisplay(id, slots, lines));
        }
        return result;
    }
}
