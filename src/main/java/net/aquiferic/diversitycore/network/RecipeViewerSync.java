package net.aquiferic.diversitycore.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeViewerRegistry;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server snapshots and the shared, viewer-independent client session cache. */
public final class RecipeViewerSync {
    private static final Map<Identifier, List<RecipeDisplay>> CLIENT_DISPLAYS = new HashMap<>();
    private static final Map<Identifier, List<RecipeDisplay>> CLIENT_PENDING = new HashMap<>();
    private static final List<BiConsumer<Identifier, List<RecipeDisplay>>> CLIENT_LISTENERS = new ArrayList<>();

    private RecipeViewerSync() {}

    public static void register(IEventBus bus) {
        bus.addListener(RecipeViewerSync::registerPayload);
        NeoForge.EVENT_BUS.addListener(RecipeViewerSync::sync);
    }

    private static void registerPayload(RegisterPayloadHandlersEvent event) {
        event.registrar("2").optional().playToClient(RecipeViewerPayload.TYPE, RecipeViewerPayload.CODEC,
            (payload, context) -> accept(payload));
    }

    private static void sync(OnDatapackSyncEvent event) {
        var players = event.getRelevantPlayers()
            .filter(player -> player.connection.hasChannel(RecipeViewerPayload.TYPE)).toList();
        if (players.isEmpty()) return;
        var level = event.getPlayerList().getServer().overworld();
        for (var category : RecipeViewerRegistry.categories()) {
            var displays = RecipeViewerRegistry.snapshot(category.id(), level);
            int start = 0;
            do {
                int end = Math.min(start + RecipeViewerPayload.BATCH_SIZE, displays.size());
                var packet = new RecipeViewerPayload(category.id(), start == 0, end == displays.size(),
                    displays.subList(start, end));
                players.forEach(player -> PacketDistributor.sendToPlayer(player, packet));
                start = end;
            } while (start < displays.size());
        }
    }

    private static void accept(RecipeViewerPayload payload) {
        var category = payload.category();
        if (payload.first()) CLIENT_PENDING.put(category, new ArrayList<>());
        var batch = CLIENT_PENDING.get(category);
        if (batch == null) return;
        batch.addAll(payload.displays());
        if (payload.last()) {
            CLIENT_PENDING.remove(category);
            var displays = List.copyOf(batch);
            CLIENT_DISPLAYS.put(category, displays);
            CLIENT_LISTENERS.forEach(listener -> listener.accept(category, displays));
        }
    }

    public static void clearClientSession() {
        var ids = List.copyOf(CLIENT_DISPLAYS.keySet());
        CLIENT_PENDING.clear();
        CLIENT_DISPLAYS.clear();
        for (var id : ids) {
            CLIENT_LISTENERS.forEach(listener -> listener.accept(id, List.of()));
        }
    }

    public static List<RecipeDisplay> clientDisplays(Identifier category) {
        return CLIENT_DISPLAYS.getOrDefault(category, List.of());
    }

    public static void addClientListener(BiConsumer<Identifier, List<RecipeDisplay>> listener) {
        CLIENT_LISTENERS.add(listener);
    }
}
