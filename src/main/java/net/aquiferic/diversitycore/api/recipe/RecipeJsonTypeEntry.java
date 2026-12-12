package net.aquiferic.diversitycore.api.recipe;

import java.util.Objects;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A native recipe type with a factory for its specialized JSON builder. */
public record RecipeJsonTypeEntry<T extends Recipe<?>, B extends RecipeJsonBuilder<B>>(
        RecipeTypeEntry<T> nativeEntry, Function<Identifier, B> builderFactory) {
    public RecipeJsonTypeEntry {
        Objects.requireNonNull(nativeEntry, "nativeEntry");
        Objects.requireNonNull(builderFactory, "builderFactory");
    }

    public DeferredHolder<RecipeType<?>, RecipeType<T>> type() {
        return nativeEntry.type();
    }

    public DeferredHolder<RecipeSerializer<?>, RecipeSerializer<T>> serializer() {
        return nativeEntry.serializer();
    }

    public B builder() {
        var id = serializer().getId();
        var builder = Objects.requireNonNull(builderFactory.apply(id), "Recipe JSON builder");
        if (!id.equals(builder.serializerId())) {
            throw new IllegalStateException("Expected recipe JSON builder for " + id + ", got " + builder.serializerId());
        }
        return builder;
    }
}
