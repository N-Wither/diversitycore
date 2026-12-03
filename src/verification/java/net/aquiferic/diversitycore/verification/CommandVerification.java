package net.aquiferic.diversitycore.verification;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.command.CommandRegistry;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CommandVerification {
    private static final String MOD_ID = "diversitycore_verification";
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS =
        DeferredRegister.create(Registries.TEST_FUNCTION, MOD_ID);
    private static final DeferredHolder<Consumer<GameTestHelper>, Consumer<GameTestHelper>> TEST =
        FUNCTIONS.register("command_registry", () -> CommandVerification::verify);
    private CommandVerification() {}

    static void register(IEventBus bus) {
        FUNCTIONS.register(bus);
        bus.addListener(CommandVerification::tests);
        new CommandRegistry().add("testutilityapi", () -> Commands.literal("testutilityapi")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(context -> 17)
            .then(Commands.literal("child").executes(context -> 23)), "testutilityalias")
            .register(NeoForge.EVENT_BUS);
    }

    private static void tests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "commands"));
        var data = new TestData<>(environment, Identifier.fromNamespaceAndPath(MOD_ID, "empty"), 100, 0, true);
        event.registerTest(TEST.getId(), new FunctionGameTestInstance(TEST.key(), data));
    }

    private static void verify(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var console = server.createCommandSourceStack().withPermission(PermissionSet.ALL_PERMISSIONS);
        var normal = console.withPermission(PermissionSet.NO_PERMISSIONS);
        try {
            helper.assertValueEqual(dispatcher.execute("testutilityapi", console), 17, "Root command");
            helper.assertValueEqual(dispatcher.execute("testutilityalias", console), 17, "Alias root");
            helper.assertValueEqual(dispatcher.execute("testutilityalias child", console), 23, "Alias child");
            helper.assertTrue(dispatcher.parse("testutilityalias child", normal).getReader().canRead(),
                "Alias preserves root permission");
            helper.succeed();
        } catch (CommandSyntaxException error) {
            helper.fail("Command registry verification failed: " + error.getMessage());
        }
    }
}
