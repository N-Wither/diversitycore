package net.aquiferic.diversitycore.verification;

import com.mojang.blaze3d.platform.InputConstants;
import net.aquiferic.diversitycore.api.machine.RedstoneMode;
import net.aquiferic.diversitycore.content.machine.FuelGenerator;
import net.aquiferic.diversitycore.client.screen.MachineScreen;
import net.aquiferic.diversitycore.content.blockentity.MachineBlockEntity;
import net.aquiferic.diversitycore.content.menu.MachineMenu;
import net.aquiferic.diversitycore.network.RecipeViewerSync;
import net.aquiferic.diversitycore.registry.ModBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.transfer.transaction.Transaction;

@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class MachineClientVerification {
    private static final boolean ENABLED = Boolean.getBoolean("diversitycore.verifyMachineClient");
    private static boolean started;
    private static boolean nativeRecipeReceived;
    private static boolean reloadRequested;
    private static boolean menuRequested;
    private static boolean redstoneRequested;
    private static long deadline;

    @SubscribeEvent
    public static void onRecipes(RecipesReceivedEvent event) {
        if (ENABLED && event.getRecipeTypes().contains(MachineVerification.TYPE.type().get())) {
            nativeRecipeReceived = event.getRecipeMap().byType(MachineVerification.TYPE.type().get()).size() == 1;
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        Minecraft client = Minecraft.getInstance();
        if (!started && client.isGameLoadFinished()) {
            started = true;
            deadline = System.nanoTime() + java.time.Duration.ofSeconds(90).toNanos();
            var models = client.getModelManager().getBlockStateModelSet();
            for (var state : ModBlocks.GENERATOR.block().get().getStateDefinition().getPossibleStates()) {
                if (models.get(state) == models.missingModel()) throw new AssertionError("Missing generator model " + state);
            }
            String world = "machine-verification-" + System.currentTimeMillis();
            var settings = new LevelSettings(world, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                true, WorldDataConfiguration.DEFAULT);
            client.createWorldOpenFlows().createFreshLevel(world, settings, WorldOptions.testWorldWithRandomSeed(),
                WorldPresets::createTestWorldDimensions, new TitleScreen());
        }
        if (!started) return;
        if (System.nanoTime() > deadline) throw new AssertionError("Timed out waiting for machine viewer synchronization");
        var server = client.getSingleplayerServer();
        if (server == null || client.player == null || !nativeRecipeReceived) return;
        var fuels = RecipeViewerSync.clientDisplays(FuelGenerator.CATEGORY);
        var fixture = RecipeViewerSync.clientDisplays(MachineVerification.CATEGORY);
        if (fuels.isEmpty() || fixture.isEmpty()) return;
        boolean expectJei = ModList.get().isLoaded("jei");
        if (expectJei && !MachineJeiVerification.ready()) return;
        if (reloadRequested && !fixture.getFirst().lines().contains(Component.literal("Revision 1"))) return;

        var coal = fuels.stream().filter(fuel -> fuel.slots().getFirst().stack().is(Items.COAL)).findFirst().orElseThrow();
        if (coal.lines().stream().noneMatch(line -> line.getString().contains("32000"))) {
            throw new AssertionError("Client coal display has the wrong FE total: " + coal.lines());
        }
        if (expectJei) MachineJeiVerification.verify(reloadRequested);
        if (!reloadRequested) {
            reloadRequested = true;
            server.execute(() -> {
                MachineVerification.viewerRevision = 1;
                server.reloadResources(server.getPackRepository().getSelectedIds());
            });
            return;
        }
        if (!menuRequested) {
            menuRequested = true;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var pos = player.blockPosition().above(2);
                var level = server.overworld();
                level.setBlockAndUpdate(pos, ModBlocks.GENERATOR.block().get().defaultBlockState());
                var machine = (MachineBlockEntity) level.getBlockEntity(pos);
                try (var transaction = Transaction.openRoot()) {
                    machine.generateEnergy(9980, transaction);
                    transaction.commit();
                }
                var fuel = Items.COAL.getDefaultInstance();
                fuel.set(DataComponents.COOKING_FUEL,
                    new CookingFuel(new ResolvableInt.Constant(70_001), new ResolvableFloat.Constant(1)));
                machine.setItem(0, fuel);
                MachineBlockEntity.serverTick(level, pos, machine.state(), machine);
                player.openMenu(machine);
            });
            return;
        }
        if (!(client.gui.screen() instanceof MachineScreen screen) || !(client.player.containerMenu instanceof MachineMenu menu)
                || menu.energyCapacity() != 10_000 || menu.storedEnergy() != 10_000 || menu.remainingBurnTicks() != 70_000) return;
        if (!redstoneRequested) {
            if (!menu.redstoneControl() || !menu.mainTabIcon().is(ModBlocks.GENERATOR.item().get())) {
                throw new AssertionError("Missing generator redstone control or main tab icon");
            }
            click(screen, -12, 42);
            if (!menu.redstoneTab() || menu.getSlot(0).isActive()) {
                throw new AssertionError("Redstone tab should hide the generator's slots");
            }
            click(screen, 52, 44);
            redstoneRequested = true;
            return;
        }
        if (menu.redstoneMode() != RedstoneMode.DISABLED || menu.isEnabled()) return;
        click(screen, -12, 16);
        if (menu.redstoneTab() || !menu.getSlot(0).isActive()) {
            throw new AssertionError("Main tab should restore the generator's slots");
        }
        System.out.println("Machine menu and viewer verified after login and reload (JEI installed: " + expectJei + ")");
        client.stop();
    }

    private static void click(MachineScreen screen, int x, int y) {
        var event = new MouseButtonEvent(screen.getLeftPos() + x, screen.getTopPos() + y,
            new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        if (!screen.mouseClicked(event, false)) throw new AssertionError("Machine control did not handle click");
    }
}
