package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** 可选的客户端贴图资源 ID。每个位置独立回退到默认外观。 */
public record GuidebookTheme(Optional<Identifier> background, Optional<Identifier> border,
                             Optional<Identifier> navigationButton) {
    public static final GuidebookTheme DEFAULT = new GuidebookTheme(Optional.empty(), Optional.empty(), Optional.empty());
    public static final Codec<GuidebookTheme> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Identifier.CODEC.optionalFieldOf("background").forGetter(GuidebookTheme::background),
        Identifier.CODEC.optionalFieldOf("border").forGetter(GuidebookTheme::border),
        Identifier.CODEC.optionalFieldOf("navigation_button").forGetter(GuidebookTheme::navigationButton)
    ).apply(builder, GuidebookTheme::new));
}
