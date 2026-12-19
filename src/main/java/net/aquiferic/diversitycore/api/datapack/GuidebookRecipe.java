package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.Identifier;

/** Representative vanilla display resolved with the server's recipe registry and enabled features. */
public record GuidebookRecipe(List<Identifier> inputs, Identifier result, int count, Optional<Identifier> station, int duration) {
    public GuidebookRecipe {
        inputs = List.copyOf(inputs);
    }

    static final Codec<GuidebookRecipe> CODEC = RecordCodecBuilder.create(b -> b.group(
        Identifier.CODEC.listOf(0, 9).fieldOf("inputs").forGetter(GuidebookRecipe::inputs),
        Identifier.CODEC.fieldOf("result").forGetter(GuidebookRecipe::result),
        Codec.intRange(1, Integer.MAX_VALUE).fieldOf("count").forGetter(GuidebookRecipe::count),
        Identifier.CODEC.optionalFieldOf("station").forGetter(GuidebookRecipe::station),
        Codec.intRange(0, Integer.MAX_VALUE).optionalFieldOf("duration", 0).forGetter(GuidebookRecipe::duration)
    ).apply(b, GuidebookRecipe::new));
}
