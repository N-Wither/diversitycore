package net.aquiferic.diversitycore.content.effect;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public final class WarmedEffect extends MobEffect {
    public WarmedEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xF6A34B);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        entity.clearFreeze();
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(ServerLevel level, LivingEntity entity, int amplifier) {
        entity.clearFreeze();
        return true;
    }
}
