package net.aquiferic.diversitycore.api.datapack;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;

public final class EntityBehaviorProviders {
    private static final Map<Identifier, Provider> PROVIDERS = new ConcurrentHashMap<>();

    static {
        builtin("wander", EntityBehaviorProviders::wander);
        builtin("stationary", (mob, config, goals) -> {});
        builtin("avoid_player", (mob, config, goals) -> {
            goals.goal(2, new AvoidEntityGoal<>(mob, Player.class, (float) config.detectionRange(), 1, 1.2));
            if (config.goals().isEmpty()) wander(mob, config, goals);
        });
        builtin("follow_player", (mob, config, goals) -> {
            goals.goal(2, new FollowPlayerGoal(mob, config.detectionRange()));
            if (config.goals().isEmpty()) wander(mob, config, goals);
        });
        builtin("melee", (mob, config, goals) -> {
            goals.target(config.targetPriority().orElse(2), new NearestAttackableTargetGoal<>(mob, Player.class, true));
            combat(mob, config, goals);
        });
        builtin("neutral", (mob, config, goals) -> {
            goals.target(config.targetPriority().orElse(1), new HurtByTargetGoal(mob));
            combat(mob, config, goals);
        });
    }

    private EntityBehaviorProviders() {}

    @FunctionalInterface
    public interface Provider {
        /** 在服务端创建此实体专用的 Goal，定义变化时将重新调用。 */
        void install(DatapackMob mob, EntityBehavior config, Goals goals);
    }

    public interface Goals {
        void goal(int priority, Goal goal);
        void target(int priority, Goal goal);
    }

    public static void register(Identifier id, Provider provider) {
        if (PROVIDERS.putIfAbsent(id, provider) != null) throw new IllegalArgumentException("Duplicate behavior " + id);
    }

    public static Provider find(Identifier id) {
        return PROVIDERS.get(id);
    }

    private static void builtin(String id, Provider provider) {
        register(Identifier.fromNamespaceAndPath("diversitycore", id), provider);
    }

    private static void wander(DatapackMob mob, EntityBehavior config, Goals goals) {
        Goal goal = switch (config.navigation()) {
            case "flying" -> new WaterAvoidingRandomFlyingGoal(mob, 1);
            case "aquatic" -> new RandomSwimmingGoal(mob, 1, 30);
            default -> new RandomStrollGoal(mob, 1);
        };
        goals.goal(5, goal);
    }

    private static void combat(DatapackMob mob, EntityBehavior config, Goals goals) {
        goals.goal(2, new MeleeAttackGoal(mob, 1, false) {
            private long nextAttackAt;

            @Override
            protected void checkAndPerformAttack(net.minecraft.world.entity.LivingEntity target) {
                long now = mob.level().getGameTime();
                if (now >= nextAttackAt && mob.distanceToSqr(target) <= config.attackRange() * config.attackRange()
                    && mob.getSensing().hasLineOfSight(target)
                    && mob.level() instanceof net.minecraft.server.level.ServerLevel server) {
                    nextAttackAt = now + config.attackCooldown();
                    mob.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
                    mob.doHurtTarget(server, target);
                }
            }
        });
        if (config.goals().isEmpty()) wander(mob, config, goals);
    }

    private static final class FollowPlayerGoal extends Goal {
        private final DatapackMob mob;
        private final double range;
        private Player player;
        private int ticksUntilRepath;

        private FollowPlayerGoal(DatapackMob mob, double range) {
            this.mob = mob;
            this.range = range;
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            player = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), range,
                entity -> entity.isAlive() && !entity.isSpectator());
            return player != null && mob.distanceToSqr(player) > 9;
        }

        @Override
        public boolean canContinueToUse() {
            return player != null && player.level() == mob.level() && player.isAlive() && !player.isSpectator()
                && mob.distanceToSqr(player) > 4 && mob.distanceToSqr(player) <= range * range;
        }

        @Override
        public void start() {
            ticksUntilRepath = 0;
        }

        @Override
        public void tick() {
            mob.getLookControl().setLookAt(player);
            if (--ticksUntilRepath <= 0) {
                ticksUntilRepath = adjustedTickDelay(10);
                mob.getNavigation().moveTo(player, 1);
            }
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            player = null;
        }
    }
}
