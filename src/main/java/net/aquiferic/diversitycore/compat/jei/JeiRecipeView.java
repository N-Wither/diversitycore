package net.aquiferic.diversitycore.compat.jei;

import java.util.Optional;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.client.screen.RecipeView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Resolve only visible recipes. Never expose JEI types on the common or vanilla rendering path. */
record JeiRecipeView(IJeiRuntime runtime) implements RecipeView.Provider {
    public Optional<RecipeView.Display> find(Identifier id) {
        return runtime.getRecipeManager().createRecipeCategoryLookup().get()
            .flatMap(category -> lookup(category, id).stream()).findFirst();
    }

    private <T> Optional<RecipeView.Display> lookup(IRecipeCategory<T> category, Identifier id) {
        try {
            var manager = runtime.getRecipeManager();
            var focus = runtime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
            return manager.createRecipeLookup(category.getRecipeType()).get()
                .filter(recipe -> id.equals(category.getIdentifier(recipe)) || category.getSourceRecipeIds(recipe).contains(id))
                .flatMap(recipe -> manager.createRecipeLayoutDrawable(category, recipe, focus).stream())
                .<RecipeView.Display>map(Layout::new).findFirst();
        } catch (RuntimeException | LinkageError error) {
            DiversityCore.LOGGER.debug("Skipping incompatible JEI category for {}", id, error);
            return Optional.empty();
        }
    }

    private record Layout(IRecipeLayoutDrawable<?> drawable) implements RecipeView.Display {
        public int width() { return drawable.getRectWithBorder().getWidth(); }
        public int height() { return drawable.getRectWithBorder().getHeight(); }
        public void tick() { drawable.tick(); }
        public void draw(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
            var rect = drawable.getRect();
            var border = drawable.getRectWithBorder();
            drawable.setPosition(x + rect.getX() - border.getX(), y + rect.getY() - border.getY());
            drawable.drawRecipe(g, mx, my);
            if (drawable.isMouseOver(mx, my)) drawable.drawOverlays(g, mx, my);
        }
    }
}
