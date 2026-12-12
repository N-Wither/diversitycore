package net.aquiferic.diversitycore.api.recipe;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Native type and serializer handles registered under the same identifier. */
public record RecipeTypeEntry<T extends Recipe<?>>(DeferredHolder<RecipeType<?>, RecipeType<T>> type,
        DeferredHolder<RecipeSerializer<?>, RecipeSerializer<T>> serializer) {
    /** Starts a generic JSON builder using this entry's serializer ID. */
    public RecipeJsonBuilder<?> builder() {
        return RecipeJsonBuilder.create(serializer.getId());
    }
}
