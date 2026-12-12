package net.aquiferic.diversitycore.config;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class CommonConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<List<? extends String>> RECIPE_OUTPUT_MOD_PRIORITY;

    static {
        var builder = new ModConfigSpec.Builder();
        RECIPE_OUTPUT_MOD_PRIORITY = builder
            .comment("Preferred item namespaces for recipe tag outputs, highest priority first.",
                "Unlisted namespaces follow the listed ones. Ties use the full item ID in lexical order.",
                "Changes take effect the next time the server loads recipes.")
            .defineListAllowEmpty(
                "recipeOutputModPriority",
                List.<String>of("diversitycore", "minecraft", "mekanism", "immersiveengineering"),
                () -> "minecraft",
                value -> value instanceof String id && id.matches("[a-z0-9_]+")
            );
        SPEC = builder.build();
    }

    private CommonConfig() {}

    public static List<String> recipeOutputModPriority() {
        return List.copyOf(SPEC.isLoaded() ? RECIPE_OUTPUT_MOD_PRIORITY.getRaw() : RECIPE_OUTPUT_MOD_PRIORITY.getDefault());
    }
}
