package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** 分类及条目按作者声明顺序显示。文本可写成字面量或翻译键。 */
public record GuidebookChapter(Identifier id, String title, List<Entry> entries, Optional<GuidebookStyle> style,
                               String sidebarTitle) {
    public GuidebookChapter(Identifier id, String title, List<Entry> entries, Optional<GuidebookStyle> style) {
        this(id, title, entries, style, "");
    }

    public GuidebookChapter(Identifier id, String title, List<Entry> entries) {
        this(id, title, entries, Optional.empty());
    }

    private static final Codec<String> TITLE = Codec.string(1, 256);
    public static final Codec<GuidebookChapter> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Identifier.CODEC.fieldOf("id").forGetter(GuidebookChapter::id),
        TITLE.fieldOf("title").forGetter(GuidebookChapter::title),
        Entry.CODEC.listOf(0, 64).fieldOf("entries").forGetter(GuidebookChapter::entries),
        GuidebookStyle.CODEC.optionalFieldOf("style").forGetter(GuidebookChapter::style),
        Codec.string(0, 256).optionalFieldOf("sidebar_title", "").forGetter(GuidebookChapter::sidebarTitle)
    ).apply(builder, GuidebookChapter::new));

    public GuidebookChapter {
        entries = List.copyOf(entries);
    }

    public record Entry(Identifier id, String title, Optional<Identifier> requiredItem, Optional<Identifier> condition,
                        List<Page> pages, Optional<Identifier> advancement, Optional<GuidebookStyle> style) {
        public Entry(Identifier id, String title, Optional<Identifier> requiredItem, Optional<Identifier> condition,
                     List<Page> pages, Optional<Identifier> advancement) {
            this(id, title, requiredItem, condition, pages, advancement, Optional.empty());
        }

        public Entry(Identifier id, String title, Optional<Identifier> requiredItem, Optional<Identifier> condition, List<Page> pages) {
            this(id, title, requiredItem, condition, pages, Optional.empty());
        }

        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Identifier.CODEC.fieldOf("id").forGetter(Entry::id),
            TITLE.fieldOf("title").forGetter(Entry::title),
            Identifier.CODEC.optionalFieldOf("required_item").forGetter(Entry::requiredItem),
            Identifier.CODEC.optionalFieldOf("condition").forGetter(Entry::condition),
            Page.CODEC.listOf(1, 32).fieldOf("pages").forGetter(Entry::pages),
            Identifier.CODEC.optionalFieldOf("advancement").forGetter(Entry::advancement),
            GuidebookStyle.CODEC.optionalFieldOf("style").forGetter(Entry::style)
        ).apply(builder, Entry::new));

        public Entry {
            pages = List.copyOf(pages);
        }
    }

    public record Page(String type, String text, Optional<Identifier> reference, Optional<Identifier> link,
                       Optional<String> url, List<Identifier> ingredients, Optional<Identifier> result,
                       Optional<EntityPreview> preview, List<Identifier> images, int resultCount, Optional<Dynamic<?>> data,
                       List<GuidebookElement> elements, Optional<Identifier> station, int duration) {
        public Page(String type, String text, Optional<Identifier> reference, Optional<Identifier> link,
                    Optional<String> url, List<Identifier> ingredients, Optional<Identifier> result,
                    Optional<EntityPreview> preview, List<Identifier> images, int resultCount, Optional<Dynamic<?>> data,
                    List<GuidebookElement> elements) {
            this(type, text, reference, link, url, ingredients, result, preview, images, resultCount, data, elements,
                Optional.empty(), 0);
        }

        public boolean isRecipe() {
            return type.equals("recipe") || type.equals("cooking") || type.equals("recipe_view");
        }

        public Optional<GuidebookRecipe> recipeDisplay() {
            return result.map(output -> new GuidebookRecipe(ingredients, output, resultCount, station, duration));
        }

        public Page(String type, String text, Optional<Identifier> reference, Optional<Identifier> link,
                    Optional<String> url, List<Identifier> ingredients, Optional<Identifier> result,
                    Optional<EntityPreview> preview, List<Identifier> images, int resultCount, Optional<Dynamic<?>> data) {
            this(type, text, reference, link, url, ingredients, result, preview, images, resultCount, data, List.of());
        }

        public Page {
            elements = List.copyOf(elements);
            ingredients = List.copyOf(ingredients);
            images = List.copyOf(images);
            data = copyData(data);
        }

        @Override
        public Optional<Dynamic<?>> data() {
            return copyData(data);
        }

        private static Optional<Dynamic<?>> copyData(Optional<Dynamic<?>> data) {
            return data.map(value -> new Dynamic<>(JsonOps.INSTANCE, value.convert(JsonOps.INSTANCE).getValue().deepCopy()));
        }

        public Page(String type, String text, Optional<Identifier> reference, Optional<Identifier> link,
                    Optional<String> url, List<Identifier> ingredients, Optional<Identifier> result,
                    Optional<EntityPreview> preview, List<Identifier> images, int resultCount) {
            this(type, text, reference, link, url, ingredients, result, preview, images, resultCount, Optional.empty());
        }

        public Page(String type, String text, Optional<Identifier> reference, Optional<Identifier> link,
                    Optional<String> url, List<Identifier> ingredients, Optional<Identifier> result,
                    Optional<EntityPreview> preview, List<Identifier> images) {
            this(type, text, reference, link, url, ingredients, result, preview, images, 1);
        }

        static final Codec<Page> CODEC = RecordCodecBuilder.<Page>create(builder -> builder.group(
            Codec.string(1, 64).optionalFieldOf("type", "text").forGetter(Page::type),
            Codec.string(0, 4096).optionalFieldOf("text", "").forGetter(Page::text),
            Identifier.CODEC.optionalFieldOf("reference").forGetter(Page::reference),
            Identifier.CODEC.optionalFieldOf("link").forGetter(Page::link),
            Codec.string(1, 1024).optionalFieldOf("url").forGetter(Page::url),
            Identifier.CODEC.listOf(0, 9).optionalFieldOf("ingredients", List.of()).forGetter(Page::ingredients),
            Identifier.CODEC.optionalFieldOf("result").forGetter(Page::result),
            EntityPreview.CODEC.optionalFieldOf("preview").forGetter(Page::preview),
            Identifier.CODEC.listOf(0, 12).optionalFieldOf("images", List.of()).forGetter(Page::images),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("result_count", 1).forGetter(Page::resultCount),
            Codec.PASSTHROUGH.optionalFieldOf("data").forGetter(Page::data),
            GuidebookElement.CODEC.listOf(0, 64).optionalFieldOf("elements", List.of()).forGetter(Page::elements),
            Identifier.CODEC.optionalFieldOf("station").forGetter(Page::station),
            Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("duration", 0).forGetter(Page::duration)
        ).apply(builder, Page::new)).validate(page -> {
            var ids = new java.util.HashSet<String>();
            for (var element : page.elements) {
                if (!element.id().isEmpty() && !ids.add(element.id())) {
                    return com.mojang.serialization.DataResult.error(() -> "Duplicate page element ID " + element.id());
                }
            }
            return GuidebookPageTypes.validate(page);
        });
    }
    /** 服务端从逻辑实体定义解析的预览资源。 */
    public record EntityPreview(Identifier model, Identifier texture, Identifier animations, float height,
                                Optional<EntitySummary> summary) {
        public EntityPreview(Identifier model, Identifier texture, Identifier animations, float height) {
            this(model, texture, animations, height, Optional.empty());
        }

        static final Codec<EntityPreview> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Identifier.CODEC.fieldOf("model").forGetter(EntityPreview::model),
            Identifier.CODEC.fieldOf("texture").forGetter(EntityPreview::texture),
            Identifier.CODEC.fieldOf("animations").forGetter(EntityPreview::animations),
            Codec.floatRange(0.1F, 16).fieldOf("height").forGetter(EntityPreview::height),
            EntitySummary.CODEC.optionalFieldOf("summary").forGetter(EntityPreview::summary)
        ).apply(builder, EntityPreview::new));
    }

    /** 作为结构化数据传送，以便客户端独立翻译名称、属性和行为。 */
    public record EntitySummary(String name, double health, double damage, boolean hostile) {
        static final Codec<EntitySummary> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.STRING.fieldOf("name").forGetter(EntitySummary::name),
            Codec.doubleRange(1, 1024).fieldOf("health").forGetter(EntitySummary::health),
            Codec.doubleRange(0, 2048).fieldOf("damage").forGetter(EntitySummary::damage),
            Codec.BOOL.fieldOf("hostile").forGetter(EntitySummary::hostile)
        ).apply(builder, EntitySummary::new));
    }
}
