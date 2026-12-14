package net.aquiferic.diversitycore.api.datapack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;

/** 生物行为参数。provider 指向内置或外部模组注册的行为。 */
public record EntityBehavior(Identifier provider, String navigation, double detectionRange, double attackRange,
                             int attackCooldown, boolean persistent, boolean fireImmune, double armor,
                             double knockbackResistance, Optional<Integer> targetPriority, Activity activity,
                             java.util.List<Rule> goals, Optional<BehaviorProgram> program) {
    public record Rule(Identifier provider, int priority, Activity activity, float minHealth, float maxHealth) {
        static final Codec<Rule> CODEC = RecordCodecBuilder.<Rule>create(builder -> builder.group(
            Identifier.CODEC.fieldOf("provider").forGetter(Rule::provider),
            Codec.intRange(0, 31).fieldOf("priority").forGetter(Rule::priority),
            Activity.CODEC.optionalFieldOf("activity", Activity.ALWAYS).forGetter(Rule::activity),
            Codec.floatRange(0, 1).optionalFieldOf("min_health", 0F).forGetter(Rule::minHealth),
            Codec.floatRange(0, 1).optionalFieldOf("max_health", 1F).forGetter(Rule::maxHealth)
        ).apply(builder, Rule::new)).validate(rule ->
            EntityBehaviorProviders.find(rule.provider) != null && rule.minHealth <= rule.maxHealth
                ? com.mojang.serialization.DataResult.success(rule)
                : com.mojang.serialization.DataResult.error(() -> "Invalid behavior rule " + rule.provider));
    }

    public EntityBehavior {
        goals = java.util.List.copyOf(goals);
    }

    public EntityBehavior(Identifier provider, String navigation, double detectionRange, double attackRange,
                          int attackCooldown, boolean persistent, boolean fireImmune, double armor,
                          double knockbackResistance, Optional<Integer> targetPriority, Activity activity) {
        this(provider, navigation, detectionRange, attackRange, attackCooldown, persistent, fireImmune,
            armor, knockbackResistance, targetPriority, activity, java.util.List.of(), Optional.empty());
    }

    public enum Activity implements StringRepresentable {
        ALWAYS("always"), DAY("day"), NIGHT("night");

        private static final Codec<Activity> CODEC = StringRepresentable.fromEnum(Activity::values);
        private final String name;

        Activity(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        public boolean permits(Level level) {
            return this == ALWAYS || (this == DAY) == level.isBrightOutside();
        }
    }

    public EntityBehavior(Identifier provider, String navigation, double detectionRange, double attackRange,
                          int attackCooldown, boolean persistent, boolean fireImmune, double armor,
                          double knockbackResistance) {
        this(provider, navigation, detectionRange, attackRange, attackCooldown, persistent, fireImmune, armor,
            knockbackResistance, Optional.empty(), Activity.ALWAYS);
    }

    public static final Codec<EntityBehavior> CODEC = RecordCodecBuilder.<EntityBehavior>create(builder -> builder.group(
        Identifier.CODEC.optionalFieldOf("provider", Identifier.parse("diversitycore:stationary")).forGetter(EntityBehavior::provider),
        Codec.stringResolver(java.util.function.Function.identity(),
            name -> java.util.Set.of("ground", "flying", "aquatic").contains(name) ? name : null)
            .optionalFieldOf("navigation", "ground").forGetter(EntityBehavior::navigation),
        Codec.doubleRange(1, 128).optionalFieldOf("detection_range", 16.0).forGetter(EntityBehavior::detectionRange),
        Codec.doubleRange(0.5, 16).optionalFieldOf("attack_range", 2.0).forGetter(EntityBehavior::attackRange),
        Codec.intRange(1, 1200).optionalFieldOf("attack_cooldown", 20).forGetter(EntityBehavior::attackCooldown),
        Codec.BOOL.optionalFieldOf("persistent", false).forGetter(EntityBehavior::persistent),
        Codec.BOOL.optionalFieldOf("fire_immune", false).forGetter(EntityBehavior::fireImmune),
        Codec.doubleRange(0, 30).optionalFieldOf("armor", 0.0).forGetter(EntityBehavior::armor),
        Codec.doubleRange(0, 1).optionalFieldOf("knockback_resistance", 0.0).forGetter(EntityBehavior::knockbackResistance),
        Codec.intRange(0, 31).optionalFieldOf("target_priority").forGetter(EntityBehavior::targetPriority),
        Activity.CODEC.optionalFieldOf("activity", Activity.ALWAYS).forGetter(EntityBehavior::activity),
        Rule.CODEC.listOf(0, 16).optionalFieldOf("goals", java.util.List.of()).forGetter(EntityBehavior::goals),
        BehaviorProgram.CODEC.optionalFieldOf("program").forGetter(EntityBehavior::program)
    ).apply(builder, EntityBehavior::new)).validate(config ->
        EntityBehaviorProviders.find(config.provider()) != null && config.program().map(p -> p.valid(config.goals.size())).orElse(true)
            ? com.mojang.serialization.DataResult.success(config)
            : com.mojang.serialization.DataResult.error(() -> "Invalid AI program or provider " + config.provider()));

    public static EntityBehavior legacy(boolean hostile) {
        return new EntityBehavior(Identifier.fromNamespaceAndPath("diversitycore", hostile ? "melee" : "wander"),
            "ground", 16, 2, 20, false, false, 0, 0);
    }
}
