package net.aquiferic.diversitycore.client.screen;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookElement;
import net.aquiferic.diversitycore.api.datapack.GuidebookFlow;
import net.aquiferic.diversitycore.network.GuidebookReadPayload;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.aquiferic.diversitycore.api.datapack.GuidebookStyle;
import net.aquiferic.diversitycore.network.GuidebookActionPayload;
import net.aquiferic.diversitycore.network.GuidebookOpenPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class GuidebookScreen extends Screen {
    @FunctionalInterface
    public interface PageRenderer {
        /** 在坐标和尺寸指定的裁剪区内绘制该页。 */
        void render(GuidebookChapter.Page page, GuiGraphicsExtractor graphics, int x, int y, int width, int height);
    }

    private static final java.util.Map<Identifier, PageRenderer> RENDERERS = new java.util.HashMap<>();
    private static final java.util.Map<Identifier, TypedRegistration<?>> TYPED_RENDERERS = new java.util.HashMap<>();

    @FunctionalInterface
    public interface TypedPageRenderer<T> {
        void render(T data, GuiGraphicsExtractor graphics, int x, int y, int width, int height);
    }

    @FunctionalInterface
    public interface TypedPageControls<T> {
        void init(T data, PageControls<T> controls);
    }

    public final class PageControls<T> {
        private final GuidebookPageTypes.Type<T> type;
        private final Location origin;
        private final Section section;

        private PageControls(GuidebookPageTypes.Type<T> type, Section section) {
            this.section = section;
            this.type = type;
            origin = location;
        }

        public int width() { return body.width() - 2 * padding; }
        public int height() { return body.height(); }

        /** 相对于正文区添加按钮。会话不可用时按钮禁用。 */
        public <A> Button addButton(Component label, int x, int y, int width, int height,
                                    GuidebookPageTypes.Action<T, A> action, A arguments) {
            if (action.type() != type) throw new IllegalArgumentException("Action is registered on a different page type");
            if (x < 0 || y < 0 || width <= 0 || height <= 0 || x > width() - width || y > height() - height) {
                throw new IllegalArgumentException("Guidebook action button exceeds the page area");
            }
            var data = action.encode(arguments).getOrThrow().toString();
            if (data.length() > GuidebookActionPayload.MAX_ARGUMENTS) throw new IllegalArgumentException("Guidebook action arguments too large");
            var button = addRenderableWidget(Button.builder(label, ignored -> {
                if (session != null && location.equals(origin) && minecraft.gui.screen() == GuidebookScreen.this) {
                    ClientPacketDistributor.sendToServer(new GuidebookActionPayload(session, origin.entry.id(), section.sourceIndex, action.id(), data));
                }
            }).bounds(body.x() + padding + x, body.y() + y, width, height).build());
            button.active = session != null;
            section.widgets.add(new InlineButton(button, y));
            return button;
        }
    }

    private record TypedRegistration<T>(GuidebookPageTypes.Type<T> type, TypedPageRenderer<T> renderer, TypedPageControls<T> controls) {
        PageRenderer bind(GuidebookScreen screen, GuidebookChapter.Page page, Section section) {
            return type.decode(page).result().map(data -> {
                controls.init(data, screen.new PageControls<>(type, section));
                return (PageRenderer) (ignored, graphics, x, y, width, height) -> renderer.render(data, graphics, x, y, width, height);
            }).orElse(null);
        }
    }

    public static <T> void registerPageRenderer(GuidebookPageTypes.Type<T> type, TypedPageRenderer<T> renderer) {
        registerPageRenderer(type, renderer, (data, controls) -> {});
    }

    /** 在客户端初始化阶段注册类型化绘制与可选操作按钮。 */
    public static <T> void registerPageRenderer(GuidebookPageTypes.Type<T> type, TypedPageRenderer<T> renderer, TypedPageControls<T> controls) {
        var registration = new TypedRegistration<>(type, java.util.Objects.requireNonNull(renderer), java.util.Objects.requireNonNull(controls));
        if (RENDERERS.containsKey(type.id()) || TYPED_RENDERERS.putIfAbsent(type.id(), registration) != null) {
            throw new IllegalArgumentException("Duplicate guidebook page renderer " + type.id());
        }
    }

    /** 在客户端初始化阶段注册扩展页类型。 */
    public static void registerPageRenderer(Identifier id, PageRenderer renderer) {
        if (TYPED_RENDERERS.containsKey(id) || RENDERERS.putIfAbsent(id, java.util.Objects.requireNonNull(renderer)) != null) {
            throw new IllegalArgumentException("Duplicate guidebook page renderer " + id);
        }
    }

    private static final int INK = 0xFF3A2B20;
    private static final int PAPER = 0xFFF3E6C6;
    private record Location(GuidebookChapter chapter, GuidebookChapter.Entry entry, int page) {}
    private record Bounds(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
        int centerX() { return x + width / 2; }
    }
    private final Identifier id;
    private final GuidebookDefinition book;
    private final UUID session;
    private GuidebookStyle style;
    private final GuidebookSidebar sidebar;
    private record InlineButton(Button button, int offset) {}
    private static final class Section {
        final GuidebookChapter.Page page;
        final int sourceIndex;
        final List<InlineButton> widgets = new ArrayList<>();
        PageRenderer renderer;
        GuidebookElements elements;
        net.minecraft.world.entity.Entity preview;
        Button link;
        Button external;

        Section(GuidebookFlow.Part part) {
            page = part.page();
            sourceIndex = part.sourceIndex();
        }
    }

    private final java.util.Map<Identifier, GuidebookImage> images = new java.util.HashMap<>();
    private List<Section> sections = List.of();
    private int sheetCount;
    private UUID readingSession;
    private Identifier lastReported;
    private GuidebookElement.Style headingStyle;
    private GuidebookElement.Style toolbarStyle;
    private int split, toolbarY, toolbarBottom;
    private int padding;
    private int ink;
    private int headingColor;
    private int paperColor;
    private final ArrayDeque<Location> backHistory = new ArrayDeque<>();
    private final ArrayDeque<Location> forwardHistory = new ArrayDeque<>();
    private Location location = new Location(null, null, 0);
    private final java.util.LinkedHashSet<Identifier> favorites = new java.util.LinkedHashSet<>();
    private Button favoriteButton;
    private String query = "";
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int scroll;
    private int maxScroll;
    private Bounds body;
    private Bounds contentsButton;
    private Identifier navigationTexture;
    private Identifier navigationHoverTexture;
    private Identifier navigationDisabledTexture;
    private long openedAt = System.nanoTime();

    private GuidebookScreen(Identifier id, GuidebookDefinition book, UUID session) {
        super(label(book.title()));
        this.id = id;
        this.book = book;
        this.session = session;
        sidebar = book.layout().sidebar() ? new GuidebookSidebar(book, favorites, this::addRenderableWidget, this::removeWidget,
            (chapter, entry) -> go(new Location(chapter, entry, 0))) : null;
        if (sidebar != null) location = firstLocation();
    }

    private Location firstLocation() {
        for (var chapter : book.chapters()) {
            if (!chapter.entries().isEmpty()) return new Location(chapter, chapter.entries().getFirst(), 0);
        }
        return new Location(null, null, 0);
    }

    private void home() {
        sidebar.reset();
        var first = firstLocation();
        if (first.equals(location)) rebuild();
        else go(first);
    }

    public static void open(GuidebookOpenPayload payload) {
        try {
            var json = JsonParser.parseString(payload.definition()).getAsJsonObject();
            UUID session = json.has("action_session") ? UUID.fromString(json.get("action_session").getAsString()) : null;
            GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, json).result()
                .ifPresent(book -> {
                    var screen = new GuidebookScreen(payload.id(), book, session);
                    if (json.has("reading_session")) {
                        screen.readingSession = UUID.fromString(json.get("reading_session").getAsString());
                    }
                    if (json.has("last_entry")) {
                        var last = Identifier.tryParse(json.get("last_entry").getAsString());
                        for (var chapter : book.chapters()) {
                            for (var entry : chapter.entries()) {
                                if (entry.id().equals(last)) {
                                    screen.location = new Location(chapter, entry, 0);
                                    screen.lastReported = last;
                                }
                            }
                        }
                    }
                    for (var value : screen.bookmarks().getProperty(payload.id().toString(), "").split(",")) {
                        var saved = Identifier.tryParse(value);
                        if (saved != null) screen.favorites.add(saved);
                    }
                    Minecraft.getInstance().gui.setScreen(screen);
                });
        } catch (RuntimeException ex) {
            DiversityCore.LOGGER.warn("Invalid guidebook snapshot {}", payload.id(), ex);
        }
    }

    @Override
    protected void init() {
        rebuild();
    }

    private void applyStyle() {
        style = book.style();
        if (location.chapter != null) style = location.chapter.style().orElse(style);
        if (location.entry != null) style = location.entry.style().orElse(style);
        ink = 0xFF000000 | style.theme().textColor().orElse(INK);
        headingColor = 0xFF000000 | style.theme().headingColor().orElse(ink);
        paperColor = 0xFF000000 | style.theme().paperColor().orElse(PAPER);
        var frame = sidebar == null ? style.layout() : book.layout();
        panelWidth = Math.min(frame.width(), width - 12);
        panelHeight = Math.min(frame.height(), height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
    }

    private Bounds region(String name, Bounds fallback, int minWidth, int minHeight) {
        var placement = style.layout().regions().get(name);
        if (placement == null) return fallback;
        int innerWidth = panelWidth - 8;
        int innerHeight = panelHeight - 8;
        int x = innerWidth * placement.x() / 100;
        int y = innerHeight * placement.y() / 100;
        int right = innerWidth * (placement.x() + placement.width()) / 100;
        int bottom = innerHeight * (placement.y() + placement.height()) / 100;
        return right - x < minWidth || bottom - y < minHeight ? fallback
            : new Bounds(left + 4 + x, top + 4 + y, right - x, bottom - y);
    }

    private void rebuild() {
        applyStyle();
        setFocused(null);
        clearWidgets();
        images.clear();
        sections = List.of();
        if (location.entry != null) {
            var sheets = GuidebookFlow.paginate(location.entry);
            sheetCount = sheets.size();
            sections = sheets.get(location.page).stream().map(Section::new).toList();
            if (readingSession != null && !location.entry.id().equals(lastReported)) {
                lastReported = location.entry.id();
                ClientPacketDistributor.sendToServer(new GuidebookReadPayload(readingSession, lastReported));
            }
        }
        contentsButton = null;
        scroll = 0;
        maxScroll = 0;
        if (sidebar != null) {
            rebuildReader();
            return;
        }
        int footer = top + panelHeight - 27;
        action("back", "‹", left + 8, footer, 18, () -> navigateHistory(backHistory, forwardHistory))
            .active = !backHistory.isEmpty();
        action("forward", "›", left + 28, footer, 18, () -> navigateHistory(forwardHistory, backHistory))
            .active = !forwardHistory.isEmpty();
        action("home", "⌂", left + 49, footer, 20, () -> go(new Location(null, null, 0)));
        favoriteButton = action("bookmark", "★", left + 71, footer, 22, this::bookmark);
        updateFavorite();
        action("close", "×", left + panelWidth - 34, footer, 24, this::onClose);
        if (location.entry != null) {
            action("previous_page", "←", left + panelWidth - 94, footer, 24, () -> turn(-1)).active = location.page > 0;
            action("next_page", "→", left + panelWidth - 64, footer, 24, () -> turn(1)).active = location.page + 1 < sheetCount;
            if (sections.stream().anyMatch(section -> section.page.type().equals("contents"))) {
                var contents = region("contents_link", new Bounds(left + 12, top + 32, panelWidth - 24, 20), 64, 14);
                contentsButton = contents;
                navigation(Component.translatable("screen.diversitycore.guidebook.contents"), contents.x(), contents.y(),
                    contents.width(), contents.height(), () -> go(new Location(null, null, 0)));
            }
            var external = externalLink();
            boolean separateLinks = panelWidth < 320 && (internalLink().isPresent() || external.isPresent());
            int linkRow = separateLinks ? footer - 22 : footer;
            int linkLeft = separateLinks ? left + 12 : left + 97;
            int defaultPageBottom = separateLinks ? linkRow - 3 : footer - 3;
            body = region("body", new Bounds(left + 8, top + 34, panelWidth - 16, defaultPageBottom - top - 34), 110, 64);
            // Keep the full 98-pixel recipe grid visible even in narrow custom regions.
            padding = Math.min(style.typography().padding(), Math.max(0, (body.width() - 98) / 2));
            internalLink().ifPresent(link -> action("internal_link", "↗", linkLeft, linkRow, 24, () -> openEntry(link)));
            external.ifPresent(uri -> action("external_link", "↗ URL", linkLeft + 29, linkRow, 46,
                () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, uri, false)));
            bindSections();
            return;
        }
        if (location.chapter == null) {
            var bounds = region("search", new Bounds(left + 12, top + 34, panelWidth - 24, 18), 64, 14);
            var search = new EditBox(font, bounds.x(), bounds.y(), bounds.width(), bounds.height(),
                Component.translatable("screen.diversitycore.guidebook.search"));
            search.setHint(Component.translatable("screen.diversitycore.guidebook.search"));
            search.setValue(query);
            search.setResponder(value -> {
                query = value;
                location = new Location(null, null, 0);
                rebuild();
                children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(this::setFocused);
            });
            addRenderableWidget(search);
        }
        var listBounds = region("list", new Bounds(left + 12, top + 56, panelWidth - 24, panelHeight - 87),
            64, style.layout().rowHeight() + style.layout().rowGap());
        if (location.chapter == null && query.isBlank()) {
            var visible = book.chapters();
            list(visible, listBounds, chapter -> label(chapter.title()), chapter -> go(new Location(chapter, null, 0)));
        } else {
            var entries = location.chapter == null
                ? book.chapters().stream().flatMap(chapter -> chapter.entries().stream())
                    .filter(entry -> label(entry.title()).getString().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
                    .toList()
                : location.chapter.entries();
            list(entries, listBounds, entry -> label(entry.title()), entry -> openEntry(entry.id()));
        }
    }

    private java.util.Optional<Identifier> internalLink() {
        return sections.stream().flatMap(s -> s.page.link().stream()).findFirst();
    }

    private java.util.Optional<java.net.URI> externalLink() {
        return sections.stream().flatMap(s -> s.page.url().stream()).flatMap(url -> httpsLink(url).stream()).findFirst();
    }

    private void bindSections() {
        boolean hasLink = false;
        boolean hasExternal = false;
        for (var section : sections) {
            bindSection(section);
            // The first link keeps the toolbar shortcut. Later links stay with their own content.
            if (section.page.link().isPresent()) {
                var target = section.page.link().orElseThrow();
                if (hasLink) {
                    book.chapters().stream().flatMap(c -> c.entries().stream()).filter(e -> e.id().equals(target))
                        .findFirst().ifPresent(e -> section.link = navigation(Component.literal("↗ ").append(label(e.title())),
                            body.x() + padding, 0, body.width() - 2 * padding, 16, () -> openEntry(target)));
                }
                hasLink = true;
            }
            var external = section.page.url().flatMap(GuidebookScreen::httpsLink);
            if (external.isPresent()) {
                if (hasExternal) {
                    var uri = external.orElseThrow();
                    section.external = navigation(Component.literal("↗ " + uri.getHost()), body.x() + padding,
                        0, body.width() - 2 * padding, 16,
                        () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, uri, false));
                }
                hasExternal = true;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        for (var section : sections) section.elements.tick();
    }

    private void bindSection(Section section) {
        var page = section.page;
        var type = Identifier.tryParse(page.type());
        var typed = TYPED_RENDERERS.get(type);
        section.renderer = typed == null ? RENDERERS.get(type) : typed.bind(this, page, section);
        if (section.renderer == null && page.type().equals("entity") && minecraft.level != null) {
            section.preview = page.reference().flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                .map(entity -> entity.create(minecraft.level, net.minecraft.world.entity.EntitySpawnReason.LOAD)).orElse(null);
            if (section.preview != null) section.preview.setId(-1);
        }
        var flow = new ArrayList<GuidebookElement>();
        if (page.isRecipe() && page.reference().isPresent()) {
            flow.add(new GuidebookElement("recipe_view", "", "recipe", "", page.reference(), GuidebookElement.Style.EMPTY,
                page.recipeDisplay()));
        }
        if (sidebar != null || page.isRecipe()) {
            if (page.reference().isPresent() && (page.type().equals("item") || page.type().equals("block"))) {
                flow.add(new GuidebookElement("item", "illustration", "preview", "", page.reference(), GuidebookElement.Style.EMPTY));
            }
            if (!page.text().isEmpty() && !page.type().equals("entity")) {
                flow.add(new GuidebookElement("text", "description", "prose", page.text(), java.util.Optional.empty(), GuidebookElement.Style.EMPTY));
            }
        }
        flow.addAll(page.elements());
        if (page.type().equals("image")) page.reference().ifPresent(this::image);
        if (page.type().equals("gallery")) page.images().forEach(this::image);
        section.elements = new GuidebookElements(flow, style, body.width() - 2 * padding, ink, headingColor, font, this::image, this);
    }

    Button structureButton(String symbol, int width, String tooltip, Runnable action) {
        var button = addRenderableWidget(new NavigationButton(0, 0, width, 18, Component.literal(symbol), action, "structure"));
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(tooltip)));
        button.visible = false;
        return button;
    }

    Button inlineLink(GuidebookElement element, int width, GuidebookElement.Style style) {
        var target = element.reference().flatMap(id -> book.chapters().stream().flatMap(c -> c.entries().stream())
            .filter(e -> e.id().equals(id)).findFirst());
        var uri = element.url().flatMap(GuidebookScreen::httpsLink);
        String fallback = target.map(GuidebookChapter.Entry::title)
            .orElseGet(() -> element.url().orElseGet(() -> element.reference().orElseThrow().toString()));
        var caption = Component.literal(element.url().isPresent() ? "↗ " : "→ ")
            .append(label(element.text().isBlank() ? fallback : element.text()));
        var button = addRenderableWidget(new NavigationButton(0, 0, width, Math.clamp(style.number("height", 18), 14, 40),
            caption, () -> {
                target.ifPresent(entry -> openEntry(entry.id()));
                uri.ifPresent(address -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, address, false));
            }, "inline-link", style));
        button.visible = false;
        button.active = target.isPresent() || uri.isPresent();
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
            element.url().orElseGet(() -> element.reference().orElseThrow().toString()))));
        return button;
    }

    private void rebuildReader() {
        int right = left + panelWidth - 2;
        split = sidebar.mount(left + 2, top + 2, panelWidth - 4, panelHeight - 4, location.chapter, location.entry);
        var layout = style.layout();
        headingStyle = layout.rule("heading", "title", "");
        toolbarStyle = layout.rule("panel", "toolbar", "");
        var content = layout.rule("panel", "body", "");
        paperColor = content.color("background-color", paperColor);
        toolbarY = top + 2 + Math.clamp(headingStyle.number("height", 25), 19, 38);
        toolbarBottom = toolbarY + Math.clamp(toolbarStyle.number("height", 23), 20, 32);
        int inset = Math.clamp(content.number("padding", style.typography().padding()), 2, 24);
        body = new Bounds(split + 2, toolbarBottom + inset, right - split - 4,
            Math.max(1, top + panelHeight - toolbarBottom - inset - 5));
        padding = Math.min(inset, Math.max(0, (body.width() - 98) / 2));
        int step = Math.clamp((right - split - 8) / 9, 16, 23);
        int y = toolbarY + (toolbarBottom - toolbarY - 16) / 2;
        int x = split + 4;
        tool("back", "‹", x, y, step - 2, 16, () -> navigateHistory(backHistory, forwardHistory))
            .active = !backHistory.isEmpty();
        tool("forward", "›", x + step, y, step - 2, 16, () -> navigateHistory(forwardHistory, backHistory))
            .active = !forwardHistory.isEmpty();
        tool("home", "⌂", x + step * 2, y, step - 2, 16, this::home);
        favoriteButton = tool("bookmark", "★", x + step * 3, y, step - 2, 16, this::bookmark);
        updateFavorite();
        tool("close", "×", right - step - 2, y, step - 2, 16, this::onClose);
        if (location.entry == null) return;
        tool("previous", "←", right - step * 3 - 2, y, step - 2, 16, () -> turn(-1)).active = location.page > 0;
        tool("next", "→", right - step * 2 - 2, y, step - 2, 16, () -> turn(1))
            .active = location.page + 1 < sheetCount;
        internalLink().ifPresent(link -> tool("link", "↗", x + step * 4, y, step - 2, 16, () -> openEntry(link)));
        externalLink().ifPresent(uri ->
            tool("external", "URL", x + step * 5, y, step - 2, 16,
                () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, uri, false)));
        bindSections();
    }

    private Button tool(String id, String symbol, int x, int y, int width, int height, Runnable action) {
        var button = addRenderableWidget(new NavigationButton(x, y, width, height, Component.literal(symbol), action, id));
        button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
            Component.translatable("screen.diversitycore.guidebook." + id)));
        return button;
    }

    private void drawReader(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int right = left + panelWidth - 2;
        int bottom = top + panelHeight - 2;
        int edge = 0xff000000 | style.accent();
        g.fill(left, top, right + 2, bottom + 2, edge);
        var resources = minecraft.getResourceManager();
        style.theme().border().filter(tex -> resources.getResource(tex).isPresent())
            .ifPresent(tex -> g.blit(tex, left, top, right + 2, bottom + 2, 0, 1, 0, 1));
        sidebar.draw(g);
        g.fill(split, top + 2, right, bottom, paperColor);
        style.theme().background().filter(tex -> resources.getResource(tex).isPresent())
            .ifPresent(tex -> g.blit(tex, split, toolbarBottom, right, bottom, 0, 1, 0, 1));
        g.fill(split, top + 2, right, toolbarY, headingStyle.color("background-color", 0x55ffffff));
        g.fill(split, toolbarY - 1, right, toolbarY, headingStyle.color("border-color", edge));
        g.fill(split, toolbarY, right, toolbarBottom - 1, toolbarStyle.color("background-color", 0x10000000));
        g.fill(split, toolbarBottom - 1, right, toolbarBottom, toolbarStyle.color("border-color", edge));
        int color = headingStyle.color("color", headingColor);
        int y = (top + 2 + toolbarY - font.lineHeight) / 2;
        int end = right - 9;
        if (location.entry != null && sheetCount > 1) {
            String count = (location.page + 1) + " / " + sheetCount;
            end -= font.width(count);
            g.text(font, count, end, y, color, false);
            end -= 8;
        }
        var heading = location.entry != null ? label(location.entry.title()) : title;
        int start = split + 10;
        var caption = Component.literal(font.plainSubstrByWidth(heading.getString(), end - start))
            .withStyle(s -> s.withBold(headingStyle.values().getOrDefault("font-weight", "bold").equals("bold")));
        int tx = GuidebookElements.aligned(headingStyle.values().getOrDefault("text-align", "left"), start, end, font.width(caption));
        g.enableScissor(start, top + 2, end, toolbarY);
        g.text(font, caption, tx, y, color, false);
        g.disableScissor();
        if (location.entry != null) extractPage(g, mouseX, mouseY);
        if (maxScroll > 0) {
            int h = Math.max(6, body.height() * body.height() / (body.height() + maxScroll));
            int sy = body.y() + (body.height() - h) * scroll / maxScroll;
            g.fill(right - 4, sy, right - 2, sy + h, edge);
        }
    }

    private <T> void list(List<T> values, Bounds bounds, java.util.function.Function<T, Component> name,
                          java.util.function.Consumer<T> select) {
        int rowHeight = style.layout().rowHeight();
        int rowStep = rowHeight + style.layout().rowGap();
        int rows = Math.max(1, bounds.height() / rowStep);
        int page = Math.min(location.page, Math.max(0, (values.size() - 1) / rows));
        location = new Location(location.chapter, location.entry, page);
        int start = page * rows;
        for (int i = start; i < Math.min(values.size(), start + rows); i++) {
            var value = values.get(i);
            navigation(name.apply(value), bounds.x(), bounds.y() + (i - start) * rowStep,
                bounds.width(), rowHeight, () -> select.accept(value));
        }
        int footer = top + panelHeight - 27;
        action("previous_page", "←", left + panelWidth - 94, footer, 24, () -> turn(-1)).active = start > 0;
        action("next_page", "→", left + panelWidth - 64, footer, 24, () -> turn(1)).active = start + rows < values.size();
    }

    private Button action(String key, String text, int x, int y, int size, Runnable callback) {
        var bounds = region(key, new Bounds(x, y, size, 20), size, 14);
        return navigation(Component.literal(text), bounds.x(), bounds.y(), bounds.width(), bounds.height(), callback);
    }

    private Button navigation(Component label, int x, int y, int width, int height, Runnable callback) {
        return addRenderableWidget(new NavigationButton(x, y, width, height, label, callback, ""));
    }

    private final class NavigationButton extends Button.Plain {
        private final GuidebookElement.Style control;
        private final String controlId;

        private NavigationButton(int x, int y, int width, int height, Component label, Runnable callback, String id) {
            this(x, y, width, height, label, callback, id, style.layout().rule("button", id, "control"));
        }

        private NavigationButton(int x, int y, int width, int height, Component label, Runnable callback,
                                 String id, GuidebookElement.Style rule) {
            super(x, y, width, height, label, button -> callback.run(), DEFAULT_NARRATION);
            this.controlId = id;
            control = rule;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            boolean highlighted = active && isHoveredOrFocused();
            Identifier stateTexture = !active ? navigationDisabledTexture : highlighted ? navigationHoverTexture : null;
            Identifier texture = stateTexture == null ? navigationTexture : stateTexture;
            if (texture == null && sidebar != null) {
                boolean saved = controlId.equals("bookmark") && location.entry != null && favorites.contains(location.entry.id());
                int text = !active ? 0x80343c39 : highlighted ? 0xffffffff : saved ? 0xffa36107 : control.color("color", ink);
                int bg = highlighted ? headingColor : control.color("background-color", 0x66ffffff);
                graphics.fill(getX(), getY(), getRight(), getBottom(), highlighted ? headingColor : control.color("border-color", 0x60455249));
                graphics.fill(getX() + 1, getY() + 1, getRight() - 1, getBottom() - 1, bg);
                var caption = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 2);
                graphics.text(font, caption, GuidebookElements.aligned(control.values().getOrDefault("text-align", "center"),
                    getX() + 1, getRight() - 1, font.width(caption)),
                    getY() + (getHeight() - font.lineHeight) / 2 + 1, text, false);
                return;
            }
            if (texture == null) {
                super.extractContents(graphics, mouseX, mouseY, delta);
                return;
            }
            graphics.blit(texture, getX(), getY(), getRight(), getBottom(), 0, 1, 0, 1);
            if (stateTexture == null && (!active || highlighted)) {
                graphics.fill(getX(), getY(), getRight(), getBottom(), active ? 0x33FFFFFF : 0x66000000);
            }
            extractDefaultLabel(graphics.textRendererForWidget(this, GuiGraphicsExtractor.HoveredTextEffects.NONE));
        }
    }

    private void openEntry(Identifier id) {
        for (var chapter : book.chapters()) {
            for (var entry : chapter.entries()) {
                if (entry.id().equals(id)) {
                    go(new Location(chapter, entry, 0));
                    return;
                }
            }
        }
    }

    private void go(Location next) {
        if (location.equals(next)) return;
        if (backHistory.size() >= 64) backHistory.removeLast();
        backHistory.push(location);
        forwardHistory.clear();
        location = next;
        rebuild();
    }

    private void navigateHistory(ArrayDeque<Location> from, ArrayDeque<Location> to) {
        if (from.isEmpty()) return;
        to.push(location);
        location = from.pop();
        rebuild();
    }

    private void turn(int delta) {
        int next = Math.max(0, location.page + delta);
        if (location.entry != null && next >= sheetCount) return;
        location = new Location(location.chapter, location.entry, next);
        rebuild();
    }

    private void updateFavorite() {
        boolean saved = location.entry != null && favorites.contains(location.entry.id());
        favoriteButton.setMessage(Component.literal(saved || location.entry == null ? "★" : "☆"));
        String hint = location.entry == null ? "restore" : saved ? "unfavorite" : "bookmark";
        favoriteButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
            Component.translatable("screen.diversitycore.guidebook." + hint)));
        favoriteButton.active = location.entry != null || !favorites.isEmpty();
    }

    private void bookmark() {
        if (location.entry == null) {
            for (var saved : favorites.reversed()) {
                if (book.chapters().stream().flatMap(c -> c.entries().stream()).anyMatch(e -> e.id().equals(saved))) {
                    openEntry(saved);
                    break;
                }
            }
            return;
        }
        var entry = location.entry.id();
        if (!favorites.remove(entry)) favorites.add(entry);
        updateFavorite();
        if (sidebar != null) sidebar.favoritesChanged();
        var values = bookmarks();
        if (favorites.isEmpty()) values.remove(id.toString());
        else values.setProperty(id.toString(), String.join(",", favorites.stream().map(Identifier::toString).toList()));
        try (var file = Files.newOutputStream(minecraft.gameDirectory.toPath().resolve("diversitycore-guidebook-bookmarks.properties"))) {
            values.store(file, "DiversityCore guidebook bookmarks");
        } catch (IOException ex) {
            DiversityCore.LOGGER.warn("Could not save guidebook bookmarks", ex);
        }
    }

    private Properties bookmarks() {
        var values = new Properties();
        var path = Minecraft.getInstance().gameDirectory.toPath().resolve("diversitycore-guidebook-bookmarks.properties");
        if (Files.isRegularFile(path)) {
            try (var file = Files.newInputStream(path)) {
                values.load(file);
            } catch (IOException | IllegalArgumentException ex) {
                DiversityCore.LOGGER.warn("Could not load guidebook bookmarks", ex);
            }
        }
        return values;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        // 每帧读取当前资源包，已打开的书也能随资源包重载切换贴图。
        var resources = minecraft.getResourceManager();
        var theme = style.theme();
        navigationTexture = theme.navigationButton().filter(texture -> resources.getResource(texture).isPresent()).orElse(null);
        navigationHoverTexture = theme.navigationHover().filter(texture -> resources.getResource(texture).isPresent()).orElse(null);
        navigationDisabledTexture = theme.navigationDisabled().filter(texture -> resources.getResource(texture).isPresent()).orElse(null);
        if (sidebar != null) {
            drawReader(graphics, mouseX, mouseY);
            super.extractRenderState(graphics, mouseX, mouseY, delta);
            return;
        }
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFF000000 | style.accent());
        theme.border().filter(texture -> resources.getResource(texture).isPresent())
            .ifPresent(texture -> graphics.blit(texture, left, top, left + panelWidth, top + panelHeight, 0, 1, 0, 1));
        graphics.fill(left + 4, top + 4, left + panelWidth - 4, top + panelHeight - 4, paperColor);
        theme.background().filter(texture -> resources.getResource(texture).isPresent()).ifPresent(texture ->
            graphics.blit(texture, left + 4, top + 4, left + panelWidth - 4, top + panelHeight - 4, 0, 1, 0, 1));
        var heading = location.entry != null ? label(location.entry.title())
            : location.chapter != null ? label(location.chapter.title()) : title;
        var headingBounds = region("heading", new Bounds(left + 31, top + 14, panelWidth - 62, font.lineHeight), 48, font.lineHeight);
        drawHeading(graphics, heading.getString(), headingBounds, headingColor);
        if (location.entry != null) extractPage(graphics, mouseX, mouseY);
        else if (location.chapter == null) {
            var icon = stack(book.icon());
            if (!icon.isEmpty()) {
                var bounds = region("icon", new Bounds(left + 12, top + 8, 16, 16), 16, 16);
                graphics.item(icon, bounds.centerX() - 8, bounds.y() + (bounds.height() - 16) / 2);
            }
            if (resources.getResource(book.cover()).isPresent()) {
                var bounds = region("cover", new Bounds(left + panelWidth - 29, top + 8, 18, 18), 8, 8);
                graphics.blit(book.cover(), bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), 0, 1, 0, 1);
            }
            String subtitle = label(book.subtitle()).getString();
            String author = label(book.author()).getString();
            if (!author.isBlank()) subtitle = subtitle.isBlank() ? author : subtitle + " · " + author;
            if (!subtitle.isBlank()) {
                var bounds = region("subtitle", new Bounds(left + 31, top + 24, panelWidth - 62, font.lineHeight), 32, font.lineHeight);
                drawHeading(graphics, subtitle, bounds, ink);
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawHeading(GuiGraphicsExtractor graphics, String text, Bounds bounds, int color) {
        graphics.centeredText(font, font.plainSubstrByWidth(text, bounds.width()), bounds.centerX(),
            bounds.y() + (bounds.height() - font.lineHeight) / 2, color);
    }

    private void extractPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int line = body.y() - scroll;
        if (mouseY < body.y() || mouseY >= body.bottom() || mouseX < body.x() || mouseX >= body.right()) {
            mouseX = mouseY = -10000;
        }
        graphics.enableScissor(body.x(), body.y(), body.right(), body.bottom());
        try {
            for (var section : sections) {
                if (section != sections.getFirst()) {
                    line += 5;
                    graphics.fill(body.x() + padding, line, body.right() - padding, line + 1, 0x30363636);
                    line += 7;
                }
                for (var widget : section.widgets) position(widget.button, line + widget.offset);
                line = extractSection(section, graphics, mouseX, mouseY, line);
                if (section.link != null) line = position(section.link, line) + 3;
                if (section.external != null) line = position(section.external, line) + 3;
            }
        } finally {
            graphics.disableScissor();
        }
        maxScroll = Math.max(0, line + scroll - body.bottom());
        scroll = Math.min(scroll, maxScroll);
    }

    private int position(Button button, int line) {
        button.setY(line);
        button.visible = line >= body.y() && line + button.getHeight() <= body.bottom();
        return line + button.getHeight();
    }

    private int extractSection(Section section, GuiGraphicsExtractor graphics, int mouseX, int mouseY, int line) {
        var page = section.page;
        int textX = body.x() + padding;
        int textWidth = body.width() - 2 * padding;
        if (section.renderer != null) {
            if (line < body.bottom() && line + body.height() > body.y()) {
                section.renderer.render(page, graphics, textX, line, textWidth, body.height());
            }
            return line + body.height();
        }
        var previewEntity = section.preview;
        if (previewEntity != null) {
            var rendererForEntity = minecraft.getEntityRenderDispatcher().getRenderer(previewEntity);
            if (rendererForEntity != null) {
                var state = rendererForEntity.createRenderState(previewEntity, 0);
                state.ageInTicks = (System.nanoTime() - openedAt) / 50_000_000F;
                state.nameTag = null;
                int size = Math.min(textWidth, Math.min(90, panelHeight / 2));
                int x = body.centerX() - size / 2;
                var rotation = new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.PI / 5);
                graphics.entity(state, size * 0.7F / Math.max(1, Math.max(state.boundingBoxHeight, state.boundingBoxWidth)),
                    new org.joml.Vector3f(0, state.boundingBoxHeight / 2, 0), rotation,
                    new org.joml.Quaternionf(), x, line, x + size, line + size);
                line += size + 6;
            }
        }
        var reference = page.reference().orElse(null);
        if (reference != null && page.type().equals("image")) {
            var picture = image(reference);
            int h = picture.measure(textWidth, Math.min(72, panelHeight / 3));
            picture.draw(graphics, textX, line, textWidth, h, "center");
            line += h + 6;
        }
        if (page.type().equals("gallery")) {
            int size = Math.clamp((textWidth - 4) / 3 - 4, 12, 72);
            int columns = Math.max(1, textWidth / (size + 5));
            int column = 0;
            for (var id : page.images()) {
                var picture = image(id);
                if (picture.error() != null) {
                    if (column != 0) line += size + 5;
                    column = 0;
                    int h = picture.measure(textWidth, size);
                    picture.draw(graphics, textX, line, textWidth, h, "left");
                    line += h + 5;
                } else {
                    int h = picture.measure(size, size);
                    if (line + size >= body.y() && line < body.bottom()) {
                        picture.draw(graphics, textX + column * (size + 5), line, size, h, "center");
                    }
                    if (++column == columns) {
                        column = 0;
                        line += size + 5;
                    }
                }
            }
            if (column != 0) line += size + 5;
        }
        if (page.type().equals("contents")) {
            if (contentsButton != null && contentsButton.y() < body.y() + 24 && contentsButton.bottom() > body.y()) {
                line += contentsButton.bottom() - body.y() + 6;
            }
            for (var chapter : book.chapters()) {
                graphics.text(font, label(chapter.title()), textX, line, ink, false);
                line += font.lineHeight + 4;
            }
        }
        if (sidebar == null && reference != null && (page.type().equals("item") || page.type().equals("block"))) {
            var stack = BuiltInRegistries.ITEM.getOptional(reference).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                graphics.item(stack, textX, line);
                if (mouseX >= textX && mouseX < textX + 16 && mouseY >= line && mouseY < line + 16) {
                    graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
                }
                line += 20;
            }
        }
        var description = Component.empty();
        if (page.type().equals("entity") || sidebar == null && !page.isRecipe()) description.append(label(page.text()));
        if (previewEntity != null && page.preview().flatMap(GuidebookChapter.EntityPreview::summary).isEmpty()) {
            if (!page.text().isEmpty()) description.append("\n");
            description.append(previewEntity.getType().getDescription());
        }
        if (page.type().equals("entity")) {
            page.preview().flatMap(GuidebookChapter.EntityPreview::summary).ifPresent(details -> {
                if (!page.text().isEmpty()) description.append("\n");
                description.append(Component.translatable(details.name())).append("\n")
                    .append(Component.translatable("screen.diversitycore.guidebook.entity_stats", details.health(), details.damage()))
                    .append("\n").append(Component.translatable(details.hostile()
                        ? "screen.diversitycore.guidebook.hostile" : "screen.diversitycore.guidebook.passive"));
            });
        }
        var typography = style.typography();
        description.withStyle(s -> s.withBold(typography.bold()).withItalic(typography.italic()));
        var lines = description.getString().isEmpty() ? List.<net.minecraft.util.FormattedCharSequence>of()
            : font.split(description, textWidth);
        for (var text : lines) {
            int x = GuidebookElements.aligned(typography.align(), textX, textX + textWidth, font.width(text));
            graphics.text(font, text, x, line, ink, typography.shadow());
            line += typography.lineHeight();
        }
        return section.elements.draw(graphics, textX, line, body.y(), body.bottom(), mouseX, mouseY, typography.shadow());
    }

    private GuidebookImage image(Identifier id) {
        return images.computeIfAbsent(id, GuidebookImage::load);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (sidebar != null && sidebar.scroll(x, y, vertical)) return true;
        var area = sidebar != null || style.layout().regions().containsKey("body") ? body : new Bounds(left, top, panelWidth, panelHeight);
        if (location.entry != null && area != null && maxScroll > 0 && x >= area.x() && x < area.right()
            && y >= area.y() && y < area.bottom()) {
            scroll = Math.clamp(scroll - (int) Math.round(vertical * 24), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    static void drawStack(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        if (stack.isEmpty()) return;
        graphics.item(stack, x, y);
        var font = Minecraft.getInstance().font;
        graphics.itemDecorations(font, stack, x, y);
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
            graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
        }
    }

    static ItemStack stack(Identifier id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
    }

    private static java.util.Optional<java.net.URI> httpsLink(String url) {
        try {
            var uri = java.net.URI.create(url);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null) {
                return java.util.Optional.of(uri);
            }
        } catch (IllegalArgumentException ignored) {
            // 无效 URL 不产生可点击控件。
        }
        return java.util.Optional.empty();
    }

    static Component label(String content) {
        return content.startsWith("@") ? Component.translatable(content.substring(1)) : Component.literal(content);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
