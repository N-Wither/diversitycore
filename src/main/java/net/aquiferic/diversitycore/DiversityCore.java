package net.aquiferic.diversitycore;

import com.mojang.logging.LogUtils;
import net.aquiferic.diversitycore.command.ModCommands;
import net.aquiferic.diversitycore.config.CommonConfig;
import net.aquiferic.diversitycore.registry.ModRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(DiversityCore.MODID)
public final class DiversityCore {
    public static final String MODID = "diversitycore";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DiversityCore(IEventBus modEventBus, ModContainer container) {
        LOGGER.info("[Diversity Core] Registering contents...");
        container.registerConfig(ModConfig.Type.LOCAL, CommonConfig.SPEC);
        ModRegistries.register(modEventBus);
        modEventBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            event.registrar("1").optional().playToClient(
                net.aquiferic.diversitycore.network.EntityVisualPayload.TYPE,
                net.aquiferic.diversitycore.network.EntityVisualPayload.CODEC));
        modEventBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) ->
            event.registrar("1").optional().playToClient(
                net.aquiferic.diversitycore.network.SpawnEggPayload.TYPE,
                net.aquiferic.diversitycore.network.SpawnEggPayload.CODEC));
        net.aquiferic.diversitycore.datapack.DatapackEntities.register(modEventBus);
        net.aquiferic.diversitycore.datapack.Guidebooks.register(modEventBus);
        ModCommands.register(NeoForge.EVENT_BUS);
    }
}
