package net.aquiferic.diversitycore.client.screen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Persistent search and tree state, independent of the body's page number and scroll offset. */
final class GuidebookSidebar {
    private record Row(GuidebookChapter group, GuidebookChapter.Entry entry, Component label) {}

    private final GuidebookDefinition book;
    private final Set<Identifier> favorites;
    private boolean favoritesOpen;
    private static final GuidebookChapter FAVORITES = new GuidebookChapter(
        Identifier.parse("diversitycore:favorites"), "@screen.diversitycore.guidebook.favorites", List.of());
    private final Consumer<AbstractWidget> add;
    private final Consumer<AbstractWidget> remove;
    private final BiConsumer<GuidebookChapter, GuidebookChapter.Entry> select;
    private final Set<Identifier> expanded = new HashSet<>();
    private final List<Row> rows = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();
    private final GuidebookElement.Style panel;
    private final GuidebookElement.Style searchStyle;
    private GuidebookChapter.Entry selected;
    private String query = "";
    private int x, y, width, height, step, capacity, offset;
    private EditBox search;

    GuidebookSidebar(GuidebookDefinition book, Set<Identifier> favorites, Consumer<AbstractWidget> add, Consumer<AbstractWidget> remove,
                     BiConsumer<GuidebookChapter, GuidebookChapter.Entry> select) {
        this.book = book;
        this.favorites = favorites;
        this.add = add;
        this.remove = remove;
        this.select = select;
        panel = book.layout().rule("panel", "sidebar", "");
        searchStyle = book.layout().rule("input", "search", "");
    }

    int mount(int x, int y, int available, int height, GuidebookChapter chapter, GuidebookChapter.Entry entry) {
        this.x = x;
        this.y = y;
        this.width = Math.clamp(panel.width(available, available * 30 / 100), 86, Math.max(86, available - 156));
        this.height = height;
        step = Math.clamp(book.layout().rowHeight() + book.layout().rowGap(), 18, 32);
        capacity = Math.max(1, (height - 32) / step);
        boolean reveal = selected != entry;
        selected = entry;
        if (reveal && chapter != null) expanded.add(chapter.id());
        var hint = Component.translatable("screen.diversitycore.guidebook.search");
        search = new EditBox(Minecraft.getInstance().font, x + 12, y + 11, width - 24, 12, hint);
        search.setMaxLength(100);
        search.setBordered(false);
        search.setTextShadow(false);
        search.setTextColor(searchStyle.color("color", 0xff263b38));
        search.setHint(hint.withColor(0x66716e));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            offset = 0;
            filter(false);
        });
        add.accept(search);
        buttons.clear();
        filter(reveal);
        return x + width;
    }

    void reset() {
        query = "";
        offset = 0;
        selected = null;
        expanded.clear();
        favoritesOpen = false;
    }

    void favoritesChanged() {
        if (query.isBlank()) filter(false);
    }

    private void filter(boolean reveal) {
        rows.clear();
        String key = query.strip().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) {
            var saved = new ArrayList<Row>();
            for (var group : book.chapters()) {
                for (var entry : group.entries()) {
                    if (favorites.contains(entry.id())) saved.add(new Row(group, entry, GuidebookScreen.label(entry.title())));
                }
            }
            rows.add(new Row(FAVORITES, null, Component.literal("★ ").append(GuidebookScreen.label(FAVORITES.title()))
                .append(" (" + saved.size() + ")")));
            if (favoritesOpen) rows.addAll(saved);
        }
        for (var group : book.chapters()) {
            var name = GuidebookScreen.label(group.sidebarTitle().isBlank() ? group.title() : group.sidebarTitle());
            boolean matches = name.getString().toLowerCase(Locale.ROOT).contains(key)
                || GuidebookScreen.label(group.title()).getString().toLowerCase(Locale.ROOT).contains(key);
            int index = rows.size();
            rows.add(new Row(group, null, name));
            if (key.isEmpty() && !expanded.contains(group.id())) continue;
            for (var entry : group.entries()) {
                var title = GuidebookScreen.label(entry.title());
                if (matches || title.getString().toLowerCase(Locale.ROOT).contains(key)) {
                    if (reveal && entry == selected && !(favoritesOpen && favorites.contains(entry.id())) && (rows.size() < offset || rows.size() >= offset + capacity)) {
                        offset = Math.max(index, rows.size() - capacity + 1);
                    }
                    rows.add(new Row(group, entry, title));
                }
            }
            if (!matches && rows.size() == index + 1) rows.removeLast();
        }
        refresh();
    }

    private void refresh() {
        buttons.forEach(remove);
        buttons.clear();
        offset = Math.clamp(offset, 0, Math.max(0, rows.size() - capacity));
        for (int i = offset; i < Math.min(offset + capacity, rows.size()); i++) {
            var row = rows.get(i);
            int indent = row.entry == null ? 5 : 12;
            var button = new TreeButton(row, x + indent, y + 29 + (i - offset) * step, width - indent - 7, step - 2);
            buttons.add(button);
            add.accept(button);
        }
    }

    boolean scroll(double mx, double my, double delta) {
        if (mx < x || mx >= x + width || my < y || my >= y + height || delta == 0) return false;
        int next = Math.clamp(offset - (int) Math.signum(delta), 0, Math.max(0, rows.size() - capacity));
        if (next != offset) {
            offset = next;
            refresh();
        }
        return true;
    }

    private void choose(Row row) {
        if (row.group == FAVORITES) {
            favoritesOpen = !favoritesOpen;
            filter(false);
        } else if (row.entry != null) {
            select.accept(row.group, row.entry);
        } else if (query.isBlank() && expanded.remove(row.group.id())) {
            filter(false);
        } else if (!row.group.entries().isEmpty()) {
            expanded.add(row.group.id());
            var first = rows.stream().filter(r -> r.group == row.group && r.entry != null).findFirst()
                .map(Row::entry).orElse(row.group.entries().getFirst());
            filter(false);
            select.accept(row.group, first);
        }
    }

    void draw(GuiGraphicsExtractor g) {
        g.fill(x, y, x + width, y + height, panel.color("background-color", 0xfff2f2ed));
        g.fill(x + width - 1, y, x + width, y + height, panel.color("border-color", 0xff65706a));
        g.fill(x + 5, y + 5, x + width - 6, y + 25, search.isFocused() ? 0xff326446 : searchStyle.color("border-color", 0xff919c94));
        g.fill(x + 6, y + 6, x + width - 7, y + 24, searchStyle.color("background-color", 0xffffffff));
        if (rows.isEmpty()) {
            g.text(Minecraft.getInstance().font, Component.translatable("screen.diversitycore.guidebook.empty"), x + 9, y + 34, 0xff626b65, false);
        } else if (rows.size() > capacity) {
            int length = capacity * step;
            int h = Math.max(8, length * capacity / rows.size());
            int start = y + 29 + (length - h) * offset / (rows.size() - capacity);
            g.fill(x + width - 5, start, x + width - 3, start + h, 0xff79847f);
        }
    }

    private static ItemStack icon(GuidebookChapter.Entry entry) {
        for (var page : entry.pages()) {
            if (page.result().isPresent()) return GuidebookScreen.stack(page.result().get());
            if (page.type().equals("item") || page.type().equals("block")) {
                return page.reference().map(GuidebookScreen::stack).orElse(ItemStack.EMPTY);
            }
            for (var element : page.elements()) {
                if (element.type().equals("item")) return GuidebookScreen.stack(element.reference().orElseThrow());
            }
        }
        return ItemStack.EMPTY;
    }

    private static boolean dark(int rgb) {
        return (rgb >> 16 & 255) * 299 + (rgb >> 8 & 255) * 587 + (rgb & 255) * 114 < 135000;
    }

    private final class TreeButton extends Button.Plain {
        private final Row row;
        private final ItemStack icon;
        private final int accent;
        private final GuidebookElement.Style rule;

        TreeButton(Row row, int x, int y, int w, int h) {
            super(x, y, w, h, row.label, button -> choose(row), DEFAULT_NARRATION);
            this.row = row;
            var style = row.group.style().orElseGet(book::style);
            if (row.entry != null) style = row.entry.style().orElse(style);
            accent = 0xff000000 | style.accent();
            icon = row.entry == null ? ItemStack.EMPTY : icon(row.entry);
            rule = style.layout().rule("button", "", row.entry == null ? "category" : row.entry == selected ? "entry selected" : "entry");
            if (Minecraft.getInstance().font.width(row.label) > w - (icon.isEmpty() ? 20 : 26)) setTooltip(Tooltip.create(row.label));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            var font = Minecraft.getInstance().font;
            boolean header = row.entry == null;
            boolean current = !header && row.entry == selected;
            boolean hover = isHoveredOrFocused();
            int edge = rule.color("border-color", current || hover ? accent : header ? 0xffb3bdb5 : 0xffd7dcd5);
            int fill = rule.color("background-color", current ? accent : header ? 0xffe1e6df : 0xfffbfcf9);
            int color = rule.color("color", current && dark(fill) ? 0xffffffff : 0xff1d2b26);
            g.fill(getX(), getY(), getRight(), getBottom(), edge);
            g.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, fill);
            if (hover) g.fill(getX(), getY(), getRight(), getBottom(), current ? 0x22ffffff : 0x16000000);
            int tx = getX() + 5;
            int cy = getY() + getHeight() / 2;
            if (header) {
                g.fill(getX(), getY(), getX() + 3, getBottom(), accent);
                boolean open = row.group == FAVORITES ? favoritesOpen : expanded.contains(row.group.id()) || !query.isBlank();
                g.text(font, open ? "−" : "+", getRight() - 10, cy - 4, color, false);
            } else if (!icon.isEmpty()) {
                g.item(icon, getX() + 2, cy - 8);
                tx += 15;
            }
            int room = getRight() - tx - (header ? 12 : 3);
            String name = row.label.getString();
            if (font.width(name) > room) name = font.plainSubstrByWidth(name, room - font.width("…")) + "…";
            g.text(font, name, tx, cy - 4, color, false);
        }
    }
}
