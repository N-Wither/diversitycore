package net.aquiferic.diversitycore.datapack;

import java.util.Map;
import net.aquiferic.diversitycore.network.EntityVisualPayload;
import net.aquiferic.diversitycore.network.SpawnEggPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.serialization.Codec;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.DatapackCatalog.LifecycleEvent;
import net.aquiferic.diversitycore.api.datapack.EntityDefinition;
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
    private static final ListenerKey<DefinitionReloadListener<EntityDefinition>> ENTITIES =
        ListenerKey.create(id("entities"));
    private static final ListenerKey<DefinitionReloadListener<GuidebookDefinition>> BOOKS =
        ListenerKey.create(id("books"));
    private static final ListenerKey<DefinitionReloadListener<String>> VISUALS =
        ListenerKey.create(id("entity_visuals"));
    private static volatile MinecraftServer activeServer;

    private DatapackDefinitions() {}

    /** 返回该服务器最近成功应用的生物定义快照。 */
    public static Map<Identifier, EntityDefinition> entities(MinecraftServer server) {
        return server == null ? Map.of() : server.getServerResources().managers().getListener(ENTITIES).definitions();
    }

    /** 返回该服务器最近成功应用的手册定义快照。 */
    public static Map<Identifier, GuidebookDefinition> books(MinecraftServer server) {
        return server == null ? Map.of() : server.getServerResources().managers().getListener(BOOKS).definitions();
    }

    @SubscribeEvent
    static void register(AddServerReloadListenersEvent event) {
        var server = activeServer;
        event.addRetainedListener(VISUALS, new DefinitionReloadListener<>("diversitycore/entity_visuals",
            Codec.string(1, EntityVisualPayload.MAX_CHARACTERS),
            server == null ? null : server.getServerResources().managers().getListener(VISUALS).definitions(),
            (manager, key, json) -> {
                var visual = json.getAsJsonObject();
                if (visual.has("bbmodel")) {
                    var source = Identifier.parse(visual.remove("bbmodel").getAsString());
                    var path = source.withPath("diversitycore/entity_models/" + source.getPath() + ".bbmodel");
                    BlockbenchImport.load(DefinitionJson.read(manager.getResourceOrThrow(path)).getAsJsonObject(), visual);
                }
                if (!visual.has("model") && !visual.has("animations")) {
                    throw new IllegalArgumentException("Expected model or animations");
                }
                return new com.google.gson.JsonPrimitive(visual.toString());
            }));
        event.addRetainedListener(ENTITIES,
            new DefinitionReloadListener<>("diversitycore/entities", EntityDefinition.CODEC, server == null ? null : entities(server)));
        event.addRetainedListener(BOOKS,
            new DefinitionReloadListener<>("diversitycore/books", GuidebookDefinition.CODEC,
                server == null ? null : books(server), GuidebookFiles::assemble));
    }

    @SubscribeEvent
    static void start(ServerStartedEvent event) {
        activeServer = event.getServer();
        NeoForge.EVENT_BUS.post(new LifecycleEvent(event.getServer(), LifecycleEvent.Phase.STARTED));
    }

    @SubscribeEvent
    static void reloaded(OnDatapackSyncEvent event) {
        var eggs = entities(event.getPlayerList().getServer()).entrySet().stream()
            .sorted(java.util.Map.Entry.comparingByKey())
            .map(entry -> entry.getValue().spawnEgg().create(entry.getKey(), entry.getValue().name())).toList();
        event.getRelevantPlayers().filter(player -> player.connection.hasChannel(SpawnEggPayload.TYPE)).forEach(player -> {
            for (int i = 0; i == 0 || i < eggs.size(); i += SpawnEggPayload.BATCH) {
                int end = Math.min(eggs.size(), i + SpawnEggPayload.BATCH);
                PacketDistributor.sendToPlayer(player, new SpawnEggPayload(i == 0, end == eggs.size(), eggs.subList(i, end)));
            }
        });
        var visuals = event.getPlayerList().getServer().getServerResources().managers().getListener(VISUALS);
        event.getRelevantPlayers().filter(player -> player.connection.hasChannel(EntityVisualPayload.TYPE))
            .forEach(player -> {
                PacketDistributor.sendToPlayer(player, new EntityVisualPayload(id("reset"), ""));
                visuals.definitions().forEach((key, json) ->
                    PacketDistributor.sendToPlayer(player, new EntityVisualPayload(key, json)));
            });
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
