package net.aquiferic.diversitycore.verification;

import java.util.function.Consumer;
import net.aquiferic.diversitycore.registry.ModMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

final class WarmedVerification {
    private static final String MOD_ID = "diversitycore_verification";

    private WarmedVerification() {}

    static void register(IEventBus bus) {
        var functions = DeferredRegister.<Consumer<GameTestHelper>>create(Registries.TEST_FUNCTION, MOD_ID);
        var warmed = functions.register("warmed", () -> WarmedVerification::verify);
        functions.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> {
            var environment = event.registerEnvironment(Identifier.fromNamespaceAndPath(MOD_ID, "warmed"));
            var data = new TestData<>(environment, Identifier.fromNamespaceAndPath(MOD_ID, "empty"), 20, 0, true);
            event.registerTest(warmed.getId(), new FunctionGameTestInstance(warmed.key(), data));
        });
    }

    private static void verify(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var freeze = InsideBlockEffectType.FREEZE.effect();
        freeze.accept(player);
        helper.assertValueEqual(player.getTicksFrozen(), 1, "Powder snow normally builds up freezing");

        player.addEffect(new MobEffectInstance(ModMobEffects.WARMED, 1));
        helper.assertValueEqual(player.getTicksFrozen(), 0, "Warmed clears existing freezing");
        freeze.accept(player);
        helper.assertValueEqual(player.getTicksFrozen(), 0, "Warmed prevents freezing from powder snow");

        player.baseTick();
        helper.assertFalse(player.hasEffect(ModMobEffects.WARMED), "Warmed expires after its duration");
        freeze.accept(player);
        helper.assertValueEqual(player.getTicksFrozen(), 1, "Freezing resumes after Warmed expires");
        helper.succeed();
    }
}
