package net.aquiferic.diversitycore.client.screen;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookRecipe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** An inline recipe. Optional viewer integrations are installed only during their client runtime. */
public final class RecipeView {
    public interface Display {
        int width();
        int height();
        void draw(GuiGraphicsExtractor graphics, int x, int y, int mouseX, int mouseY);
        default void tick() {}
    }

    @FunctionalInterface
    public interface Provider {
        Optional<Display> find(Identifier recipe);
    }

    private static final Map<Identifier, Provider> PROVIDERS = new LinkedHashMap<>();

    public static void register(Identifier viewer, Provider provider) {
        PROVIDERS.put(viewer, provider);
    }

    public static void unregister(Identifier viewer) {
        PROVIDERS.remove(viewer);
    }

    private final Identifier id;
    private final int width;
    private final int height;
    private final float scale;
    private Display display;

    RecipeView(Identifier id, Optional<GuidebookRecipe> vanilla, int available) {
        this.id = id;
        width = available;
        display = vanilla.<Display>map(Vanilla::new).orElseGet(() -> lookup(id));
        scale = display == null ? 1 : Math.min(1f, (width - 8f) / display.width());
        height = display == null ? 0 : (int) Math.ceil(display.height() * scale) + 8;
    }

    private static Display lookup(Identifier id) {
        for (var provider : PROVIDERS.values()) {
            try {
                var candidate = provider.find(id).orElse(null);
                if (candidate != null && candidate.width() > 0 && candidate.height() > 0) return candidate;
            } catch (RuntimeException | LinkageError error) {
                DiversityCore.LOGGER.warn("Unable to create recipe view for {}", id, error);
            }
        }
        return null;
    }

    private Component error() {
        return Component.translatable("screen.diversitycore.guidebook.unsupported_recipe", id.toString());
    }

    int height() {
        var font = Minecraft.getInstance().font;
        return display == null ? Math.max(height, font.split(error(), width - 8).size() * font.lineHeight + 10) : height;
    }

    void tick() {
        if (display != null) {
            try {
                display.tick();
            } catch (RuntimeException | LinkageError error) {
                failed(error);
            }
        }
    }

    private void failed(Throwable error) {
        DiversityCore.LOGGER.warn("Failed to render guidebook recipe {}", id, error);
        display = null;
    }

    void draw(GuiGraphicsExtractor g, int x, int y, int mouseX, int mouseY, String align) {
        if (display != null) {
            int left = GuidebookElements.aligned(align, x + 4, x + width - 4, (int) (display.width() * scale));
            g.pose().pushMatrix();
            try {
                if (scale == 1) display.draw(g, left, y + 4, mouseX, mouseY);
                else {
                    g.pose().translate(left, y + 4).scale(scale);
                    display.draw(g, 0, 0, (int) ((mouseX - left) / scale), (int) ((mouseY - y - 4) / scale));
                }
                return;
            } catch (RuntimeException | LinkageError error) {
                failed(error);
            } finally {
                g.pose().popMatrix();
            }
        }
        g.fill(x, y, x + width, y + height(), 0xffffe5de);
        g.textWithWordWrap(Minecraft.getInstance().font, error(), x + 4, y + 5, width - 8, 0xff902c20, false);
    }

    private static final class Vanilla implements Display {
        private final ItemStack[] inputs;
        private final ItemStack result;
        private final ItemStack station;
        private final Component label;
        private final int rows;

        Vanilla(GuidebookRecipe recipe) {
            inputs = recipe.inputs().stream().map(GuidebookScreen::stack).toArray(ItemStack[]::new);
            rows = Math.max(1, (inputs.length + 2) / 3);
            result = GuidebookScreen.stack(recipe.result());
            if (!result.isEmpty()) result.setCount(recipe.count());
            station = recipe.station().map(GuidebookScreen::stack).orElse(ItemStack.EMPTY);
            var name = station.isEmpty() ? Component.empty() : station.getHoverName().copy();
            if (recipe.duration() > 0) name.append(" · " + recipe.duration() / 20f + " s");
            label = name;
        }

        public int width() { return Math.max(100, 20 + Minecraft.getInstance().font.width(label)); }
        public int height() { return rows * 19 + (station.isEmpty() ? 0 : 20); }

        public void draw(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
            var font = Minecraft.getInstance().font;
            if (!station.isEmpty()) {
                GuidebookScreen.drawStack(g, station, x, y, mx, my);
                g.text(font, label, x + 20, y + 4, 0xff37413b, false);
                y += 20;
            }
            for (int i = 0; i < inputs.length; ++i) {
                slot(g, inputs[i], x + 19 * (i % 3), y + 19 * (i / 3), mx, my);
            }
            int outputX = x + (inputs.length == 1 ? 44 : 80);
            int center = y + (rows - 1) * 19 / 2;
            g.text(font, "→", outputX - 16, center + 5, 0xff404040, false);
            slot(g, result, outputX, center, mx, my);
        }

        private void slot(GuiGraphicsExtractor g, ItemStack item, int x, int y, int mx, int my) {
            g.fill(x, y, x + 18, y + 18, 0xff9ba29a);
            g.fill(x + 1, y + 1, x + 17, y + 17, 0xffe8ebe6);
            GuidebookScreen.drawStack(g, item, x + 1, y + 1, mx, my);
        }
    }
}
