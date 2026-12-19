package net.aquiferic.diversitycore.datapack;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.GuidebookChapter;
import net.aquiferic.diversitycore.api.datapack.GuidebookDefinition;
import net.aquiferic.diversitycore.api.datapack.GuidebookPageTypes;
import net.aquiferic.diversitycore.network.GuidebookActionPayload;
import net.aquiferic.diversitycore.network.GuidebookReadPayload;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** 仅由服务器线程读取和调用。每个玩家最多保留一个打开的手册。 */
public final class GuidebookInteractions {
    private static final int LIFETIME = 20 * 60 * 5;
    private static final int MIN_INTERVAL = 4;
    private static final Map<ServerPlayer, Session> SESSIONS = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private record Session(UUID token, Identifier book, GuidebookDefinition source, Set<Identifier> visible,
                           int opened, int lastRequest) {}

    private GuidebookInteractions() {}

    public static UUID open(ServerPlayer player, Identifier id, GuidebookDefinition source, GuidebookDefinition visible) {
        var token = UUID.randomUUID();
        int now = player.level().getServer().getTickCount();
        var entries = visible.chapters().stream().flatMap(chapter -> chapter.entries().stream()).map(GuidebookChapter.Entry::id)
            .collect(Collectors.toUnmodifiableSet());
        SESSIONS.put(player, new Session(token, id, source, entries, now, now - MIN_INTERVAL));
        return token;
    }

    // Reading must not depend on the lifetime or cooldown of privileged page actions.
    private record Reading(UUID token, Identifier book, GuidebookDefinition source, InteractionHand hand,
                           ItemStack stack, Map<Identifier, GuidebookChapter.Entry> visible) {}
    private static final Map<ServerPlayer, Reading> READERS = new WeakHashMap<>();

    static UUID startReading(ServerPlayer player, Identifier book, GuidebookDefinition source,
                             GuidebookDefinition snapshot, InteractionHand hand) {
        var ids = snapshot.chapters().stream().flatMap(c -> c.entries().stream()).map(GuidebookChapter.Entry::id)
            .collect(Collectors.toSet());
        var entries = source.chapters().stream().flatMap(c -> c.entries().stream()).filter(e -> ids.contains(e.id()))
            .collect(Collectors.toUnmodifiableMap(GuidebookChapter.Entry::id, e -> e));
        var token = UUID.randomUUID();
        READERS.put(player, new Reading(token, book, source, hand, player.getItemInHand(hand), entries));
        return token;
    }

    static void remember(ServerPlayer player, GuidebookReadPayload request) {
        var reading = READERS.get(player);
        if (reading == null || !reading.token.equals(request.session()) || !player.isAlive() || player.isSpectator()) return;
        var stack = player.getItemInHand(reading.hand);
        var entry = reading.visible.get(request.entry());
        if (entry == null || stack != reading.stack || Guidebooks.stackBookId(stack).filter(reading.book::equals).isEmpty()
            || DatapackDefinitions.books(player.level().getServer()).get(reading.book) != reading.source
            || request.entry().equals(stack.get(Guidebooks.LAST_READ_ENTRY.get()))) return;
        if (Guidebooks.canRead(player, entry)) stack.set(Guidebooks.LAST_READ_ENTRY.get(), entry.id());
    }

    static void close(ServerPlayer player) {
        SESSIONS.remove(player);
        READERS.remove(player);
    }

    public static boolean handle(ServerPlayer player, GuidebookActionPayload request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token().equals(request.session())) return false;
        var server = player.level().getServer();
        int now = server.getTickCount();
        if (now - session.opened() >= LIFETIME || DatapackDefinitions.books(server).get(session.book()) != session.source()) {
            SESSIONS.remove(player);
            return false;
        }
        if (now - session.lastRequest() < MIN_INTERVAL) return false;
        SESSIONS.put(player, new Session(session.token(), session.book(), session.source(), session.visible(), session.opened(), now));
        if (request.page() < 0 || request.arguments().length() > GuidebookActionPayload.MAX_ARGUMENTS
            || !session.visible().contains(request.entry()) || !player.isAlive() || player.isSpectator()) return false;

        var entry = session.source().chapters().stream().flatMap(chapter -> chapter.entries().stream())
            .filter(candidate -> candidate.id().equals(request.entry())).findFirst().orElse(null);
        if (entry == null || request.page() >= entry.pages().size()) return false;
        try {
            if (!Guidebooks.canRead(player, entry)) return false;
            return GuidebookPageTypes.dispatch(player, session.book(), entry.id(), request.page(),
                entry.pages().get(request.page()), request.action(), DefinitionJson.parse(request.arguments()));
        } catch (IOException | RuntimeException error) {
            DiversityCore.LOGGER.debug("Rejected guidebook action {} for {}", request.action(), session.book(), error);
            return false;
        }
    }
}
