package net.aquiferic.diversitycore.client;

import net.aquiferic.diversitycore.api.registry.ContentRegistry;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;

public final class FluidModels {
    private FluidModels() {}

    public static void register(IEventBus bus, ContentRegistry content) {
        bus.addListener((RegisterFluidModelsEvent event) -> {
            for (var definition : content.fluidDefinitions()) {
                FluidTintSource tint = state -> definition.tint();
                var model = new FluidModel.Unbaked(new Material(definition.stillTexture()),
                        new Material(definition.flowingTexture()), null, tint, null);
                event.register(model, definition.entry().source(), definition.entry().flowing());
            }
        });
    }
}
