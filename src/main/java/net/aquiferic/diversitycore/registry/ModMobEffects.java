package net.aquiferic.diversitycore.registry;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.content.effect.HallucinationEffect;
import net.aquiferic.diversitycore.content.effect.WarmedEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMobEffects {
    static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, DiversityCore.MODID);
    public static final DeferredHolder<MobEffect, MobEffect> WARMED = EFFECTS.register("warmed", WarmedEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> HALLUCINATION = EFFECTS.register("hallucination", HallucinationEffect::new);

    private ModMobEffects() {}
}
