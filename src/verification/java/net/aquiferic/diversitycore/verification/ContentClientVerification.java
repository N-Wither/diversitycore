package net.aquiferic.diversitycore.verification;

import net.minecraft.resources.Identifier;

final class ContentClientVerification {
    static void verify(net.minecraft.client.Minecraft client) {
        var models = client.getModelManager();
        var states = models.getBlockStateModelSet();
        for (String path : java.util.List.of("lamp", "seat")) {
            var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                Identifier.parse("harbor:" + path)).orElseThrow();
            for (var state : block.getStateDefinition().getPossibleStates()) {
                if (states.get(state) == states.missingModel()) throw new AssertionError("Missing block model " + state);
            }
        }
        for (String path : java.util.List.of("pearl", "biscuit", "lamp", "seat", "wand")) {
            var key = Identifier.parse("harbor:" + path);
            if (models.getItemModel(key) == models.getItemModel(Identifier.parse("harbor:missing_test_model"))) {
                throw new AssertionError("Missing content item " + key);
            }
        }
        System.out.println("Content pack models verified");
    }
}
