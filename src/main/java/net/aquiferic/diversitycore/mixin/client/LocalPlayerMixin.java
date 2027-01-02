package net.aquiferic.diversitycore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.List;
import net.aquiferic.diversitycore.client.HallucinationFilter;
import net.aquiferic.diversitycore.client.HallucinationVision;
import net.aquiferic.diversitycore.registry.ModMobEffects;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin implements HallucinationVision {
    @Unique private static final int DIVERSITYCORE_FADE_TICKS = 40;
    @Unique private int diversitycore$previousFade;
    @Unique private int diversitycore$fade;
    @Unique private float diversitycore$previousBoost;
    @Unique private float diversitycore$boost;
    @Unique private double diversitycore$phase;
    @Unique private double diversitycore$phaseStep;

    @Inject(method = "tick", at = @At("TAIL"))
    private void diversitycore$tickHallucination(CallbackInfo callback) {
        var effect = ((LocalPlayer) (Object) this).getEffect(ModMobEffects.HALLUCINATION);
        if (effect == null && diversitycore$fade == 0 && diversitycore$previousFade == 0) return;

        // Ramp down before expiry. If cleared early, continue from the current strength.
        int target = effect == null ? 0 : effect.isInfiniteDuration() ? DIVERSITYCORE_FADE_TICKS
            : Math.min(DIVERSITYCORE_FADE_TICKS, effect.getDuration());
        diversitycore$previousFade = diversitycore$fade;
        diversitycore$fade += Integer.compare(target, diversitycore$fade);

        // The amplifier starts at zero. Diminishing returns keep extreme command levels readable.
        diversitycore$previousBoost = diversitycore$boost;
        if (effect != null) {
            int amplifier = effect.getAmplifier();
            float desired = amplifier / (amplifier + 3.0F);
            if (diversitycore$previousFade == 0) {
                diversitycore$previousBoost = diversitycore$boost = desired;
                diversitycore$phase = 0.0;
            } else {
                diversitycore$boost = Mth.approach(diversitycore$boost, desired, 0.05F);
            }
        }
        // Accumulate phase so level changes and early clears never restart the wave.
        diversitycore$phaseStep = Math.TAU / 160.0 * (1.0 + 2.0 * diversitycore$boost);
        diversitycore$phase = (diversitycore$phase + diversitycore$phaseStep) % Math.TAU;
    }

    @Override
    public float diversitycore$hallucinationStrength(float partialTick) {
        float t = Mth.lerp(partialTick, diversitycore$previousFade, diversitycore$fade) / DIVERSITYCORE_FADE_TICKS;
        return t * t * (3.0F - 2.0F * t);
    }

    @Override
    public HallucinationFilter.Mix diversitycore$audioMix() {
        return HallucinationFilter.Mix.of(diversitycore$hallucinationStrength(1.0F), diversitycore$boost, diversitycore$phase);
    }

    @Override
    public float diversitycore$channelOffset(float partialTick) {
        float boost = Mth.lerp(partialTick, diversitycore$previousBoost, diversitycore$boost);
        double phase = diversitycore$phase - (1.0 - partialTick) * diversitycore$phaseStep;
        return (1.0F + 1.6F * boost) * (2.3F + 0.7F * (float) Math.sin(phase));
    }

    @ModifyReturnValue(method = "getActivePostEffects", at = @At("RETURN"))
    private List<Identifier> diversitycore$hallucinationShader(List<Identifier> effects) {
        var hallucination = ModMobEffects.HALLUCINATION;
        if ((diversitycore$fade == 0 && diversitycore$previousFade == 0) || effects.contains(hallucination.getId())) {
            return effects;
        }
        // The original list belongs to the server's /posteffect command.
        var combined = new ArrayList<>(effects);
        combined.add(hallucination.getId());
        return combined;
    }
}
