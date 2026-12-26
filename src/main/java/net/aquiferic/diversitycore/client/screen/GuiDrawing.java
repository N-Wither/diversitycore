package net.aquiferic.diversitycore.client.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Shared drawing helpers for the widgets texture atlas. */
public final class GuiDrawing {
    private GuiDrawing() {
    }

    public static void drawRegion(GuiGraphicsExtractor graphics, GuiSprites.Region region, int x, int y) {
        blit(graphics, x, y, region.x(), region.y(), region.width(), region.height());
    }

    /** Stretches the middle of a vertical bar while keeping both ends at their original size. */
    public static void drawVerticalBar(GuiGraphicsExtractor graphics, GuiSprites.VerticalBar bar, int x, int y, int height) {
        var slice = new GuiSprites.NineSlice(bar.region(), 0, bar.top(), 0, bar.bottom());
        drawStretchedNineSlice(graphics, slice, x, y, bar.region().width(), height);
    }

    /**
     * Keeps corners at their original size and tiles the edges and center.
     *
     * @deprecated Since 0.3.4, prefer {@link #drawStretchedNineSlice} for panels and controls.
     * Tiling submits one blit per tile and can be expensive on large surfaces.
     * Use this method only for artwork that requires a repeating pattern.
     */
    @Deprecated(since = "0.3.4", forRemoval = false)
    public static void drawNineSlice(GuiGraphicsExtractor graphics, GuiSprites.NineSlice slice, int x, int y, int width, int height) {
        renderNineSlice(graphics, GuiSprites.TEXTURE, slice, x, y, width, height, false);
    }

    /** Keeps the corners unscaled and stretches each edge and the center in one blit each. */
    public static void drawStretchedNineSlice(GuiGraphicsExtractor graphics, GuiSprites.NineSlice slice, int x, int y, int width, int height) {
        drawStretchedNineSlice(graphics, GuiSprites.TEXTURE, slice, x, y, width, height);
    }

    /** Uses a custom atlas with the same dimensions as the Core widgets atlas. */
    public static void drawStretchedNineSlice(GuiGraphicsExtractor graphics, Identifier texture, GuiSprites.NineSlice slice, int x, int y, int width, int height) {
        renderNineSlice(graphics, texture, slice, x, y, width, height, true);
    }

    private static void renderNineSlice(GuiGraphicsExtractor graphics, Identifier texture, GuiSprites.NineSlice slice,
            int x, int y, int width, int height, boolean stretch) {
        var region = slice.region();
        int centerWidth = region.width() - slice.left() - slice.right();
        int centerHeight = region.height() - slice.top() - slice.bottom();
        if (slice.left() < 0 || slice.top() < 0 || slice.right() < 0 || slice.bottom() < 0
                || centerWidth <= 0 || centerHeight <= 0) {
            throw new IllegalArgumentException("Nine-slice borders must leave a positive center region");
        }
        if (width < slice.left() + slice.right() || height < slice.top() + slice.bottom()) {
            throw new IllegalArgumentException("Panel size must fit its nine-slice borders");
        }

        int sourceY = region.y();
        int targetY = y;
        for (int row = 0; row < 3; row++) {
            int sh = row == 0 ? slice.top() : row == 1 ? centerHeight : slice.bottom();
            int h = row == 1 ? height - slice.top() - slice.bottom() : sh;
            int sourceX = region.x();
            int targetX = x;
            for (int column = 0; column < 3; column++) {
                int sw = column == 0 ? slice.left() : column == 1 ? centerWidth : slice.right();
                int w = column == 1 ? width - slice.left() - slice.right() : sw;
                if (w > 0 && h > 0) {
                    if (stretch) {
                        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, targetX, targetY,
                            sourceX, sourceY, w, h, sw, sh, GuiSprites.TEXTURE_WIDTH, GuiSprites.TEXTURE_HEIGHT);
                    } else {
                        tile(graphics, targetX, targetY, w, h, sourceX, sourceY, sw, sh);
                    }
                }
                sourceX += sw;
                targetX += w;
            }
            sourceY += sh;
            targetY += h;
        }
    }

    private static void tile(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int sourceX, int sourceY, int tileWidth, int tileHeight) {
        if (tileWidth <= 0 || tileHeight <= 0) {
            return;
        }
        for (int dy = 0; dy < height; dy += tileHeight) {
            for (int dx = 0; dx < width; dx += tileWidth) {
                // Crop the final tile to the remaining space instead of extending into adjacent sprites.
                blit(graphics, x + dx, y + dy, sourceX, sourceY,
                    Math.min(tileWidth, width - dx), Math.min(tileHeight, height - dy));
            }
        }
    }

    private static void blit(GuiGraphicsExtractor graphics, int x, int y, int sourceX, int sourceY,
            int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, GuiSprites.TEXTURE, x, y, sourceX, sourceY,
            width, height, GuiSprites.TEXTURE_WIDTH, GuiSprites.TEXTURE_HEIGHT);
    }
}
