package net.aquiferic.diversitycore.registry;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.aquiferic.diversitycore.api.recipe.RecipeRegistry;
import net.aquiferic.diversitycore.network.RecipeViewerSync;
import net.aquiferic.diversitycore.worldgen.FruitLeavesDecorator;
import net.neoforged.bus.api.IEventBus;

public final class ModRegistries {
    public static final ContentRegistry CONTENT = new ContentRegistry(DiversityCore.MODID);

    public static final RecipeRegistry RECIPES = new RecipeRegistry(DiversityCore.MODID);

    private ModRegistries() {
    }

    public static void register(IEventBus bus) {
        // Load declaration classes explicitly before binding the registries to the event bus.
        ModItems.init();
        ModBlocks.init();
        ModFluids.register(bus);
        ModMobEffects.EFFECTS.register(bus);
        ModCreativeTabs.init();
        ModRecipes.init();
        RECIPES.register(bus);
        RecipeViewerSync.register(bus);
        CONTENT.register(bus);
        ModBlockEntities.register(bus);
        ModMenus.MENUS.register(bus);
        ModCreativeTabs.TABS.register(bus);
        FruitLeavesDecorator.register(bus);
    }
}
