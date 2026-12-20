package net.aquiferic.diversitycore.registry;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.recipe.RecipeJsonTypeEntry;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeViewerRegistry;
import net.aquiferic.diversitycore.content.recipe.ImmersionRecipe;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/** Declare production recipes here using ModRegistries.RECIPES. */
public final class ModRecipes {
    public static final Identifier IMMERSION_ID = Identifier.fromNamespaceAndPath(DiversityCore.MODID, "immersion");
    public static final RecipeJsonTypeEntry<ImmersionRecipe, ImmersionRecipe.Builder> IMMERSION =
        ModRegistries.RECIPES.registerType("immersion", () -> ImmersionRecipe.SERIALIZER, false, ImmersionRecipe.Builder::new);

    private ModRecipes() {}
    static void init() {
        RecipeViewerRegistry.register(new RecipeViewerRegistry.Category(
            IMMERSION_ID, Component.translatable("recipe.diversitycore.immersion"), Items.WATER_BUCKET::getDefaultInstance, 0),
            level -> level.getServer().getRecipeManager().recipeMap().byType(IMMERSION.type().get()).stream()
                .flatMap(holder -> holder.value().display(holder.id().identifier()).stream()).toList());
        ModRegistries.RECIPES.shapeless("manual", ModItems.MANUAL)
            .requires("#c:wrenches")
            .requires("minecraft:book")
            .register();
        ModRegistries.RECIPES.shaped("wrench", ModItems.WRENCH)
            .pattern("N N", " L ", " I ")
            .define('N', "#c:nuggets/iron")
            .define('L', "#c:leathers")
            .define('I', "#c:ingots/iron")
            .register();
        ModRegistries.RECIPES.shaped("generator", ModBlocks.GENERATOR.item())
            .pattern("IRI", "IFI", "IRI")
            .define('I', "#c:ingots/iron")
            .define('R', "minecraft:redstone")
            .define('F', "minecraft:blast_furnace")
            .register();
    }
}
