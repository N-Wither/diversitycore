package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** 可选的客户端贴图资源 ID。每个位置独立回退到默认外观。 */
public record GuidebookTheme(Optional<Identifier> background, Optional<Identifier> border,
                             Optional<Identifier> navigationButton, Optional<Identifier> navigationHover,
                             Optional<Identifier> navigationDisabled, Optional<Integer> paperColor,
                             Optional<Integer> textColor, Optional<Integer> headingColor) {
    public static final GuidebookTheme DEFAULT = new GuidebookTheme(Optional.empty(), Optional.empty(), Optional.empty());
    private static final Codec<Integer> RGB = Codec.STRING.comapFlatMap(value -> {
        if (!value.matches("#[0-9a-fA-F]{6}")) return DataResult.error(() -> "Expected a color in #RRGGBB form");
        return DataResult.success(Integer.parseInt(value.substring(1), 16));
    }, value -> String.format("#%06x", value));
    public static final Codec<GuidebookTheme> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Identifier.CODEC.optionalFieldOf("background").forGetter(GuidebookTheme::background),
        Identifier.CODEC.optionalFieldOf("border").forGetter(GuidebookTheme::border),
        Identifier.CODEC.optionalFieldOf("navigation_button").forGetter(GuidebookTheme::navigationButton),
        Identifier.CODEC.optionalFieldOf("navigation_hover").forGetter(GuidebookTheme::navigationHover),
        Identifier.CODEC.optionalFieldOf("navigation_disabled").forGetter(GuidebookTheme::navigationDisabled),
        RGB.optionalFieldOf("paper_color").forGetter(GuidebookTheme::paperColor),
        RGB.optionalFieldOf("text_color").forGetter(GuidebookTheme::textColor),
        RGB.optionalFieldOf("heading_color").forGetter(GuidebookTheme::headingColor)
    ).apply(builder, GuidebookTheme::new));

    public GuidebookTheme(Optional<Identifier> background, Optional<Identifier> border, Optional<Identifier> navigationButton) {
        this(background, border, navigationButton, Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty());
    }
}
