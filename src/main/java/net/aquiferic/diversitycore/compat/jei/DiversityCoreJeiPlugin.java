package net.aquiferic.diversitycore.compat.jei;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeViewerRegistry;
import net.aquiferic.diversitycore.network.RecipeViewerSync;
import net.aquiferic.diversitycore.registry.ModRecipes;
import net.aquiferic.diversitycore.client.screen.RecipeView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

@JeiPlugin
public final class DiversityCoreJeiPlugin implements IModPlugin {
    private final Map<Identifier, Category> categories = new HashMap<>();
    private final Map<Identifier, List<RecipeDisplay>> published = new HashMap<>();
    private @Nullable IJeiRuntime runtime;

    public DiversityCoreJeiPlugin() {
        RecipeViewerSync.addClientListener(this::publish);
    }

    @Override
    public Identifier getPluginUid() {
        return Identifier.fromNamespaceAndPath(DiversityCore.MODID, "recipe_viewer");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        categories.clear();
        published.clear();
        for (var definition : RecipeViewerRegistry.categories()) {
            var gui = registration.getJeiHelpers().getGuiHelper();
            var category = definition.id().equals(ModRecipes.IMMERSION_ID)
                ? new ImmersionCategory(definition, gui) : new Category(definition, gui);
            categories.put(definition.id(), category);
            registration.addRecipeCategories(category);
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var category : categories.values()) {
            var station = category.definition.station().get();
            if (!station.isEmpty()) registration.addCraftingStation(category.type, station);
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        categories.forEach((id, category) -> {
            var displays = RecipeViewerSync.clientDisplays(id);
            registration.addRecipes(category.type, displays);
            published.put(id, displays);
        });
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        this.runtime = runtime;
        RecipeView.register(getPluginUid(), new JeiRecipeView(runtime));
        categories.keySet().forEach(id -> publish(id, RecipeViewerSync.clientDisplays(id)));
    }

    @Override
    public void onRuntimeUnavailable() {
        RecipeView.unregister(getPluginUid());
        runtime = null;
        published.clear();
    }

    private void publish(Identifier id, List<RecipeDisplay> displays) {
        Category category = categories.get(id);
        if (runtime == null || category == null) return;
        var old = published.getOrDefault(id, List.of());
        var previous = new java.util.HashSet<>(old);
        var next = new java.util.HashSet<>(displays);
        var removed = old.stream().filter(display -> !next.contains(display)).toList();
        var added = displays.stream().filter(display -> !previous.contains(display)).toList();
        var manager = runtime.getRecipeManager();
        if (!removed.isEmpty()) manager.hideRecipes(category.type, removed);
        if (!added.isEmpty()) {
            manager.addRecipes(category.type, added);
            manager.unhideRecipes(category.type, added);
        }
        published.put(id, displays);
    }

    private static class Category implements IRecipeCategory<RecipeDisplay> {
        private static final int TEXT_Y = 23;
        private static final int LINE_HEIGHT = 10;
        private static final int BOTTOM_PADDING = 5;
        private final RecipeViewerRegistry.Category definition;
        private final IRecipeType<RecipeDisplay> type;
        private final @Nullable IDrawable icon;

        private Category(RecipeViewerRegistry.Category definition, IGuiHelper gui) {
            this.definition = definition;
            type = IRecipeType.create(definition.id(), RecipeDisplay.class);
            var station = definition.station().get();
            icon = station.isEmpty() ? null : gui.createDrawableIngredient(VanillaTypes.ITEM_STACK, station);
        }

        @Override public IRecipeType<RecipeDisplay> getRecipeType() { return type; }
        @Override public Component getTitle() { return definition.title(); }
        @Override public int getWidth() { return 160; }
        @Override public int getHeight() { return TEXT_Y + definition.textLines() * LINE_HEIGHT + BOTTOM_PADDING; }
        @Override public @Nullable IDrawable getIcon() { return icon; }
        @Override public Identifier getIdentifier(RecipeDisplay display) { return display.id(); }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, RecipeDisplay display, IFocusGroup focus) {
            int x = 4;
            for (var slot : display.slots()) {
                var role = switch (slot.role()) {
                    case INPUT -> RecipeIngredientRole.INPUT;
                    case OUTPUT -> RecipeIngredientRole.OUTPUT;
                    case CATALYST -> RecipeIngredientRole.CRAFTING_STATION;
                };
                builder.addSlot(role, x, 3).setStandardSlotBackground().add(slot.stack());
                x += 19;
            }
        }

        @Override
        public void draw(RecipeDisplay display, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            int y = TEXT_Y;
            for (var line : display.lines()) {
                graphics.text(font, line, 3, y, 0xFF404040, false);
                y += LINE_HEIGHT;
            }
        }
    }

    private static final class ImmersionCategory extends Category {
        private final IDrawable slot;
        private final IDrawable arrow;

        ImmersionCategory(RecipeViewerRegistry.Category definition, IGuiHelper gui) {
            super(definition, gui);
            slot = gui.getSlotDrawable();
            arrow = gui.getRecipeArrow();
        }

        @Override public int getWidth() { return 138; }
        @Override public int getHeight() { return 60; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, RecipeDisplay display, IFocusGroup focus) {
            builder.addInputSlot(8, 5).setStandardSlotBackground().add(display.slots().getFirst().stack());
            builder.addInputSlot(44, 39).setStandardSlotBackground()
                .setFluidRenderer(1000, false, 16, 16).add(display.fluid().orElseThrow(), 1000);
            builder.addOutputSlot(112, 22).setOutputSlotBackground().add(display.slots().getLast().stack());
        }

        @Override
        public void draw(RecipeDisplay display, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
            // Empty frames are decorative, not extra ingredients in JEI's search index.
            slot.draw(graphics, 25, 4);
            slot.draw(graphics, 43, 4);
            arrow.draw(graphics, 78, 22);
            int ink = 0xff777777;
            graphics.fill(14, 26, 18, 49, ink);
            graphics.fill(18, 45, 39, 49, ink);
            for (int i = 0; i < 7; i++) {
                graphics.fill(33 + i, 39 + i, 37 + i, 41 + i, ink);
                graphics.fill(33 + i, 53 - i, 37 + i, 55 - i, ink);
            }
        }
    }
}
