package net.aquiferic.diversitycore.util;

import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProviders;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;

/**
 * Quickly converts primitive values to other types.
 */
public final class QS {
    private QS() {
    }

    /**
     * Creates an item tag from a fully qualified ID such as {@code c:tools/wrench}.
     *
     * @throws IllegalArgumentException if the ID is null, malformed, or contains unsafe path segments
     */
    public static TagKey<Item> itt(String tag) {
        return TagKey.create(Registries.ITEM, TagValidator.parse(tag));
    }

    /**
     * Validates an existing item tag, including its registry and identifier.
     *
     * @throws IllegalArgumentException if the key is null, belongs to another registry, or has an invalid ID
     */
    public static TagKey<Item> itt(TagKey<Item> tag) {
        return TagValidator.validate(tag, Registries.ITEM);
    }

    /**
     * Creates a block tag from a fully qualified ID such as {@code minecraft:mineable/pickaxe}.
     *
     * @throws IllegalArgumentException if the ID is null, malformed, or contains unsafe path segments
     */
    public static TagKey<Block> blt(String tag) {
        return TagKey.create(Registries.BLOCK, TagValidator.parse(tag));
    }

    /**
     * Validates an existing block tag, including its registry and identifier.
     *
     * @throws IllegalArgumentException if the key is null, belongs to another registry, or has an invalid ID
     */
    public static TagKey<Block> blt(TagKey<Block> tag) {
        return TagValidator.validate(tag, Registries.BLOCK);
    }

    /** Parses a general identifier using Minecraft's default namespace when one is omitted. */
    public static Identifier idt(String path) {
        return Identifier.parse(path);
    }
    public static Identifier idt(String namespace, String path) {
        return  Identifier.fromNamespaceAndPath(namespace, path);
    }

    /** Creates a CookingFuel component. */
    public static CookingFuel cf(int time) {
        return new CookingFuel(new ResolvableInt.Constant(time), ResolvableFloat.fromKey(ContextFloatProviders.COOKING_DEFAULT_SPEED_MULTIPLIER));
    }

    /** Creates a FoodProperties instance. */
    public static FoodProperties fp(int nutrition, double saturationModifier) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationModifier((float) saturationModifier).build();
    }
}
