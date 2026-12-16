package net.aquiferic.diversitycore.verification;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

@EventBusSubscriber(modid = "diversitycore_verification", value = Dist.CLIENT)
public final class ReleaseResourceVerification {
    static final boolean ENABLED = Boolean.getBoolean("diversitycore.verifyReleaseResources");
    private static final Set<String> SOUND_IDS =
        Set.of("minecraft:entity.cat.ambient", "minecraft:entity.cat.hurt", "minecraft:entity.cat.death");
    private static final Set<String> RECEIVED = ConcurrentHashMap.newKeySet();
    private static int models;
    private static int consecutiveCrowdFrames;

    private ReleaseResourceVerification() {}

    @SubscribeEvent
    public static void sound(PlaySoundEvent event) {
        if (!ENABLED) return;
        String id = event.getOriginalSound().getIdentifier().toString();
        if (SOUND_IDS.contains(id) && RECEIVED.add(id)) System.out.println("DCORE_RELEASE_SOUND " + id);
    }

    @SubscribeEvent
    public static void rendered(RenderLivingEvent.Post<?, ?, ?> event) {
        if (ENABLED && event.getRenderState() instanceof DatapackMobRenderer.State) models++;
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Post event) {
        if (!ENABLED) return;
        consecutiveCrowdFrames = models >= 40 ? consecutiveCrowdFrames + 1 : 0;
        models = 0;
    }

    static boolean crowdRendered() {
        return consecutiveCrowdFrames >= 10;
    }

    static boolean soundsObserved() {
        return RECEIVED.containsAll(SOUND_IDS);
    }
}
