package net.aquiferic.diversitycore.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.aquiferic.diversitycore.api.datapack.GuidebookElement;
import net.aquiferic.diversitycore.api.datapack.GuidebookStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/** Measure once per page change. All coordinates here are relative to the scrolling content area. */
final class GuidebookElements {
    private record Block(int y, int width, int height, int inset, int border, int borderColor, int background,
                         int ink, String align, int lineHeight, List<FormattedCharSequence> lines,
                         ItemStack item, GuidebookImage image, int size, RecipeView recipe, Button link,
                         GuidebookStructureView structure) {}

    private final List<Block> blocks = new ArrayList<>();
    private int height;

    GuidebookElements(List<GuidebookElement> elements, GuidebookStyle theme, int available, int ink, int heading, Font font,
                      java.util.function.Function<Identifier, GuidebookImage> images, GuidebookScreen screen) {
        for (var element : elements) {
            var style = element.resolve(theme.layout().rules());
            var values = style.values();
            var text = theme.typography();
            boolean note = element.type().equals("note");
            boolean title = element.type().equals("heading");
            boolean divider = element.type().equals("divider");
            int width = Math.clamp(style.width(available, available), 32, Math.max(32, available));
            int border = Math.min(4, style.number("border-width", 0));
            int inset = border + Math.min((width - 24) / 2 - border, style.number("padding", note ? 6 : 0));
            int inner = width - 2 * inset;
            String align = values.getOrDefault("text-align", text.align());
            int lineHeight = Math.clamp(style.number("line-height", text.lineHeight()), font.lineHeight, 48);
            int color = style.color("color", title ? heading : ink);
            int edge = style.color("border-color", 0xff000000 | theme.accent());
            int fill = style.color("background-color", divider ? edge : note ? 0x42ffffff : 0);
            var item = element.type().equals("item") ? GuidebookScreen.stack(element.reference().orElseThrow()) : ItemStack.EMPTY;
            var image = element.type().equals("image") ? images.apply(element.reference().orElseThrow()) : null;
            int size = image == null ? 0 : image.measure(inner, Math.max(1, style.number("height", 64)));
            Component label = element.text().isEmpty() && !item.isEmpty() ? item.getHoverName() : GuidebookScreen.label(element.text());
            var content = Component.empty().append(label).withStyle(s -> s
                .withBold(values.getOrDefault("font-weight", title || text.bold() ? "bold" : "normal").equals("bold"))
                .withItalic(values.getOrDefault("font-style", text.italic() ? "italic" : "normal").equals("italic")));
            List<FormattedCharSequence> lines = label.getString().isEmpty() ? List.of()
                : font.split(content, inner - (item.isEmpty() ? 0 : 20));
            var recipe = element.type().equals("recipe_view") ? new RecipeView(element.reference().orElseThrow(), element.display(), inner) : null;
            var link = element.type().equals("link") ? screen.inlineLink(element, inner, style) : null;
            var structure = element.structure().map(data -> new GuidebookStructureView(screen, data, inner,
                Math.clamp(style.number("height", 138), 48, 320))).orElse(null);
            if (structure != null) size = structure.height();
            if (link != null) lines = List.of();
            int natural = (link == null ? 0 : link.getHeight()) + (recipe == null ? 0 : recipe.height()) + Math.max(item.isEmpty() ? 0 : 16, lines.size() * lineHeight) + size + 2 * inset;
            int h = image != null || structure != null ? natural : Math.max(natural, style.number("height", divider ? 1 : element.type().equals("spacer") ? 8 : 0));
            height += style.number("margin-top", 0);
            blocks.add(new Block(height, width, h, inset, border, edge, fill, color, align, lineHeight, lines, item, image, size, recipe, link, structure));
            height += h + style.number("margin-bottom", 4);
        }
    }

    void tick() {
        for (var block : blocks) if (block.recipe != null) block.recipe.tick();
    }

    int draw(GuiGraphicsExtractor g, int x, int y, int clipTop, int clipBottom, int mouseX, int mouseY, boolean shadow) {
        var client = Minecraft.getInstance();
        var font = client.font;
        for (var b : blocks) {
            int top = y + b.y;
            int bottom = top + b.height;
            if (b.structure != null) b.structure.position(x + b.inset, top + b.inset, clipTop, clipBottom);
            if (b.link != null) {
                b.link.setX(x + b.inset);
                b.link.setY(top + b.inset);
                b.link.visible = b.link.getY() >= clipTop && b.link.getBottom() <= clipBottom;
            }
            if (bottom <= clipTop || top >= clipBottom) continue;
            int right = x + b.width;
            if (b.background != 0) g.fill(x, top, right, bottom, b.background);
            if (b.border > 0) {
                g.fill(x, top, right, top + b.border, b.borderColor);
                g.fill(x, bottom - b.border, right, bottom, b.borderColor);
                g.fill(x, top, x + b.border, bottom, b.borderColor);
                g.fill(right - b.border, top, right, bottom, b.borderColor);
            }
            int start = x + b.inset;
            int line = top + b.inset;
            if (b.structure != null) {
                b.structure.draw(g, start, line, mouseX, mouseY);
                line += b.size;
            }
            if (b.recipe != null) {
                b.recipe.draw(g, start, line, mouseX, mouseY, b.align);
                line += b.recipe.height();
            }
            if (b.image != null) {
                b.image.draw(g, start, line, right - b.inset - start, b.size, b.align);
                line += b.size;
            }
            if (!b.item.isEmpty()) {
                GuidebookScreen.drawStack(g, b.item, start, line, mouseX, mouseY);
                start += 20;
                line += Math.max(0, (16 - b.lineHeight * b.lines.size()) / 2);
            }
            for (var text : b.lines) {
                if (line >= clipBottom) break;
                if (line + b.lineHeight > clipTop) {
                    int tx = aligned(b.align, start, right - b.inset, font.width(text));
                    g.text(font, text, tx, line + (b.lineHeight - font.lineHeight) / 2, b.ink, shadow);
                }
                line += b.lineHeight;
            }
        }
        return y + height;
    }

    static int aligned(String align, int start, int end, int width) {
        return switch (align) {
            case "right" -> end - width;
            case "center" -> start + (end - start - width) / 2;
            default -> start;
        };
    }
}
