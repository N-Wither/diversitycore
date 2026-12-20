package net.aquiferic.diversitycore.content.recipe;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.aquiferic.diversitycore.api.recipe.RecipeJsonBuilder;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.aquiferic.diversitycore.registry.ModRecipes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** Each dropped item becomes one result on contact. The surrounding fluid is not consumed. */
public record ImmersionRecipe(Ingredient ingredient, Fluid fluid, Item result) implements Recipe<ImmersionRecipe.Input> {
    private static final MapCodec<ImmersionRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
        Ingredient.CODEC.fieldOf("ingredient").forGetter(ImmersionRecipe::ingredient),
        BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(ImmersionRecipe::fluid),
        BuiltInRegistries.ITEM.byNameCodec().fieldOf("result").forGetter(ImmersionRecipe::result)
    ).apply(instance, ImmersionRecipe::new));
    public static final RecipeSerializer<ImmersionRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, StreamCodec.composite(
        Ingredient.CONTENTS_STREAM_CODEC, ImmersionRecipe::ingredient,
        ByteBufCodecs.registry(Registries.FLUID), ImmersionRecipe::fluid,
        ByteBufCodecs.registry(Registries.ITEM), ImmersionRecipe::result,
        ImmersionRecipe::new));

    public record Input(ItemStack stack, FluidState fluid) implements RecipeInput {
        @Override public int size() { return 1; }
        @Override public ItemStack getItem(int index) {
            if (index != 0) throw new IndexOutOfBoundsException(index);
            return stack;
        }
    }

    public static final class Builder extends RecipeJsonBuilder<Builder> {
        public Builder(Identifier id) { super(id); }
        @Override protected Builder self() { return this; }
        public Builder ingredient(String id) { return field("ingredient", new JsonPrimitive(id)); }
        public Builder fluid(String id) { return field("fluid", new JsonPrimitive(id)); }
        public Builder result(String id) { return field("result", new JsonPrimitive(id)); }
    }

    @SuppressWarnings("deprecation")
    public Optional<RecipeDisplay> display(Identifier id) {
        return ingredient.items().findFirst().map(item -> new RecipeDisplay(id, List.of(
            new RecipeDisplay.Slot(RecipeDisplay.Role.INPUT, item.value().getDefaultInstance()),
            new RecipeDisplay.Slot(RecipeDisplay.Role.OUTPUT, result.getDefaultInstance())
        ), List.of(), Optional.of(fluid)));
    }

    @Override public boolean matches(Input input, Level level) {
        return ingredient.test(input.stack()) && !input.fluid().isEmpty() && fluid.isSame(input.fluid().getType());
    }
    @Override public ItemStack assemble(Input input) { return result.getDefaultInstance(); }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public String group() { return ""; }
    @Override public RecipeSerializer<ImmersionRecipe> getSerializer() { return SERIALIZER; }
    @Override public RecipeType<ImmersionRecipe> getType() { return ModRecipes.IMMERSION.type().get(); }
    @Override public PlacementInfo placementInfo() { return PlacementInfo.NOT_PLACEABLE; }
    @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.CRAFTING_MISC; }
}
