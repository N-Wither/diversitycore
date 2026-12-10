package net.aquiferic.diversitycore.registry;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.fluid.PotionFluidType;
import net.aquiferic.diversitycore.api.registry.FluidEntry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModFluids {
    private static final DeferredRegister.DataComponents COMPONENTS =
        DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, DiversityCore.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PotionFluidType.Form>> POTION_FORM = COMPONENTS.registerComponentType("potion_form",
        builder -> builder.persistent(PotionFluidType.Form.CODEC)
            .networkSynchronized(ByteBufCodecs.fromCodec(PotionFluidType.Form.CODEC)));

    public static final FluidEntry POTION = ModRegistries.CONTENT.fluids().createThin("potion")
        .noBlock()
        .noBucket()
        .typeFactory(PotionFluidType::new)
        .displayName("en_us", "Potion")
        .displayName("zh_cn", "药水")
        .register();

    private ModFluids() {}

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
