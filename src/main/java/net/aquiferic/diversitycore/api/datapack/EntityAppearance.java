package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/** 可选的尺寸、声音、粒子和初始装备。 */
public record EntityAppearance(float scale, float visualScale, Optional<Float> eyeHeight,
                               Optional<Identifier> ambientSound, Optional<Identifier> hurtSound,
                               Optional<Identifier> deathSound, Optional<Identifier> ambientParticle,
                               Map<EquipmentSlot, Identifier> equipment) {
    public static final EntityAppearance DEFAULT = new EntityAppearance(1, 1, Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Map.of());

    private static final Codec<Identifier> SOUND = Identifier.CODEC.validate(id ->
        BuiltInRegistries.SOUND_EVENT.getOptional(id).isPresent() ? DataResult.success(id)
            : DataResult.error(() -> "Unknown sound event " + id));
    private static final Codec<Identifier> PARTICLE = Identifier.CODEC.validate(id ->
        BuiltInRegistries.PARTICLE_TYPE.getOptional(id).orElse(null) instanceof SimpleParticleType ? DataResult.success(id)
            : DataResult.error(() -> "Expected a registered particle without parameters: " + id));
    private static final Codec<Identifier> ITEM = Identifier.CODEC.validate(id ->
        BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR).isPresent() ? DataResult.success(id)
            : DataResult.error(() -> "Expected a registered equipment item: " + id));

    public static final Codec<EntityAppearance> CODEC = RecordCodecBuilder.create(builder -> builder.group(
        Codec.floatRange(0.25F, 4).optionalFieldOf("scale", 1F).forGetter(EntityAppearance::scale),
        Codec.floatRange(0.25F, 4).optionalFieldOf("visual_scale", 1F).forGetter(EntityAppearance::visualScale),
        Codec.floatRange(0.01F, 16).optionalFieldOf("eye_height").forGetter(EntityAppearance::eyeHeight),
        SOUND.optionalFieldOf("ambient_sound").forGetter(EntityAppearance::ambientSound),
        SOUND.optionalFieldOf("hurt_sound").forGetter(EntityAppearance::hurtSound),
        SOUND.optionalFieldOf("death_sound").forGetter(EntityAppearance::deathSound),
        PARTICLE.optionalFieldOf("ambient_particle").forGetter(EntityAppearance::ambientParticle),
        Codec.unboundedMap(EquipmentSlot.CODEC, ITEM).optionalFieldOf("equipment", Map.of()).forGetter(EntityAppearance::equipment)
    ).apply(builder, EntityAppearance::new));

    public EntityAppearance {
        equipment = Map.copyOf(equipment);
    }
}
