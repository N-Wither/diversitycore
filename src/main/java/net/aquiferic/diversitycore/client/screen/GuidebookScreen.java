package net.aquiferic.diversitycore.client.screen;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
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

        private PageControls(GuidebookPageTypes.Type<T> type) {
            this.type = type;
            origin = location;
        }

        public int width() { return panelWidth - 28; }
        public int height() { return pageBottom - top - 34; }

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
                    ClientPacketDistributor.sendToServer(new GuidebookActionPayload(session, origin.entry.id(), origin.page, action.id(), data));
                }
            }).bounds(left + 14 + x, top + 34 + y, width, height).build());
            button.active = session != null;
            return button;
        }
    }

    private record TypedRegistration<T>(GuidebookPageTypes.Type<T> type, TypedPageRenderer<T> renderer, TypedPageControls<T> controls) {
        PageRenderer bind(GuidebookScreen screen, GuidebookChapter.Page page) {
            return type.decode(page).result().map(data -> {
                controls.init(data, screen.new PageControls<>(type));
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
    private final Identifier id;
    private final GuidebookDefinition book;
    private final UUID session;
    private final ArrayDeque<Location> backHistory = new ArrayDeque<>();
    private final ArrayDeque<Location> forwardHistory = new ArrayDeque<>();
    private Location location = new Location(null, null, 0);
    private Identifier bookmark;
    private String query = "";
    private int left;
    private int top;
    private int panelWidth;
    private int panelHeight;
    private int scroll;
    private int maxScroll;
    private int pageBottom;
    private PageRenderer activeRenderer;
    private Identifier navigationTexture;
    private net.minecraft.world.entity.Entity previewEntity;
    private long openedAt = System.nanoTime();

    private GuidebookScreen(Identifier id, GuidebookDefinition book, UUID session) {
        super(label(book.title()));
        this.id = id;
        this.book = book;
        this.session = session;
    }

    public static void open(GuidebookOpenPayload payload) {
        try {
            var json = JsonParser.parseString(payload.definition()).getAsJsonObject();
            UUID session = json.has("action_session") ? UUID.fromString(json.get("action_session").getAsString()) : null;
            GuidebookDefinition.CODEC.parse(JsonOps.INSTANCE, json).result()
                .ifPresent(book -> {
                    var screen = new GuidebookScreen(payload.id(), book, session);
                    screen.bookmark = Identifier.tryParse(screen.bookmarks().getProperty(payload.id().toString(), ""));
                    Minecraft.getInstance().gui.setScreen(screen);
                });
        } catch (RuntimeException ex) {
            DiversityCore.LOGGER.warn("Invalid guidebook snapshot {}", payload.id(), ex);
        }
    }

    @Override
    protected void init() {
        panelWidth = Math.min(380, width - 12);
        panelHeight = Math.min(248, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        activeRenderer = null;
        previewEntity = null;
        scroll = 0;
        maxScroll = 0;
        int footer = top + panelHeight - 27;
        pageBottom = footer - 3;
        action("‹", left + 8, footer, 18, () -> navigateHistory(backHistory, forwardHistory))
            .active = !backHistory.isEmpty();
        action("›", left + 28, footer, 18, () -> navigateHistory(forwardHistory, backHistory))
            .active = !forwardHistory.isEmpty();
        action("⌂", left + 49, footer, 20, () -> go(new Location(null, null, 0)));
        action("★", left + 71, footer, 22, this::bookmark);
        action("×", left + panelWidth - 34, footer, 24, this::onClose);
        if (location.entry != null) {
            var entry = location.entry;
            action("←", left + panelWidth - 94, footer, 24, () -> turn(-1)).active = location.page > 0;
            action("→", left + panelWidth - 64, footer, 24, () -> turn(1)).active = location.page + 1 < entry.pages().size();
            var page = entry.pages().get(location.page);
            if (page.type().equals("contents")) {
                navigation(Component.translatable("screen.diversitycore.guidebook.contents"), left + 12, top + 32,
                    panelWidth - 24, 20, () -> go(new Location(null, null, 0)));
            }
            var external = page.url().flatMap(GuidebookScreen::httpsLink);
            boolean separateLinks = panelWidth < 320 && (page.link().isPresent() || external.isPresent());
            int linkRow = separateLinks ? footer - 22 : footer;
            int linkLeft = separateLinks ? left + 12 : left + 97;
            if (separateLinks) pageBottom = linkRow - 3;
            page.link().ifPresent(link -> action("↗", linkLeft, linkRow, 24, () -> openEntry(link)));
            external.ifPresent(uri -> action("↗ URL", linkLeft + 29, linkRow, 46,
                () -> net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, uri, false)));
            var type = Identifier.tryParse(page.type());
            var typed = TYPED_RENDERERS.get(type);
            activeRenderer = typed == null ? RENDERERS.get(type) : typed.bind(this, page);
            if (activeRenderer == null && page.type().equals("entity") && minecraft.level != null) {
                previewEntity = page.reference().flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                    .map(entity -> entity.create(minecraft.level, net.minecraft.world.entity.EntitySpawnReason.LOAD)).orElse(null);
                // 渲染器读取实体 ID。预览实例只用于界面，永远不会加入客户端世界。
                if (previewEntity != null) previewEntity.setId(-1);
            }
            return;
        }
        if (location.chapter == null) {
            var search = new EditBox(font, left + 12, top + 34, panelWidth - 24, 18,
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
        int rows = Math.max(1, (panelHeight - 87) / 22);
        if (location.chapter == null && query.isBlank()) {
            var visible = book.chapters();
            list(visible, rows, chapter -> label(chapter.title()), chapter -> go(new Location(chapter, null, 0)));
        } else {
            var entries = location.chapter == null
                ? book.chapters().stream().flatMap(chapter -> chapter.entries().stream())
                    .filter(entry -> label(entry.title()).getString().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))
                    .toList()
                : location.chapter.entries();
            list(entries, rows, entry -> label(entry.title()), entry -> openEntry(entry.id()));
        }
    }

    private <T> void list(List<T> values, int rows, java.util.function.Function<T, Component> name,
                          java.util.function.Consumer<T> select) {
        int page = Math.min(location.page, Math.max(0, (values.size() - 1) / rows));
        location = new Location(location.chapter, location.entry, page);
        int start = page * rows;
        for (int i = start; i < Math.min(values.size(), start + rows); i++) {
            var value = values.get(i);
            navigation(name.apply(value), left + 12, top + 56 + (i - start) * 22,
                panelWidth - 24, 19, () -> select.accept(value));
        }
        int footer = top + panelHeight - 27;
        action("←", left + panelWidth - 94, footer, 24, () -> turn(-1)).active = start > 0;
        action("→", left + panelWidth - 64, footer, 24, () -> turn(1)).active = start + rows < values.size();
    }

    private Button action(String text, int x, int y, int size, Runnable callback) {
        return navigation(Component.literal(text), x, y, size, 20, callback);
    }

    private Button navigation(Component label, int x, int y, int width, int height, Runnable callback) {
        return addRenderableWidget(new NavigationButton(x, y, width, height, label, callback));
    }

    private final class NavigationButton extends Button.Plain {
        private NavigationButton(int x, int y, int width, int height, Component label, Runnable callback) {
            super(x, y, width, height, label, button -> callback.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            if (navigationTexture == null) {
                super.extractContents(graphics, mouseX, mouseY, delta);
                return;
            }
            graphics.blit(navigationTexture, getX(), getY(), getRight(), getBottom(), 0, 1, 0, 1);
            if (!active || isHoveredOrFocused()) {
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
        location = new Location(location.chapter, location.entry, Math.max(0, location.page + delta));
        rebuild();
    }

    private void bookmark() {
        if (location.entry == null) {
            if (bookmark != null) openEntry(bookmark);
            return;
        }
        bookmark = location.entry.id();
        var values = bookmarks();
        values.setProperty(id.toString(), bookmark.toString());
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
        var theme = book.theme();
        navigationTexture = theme.navigationButton().filter(texture -> resources.getResource(texture).isPresent()).orElse(null);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFF000000 | book.accent());
        theme.border().filter(texture -> resources.getResource(texture).isPresent())
            .ifPresent(texture -> graphics.blit(texture, left, top, left + panelWidth, top + panelHeight, 0, 1, 0, 1));
        graphics.fill(left + 4, top + 4, left + panelWidth - 4, top + panelHeight - 4, PAPER);
        theme.background().filter(texture -> resources.getResource(texture).isPresent()).ifPresent(texture ->
            graphics.blit(texture, left + 4, top + 4, left + panelWidth - 4, top + panelHeight - 4, 0, 1, 0, 1));
        var heading = location.entry != null ? label(location.entry.title())
            : location.chapter != null ? label(location.chapter.title()) : title;
        graphics.centeredText(font, heading, width / 2, top + 14, INK);
        if (location.entry != null) extractPage(graphics, mouseX, mouseY);
        else if (location.chapter == null) {
            var icon = stack(book.icon());
            if (!icon.isEmpty()) graphics.item(icon, left + 12, top + 8);
            if (minecraft.getResourceManager().getResource(book.cover()).isPresent()) {
                int x = left + panelWidth - 29;
                graphics.blit(book.cover(), x, top + 8, x + 18, top + 26, 0, 1, 0, 1);
            }
            String subtitle = label(book.subtitle()).getString();
            String author = label(book.author()).getString();
            if (!author.isBlank()) subtitle = subtitle.isBlank() ? author : subtitle + " · " + author;
            if (!subtitle.isBlank()) {
                graphics.centeredText(font, font.plainSubstrByWidth(subtitle, panelWidth - 62), width / 2, top + 24, INK);
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void extractPage(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        var page = location.entry.pages().get(location.page);
        int line = top + 34;
        graphics.enableScissor(left + 8, line, left + panelWidth - 8, pageBottom);
        line -= scroll;
        var renderer = activeRenderer;
        if (renderer != null) {
            try {
                renderer.render(page, graphics, left + 14, line, panelWidth - 28, pageBottom - top - 34);
            } finally {
                graphics.disableScissor();
            }
            return;
        }
        if (previewEntity != null) {
            var rendererForEntity = minecraft.getEntityRenderDispatcher().getRenderer(previewEntity);
            if (rendererForEntity != null) {
                var state = rendererForEntity.createRenderState(previewEntity, 0);
                state.ageInTicks = (System.nanoTime() - openedAt) / 50_000_000F;
                state.nameTag = null;
                int size = Math.min(90, panelHeight / 2);
                int x = width / 2 - size / 2;
                var rotation = new org.joml.Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.PI / 5);
                graphics.entity(state, size * 0.7F / Math.max(1, Math.max(state.boundingBoxHeight, state.boundingBoxWidth)),
                    new org.joml.Vector3f(0, state.boundingBoxHeight / 2, 0), rotation,
                    new org.joml.Quaternionf(), x, line, x + size, line + size);
                line += size + 6;
            }
        }
        var reference = page.reference().orElse(null);
        if (reference != null && page.type().equals("image")) {
            int size = Math.min(72, panelHeight / 3);
            int x = width / 2 - size / 2;
            drawImage(graphics, reference, x, line, size);
            line += size + 6;
        }
        if (page.type().equals("gallery")) {
            int size = Math.clamp((panelWidth - 32) / 3 - 4, 12, 72);
            int columns = Math.max(1, (panelWidth - 28) / (size + 5));
            for (int index = 0; index < page.images().size(); index++) {
                var image = page.images().get(index);
                int x = left + 14 + (index % columns) * (size + 5);
                int y = line + (index / columns) * (size + 5);
                if (y + size < top + 34 || y >= pageBottom) continue;
                drawImage(graphics, image, x, y, size);
            }
            line += ((page.images().size() + columns - 1) / columns) * (size + 5);
        }
        if (page.type().equals("contents")) {
            line += 24;
            for (var chapter : book.chapters()) {
                graphics.text(font, label(chapter.title()), left + 14, line, INK, false);
                line += font.lineHeight + 4;
            }
        }
        if (page.result().isPresent()) {
            int base = left + 14;
            for (int i = 0; i < page.ingredients().size(); i++) {
                drawStack(graphics, stack(page.ingredients().get(i)), base + i % 3 * 18, line + i / 3 * 18, mouseX, mouseY);
            }
            graphics.text(font, "→", base + 64, line + 4, INK, false);
            var output = BuiltInRegistries.ITEM.getOptional(page.result().orElseThrow())
                .map(item -> new ItemStack(item, page.resultCount())).orElse(ItemStack.EMPTY);
            drawStack(graphics, output, base + 82, line, mouseX, mouseY);
            line += Math.max(1, (page.ingredients().size() + 2) / 3) * 18 + 4;
        }
        if (reference != null && (page.type().equals("item") || page.type().equals("block"))) {
            var stack = BuiltInRegistries.ITEM.getOptional(reference).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                graphics.item(stack, left + 14, line);
                if (mouseX >= left + 14 && mouseX < left + 30 && mouseY >= line && mouseY < line + 16) {
                    graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
                }
                line += 20;
            }
        }
        var description = Component.empty().append(label(page.text()));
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
        for (var text : font.split(description, panelWidth - 28)) {
            graphics.text(font, text, left + 14, line, INK, false);
            line += font.lineHeight + 2;
        }
        graphics.disableScissor();
        maxScroll = Math.max(0, line + scroll - pageBottom);
    }

    private void drawImage(GuiGraphicsExtractor graphics, Identifier image, int x, int y, int size) {
        if (minecraft.getResourceManager().getResource(image).isPresent()) {
            graphics.blit(image, x, y, x + size, y + size, 0, 1, 0, 1);
        } else {
            graphics.fill(x, y, x + size, y + size, 0xFFD5BFA0);
            graphics.centeredText(font, "?", x + size / 2, y + size / 2, INK);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (location.entry != null && maxScroll > 0 && x >= left && x < left + panelWidth
            && y >= top && y < top + panelHeight) {
            scroll = Math.clamp(scroll - (int) Math.round(vertical * 24), 0, maxScroll);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    private static void drawStack(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        if (stack.isEmpty()) return;
        graphics.item(stack, x, y);
        var font = Minecraft.getInstance().font;
        graphics.itemDecorations(font, stack, x, y);
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) {
            graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
        }
    }

    private static ItemStack stack(Identifier id) {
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

    private static Component label(String content) {
        return content.startsWith("@") ? Component.translatable(content.substring(1)) : Component.literal(content);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
