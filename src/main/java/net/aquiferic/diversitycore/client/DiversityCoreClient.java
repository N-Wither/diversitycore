package net.aquiferic.diversitycore.client;

import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.tooltip.TooltipEvents;
import net.aquiferic.diversitycore.client.screen.CreativePowerBankScreen;
import net.aquiferic.diversitycore.client.screen.MachineScreen;
import net.aquiferic.diversitycore.config.ClientConfig;
import net.aquiferic.diversitycore.content.block.FruitLeavesBlock;
import net.aquiferic.diversitycore.registry.ModMenus;
import net.aquiferic.diversitycore.network.RecipeViewerSync;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

/** Client entry point and initialization for screens, renderers, and other client features. */
@Mod(value = DiversityCore.MODID, dist = Dist.CLIENT)
public final class DiversityCoreClient {
    public DiversityCoreClient(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        bus.addListener((net.neoforged.neoforge.client.event.AddClientReloadListenersEvent event) ->
            event.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath(DiversityCore.MODID, "entity_animations"),
                net.aquiferic.diversitycore.client.renderer.DatapackAnimations.INSTANCE));
        bus.addListener(DiversityCoreClient::registerScreens);
        bus.addListener(CreativeSpawnEggs::build);
        bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) ->
            event.register(net.aquiferic.diversitycore.network.SpawnEggPayload.TYPE,
                (payload, context) -> CreativeSpawnEggs.accept(payload)));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> CreativeSpawnEggs.clear());
        bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) ->
            event.register(net.aquiferic.diversitycore.network.EntityVisualPayload.TYPE,
                (payload, context) -> net.aquiferic.diversitycore.client.renderer.DatapackModels.accept(payload)));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
            net.aquiferic.diversitycore.client.renderer.DatapackModels.clearServer());
        bus.addListener((net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event) ->
            event.register(net.aquiferic.diversitycore.network.GuidebookOpenPayload.TYPE,
                (payload, context) -> net.aquiferic.diversitycore.client.screen.GuidebookScreen.open(payload)));
        bus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) ->
            event.registerEntityRenderer(net.aquiferic.diversitycore.datapack.DatapackEntities.CARRIER.get(),
                net.aquiferic.diversitycore.client.renderer.DatapackMobRenderer::new));
        bus.addListener((net.neoforged.neoforge.client.event.AddClientReloadListenersEvent event) ->
            event.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath(DiversityCore.MODID, "entity_models"),
                net.aquiferic.diversitycore.client.renderer.DatapackModels.INSTANCE));
        bus.addListener(EventPriority.LOWEST, DiversityCoreClient::registerFruitLeafTints);
        TooltipEvents.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> RecipeViewerSync.clearClientSession());
    }

    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.CREATIVE_POWER_BANK.get(), CreativePowerBankScreen::new);
        event.register(ModMenus.MACHINE.get(), MachineScreen::new);
    }

    private static void registerFruitLeafTints(RegisterColorHandlersEvent.BlockTintSources event) {
        for (var block : BuiltInRegistries.BLOCK) {
            if (block instanceof FruitLeavesBlock leaves) {
                event.register(event.getBlockColors().getTintSources(leaves.baseLeaves().defaultBlockState()), leaves);
            }
        }
    }
}
