package net.aquiferic.diversitycore.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ClientConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue SHOW_FOOD_EFFECTS;

    static {
        var builder = new ModConfigSpec.Builder();
        SHOW_FOOD_EFFECTS = builder
                .comment("Show status effects and their durations in food and drink tooltips. Changes apply while in a world.")
                .define("showFoodEffects", true);
        SPEC = builder.build();
    }

    private ClientConfig() {}

    public static boolean showFoodEffects() {
        return SPEC.isLoaded() ? SHOW_FOOD_EFFECTS.getRaw() : SHOW_FOOD_EFFECTS.getDefault();
    }
}
