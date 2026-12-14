package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.MobCategory;

/** 由服务器数据包声明的逻辑实体配置。 */
public record EntityDefinition(String name, double health, double movementSpeed, double damage,
                               float width, float height, Identifier model, Identifier texture,
                               Identifier animations, boolean hostile, int experience,
                               java.util.Optional<Identifier> lootTable,
                               java.util.Optional<EntitySpawnRules> naturalSpawn, java.util.Optional<EntityBehavior> behavior,
                               java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> extensions,
                               EntityAppearance appearance, Optional<MobCategory> category, SpawnEggDefinition spawnEgg) {
    public EntityDefinition(String name, double health, double movementSpeed, double damage, float width, float height,
                            Identifier model, Identifier texture, Identifier animations, boolean hostile, int experience,
                            Optional<Identifier> lootTable, Optional<EntitySpawnRules> naturalSpawn, Optional<EntityBehavior> behavior,
                            java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> extensions, EntityAppearance appearance,
                            Optional<MobCategory> category) {
        this(name, health, movementSpeed, damage, width, height, model, texture, animations, hostile, experience,
            lootTable, naturalSpawn, behavior, extensions, appearance, category, SpawnEggDefinition.DEFAULT);
    }

    public EntityDefinition {
        extensions = copyExtensions(extensions);
    }

    public EntityDefinition(String name, double health, double movementSpeed, double damage, float width, float height,
                            Identifier model, Identifier texture, Identifier animations, boolean hostile, int experience,
                            java.util.Optional<Identifier> lootTable, java.util.Optional<EntitySpawnRules> naturalSpawn,
                            java.util.Optional<EntityBehavior> behavior,
                            java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> extensions) {
        this(name, health, movementSpeed, damage, width, height, model, texture, animations, hostile, experience,
            lootTable, naturalSpawn, behavior, extensions, EntityAppearance.DEFAULT, Optional.empty());
    }

    public EntityDefinition(String name, double health, double movementSpeed, double damage, float width, float height,
                            Identifier model, Identifier texture, Identifier animations, boolean hostile, int experience,
                            Optional<Identifier> lootTable, Optional<EntitySpawnRules> naturalSpawn,
                            Optional<EntityBehavior> behavior,
                            java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> extensions, EntityAppearance appearance) {
        this(name, health, movementSpeed, damage, width, height, model, texture, animations, hostile, experience,
            lootTable, naturalSpawn, behavior, extensions, appearance, Optional.empty());
    }
    @Override
    public java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> extensions() {
        return copyExtensions(extensions);
    }

    private static java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> copyExtensions(
        java.util.Map<Identifier, com.mojang.serialization.Dynamic<?>> source) {
        var copy = new java.util.HashMap<Identifier, com.mojang.serialization.Dynamic<?>>();
        source.forEach((id, value) -> {
            var ops = com.mojang.serialization.JsonOps.INSTANCE;
            copy.put(id, new com.mojang.serialization.Dynamic<>(ops, value.convert(ops).getValue().deepCopy()));
        });
        return java.util.Map.copyOf(copy);
    }

    public EntityBehavior effectiveBehavior() {
        return behavior.orElseGet(() -> EntityBehavior.legacy(hostile));
    }

    /** 数据包侧的分类。一个静态承载类型可以服务多个分类。 */
    public MobCategory effectiveCategory() {
        return category.orElse(hostile ? MobCategory.MONSTER : MobCategory.CREATURE);
    }

    private record Presentation(EntityAppearance appearance, Optional<MobCategory> category, SpawnEggDefinition egg) {
        private static final MapCodec<Presentation> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            EntityAppearance.CODEC.optionalFieldOf("appearance", EntityAppearance.DEFAULT).forGetter(Presentation::appearance),
            MobCategory.CODEC.optionalFieldOf("category").forGetter(Presentation::category),
            SpawnEggDefinition.CODEC.optionalFieldOf("spawn_egg", SpawnEggDefinition.DEFAULT).forGetter(Presentation::egg)
        ).apply(builder, Presentation::new));
    }

    private static final MapCodec<EntityDefinition> FIELDS = RecordCodecBuilder.mapCodec(builder -> builder.group(
        Codec.STRING.fieldOf("name").forGetter(EntityDefinition::name),
        Codec.doubleRange(1, 1024).optionalFieldOf("health", 20.0).forGetter(EntityDefinition::health),
        Codec.doubleRange(0, 4).optionalFieldOf("movement_speed", 0.25).forGetter(EntityDefinition::movementSpeed),
        Codec.doubleRange(0, 2048).optionalFieldOf("damage", 2.0).forGetter(EntityDefinition::damage),
        Codec.floatRange(0.1F, 16).optionalFieldOf("width", 0.6F).forGetter(EntityDefinition::width),
        Codec.floatRange(0.1F, 16).optionalFieldOf("height", 1.8F).forGetter(EntityDefinition::height),
        Identifier.CODEC.fieldOf("model").forGetter(EntityDefinition::model),
        Identifier.CODEC.fieldOf("texture").forGetter(EntityDefinition::texture),
        Identifier.CODEC.fieldOf("animations").forGetter(EntityDefinition::animations),
        Codec.BOOL.optionalFieldOf("hostile", false).forGetter(EntityDefinition::hostile),
        Codec.intRange(0, 10000).optionalFieldOf("experience", 0).forGetter(EntityDefinition::experience),
        Identifier.CODEC.optionalFieldOf("loot_table").forGetter(EntityDefinition::lootTable),
        EntitySpawnRules.CODEC.optionalFieldOf("natural_spawn").forGetter(EntityDefinition::naturalSpawn),
        EntityBehavior.CODEC.optionalFieldOf("behavior").forGetter(EntityDefinition::behavior),
        EntityDefinitionExtensions.CODEC.optionalFieldOf("extensions", java.util.Map.of()).forGetter(EntityDefinition::extensions),
        Presentation.CODEC.forGetter(definition -> new Presentation(definition.appearance(), definition.category(), definition.spawnEgg()))
    ).apply(builder, (name, health, movementSpeed, damage, width, height, model, texture, animations, hostile, experience,
                      lootTable, naturalSpawn, behavior, extensions, presentation) ->
        new EntityDefinition(name, health, movementSpeed, damage, width, height, model, texture, animations, hostile,
            experience, lootTable, naturalSpawn, behavior, extensions, presentation.appearance(), presentation.category(), presentation.egg())));

    public static final Codec<EntityDefinition> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Codec.intRange(1, 1).fieldOf("schema").forGetter(definition -> 1),
        FIELDS.forGetter(definition -> definition)
    ).apply(builder, (schema, definition) -> definition));
}
