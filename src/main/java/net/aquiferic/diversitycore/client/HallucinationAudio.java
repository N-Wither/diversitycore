package net.aquiferic.diversitycore.client;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.client.HallucinationFilter.Mix;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = DiversityCore.MODID, value = Dist.CLIENT)
public final class HallucinationAudio {
    private HallucinationAudio() {}

    // The sound thread reads a single immutable snapshot and never accesses player data.
    private static volatile Mix current = Mix.DRY;

    public static Mix current() {
        return current;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        current = Minecraft.getInstance().player instanceof HallucinationVision vision
            ? vision.diversitycore$audioMix() : Mix.DRY;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        current = Mix.DRY;
    }
}
