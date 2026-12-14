package net.aquiferic.diversitycore.verification;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** 检查真实联机实体的客户端渲染状态。场景由隔离专用服摆放。 */
@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class WorldMotionVerification {
    private static final Set<String> REQUIRED = Set.of("idle", "walk", "run", "jump", "swim", "fly");
    private static final Map<UUID, Vec3> ORIGINS = new HashMap<>();
    private static final Set<String> OBSERVED = new HashSet<>();
    private static int ticks;

    private WorldMotionVerification() {}

    @SubscribeEvent
    public static void inspect(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("diversitycore.verifyMotion")) return;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.level == null) return;
        var mobs = client.level.getEntitiesOfClass(DatapackMob.class, player.getBoundingBox().inflate(32),
            mob -> mob.logicalId().filter(id -> id.getNamespace().equals("dcore_motion")).isPresent());
        if (mobs.isEmpty() && ticks == 0) return;
        if (++ticks > 600) throw new AssertionError("Timed out waiting for movement clips. Observed: " + OBSERVED);
        for (var mob : mobs) {
            if (!(client.getEntityRenderDispatcher().getRenderer(mob) instanceof DatapackMobRenderer renderer)) continue;
            var state = renderer.createRenderState();
            renderer.extractRenderState(mob, state, 0);
            var position = new Vec3(mob.getX(), mob.getY(), mob.getZ());
            var start = ORIGINS.computeIfAbsent(mob.getUUID(), unused -> position);
            String clip = state.dominantAnimation();
            if (clip == null || !REQUIRED.contains(clip)) continue;
            double travel = start.distanceTo(position);
            if (!clip.equals("idle") && travel < 0.25) continue;
            if (OBSERVED.add(clip)) {
                System.out.println("DCORE_MOTION " + clip + " id=" + mob.logicalId().orElseThrow()
                    + " speed=" + state.walkAnimationSpeed + " displacement=" + travel);
                Screenshot.grab(client, false);
            }
        }
        if (OBSERVED.containsAll(REQUIRED)) {
            System.out.println("DCORE_MOTION_COMPLETED");
            client.stop();
        }
    }
}
