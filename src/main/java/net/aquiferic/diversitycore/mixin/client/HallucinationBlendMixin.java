package net.aquiferic.diversitycore.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.aquiferic.diversitycore.client.HallucinationVision;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class HallucinationBlendMixin {
    // Share vanilla's spinning animation and accessibility settings without granting a second status.
    @ModifyReturnValue(method = "getEffectBlendFactor", at = @At("RETURN"))
    private float diversitycore$blendHallucination(float original, Holder<MobEffect> effect, float partialTicks) {
        if (effect.is(MobEffects.NAUSEA) && this instanceof HallucinationVision vision) {
            return Math.max(original, vision.diversitycore$hallucinationStrength(partialTicks));
        }
        return original;
    }
}
