package net.aquiferic.diversitycore.client;

import net.aquiferic.diversitycore.api.fluid.PotionFluidType;
import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FluidModels {
    private FluidModels() {}

    public static void register(IEventBus bus, ContentRegistry content) {
        bus.addListener((RegisterFluidModelsEvent event) -> {
            for (var definition : content.fluidDefinitions()) {
                FluidTintSource tint = definition.entry().type().get() instanceof PotionFluidType
                    ? new FluidTintSource() {
                        @Override
                        public int color(FluidState state) {
                            return PotionContents.BASE_POTION_COLOR;
                        }

                        @Override
                        public int colorAsStack(FluidStack stack) {
                            return ARGB.opaque(stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getColor());
                        }
                    }
                    : state -> definition.tint();
                var model = new FluidModel.Unbaked(new Material(definition.stillTexture()),
                        new Material(definition.flowingTexture()), null, tint, null);
                event.register(model, definition.entry().source(), definition.entry().flowing());
            }
        });
    }
}
