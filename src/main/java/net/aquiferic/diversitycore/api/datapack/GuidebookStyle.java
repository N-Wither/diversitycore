package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;

/** 已完成继承的样式。客户端只需要选择当前位置最近的样式。 */
public record GuidebookStyle(GuidebookTheme theme, GuidebookLayout layout, int accent, Typography typography) {
    public static final Codec<GuidebookStyle> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        GuidebookTheme.CODEC.optionalFieldOf("theme", GuidebookTheme.DEFAULT).forGetter(GuidebookStyle::theme),
        GuidebookLayout.CODEC.optionalFieldOf("layout", GuidebookLayout.DEFAULT).forGetter(GuidebookStyle::layout),
        Codec.intRange(0, 0xFFFFFF).optionalFieldOf("accent", 0x41664E).forGetter(GuidebookStyle::accent),
        Typography.CODEC.optionalFieldOf("typography", Typography.DEFAULT).forGetter(GuidebookStyle::typography)
    ).apply(builder, GuidebookStyle::new));

    public record Typography(int padding, int lineHeight, String align, boolean bold, boolean italic, boolean shadow) {
        public static final Typography DEFAULT = new Typography(6, 11, "left", false, false, false);
        private static final Codec<String> ALIGN = Codec.STRING.validate(value -> Set.of("left", "center", "right").contains(value)
            ? DataResult.success(value) : DataResult.error(() -> "Invalid text-align: " + value));
        public static final Codec<Typography> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(0, 32).optionalFieldOf("padding", DEFAULT.padding).forGetter(Typography::padding),
            Codec.intRange(9, 32).optionalFieldOf("line_height", DEFAULT.lineHeight).forGetter(Typography::lineHeight),
            ALIGN.optionalFieldOf("align", DEFAULT.align).forGetter(Typography::align),
            Codec.BOOL.optionalFieldOf("bold", false).forGetter(Typography::bold),
            Codec.BOOL.optionalFieldOf("italic", false).forGetter(Typography::italic),
            Codec.BOOL.optionalFieldOf("shadow", false).forGetter(Typography::shadow)
        ).apply(builder, Typography::new));
    }
}
