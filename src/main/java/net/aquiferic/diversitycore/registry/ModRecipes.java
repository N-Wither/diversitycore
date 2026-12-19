package net.aquiferic.diversitycore.registry;

/** Declare production recipes here using ModRegistries.RECIPES. */
public final class ModRecipes {
    private ModRecipes() {}
    static void init() {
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
