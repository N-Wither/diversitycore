package net.aquiferic.diversitycore.util;

import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContextAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/** Creates native recipe inputs and result templates inside a recipe factory. */
public final class RecipeUtil {
    private RecipeUtil() {}

    public static Ingredient ingredient(ItemLike item) {
        return Ingredient.of(item);
    }

    public static SizedIngredient ingredient(ItemLike item, int count) {
        return ingredient(ingredient(item), count);
    }

    public static SizedIngredient ingredient(Ingredient ingredient, int count) {
        return new SizedIngredient(ingredient, count);
    }

    /** Accepts a qualified item ID or an item tag prefixed with {@code #}. */
    public static Ingredient ingredient(BootstrapContextAccess lookup, String id) {
        if (id.startsWith("#")) {
            return ingredient(lookup, QS.itt(id.substring(1)));
        }
        var key = ResourceKey.create(Registries.ITEM, TagValidator.parse(id));
        return Ingredient.of(HolderSet.direct(lookup.lookup(Registries.ITEM).getOrThrow(key)));
    }

    public static Ingredient ingredient(BootstrapContextAccess lookup, TagKey<Item> tag) {
        return Ingredient.of(lookup.lookup(Registries.ITEM).getOrThrow(QS.itt(tag)));
    }

    public static SizedIngredient ingredient(BootstrapContextAccess lookup, String id, int count) {
        return ingredient(ingredient(lookup, id), count);
    }

    public static SizedIngredient ingredient(BootstrapContextAccess lookup, TagKey<Item> tag, int count) {
        return ingredient(ingredient(lookup, tag), count);
    }

    public static ItemStackTemplate item(ItemLike item) {
        return item(item, 1);
    }

    public static ItemStackTemplate item(ItemLike item, int count) {
        return new ItemStackTemplate(item.asItem(), resultCount(count));
    }

    /** Supplies a component patch without constructing an item stack during datagen. */
    public static ItemStackTemplate item(ItemLike item, int count, DataComponentPatch components) {
        return new ItemStackTemplate(item.asItem(), resultCount(count), components);
    }

    public static ItemStackTemplate item(BootstrapContextAccess lookup, String id) {
        return item(lookup, id, 1);
    }

    public static ItemStackTemplate item(BootstrapContextAccess lookup, String id, int count) {
        var key = ResourceKey.create(Registries.ITEM, TagValidator.parse(id));
        return new ItemStackTemplate(lookup.lookup(Registries.ITEM).getOrThrow(key), resultCount(count));
    }

    /** Preserves the stack's count and data component patch. */
    public static ItemStackTemplate item(ItemStack stack) {
        return ItemStackTemplate.fromNonEmptyStack(stack, resultCount(stack.getCount()));
    }

    public static SizedFluidIngredient fluid(Fluid fluid, int millibuckets) {
        return SizedFluidIngredient.of(fluid, millibuckets);
    }

    /** Accepts a qualified fluid ID or a fluid tag prefixed with {@code #}. */
    public static SizedFluidIngredient fluid(BootstrapContextAccess lookup, String id, int millibuckets) {
        if (id.startsWith("#")) {
            return fluid(lookup, TagKey.create(Registries.FLUID, TagValidator.parse(id.substring(1))), millibuckets);
        }
        var key = ResourceKey.create(Registries.FLUID, TagValidator.parse(id));
        var holder = lookup.lookup(Registries.FLUID).getOrThrow(key);
        return new SizedFluidIngredient(FluidIngredient.of(HolderSet.direct(holder)), millibuckets);
    }

    public static SizedFluidIngredient fluid(BootstrapContextAccess lookup, TagKey<Fluid> tag, int millibuckets) {
        var holders = lookup.lookup(Registries.FLUID).getOrThrow(TagValidator.validate(tag, Registries.FLUID));
        return new SizedFluidIngredient(FluidIngredient.of(holders), millibuckets);
    }

    private static int resultCount(int count) {
        if (count < 1 || count > 99) {
            throw new IllegalArgumentException("Recipe result count must be between 1 and 99: " + count);
        }
        return count;
    }
}
