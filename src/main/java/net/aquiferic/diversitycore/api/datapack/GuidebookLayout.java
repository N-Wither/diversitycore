package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Set;

/** 手册面板尺寸与相对于面板内框的百分比区域。未声明的区域沿用默认布局。 */
public record GuidebookLayout(int width, int height, int rowHeight, int rowGap, Map<String, Region> regions,
                              boolean sidebar, Map<String, GuidebookElement.Style> rules) {
    public GuidebookLayout(int width, int height, int rowHeight, int rowGap, Map<String, Region> regions) {
        this(width, height, rowHeight, rowGap, regions, false, Map.of());
    }

    private static final Set<String> REGION_NAMES = Set.of("heading", "subtitle", "icon", "cover",
        "search", "list", "body", "contents_link", "back", "forward", "home", "bookmark", "close",
        "previous_page", "next_page", "internal_link", "external_link");
    private static final Codec<String> REGION_NAME = Codec.STRING.validate(name -> REGION_NAMES.contains(name)
        ? DataResult.success(name) : DataResult.error(() -> "Unknown guidebook layout region: " + name));

    public static final GuidebookLayout DEFAULT = new GuidebookLayout(380, 248, 19, 3, Map.of());
    public static final Codec<GuidebookLayout> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Codec.intRange(260, 720).optionalFieldOf("width", DEFAULT.width()).forGetter(GuidebookLayout::width),
        Codec.intRange(180, 480).optionalFieldOf("height", DEFAULT.height()).forGetter(GuidebookLayout::height),
        Codec.intRange(16, 40).optionalFieldOf("row_height", DEFAULT.rowHeight()).forGetter(GuidebookLayout::rowHeight),
        Codec.intRange(0, 16).optionalFieldOf("row_gap", DEFAULT.rowGap()).forGetter(GuidebookLayout::rowGap),
        Codec.unboundedMap(REGION_NAME, Region.CODEC).optionalFieldOf("regions", Map.of()).forGetter(GuidebookLayout::regions),
        Codec.BOOL.optionalFieldOf("sidebar", false).forGetter(GuidebookLayout::sidebar),
        GuidebookElement.RULES.optionalFieldOf("rules", Map.of()).forGetter(GuidebookLayout::rules)
    ).apply(builder, GuidebookLayout::new));

    public GuidebookLayout {
        regions = Map.copyOf(regions);
        rules = Map.copyOf(rules);
    }

    public GuidebookElement.Style rule(String type, String id, String classes) {
        return new GuidebookElement(type, id, classes, "", java.util.Optional.empty(), GuidebookElement.Style.EMPTY)
            .resolve(rules);
    }

    public record Region(int x, int y, int width, int height) {
        public static final Codec<Region> CODEC = RecordCodecBuilder.<Region>create(builder -> builder.group(
            Codec.intRange(0, 99).fieldOf("x").forGetter(Region::x),
            Codec.intRange(0, 99).fieldOf("y").forGetter(Region::y),
            Codec.intRange(1, 100).fieldOf("width").forGetter(Region::width),
            Codec.intRange(1, 100).fieldOf("height").forGetter(Region::height)
        ).apply(builder, Region::new)).validate(region -> region.x + region.width <= 100 && region.y + region.height <= 100
            ? DataResult.success(region) : DataResult.error(() -> "Guidebook region exceeds the panel: " + region));
    }
}
