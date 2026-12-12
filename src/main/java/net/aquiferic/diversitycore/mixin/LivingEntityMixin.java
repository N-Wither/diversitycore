package net.aquiferic.diversitycore.mixin;

import net.aquiferic.diversitycore.registry.ModMobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
    private void diversitycore$preventFreezingWhileWarmed(CallbackInfoReturnable<Boolean> callback) {
        if (((LivingEntity) (Object) this).hasEffect(ModMobEffects.WARMED)) {
            callback.setReturnValue(false);
        }
    }
}
