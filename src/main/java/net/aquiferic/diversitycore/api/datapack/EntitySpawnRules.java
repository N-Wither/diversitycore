package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/** 单一逻辑实体的地表自然生成配置。 */
public record EntitySpawnRules(List<Identifier> dimensions, List<String> biomes, List<String> substrates,
                               int minY, int maxY, int minLight, int maxLight, int weight,
                               int minGroup, int maxGroup, int populationLimit) {
    private static final Codec<String> SELECTOR = Codec.STRING.validate(value -> {
        String path = value.startsWith("#") ? value.substring(1) : value;
        return !path.isEmpty() && Identifier.tryParse(path) != null
            ? DataResult.success(value) : DataResult.error(() -> "Invalid registry selector " + value);
    });

    public EntitySpawnRules {
        dimensions = List.copyOf(dimensions);
        biomes = List.copyOf(biomes);
        substrates = List.copyOf(substrates);
    }

    public static final Codec<EntitySpawnRules> CODEC = RecordCodecBuilder.<EntitySpawnRules>create(builder -> builder.group(
        Identifier.CODEC.listOf(0, 32).optionalFieldOf("dimensions", List.of()).forGetter(EntitySpawnRules::dimensions),
        SELECTOR.listOf(0, 128).optionalFieldOf("biomes", List.of()).forGetter(EntitySpawnRules::biomes),
        SELECTOR.listOf(0, 128).optionalFieldOf("substrates", List.of()).forGetter(EntitySpawnRules::substrates),
        Codec.INT.optionalFieldOf("min_y", Integer.MIN_VALUE).forGetter(EntitySpawnRules::minY),
        Codec.INT.optionalFieldOf("max_y", Integer.MAX_VALUE).forGetter(EntitySpawnRules::maxY),
        Codec.intRange(0, 15).optionalFieldOf("min_light", 0).forGetter(EntitySpawnRules::minLight),
        Codec.intRange(0, 15).optionalFieldOf("max_light", 15).forGetter(EntitySpawnRules::maxLight),
        Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(EntitySpawnRules::weight),
        Codec.intRange(1, 8).optionalFieldOf("min_group", 1).forGetter(EntitySpawnRules::minGroup),
        Codec.intRange(1, 8).optionalFieldOf("max_group", 1).forGetter(EntitySpawnRules::maxGroup),
        Codec.intRange(1, 64).optionalFieldOf("population_limit", 6).forGetter(EntitySpawnRules::populationLimit)
    ).apply(builder, EntitySpawnRules::new)).validate(rules ->
        rules.minY <= rules.maxY && rules.minLight <= rules.maxLight && rules.minGroup <= rules.maxGroup
            ? DataResult.success(rules) : DataResult.error(() -> "Spawn rule minimum exceeds maximum"));
}
