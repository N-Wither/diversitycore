package net.aquiferic.diversitycore.content.entity;

import java.util.Optional;
import net.aquiferic.diversitycore.api.datapack.EntityDefinition;
import net.aquiferic.diversitycore.datapack.DatapackDefinitions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.aquiferic.diversitycore.api.datapack.EntityBehavior;
import net.aquiferic.diversitycore.api.datapack.EntityBehaviorProviders;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class DatapackMob extends PathfinderMob {
    private static final EntityDataAccessor<String> ID =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> WIDTH =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> EYE_HEIGHT =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> VISUAL_SCALE =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> MODEL =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> TEXTURE =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ANIMATION =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.STRING);
    private static final byte ATTACK_EVENT = 61;
    private int lastAttackTick = -1;
    private EntityDefinition applied;
    private static final EntityDataAccessor<String> PHASE =
        SynchedEntityData.defineId(DatapackMob.class, EntityDataSerializers.STRING);
    private int phaseTicks;
    private int enabledGoals;

    public String phase() {
        return entityData.get(PHASE);
    }

    private EntityBehavior behavior = EntityBehavior.legacy(false);
    private SimpleParticleType ambientParticle;

    public DatapackMob(EntityType<? extends DatapackMob> type, Level level) {
        super(type, level);
    }

    /** 数据包定义的身份，与承载实体的 EntityType ID 相互独立。 */
    public Optional<Identifier> logicalId() {
        String id = entityData.get(ID);
        return id.isEmpty() ? Optional.empty() : Optional.ofNullable(Identifier.tryParse(id));
    }

    public Identifier modelId() {
        String id = entityData.get(MODEL);
        return id.isEmpty() ? null : Identifier.tryParse(id);
    }

    public Identifier textureId() {
        String id = entityData.get(TEXTURE);
        return id.isEmpty() ? null : Identifier.tryParse(id);
    }

    public Identifier animationId() {
        String id = entityData.get(ANIMATION);
        return id.isEmpty() ? null : Identifier.tryParse(id);
    }

    public float attackAge(float partialTick) {
        return lastAttackTick < 0 ? -1 : tickCount - lastAttackTick + partialTick;
    }

    public float visualScale() {
        return entityData.get(VISUAL_SCALE);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, net.minecraft.world.entity.Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) level.broadcastEntityEvent(this, ATTACK_EVENT);
        return hit;
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == ATTACK_EVENT) lastAttackTick = tickCount;
        else super.handleEntityEvent(event);
    }

    public void initialize(Identifier id, EntityDefinition definition) {
        entityData.set(ID, id.toString());
        apply(definition, true);
    }

    private void apply(EntityDefinition definition, boolean freshSpawn) {
        var config = definition.effectiveBehavior();
        if (applied == null || !behavior.equals(config)) {
            installBehavior(config);
        }
        applied = definition;
        entityData.set(MODEL, definition.model().toString());
        entityData.set(TEXTURE, definition.texture().toString());
        entityData.set(ANIMATION, definition.animations().toString());
        xpReward = definition.experience();
        setCustomName(Component.translatable(definition.name()));
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(definition.health());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(definition.movementSpeed());
        getAttribute(Attributes.FLYING_SPEED).setBaseValue(definition.movementSpeed());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(definition.damage());
        var appearance = definition.appearance();
        getAttribute(Attributes.SCALE).setBaseValue(appearance.scale());
        entityData.set(WIDTH, definition.width());
        entityData.set(HEIGHT, definition.height());
        entityData.set(EYE_HEIGHT, appearance.eyeHeight().orElse(0F));
        entityData.set(VISUAL_SCALE, appearance.visualScale());
        ambientParticle = appearance.ambientParticle().flatMap(BuiltInRegistries.PARTICLE_TYPE::getOptional)
            .filter(SimpleParticleType.class::isInstance).map(SimpleParticleType.class::cast).orElse(null);
        refreshDimensions();
        if (freshSpawn) {
            appearance.equipment().forEach((slot, item) -> BuiltInRegistries.ITEM.getOptional(item)
                .ifPresent(value -> setItemSlot(slot, new ItemStack(value))));
            setHealth(getMaxHealth());
        } else if (getHealth() > getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    private void installBehavior(EntityBehavior config) {
        goalSelector.removeAllGoals(goal -> true);
        targetSelector.removeAllGoals(goal -> true);
        getNavigation().stop();
        setTarget(null);
        behavior = config;
        setNoGravity(config.navigation().equals("flying"));
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(config.detectionRange());
        getAttribute(Attributes.ARMOR).setBaseValue(config.armor());
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(config.knockbackResistance());
        switch (config.navigation()) {
            case "flying" -> {
                moveControl = new FlyingMoveControl<>(this, 30, true);
                navigation = new FlyingPathNavigation(this, level());
            }
            case "aquatic" -> {
                moveControl = new SmoothSwimmingMoveControl<>(this, 85, 10, 1, 0.1F, false);
                navigation = new WaterBoundPathNavigation(this, level());
            }
            default -> {
                moveControl = new MoveControl(this);
                navigation = new GroundPathNavigation(this, level());
                goalSelector.addGoal(0, new FloatGoal(this));
            }
        }
        installProvider(config, null, -1);
        for (int i = 0; i < config.goals().size(); i++) installProvider(config, config.goals().get(i), i);
        if (config.program().isEmpty()) {
            enabledGoals = -1;
            entityData.set(PHASE, "");
            phaseTicks = 0;
        } else {
            enabledGoals = 0;
        }
    }

    private void installProvider(EntityBehavior config, EntityBehavior.Rule rule, int index) {
        var provider = EntityBehaviorProviders.find(rule == null ? config.provider() : rule.provider());
        if (provider == null) return;
        provider.install(this, config, new EntityBehaviorProviders.Goals() {
            @Override public void goal(int priority, Goal goal) {
                goalSelector.addGoal(rule == null ? priority : rule.priority(), restrictActivity(goal, config, rule, index));
            }
            @Override public void target(int priority, Goal goal) {
                targetSelector.addGoal(rule == null ? priority : rule.priority(), restrictActivity(goal, config, rule, index));
            }
        });
    }

    private Goal restrictActivity(Goal goal, EntityBehavior config, EntityBehavior.Rule rule, int index) {
        if (rule == null && config.activity() == EntityBehavior.Activity.ALWAYS) return goal;
        var gated = new Goal() {
            private boolean allowed() {
                if (!config.activity().permits(level())) return false;
                if (rule == null) return true;
                if ((enabledGoals & (1 << index)) == 0) return false;
                float health = getHealth() / getMaxHealth();
                return rule.activity().permits(level()) && health >= rule.minHealth() && health <= rule.maxHealth();
            }
            @Override public boolean canUse() { return allowed() && goal.canUse(); }
            @Override public boolean canContinueToUse() { return allowed() && goal.canContinueToUse(); }
            @Override public boolean isInterruptable() { return goal.isInterruptable(); }
            @Override public boolean requiresUpdateEveryTick() { return goal.requiresUpdateEveryTick(); }
            @Override public void start() { goal.start(); }
            @Override public void stop() { goal.stop(); }
            @Override public void tick() { goal.tick(); }
        };
        gated.setFlags(goal.getFlags());
        return gated;
    }

    @Override
    public boolean fireImmune() {
        return behavior != null && behavior.fireImmune();
    }

    @Override
    public boolean canBreatheUnderwater() {
        return behavior != null && behavior.navigation().equals("aquatic");
    }

    @Override
    public boolean requiresCustomPersistence() {
        return super.requiresCustomPersistence() || behavior != null && behavior.persistent();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ID, "");
        builder.define(PHASE, "");
        builder.define(MODEL, "");
        builder.define(TEXTURE, "");
        builder.define(ANIMATION, "");
        builder.define(WIDTH, 0.6F);
        builder.define(HEIGHT, 1.8F);
        builder.define(EYE_HEIGHT, 0F);
        builder.define(VISUAL_SCALE, 1F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (WIDTH.equals(key) || HEIGHT.equals(key) || EYE_HEIGHT.equals(key)) refreshDimensions();
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        float height = entityData.get(HEIGHT);
        float eyeHeight = entityData.get(EYE_HEIGHT);
        var dimensions = EntityDimensions.scalable(entityData.get(WIDTH), height);
        return eyeHeight > 0 ? dimensions.withEyeHeight(Math.min(eyeHeight, height)) : dimensions;
    }

    private net.aquiferic.diversitycore.api.datapack.BehaviorProgram.Inputs behaviorInputs() {
        return new net.aquiferic.diversitycore.api.datapack.BehaviorProgram.Inputs(getHealth() / getMaxHealth(),
            level().isBrightOutside(), isInWater(), getTarget() != null, phaseTicks);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel && behavior.program().isPresent()) {
            var program = behavior.program().get();
            String current = phase();
            if (!program.phases().containsKey(current)) {
                current = program.initial();
                phaseTicks = 0;
            }
            var inputs = behaviorInputs();
            String next = program.phases().get(current).next(current, inputs);
            if (!next.equals(current)) {
                phaseTicks = 0;
                inputs = behaviorInputs();
            }
            entityData.set(PHASE, next);
            enabledGoals = Math.max(0, program.phases().get(next).tree().evaluate(inputs));
            if (phaseTicks < Integer.MAX_VALUE) phaseTicks++;
        }
        super.tick();
        if (level() instanceof ServerLevel server) {
            if (applied == null || tickCount % 40 == 0) {
                var definition = logicalId().map(DatapackDefinitions.entities(server.getServer())::get).orElse(null);
                if (definition != null && definition != applied) apply(definition, false);
            }
            if (ambientParticle != null && isAlive() && tickCount % 20 == 0) {
                server.sendParticles(ambientParticle, getX(), getY(0.65), getZ(), 1, 0.15, 0.15, 0.15, 0);
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return applied == null ? super.getAmbientSound()
            : applied.appearance().ambientSound().flatMap(BuiltInRegistries.SOUND_EVENT::getOptional).orElseGet(super::getAmbientSound);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return applied == null ? super.getHurtSound(source)
            : applied.appearance().hurtSound().flatMap(BuiltInRegistries.SOUND_EVENT::getOptional).orElseGet(() -> super.getHurtSound(source));
    }

    @Override
    protected SoundEvent getDeathSound() {
        return applied == null ? super.getDeathSound()
            : applied.appearance().deathSound().flatMap(BuiltInRegistries.SOUND_EVENT::getOptional).orElseGet(super::getDeathSound);
    }

    @Override
    protected void dropFromLootTable(ServerLevel level, net.minecraft.world.damagesource.DamageSource source,
                                     boolean playerKilled) {
        if (applied != null && applied.lootTable().isPresent()) {
            dropFromLootTable(level, source, playerKilled, net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.LOOT_TABLE, applied.lootTable().orElseThrow()));
        } else {
            super.dropFromLootTable(level, source, playerKilled);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("diversitycore_phase", phase());
        output.putInt("diversitycore_phase_ticks", phaseTicks);
        logicalId().ifPresent(id -> output.putString("diversitycore_definition", id.toString()));
        output.putFloat("diversitycore_width", entityData.get(WIDTH));
        output.putFloat("diversitycore_height", entityData.get(HEIGHT));
        output.putFloat("diversitycore_eye_height", entityData.get(EYE_HEIGHT));
        output.putFloat("diversitycore_visual_scale", entityData.get(VISUAL_SCALE));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(PHASE, input.getStringOr("diversitycore_phase", ""));
        phaseTicks = Math.max(0, input.getIntOr("diversitycore_phase_ticks", 0));
        entityData.set(ID, input.getStringOr("diversitycore_definition", ""));
        entityData.set(WIDTH, Math.clamp(input.getFloatOr("diversitycore_width", 0.6F), 0.1F, 16F));
        entityData.set(HEIGHT, Math.clamp(input.getFloatOr("diversitycore_height", 1.8F), 0.1F, 16F));
        entityData.set(EYE_HEIGHT, Math.clamp(input.getFloatOr("diversitycore_eye_height", 0F), 0F, 16F));
        entityData.set(VISUAL_SCALE, Math.clamp(input.getFloatOr("diversitycore_visual_scale", 1F), 0.25F, 4F));
    }
}
