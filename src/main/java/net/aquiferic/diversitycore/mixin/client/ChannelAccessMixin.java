package net.aquiferic.diversitycore.mixin.client;

import java.util.concurrent.Executor;
import net.aquiferic.diversitycore.client.HallucinationAudio;
import net.aquiferic.diversitycore.client.HallucinationFilter.Mix;
import net.aquiferic.diversitycore.client.HallucinationReverb;
import net.minecraft.client.sounds.ChannelAccess;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChannelAccess.class)
abstract class ChannelAccessMixin {
    @Shadow @Final private Executor executor;

    // Keep short sounds' tails alive even between sources. Release after the final dry channel update.
    @Inject(method = "scheduleTick", at = @At("TAIL"))
    private void diversitycore$finishReverb(CallbackInfo callback) {
        if (HallucinationReverb.allocated() && HallucinationAudio.current() == Mix.DRY) {
            executor.execute(HallucinationReverb::releaseIfIdle);
        }
    }

    @Inject(method = "clear", at = @At("TAIL"))
    private void diversitycore$closeReverb(CallbackInfo callback) {
        HallucinationReverb.releaseIfIdle();
    }
}
