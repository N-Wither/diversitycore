package net.aquiferic.diversitycore.mixin.client;

import com.mojang.blaze3d.audio.Channel;
import net.aquiferic.diversitycore.client.HallucinationAudio;
import net.aquiferic.diversitycore.client.HallucinationFilter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Channel.class)
abstract class ChannelMixin {
    @Shadow @Final private int source;
    @Unique private HallucinationFilter diversitycore$filter;

    // play covers the first sample of new sounds. ChannelAccess calls updateStream for all live channels.
    @Inject(method = {"play", "updateStream"}, at = @At("HEAD"))
    private void diversitycore$applyMuffling(CallbackInfo callback) {
        var mix = HallucinationAudio.current();
        if (mix == HallucinationFilter.Mix.DRY) {
            diversitycore$releaseFilter();
            return;
        }
        if (diversitycore$filter == null) diversitycore$filter = new HallucinationFilter(source);
        diversitycore$filter.apply(mix);
    }

    @ModifyArg(method = "setPitch", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/AL10;alSourcef(IIF)V"), index = 2)
    private float diversitycore$adjustPitch(float pitch) {
        return diversitycore$filter == null ? pitch : diversitycore$filter.pitch(pitch);
    }

    @ModifyArg(method = "setVolume", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openal/AL10;alSourcef(IIF)V"), index = 2)
    private float diversitycore$adjustVolume(float volume) {
        return diversitycore$filter == null ? volume : diversitycore$filter.volume(volume);
    }

    @Inject(method = "destroy", at = @At("HEAD"))
    private void diversitycore$destroyFilter(CallbackInfo callback) {
        diversitycore$releaseFilter();
    }

    @Unique
    private void diversitycore$releaseFilter() {
        if (diversitycore$filter != null) {
            diversitycore$filter.release();
            diversitycore$filter = null;
        }
    }
}
