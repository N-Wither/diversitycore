package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/** 手册元数据和作者声明的分类顺序。 */
public record GuidebookDefinition(String title, String subtitle, String author, Identifier icon,
                                  Identifier cover, List<Identifier> categories, List<GuidebookChapter> chapters, int accent,
                                  GuidebookTheme theme, GuidebookLayout layout, GuidebookStyle.Typography typography) {
    public GuidebookDefinition(String title, String subtitle, String author, Identifier icon, Identifier cover,
                               List<Identifier> categories, List<GuidebookChapter> chapters, int accent,
                               GuidebookTheme theme, GuidebookLayout layout) {
        this(title, subtitle, author, icon, cover, categories, chapters, accent, theme, layout, GuidebookStyle.Typography.DEFAULT);
    }

    public GuidebookStyle style() {
        return new GuidebookStyle(theme, layout, accent, typography);
    }

    public GuidebookDefinition {
        categories = List.copyOf(categories);
        chapters = List.copyOf(chapters);
    }

    public GuidebookDefinition(String title, String subtitle, String author, Identifier icon, Identifier cover,
                               List<Identifier> categories, List<GuidebookChapter> chapters, int accent) {
        this(title, subtitle, author, icon, cover, categories, chapters, accent, GuidebookTheme.DEFAULT, GuidebookLayout.DEFAULT);
    }

    public GuidebookDefinition(String title, String subtitle, String author, Identifier icon, Identifier cover,
                               List<Identifier> categories, List<GuidebookChapter> chapters, int accent, GuidebookTheme theme) {
        this(title, subtitle, author, icon, cover, categories, chapters, accent, theme, GuidebookLayout.DEFAULT);
    }

    public static final Codec<GuidebookDefinition> CODEC = RecordCodecBuilder.<GuidebookDefinition>create(builder -> builder.group(
        Codec.intRange(1, 1).fieldOf("schema").forGetter(definition -> 1),
        Codec.STRING.fieldOf("title").forGetter(GuidebookDefinition::title),
        Codec.STRING.optionalFieldOf("subtitle", "").forGetter(GuidebookDefinition::subtitle),
        Codec.STRING.optionalFieldOf("author", "").forGetter(GuidebookDefinition::author),
        Identifier.CODEC.fieldOf("icon").forGetter(GuidebookDefinition::icon),
        Identifier.CODEC.fieldOf("cover").forGetter(GuidebookDefinition::cover),
        Identifier.CODEC.listOf(0, 128).optionalFieldOf("categories", List.of()).forGetter(GuidebookDefinition::categories),
        GuidebookChapter.CODEC.listOf(0, 32).optionalFieldOf("chapters", List.of()).forGetter(GuidebookDefinition::chapters),
        Codec.intRange(0, 0xFFFFFF).optionalFieldOf("accent", 0x41664E).forGetter(GuidebookDefinition::accent),
        GuidebookTheme.CODEC.optionalFieldOf("theme", GuidebookTheme.DEFAULT).forGetter(GuidebookDefinition::theme),
        GuidebookLayout.CODEC.optionalFieldOf("layout", GuidebookLayout.DEFAULT).forGetter(GuidebookDefinition::layout),
        GuidebookStyle.Typography.CODEC.optionalFieldOf("typography", GuidebookStyle.Typography.DEFAULT).forGetter(GuidebookDefinition::typography)
    ).apply(builder, (schema, title, subtitle, author, icon, cover, categories, chapters, accent, theme, layout, typography) ->
        new GuidebookDefinition(title, subtitle, author, icon, cover, categories, chapters, accent, theme, layout, typography)))
        .validate(GuidebookDefinition::rejectDuplicateIds);

    private static com.mojang.serialization.DataResult<GuidebookDefinition> rejectDuplicateIds(GuidebookDefinition book) {
        var categories = new java.util.HashSet<Identifier>();
        var entries = new java.util.HashSet<Identifier>();
        for (var category : book.chapters) {
            if (!categories.add(category.id())) {
                return com.mojang.serialization.DataResult.error(() -> "Duplicate category ID " + category.id());
            }
            for (var entry : category.entries()) {
                if (!entries.add(entry.id())) {
                    return com.mojang.serialization.DataResult.error(() -> "Duplicate entry ID " + entry.id());
                }
            }
        }
        return com.mojang.serialization.DataResult.success(book);
    }
}
