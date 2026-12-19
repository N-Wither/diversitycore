package net.aquiferic.diversitycore.datapack;

import java.util.Map;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.DatapackCatalog.LifecycleEvent;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.resource.ListenerKey;

@EventBusSubscriber(modid = DiversityCore.MODID)
public final class DatapackDefinitions {
    private static final ListenerKey<DefinitionReloadListener<GuidebookDefinition>> BOOKS =
        ListenerKey.create(id("books"));
    private static volatile MinecraftServer activeServer;

    private DatapackDefinitions() {}

    /** 返回该服务器最近成功应用的手册定义快照。 */
    public static Map<Identifier, GuidebookDefinition> books(MinecraftServer server) {
        return server == null ? Map.of() : server.getServerResources().managers().getListener(BOOKS).definitions();
    }

    @SubscribeEvent
    static void register(AddServerReloadListenersEvent event) {
        var server = activeServer;
        event.addRetainedListener(BOOKS,
            new DefinitionReloadListener<>("diversitycore/books", GuidebookDefinition.CODEC,
                server == null ? null : books(server), GuidebookFiles::assemble, GuidebookExtensions::apply));
    }

    @SubscribeEvent
    static void start(ServerStartedEvent event) {
        activeServer = event.getServer();
        NeoForge.EVENT_BUS.post(new LifecycleEvent(event.getServer(), LifecycleEvent.Phase.STARTED));
    }

    @SubscribeEvent
    static void reloaded(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            NeoForge.EVENT_BUS.post(new LifecycleEvent(event.getPlayerList().getServer(), LifecycleEvent.Phase.RELOADED));
        }
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        NeoForge.EVENT_BUS.post(new LifecycleEvent(event.getServer(), LifecycleEvent.Phase.STOPPING));
    }

    @SubscribeEvent
    static void stop(ServerStoppedEvent event) {
        if (activeServer == event.getServer()) activeServer = null;
    }

    @SubscribeEvent
    static void loggedOut(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) GuidebookInteractions.close(player);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(DiversityCore.MODID, path);
    }
}
