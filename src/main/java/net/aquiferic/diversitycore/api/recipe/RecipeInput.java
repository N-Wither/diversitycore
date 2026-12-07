package net.aquiferic.diversitycore.api.recipe;

import java.util.Objects;
import net.aquiferic.diversitycore.api.registry.TagValidator;
import net.aquiferic.diversitycore.util.QS;
import net.aquiferic.diversitycore.util.RecipeUtil;
import net.minecraft.data.worldgen.BootstrapContextAccess;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/** A deferred, typed ingredient conversion. */
@FunctionalInterface
interface RecipeInput {
    Ingredient resolve(BootstrapContextAccess lookup);

    static RecipeInput of(ItemLike item) {
        Objects.requireNonNull(item, "ingredient");
        return lookup -> RecipeUtil.ingredient(item);
    }

    static RecipeInput of(TagKey<Item> tag) {
        var checked = QS.itt(tag);
        return lookup -> RecipeUtil.ingredient(lookup, checked);
    }

    static RecipeInput of(Ingredient ingredient) {
        Objects.requireNonNull(ingredient, "ingredient");
        return lookup -> ingredient;
    }

    static RecipeInput of(String id) {
        Objects.requireNonNull(id, "ingredient");
        if (id.startsWith("#")) return of(QS.itt(id.substring(1)));
        var identifier = TagValidator.parse(id);
        return lookup -> RecipeUtil.ingredient(lookup, identifier.toString());
    }
}
