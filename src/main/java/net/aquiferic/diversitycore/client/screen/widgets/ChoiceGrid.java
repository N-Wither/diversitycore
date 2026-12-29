package net.aquiferic.diversitycore.client.screen.widgets;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.aquiferic.diversitycore.client.screen.GuiDrawing;
import net.aquiferic.diversitycore.client.screen.GuiSprites;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * A paged grid of 16px icons. The owner supplies stable values, the current selection
 * (null for none), and a confirmation callback. Keyboard focus never commits a choice.
 * Register once with addRenderableWidget, forwarding wheel events in container screens.
 * @since 0.3.6
 */
public final class ChoiceGrid<T> extends AbstractContainerWidget {
    @FunctionalInterface
    public interface Icon {
        void draw(GuiGraphicsExtractor graphics, int x, int y);
    }

    public record Entry<T>(T value, Component label, Icon icon) {
        public static <T> Entry<T> item(T value, ItemStack item) {
            return new Entry<>(value, item.getHoverName(), (g, x, y) -> g.item(item, x, y));
        }
    }

    /** Override only the drawing operations that need a custom atlas or palette. */
    public interface Skin {
        Skin DEFAULT = new Skin() {};

        default void panel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
            GuiDrawing.drawStretchedNineSlice(g, GuiSprites.PANEL, x, y, width, height);
        }

        default void button(GuiGraphicsExtractor g, int x, int y, int size, boolean selected, boolean highlighted) {
            var frame = selected || highlighted ? GuiSprites.BUTTON_ACTIVE : GuiSprites.BUTTON;
            GuiDrawing.drawStretchedNineSlice(g, frame, x, y, size, size);
            if (selected) g.outline(x + 1, y + 1, size - 2, size - 2, 0xFF865038);
        }

        default void focus(GuiGraphicsExtractor g, int x, int y, int size) {
            g.outline(x, y, size, size, 0xFF644127);
        }

        default void scrollbar(GuiGraphicsExtractor g, int x, int y, int height, int thumbTop, int thumbHeight) {
            g.fill(x, y, x + 4, y + height, 0xFFE5CFA6);
            g.fill(x, thumbTop, x + 4, thumbTop + thumbHeight, 0xFF865038);
            g.fill(x + 1, thumbTop + 1, x + 3, thumbTop + thumbHeight - 1, 0xFFF4BE56);
        }
    }

    private final Skin skin;
    private final Map<T, Button> all = new LinkedHashMap<>();
    private final List<Button> buttons = new ArrayList<>();
    private final List<Button> children = Collections.unmodifiableList(buttons);
    private final Supplier<T> selection;
    private final int columns, pageRows, spacing;
    private int firstRow, lastRow, dragOffset = -1;
    private T selected;

    public ChoiceGrid(int x, int y, int width, int columns, int pageRows, List<Entry<T>> entries,
                      Supplier<T> selection, Consumer<T> confirm) {
        this(x, y, width, columns, pageRows, entries, selection, confirm, Skin.DEFAULT);
    }

    /** Allow 16 pixels per column plus 12 pixels for a scrolling grid, or 4 if all rows fit. */
    public ChoiceGrid(int x, int y, int width, int columns, int pageRows, List<Entry<T>> entries,
                      Supplier<T> selection, Consumer<T> confirm, Skin skin) {
        super(x, y, width, 0, Component.empty());
        this.skin = Objects.requireNonNull(skin);
        Objects.requireNonNull(confirm);
        if (columns < 1 || pageRows < 1) throw new IllegalArgumentException("Grid dimensions must be positive");
        this.columns = columns;
        this.pageRows = pageRows;
        this.selection = Objects.requireNonNull(selection);
        int padding = Math.ceilDiv(entries.size(), columns) > pageRows ? 12 : 4;
        spacing = Math.min(21, (width - padding) / columns);
        if (spacing < 16) throw new IllegalArgumentException("Not enough space for the icon columns");
        for (var entry : entries) {
            var value = Objects.requireNonNull(entry.value());
            var button = Button.builder(entry.label(), b -> confirm.accept(value))
                .bounds(0, 0, spacing, spacing).build(builder -> new Button(builder) {
                    @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float tick) {
                        skin.button(g, getX(), getY(), spacing, value.equals(selected), isHoveredOrFocused());
                        if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard())
                            skin.focus(g, getX(), getY(), spacing);
                        int pad = (spacing - 16) / 2;
                        entry.icon().draw(g, getX() + pad, getY() + pad);
                    }
                });
            button.setTooltip(Tooltip.create(entry.label()));
            if (all.put(value, button) != null) throw new IllegalArgumentException("Duplicate choice " + value);
        }
        filter(value -> true, true);
    }

    @Override public List<Button> children() { return children; }
    @Override protected int contentHeight() { return height; }

    @Override public void setX(int x) {
        super.setX(x);
        layout(firstRow);
    }

    @Override public void setY(int y) {
        super.setY(y);
        layout(firstRow);
    }

    /** Keep the buttons and their identities when the available choices change. */
    public void filter(Predicate<T> include, boolean enabled) {
        buttons.clear();
        all.forEach((value, button) -> {
            button.visible = button.active = false;
            if (include.test(value)) buttons.add(button);
        });
        int rows = Math.ceilDiv(buttons.size(), columns);
        visible = rows > 0;
        active = enabled && visible;
        height = visible ? Math.min(pageRows, rows) * spacing + 8 : 0;
        lastRow = Math.max(0, rows - pageRows);
        if (!active || lastRow == 0) dragOffset = -1;
        layout(firstRow);
        syncSelection();
    }

    private void syncSelection() {
        T value = selection.get();
        if (Objects.equals(value, selected)) return;
        selected = value;
        int index = buttons.indexOf(all.get(value));
        if (index < 0) return;
        int row = index / columns;
        layout(Math.clamp(firstRow, Math.max(0, row - pageRows + 1), row));
    }

    private void layout(int row) {
        firstRow = Math.clamp(row, 0, lastRow);
        int left = getX() + (width - columns * spacing - (lastRow > 0 ? 6 : 0)) / 2;
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            int relative = i / columns - firstRow;
            button.visible = relative >= 0 && relative < pageRows;
            button.active = active && button.visible;
            if (button.visible) button.setPosition(left + i % columns * spacing, getY() + 4 + relative * spacing);
        }
        if (getFocused() instanceof Button focus && !focus.isActive()) setFocused(null);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (lastRow == 0 || sy == 0 || !isMouseOver(mx, my)) return false;
        layout(firstRow + (sy > 0 ? -1 : 1));
        return true;
    }

    /** Let a screen with no focused widget start at the current selection on the first arrow. */
    public boolean startNavigation(Screen screen, KeyEvent event) {
        if (screen.getFocused() != null || !navigate(event.key())) return false;
        screen.setFocused(this);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        return navigate(event.key()) || (isActive() && super.keyPressed(event));
    }

    private boolean navigate(int key) {
        if (!isActive() || dragOffset >= 0) return false;
        int index = buttons.indexOf(getFocused());
        if (index < 0) index = buttons.indexOf(all.get(selected));
        if (index < 0 || !buttons.get(index).visible) index = firstRow * columns;
        int row = index / columns, column = index % columns;
        switch (key) {
            case InputConstants.KEY_LEFT -> column = Math.max(0, column - 1);
            case InputConstants.KEY_RIGHT -> column = Math.min(columns - 1, column + 1);
            case InputConstants.KEY_UP -> row--;
            case InputConstants.KEY_DOWN -> row++;
            case InputConstants.KEY_PAGEUP -> row -= pageRows;
            case InputConstants.KEY_PAGEDOWN -> row += pageRows;
            default -> { return false; }
        }
        int last = buttons.size() - 1;
        row = Math.clamp(row, 0, last / columns);
        if (row < firstRow) layout(firstRow - pageRows);
        else if (row >= firstRow + pageRows) layout(firstRow + pageRows);
        // The final row may have fewer buttons than the row above it.
        setFocused(buttons.get(Math.min(row * columns + column, last)));
        return true;
    }

    private int thumbHeight() { return Math.max(6, (height - 8) * pageRows / (pageRows + lastRow)); }
    private int travel() { return height - 8 - thumbHeight(); }
    private int thumbY() { return getY() + 4 + travel() * firstRow / lastRow; }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isActive()) return false;
        if (lastRow == 0 || event.button() != InputConstants.MOUSE_BUTTON_LEFT || event.x() < getX() + width - 8 || event.x() >= getX() + width
                || event.y() < getY() + 4 || event.y() >= getY() + height - 4) return super.mouseClicked(event, doubleClick);
        int offset = (int) event.y() - thumbY();
        if (offset < 0 || offset >= thumbHeight()) {
            layout(firstRow + (offset < 0 ? -1 : 1));
            offset = (int) event.y() - thumbY();
        }
        dragOffset = Math.clamp(offset, 0, thumbHeight() - 1);
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragOffset < 0) return super.mouseDragged(event, dx, dy);
        layout((int) Math.round((event.y() - getY() - 4 - dragOffset) * lastRow / travel()));
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (dragOffset < 0) return super.mouseReleased(event);
        dragOffset = -1;
        return true;
    }

    @Override protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
        syncSelection();
        skin.panel(g, getX(), getY(), width, height);
        if (lastRow > 0) skin.scrollbar(g, getX() + width - 7, getY() + 4, height - 8, thumbY(), thumbHeight());
        for (var button : buttons) if (button.visible) button.extractRenderState(g, mx, my, tick);
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) {
        for (var button : buttons) {
            if (button.visible && button.isHoveredOrFocused()) {
                button.updateNarration(output);
                return;
            }
        }
    }
}
