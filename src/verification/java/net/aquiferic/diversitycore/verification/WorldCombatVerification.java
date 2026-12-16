package net.aquiferic.diversitycore.verification;

import java.util.Comparator;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Items;

/** Observe networked combat while using normal client attack packets. */
final class WorldCombatVerification {
    private int ticks;
    private int lastSwing;
    private DatapackMob opponent;
    private boolean attacked;
    private boolean hurt;
    private int observedDeathTime;

    void tick(Minecraft client, LocalPlayer player) {
        if (!player.getMainHandItem().is(Items.DIAMOND_SWORD)) return;
        if (++ticks > 320) throw new AssertionError("Timed out observing all three combat transitions");
        if (opponent == null) {
            opponent = client.level.getEntitiesOfClass(DatapackMob.class, player.getBoundingBox().inflate(5),
                mob -> mob.logicalId().filter(id -> id.getPath().equals("forest_spirit")).isPresent())
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
            return;
        }
        if (!attacked) {
            float age = opponent.attackAge(0);
            if (age >= 2 && age <= 8) {
                attacked = true;
                lastSwing = ticks;
                System.out.println("DCORE_WORLD_COMBAT_ATTACK age=" + age);
                Screenshot.grab(client, false);
            }
            return;
        }
        if (!hurt && opponent.hurtTime >= 3 && opponent.hurtTime <= 8 && opponent.deathTime == 0) {
            hurt = true;
            System.out.println("DCORE_WORLD_COMBAT_HURT hurtTime=" + opponent.hurtTime);
            Screenshot.grab(client, false);
        }
        if (lastSwing == Integer.MAX_VALUE) {
            if (opponent.isRemoved()) client.stop();
            return;
        }
        if (opponent.deathTime > 0) {
            observedDeathTime = Math.max(observedDeathTime, (int) opponent.deathTime);
            if (observedDeathTime >= 19 && hurt) {
                var dispatcher = client.getEntityRenderDispatcher();
                if (!(dispatcher.getRenderer(opponent) instanceof net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer renderer)) {
                    throw new AssertionError("Datapack combatant did not have the datapack renderer");
                }
                var state = renderer.createRenderState();
                renderer.extractRenderState(opponent, state, 0);
                if (!"death".equals(state.dominantAnimation())) throw new AssertionError("Final death frame lost animation priority");
                System.out.println("DCORE_WORLD_COMBAT_DEATH deathTime=" + observedDeathTime);
                Screenshot.grab(client, false);
                lastSwing = Integer.MAX_VALUE;
            }
        }
        if (opponent.isAlive() && player.distanceToSqr(opponent) < 12 && ticks - lastSwing >= 23) {
            client.gameMode.attack(player, opponent);
            lastSwing = ticks;
        }
    }
}
