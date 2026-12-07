package net.aquiferic.diversitycore.registry;

import static net.aquiferic.diversitycore.registry.ModRegistries.CONTENT;

import net.aquiferic.diversitycore.content.block.CreativePowerBankBlock;
import net.aquiferic.diversitycore.api.machine.MachineEntry;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeViewerRegistry;
import net.aquiferic.diversitycore.content.machine.FuelGenerator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

public final class ModBlocks {
    public static final DeferredBlock<CreativePowerBankBlock> CREATIVE_POWER_BANK =
        CONTENT.blocks().create("creative_power_bank", CreativePowerBankBlock::new)
        .strength(1.5F, 6.0F)
        .soundType(SoundType.STONE)
        .properties(p -> p.mapColor(MapColor.COLOR_MAGENTA))
        .displayName("en_us", "Creative Power Bank")
        .displayName("zh_cn", "创造电能库")
        .tag("minecraft:mineable/pickaxe")
        .tag("diversitycore:wrench_breakable")
        .register();

    public static final MachineEntry GENERATOR = CONTENT.machines().create("generator")
        .input(FuelGenerator.FUEL_SLOT, FuelGenerator::hasFuelComponent)
        .output(FuelGenerator.REMAINDER_SLOT)
        .energy(e -> e.capacity(10_000).maxInput(0).maxOutput(1_000).acceptsEnergy(false))
        .pushEnergy()
        .redstoneControl(ModBlocks::generatorIcon)
        .stat(FuelGenerator.POWER, FuelGenerator.BASE_POWER)
        .logic(FuelGenerator::new)
        .displayName("Fuel Generator")
        .displayName("zh_cn", "燃料发电机")
        .customModel()
        .register();

    private ModBlocks() {
    }

    private static ItemStack generatorIcon() { return GENERATOR.item().get().getDefaultInstance(); }

    static void init() {
        RecipeViewerRegistry.register(new RecipeViewerRegistry.Category(FuelGenerator.CATEGORY,
            Component.translatable("recipe.diversitycore.fuel_generator"), () -> GENERATOR.item().get().getDefaultInstance(), 3),
            level -> FuelGenerator.displays(level, GENERATOR));
    }
}
