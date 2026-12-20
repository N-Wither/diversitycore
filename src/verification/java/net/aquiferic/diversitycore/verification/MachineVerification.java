package net.aquiferic.diversitycore.verification;

import java.util.List;
import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.api.machine.MachineStats;
import net.aquiferic.diversitycore.api.machine.MachineStatus;
import net.aquiferic.diversitycore.api.machine.RedstoneMode;
import net.aquiferic.diversitycore.api.recipe.RecipeRegistry;
import net.aquiferic.diversitycore.api.recipe.RecipeTypeEntry;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeViewerRegistry;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.aquiferic.diversitycore.config.CommonConfig;
import net.aquiferic.diversitycore.content.block.MachineBlock;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.aquiferic.diversitycore.content.machine.FuelGenerator;
import net.aquiferic.diversitycore.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

final class MachineVerification {
    private static final String NS = "diversitycore_verification";
    static final Identifier CATEGORY = Identifier.fromNamespaceAndPath(NS, "stone_fixture");
    private static final RecipeRegistry RECIPES = new RecipeRegistry(NS);
    static final RecipeTypeEntry<FixtureRecipe> TYPE = RECIPES.registerType("stone_fixture",
        () -> new RecipeSerializer<>(SingleItemRecipe.simpleMapCodec(FixtureRecipe::new),
            SingleItemRecipe.simpleStreamCodec(FixtureRecipe::new)), true);
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, NS);
    private static final BlockPos POS = new BlockPos(2, 2, 2);
    private static MachineEntry fixture;
    static int viewerRevision;

    static void register(IEventBus bus, ContentRegistry content) {
        fixture = content.machines().create("machine_fixture")
            .input("upgrade", stack -> stack.is(Items.DIAMOND), direction -> direction == Direction.NORTH)
            .energy(e -> e.capacity(100).maxInput(100).maxOutput(100))
            .modifiers((machine, values) -> {
                values.override(MachineStats.CAPACITY, 60);
                if (machine.item("upgrade").is(Items.DIAMOND)) {
                    values.add(MachineStats.CAPACITY, 40);
                    values.multiply(MachineStats.CAPACITY, 2);
                }
            })
            .logic(() -> context -> {})
            .wrenchSupport(false)
            .texture("minecraft:block/stone")
            .register();

        RECIPES.register(bus);
        RecipeViewerRegistry.registerNative(new RecipeViewerRegistry.Category(CATEGORY, Component.literal("Fixture"),
            () -> fixture.item().get().getDefaultInstance()), TYPE,
            (level, recipe) -> new RecipeDisplay(recipe.id().identifier(),
                List.of(new RecipeDisplay.Slot(RecipeDisplay.Role.INPUT, new ItemStack(Items.STONE)),
                    new RecipeDisplay.Slot(RecipeDisplay.Role.OUTPUT, recipe.value().assemble(new SingleRecipeInput(new ItemStack(Items.STONE))))),
                List.of(Component.literal("Revision " + viewerRevision))));
        var immersion = FUNCTIONS.register("immersion", () -> MachineVerification::immersion);
        var generation = FUNCTIONS.register("machine_fuel_generator", () -> MachineVerification::fuelGenerator);
        var automation = FUNCTIONS.register("machine_automation", () -> MachineVerification::automation);
        var redstone = FUNCTIONS.register("machine_redstone", () -> MachineVerification::redstone);
        FUNCTIONS.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(NS, "machines"));
            var data = new TestData<>(env, Identifier.fromNamespaceAndPath(NS, "empty"), 100, 0, true);
            event.registerTest(immersion.getId(), new FunctionGameTestInstance(immersion.key(), data));
            event.registerTest(generation.getId(), new FunctionGameTestInstance(generation.key(), data));
            event.registerTest(automation.getId(), new FunctionGameTestInstance(automation.key(), data));
            event.registerTest(redstone.getId(), new FunctionGameTestInstance(redstone.key(), data));
        });
    }

    private static void immersion(GameTestHelper helper) {
        var level = helper.getLevel();
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, Blocks.WATER);
        var pos = helper.absolutePos(POS);
        var item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, new ItemStack(Items.WHEAT, 7));
        level.addFreshEntity(item);
        var displays = RecipeViewerRegistry.snapshot(Identifier.parse("diversitycore:immersion"), level);
        helper.assertTrue(displays.stream().anyMatch(display -> display.id().equals(Identifier.fromNamespaceAndPath(NS, "immersion_fixture"))
            && display.slots().size() == 2 && display.lines().isEmpty()
            && display.fluid().orElseThrow() == net.minecraft.world.level.material.Fluids.WATER
            && display.slots().getLast().stack().is(Items.BREAD)), "Immersion shows item, fluid and output without text");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(item.getItem().is(Items.BREAD) && item.getItem().getCount() == 7, "Convert the whole stack");
            helper.assertTrue(level.getFluidState(pos).isSource(), "Keep the water source");
            helper.succeed();
        });
    }

    private static void fuelGenerator(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.GENERATOR.block().get());
        var machine = helper.getBlockEntity(POS, MachineBlockEntity.class);
        machine.setItem(0, new ItemStack(Items.STONE));
        tick(machine);
        helper.assertValueEqual(machine.storedEnergy(), 0L, "Non-fuel produces no energy");
        helper.assertTrue(machine.getItem(0).is(Items.STONE), "Non-fuel remains in the slot");

        machine.setItem(0, new ItemStack(Items.COAL));
        for (int i = 0; i < 500; i++) tick(machine);
        helper.assertValueEqual(machine.storedEnergy(), 10_000L, "Coal fills the buffer");
        int pausedProgress = machine.progress();
        tick(machine);
        helper.assertValueEqual(machine.progress(), pausedProgress, "A full buffer pauses the fuel");
        helper.assertTrue(machine.getItem(0).isEmpty(), "One coal was ignited");

        var level = helper.getLevel();
        var restored = (MachineBlockEntity) BlockEntity.loadStatic(machine.position(), machine.state(),
            machine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        helper.assertTrue(restored != null, "Saved machine can be loaded");
        restored.setLevel(level);
        helper.assertValueEqual(restored.storedEnergy(), 10_000L, "Energy survives save/load");
        helper.assertValueEqual(restored.progress(), pausedProgress, "Progress survives save/load");
        long generated = drain(restored);
        for (int i = 500; i < 1600; i++) {
            tick(restored);
            generated += drain(restored);
        }
        helper.assertValueEqual(generated, 32_000L, "Coal yields exactly 32,000 FE");
        helper.assertValueEqual(restored.progress(), 0, "Coal fully consumed after 1600 productive ticks");

        restored.setItem(0, new ItemStack(Items.LAVA_BUCKET));
        restored.setItem(1, new ItemStack(Items.STONE));
        tick(restored);
        helper.assertTrue(restored.getItem(0).is(Items.LAVA_BUCKET), "Blocked remainder prevents ignition");
        restored.setItem(1, ItemStack.EMPTY);
        tick(restored);
        helper.assertTrue(restored.getItem(1).is(Items.BUCKET) && restored.getItem(0).isEmpty(), "Lava bucket returns a bucket");

        var displays = RecipeViewerRegistry.snapshot(FuelGenerator.CATEGORY, level);
        var coal = displays.stream().filter(display -> display.slots().getFirst().stack().is(Items.COAL)).findFirst().orElseThrow();
        helper.assertTrue(coal.lines().contains(Component.translatable("recipe.diversitycore.fuel_generator.total", 32_000L)),
            "Viewer and generator agree on coal output");
        helper.assertTrue(displays.stream().noneMatch(display -> display.slots().getFirst().stack().is(Items.STONE)),
            "Viewer excludes non-fuels");
        helper.succeed();
    }

    private static void redstone(GameTestHelper helper) {
        helper.setBlock(POS, ModBlocks.GENERATOR.block().get());
        var machine = helper.getBlockEntity(POS, MachineBlockEntity.class);
        var level = helper.getLevel();
        var signalPos = machine.position().east();
        var target = Blocks.TARGET.defaultBlockState();
        machine.setItem(0, new ItemStack(Items.COAL));
        helper.assertValueEqual(machine.redstoneMode(), RedstoneMode.LOW_SIGNAL, "Default mode");

        level.setBlock(signalPos, target, Block.UPDATE_CLIENTS);
        level.setBlock(signalPos, target.setValue(BlockStateProperties.POWER, 6), Block.UPDATE_CLIENTS);
        tick(machine);
        helper.assertTrue(machine.isEnabled(), "Low mode enables the machine at signal 6");
        helper.assertTrue(machine.storedEnergy() > 0, "Generator runs in low mode");
        long stored = machine.storedEnergy();
        int burnTicks = machine.remainingBurnTicks();

        level.setBlock(signalPos, target.setValue(BlockStateProperties.POWER, 7), Block.UPDATE_CLIENTS);
        tick(machine);
        helper.assertFalse(machine.isEnabled(), "Low mode disables the machine at signal 7");
        helper.assertValueEqual(machine.state().getValue(MachineBlock.STATUS), MachineStatus.PAUSED, "Paused block model");
        helper.assertValueEqual(machine.storedEnergy(), stored, "Disabled machine produces no energy");
        helper.assertValueEqual(machine.remainingBurnTicks(), burnTicks, "Disabled machine preserves fuel progress");

        machine.setRedstoneMode(RedstoneMode.DISABLED);
        helper.assertFalse(machine.isEnabled(), "Disabled mode ignores signal 7");
        machine.setRedstoneMode(RedstoneMode.HIGH_SIGNAL);
        tick(machine);
        helper.assertTrue(machine.isEnabled(), "High mode enables the machine at signal 7");
        helper.assertTrue(machine.storedEnergy() > stored, "Generator resumes producing energy");

        var restored = (MachineBlockEntity) BlockEntity.loadStatic(machine.position(), machine.state(),
            machine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        helper.assertValueEqual(restored.redstoneMode(), RedstoneMode.HIGH_SIGNAL, "Redstone mode survives save/load");
        level.setBlock(signalPos, target.setValue(BlockStateProperties.POWER, 6), Block.UPDATE_CLIENTS);
        helper.assertFalse(machine.isEnabled(), "High mode disables the machine at signal 6");

        var receiverPos = machine.position().west();
        level.setBlockAndUpdate(receiverPos, fixture.block().get().defaultBlockState());
        var receiver = (MachineBlockEntity) level.getBlockEntity(receiverPos);
        long energyBeforePush = machine.storedEnergy();
        int fuelBeforePush = machine.remainingBurnTicks();
        tick(machine);
        helper.assertTrue(receiver.storedEnergy() > 0, "Disabled machine still pushes stored energy");
        helper.assertValueEqual(machine.storedEnergy() + receiver.storedEnergy(), energyBeforePush,
            "Transfer does not generate energy while disabled");
        helper.assertValueEqual(machine.remainingBurnTicks(), fuelBeforePush, "Transfer does not advance fuel processing");
        helper.succeed();
    }

    private static void automation(GameTestHelper helper) {
        helper.setBlock(POS, fixture.block().get());
        var machine = helper.getBlockEntity(POS, MachineBlockEntity.class);
        var level = helper.getLevel();
        var north = level.getCapability(Capabilities.Item.BLOCK, machine.position(), Direction.NORTH);
        var east = level.getCapability(Capabilities.Item.BLOCK, machine.position(), Direction.EAST);
        var diamond = ItemResource.of(Items.DIAMOND);
        helper.assertTrue(north != null && east != null && north.isValid(0, diamond) && !east.isValid(0, diamond),
            "Only the relative front accepts the upgrade");
        level.setBlock(machine.position(), machine.state().setValue(MachineBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        helper.assertTrue(!north.isValid(0, diamond) && east.isValid(0, diamond), "Existing ports honor rotation");
        try (var tx = Transaction.openRoot()) {
            helper.assertValueEqual(east.insert(0, diamond, 1, tx), 1, "Sided inventory accepts valid input");
        }
        helper.assertTrue(machine.getItem(0).isEmpty(), "Aborted item transfer rolls back");
        try (var tx = Transaction.openRoot()) {
            east.insert(0, diamond, 1, tx);
            tx.commit();
        }
        helper.assertValueEqual(machine.stats().get(MachineStats.CAPACITY), 200L, "Override, add and multiply apply in order");
        var powerNorth = level.getCapability(Capabilities.Energy.BLOCK, machine.position(), Direction.NORTH);
        var powerEast = level.getCapability(Capabilities.Energy.BLOCK, machine.position(), Direction.EAST);
        try (var tx = Transaction.openRoot()) {
            machine.generateEnergy(150, tx);
            tx.commit();
        }
        try (var tx = Transaction.openRoot()) {
            helper.assertValueEqual(powerNorth.extract(70, tx), 70, "First side draws 70 FE");
            helper.assertValueEqual(powerEast.extract(70, tx), 30, "Another side shares the same FE/t budget");
        }
        helper.assertValueEqual(machine.storedEnergy(), 150L, "Energy and budget roll back together");
        machine.setItem(0, ItemStack.EMPTY);
        helper.assertValueEqual(machine.stats().get(MachineStats.CAPACITY), 60L, "Removing the upgrade lowers effective capacity");
        try (var tx = Transaction.openRoot()) {
            helper.assertValueEqual(powerNorth.insert(1, tx), 0, "Over-capacity storage rejects input");
            helper.assertValueEqual(powerEast.extract(100, tx), 100, "Retained energy remains extractable");
            tx.commit();
        }
        helper.assertValueEqual(machine.storedEnergy(), 50L, "Capacity change does not void energy");

        var input = new SingleRecipeInput(new ItemStack(Items.STONE));
        var recipe = level.getServer().getRecipeManager().getRecipeFor(TYPE.type().get(), input, level).orElseThrow();
        helper.assertTrue(recipe.value().assemble(input).is(Items.EMERALD), "Fixture loaded through its registered native serializer");
        helper.assertValueEqual(RecipeViewerRegistry.snapshot(CATEGORY, level).size(), 1, "Native recipe maps to a viewer display");
        var recipeMap = level.getServer().getRecipeManager().recipeMap();
        var taggedKey = ResourceKey.create(Registries.RECIPE,
            Identifier.fromNamespaceAndPath(NS, "native/output_tag"));
        var tagged = (SingleItemRecipe) recipeMap.byKey(taggedKey).value();
        var chosen = tagged.assemble(input);
        var priority = CommonConfig.recipeOutputModPriority();
        var preferredNamespace = priority.stream().filter(id -> id.equals("minecraft") || id.equals("diversitycore"))
            .findFirst().orElse("diversitycore");
        var preferredItem = preferredNamespace.equals("minecraft")
            ? Items.FLINT : ModBlocks.GENERATOR.item().get();
        helper.assertValueEqual(chosen.getItem(), preferredItem, "Recipe tag output respects mod priority and ID ordering");
        helper.assertValueEqual(chosen.getCount(), 2, "Recipe tag output preserves the declared count");
        var missingKey = ResourceKey.create(Registries.RECIPE,
            Identifier.fromNamespaceAndPath(NS, "native/missing_output_tag"));
        helper.assertTrue(recipeMap.byKey(missingKey) == null, "A missing output tag skips only its recipe");
        helper.succeed();
    }

    private static void tick(MachineBlockEntity machine) {
        MachineBlockEntity.serverTick(machine.serverLevel(), machine.position(), machine.state(), machine);
    }

    private static long drain(MachineBlockEntity machine) {
        long amount = machine.storedEnergy();
        try (var tx = Transaction.openRoot()) {
            machine.consumeEnergy(amount, tx);
            tx.commit();
        }
        return amount;
    }

    static final class FixtureRecipe extends SingleItemRecipe {
        FixtureRecipe(Recipe.CommonInfo info, Ingredient input, ItemStackTemplate result) { super(info, input, result); }
        @Override public String group() { return ""; }
        @Override public RecipeType<FixtureRecipe> getType() { return TYPE.type().get(); }
        @Override public RecipeSerializer<FixtureRecipe> getSerializer() { return TYPE.serializer().get(); }
        @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.STONECUTTER; }
    }
}
