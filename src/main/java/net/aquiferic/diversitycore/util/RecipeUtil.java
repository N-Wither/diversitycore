package net.aquiferic.diversitycore.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Objects;
import java.util.function.Consumer;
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

    public static final class Json {
        public static final String OUTPUT_TAG_KEY = "diversitycore:tag";

        private Json() {}

        /** Builds the array of conditions for a recipe's {@code neoforge:conditions} field. */
        public static JsonArray condition(Consumer<Condition> configure) {
            var condition = new Condition();
            Objects.requireNonNull(configure, "configure").accept(condition);
            return condition.entries.deepCopy();
        }

        public static final class Condition {
            private final JsonArray entries = new JsonArray();

            private Condition() {}

            public Condition modLoaded(String id) {
                var condition = new JsonObject();
                condition.addProperty("type", "neoforge:mod_loaded");
                condition.addProperty("modid", Objects.requireNonNull(id, "mod ID"));
                entries.add(condition);
                return this;
            }

            /** Requires a non-empty item tag. Accepts a qualified tag ID with an optional {@code #}. */
            public Condition hasTag(String tag) {
                Objects.requireNonNull(tag, "item tag");
                return hasTag(TagKey.create(Registries.ITEM, TagValidator.parse(tag.startsWith("#") ? tag.substring(1) : tag)));
            }

            /** Requires the item tag to contain at least one entry. */
            public Condition hasTag(TagKey<Item> tag) {
                var tagEmpty = new JsonObject();
                tagEmpty.addProperty("type", "neoforge:tag_empty");
                tagEmpty.addProperty("tag", TagValidator.validate(tag, Registries.ITEM).location().toString());
                var nonEmpty = new JsonObject();
                nonEmpty.addProperty("type", "neoforge:not");
                nonEmpty.add("value", tagEmpty);
                entries.add(nonEmpty);
                return this;
            }
        }

        /** Encodes an item ID or an item tag prefixed with {@code #}. */
        public static JsonPrimitive ingredient(String id) {
            Objects.requireNonNull(id, "ingredient ID");
            TagValidator.parse(id.startsWith("#") ? id.substring(1) : id);
            return new JsonPrimitive(id);
        }

        /** Encodes a NeoForge nested sized item ingredient. */
        public static JsonObject ingredient(String id, int count) {
            return sizedIngredient(id, "count", count);
        }

        public static JsonObject item(String id) {
            return item(id, 1);
        }

        public static JsonObject item(String id, int count) {
            resultCount(count);
            JsonObject json;
            if (Objects.requireNonNull(id, "item ID").startsWith("#")) {
                json = new JsonObject();
                json.addProperty(OUTPUT_TAG_KEY, TagValidator.parse(id.substring(1)).toString());
            } else {
                json = stack(id);
            }
            if (count != 1) json.addProperty("count", count);
            return json;
        }

        /** Encodes a sized fluid ingredient using a fluid ID or a tag prefixed with {@code #}. */
        public static JsonObject fluid(String id, int millibuckets) {
            return sizedIngredient(id, "amount", millibuckets);
        }

        /** Encodes a sized fluid ingredient using a fluid tag key. */
        public static JsonObject fluid(TagKey<Fluid> tag, int millibuckets) {
            return fluid("#" + TagValidator.validate(tag, Registries.FLUID).location(), millibuckets);
        }

        /** Encodes a fluid stack template using a fluid ID and an amount in millibuckets. */
        public static JsonObject fluidStack(String id, int millibuckets) {
            var json = stack(id);
            json.addProperty("amount", positive("amount", millibuckets));
            return json;
        }

        private static JsonObject sizedIngredient(String id, String quantity, int value) {
            var json = new JsonObject();
            json.add("ingredient", ingredient(id));
            json.addProperty(quantity, positive(quantity, value));
            return json;
        }

        private static JsonObject stack(String id) {
            var json = new JsonObject();
            json.addProperty("id", TagValidator.parse(id).toString());
            return json;
        }

        private static int positive(String field, int value) {
            if (value <= 0) throw new IllegalArgumentException(field + " must be positive: " + value);
            return value;
        }
    }
}
