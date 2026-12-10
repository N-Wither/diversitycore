package net.aquiferic.diversitycore.api.recipe;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.worldgen.BootstrapContextAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;

/** Declares an instance of a native custom recipe for data generation. */
public final class CustomRecipeDeclaration<T extends Recipe<?>> extends RecipeDeclaration<CustomRecipeDeclaration<T>> {
    private final RecipeTypeEntry<T> definition;
    private final Function<? super BootstrapContextAccess, ? extends T> factory;

    CustomRecipeDeclaration(RecipeRegistry registry, Identifier id, RecipeTypeEntry<T> definition,
            Function<? super BootstrapContextAccess, ? extends T> factory) {
        super(registry, id);
        this.definition = Objects.requireNonNull(definition, "recipe type");
        this.factory = Objects.requireNonNull(factory, "recipe factory");
    }

    @Override protected CustomRecipeDeclaration<T> self() { return this; }
    @Override void validate() {}

    @Override
    void build(RecipeOutput output) {
        var recipe = Objects.requireNonNull(factory.apply(output), "Custom recipe factory returned null");
        if (recipe.getType() != definition.type().get() || recipe.getSerializer() != definition.serializer().get()) {
            throw invalid("Expected recipe type and serializer " + definition.type().getId());
        }
        output(output).accept(key(), recipe, explicitAdvancement(output));
    }
}
