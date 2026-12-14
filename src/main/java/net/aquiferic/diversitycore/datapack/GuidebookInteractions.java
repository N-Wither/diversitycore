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

    static void close(ServerPlayer player) {
        SESSIONS.remove(player);
    }

    public static boolean handle(ServerPlayer player, GuidebookActionPayload request) {
        var session = SESSIONS.get(player);
        if (session == null || !session.token().equals(request.session())) return false;
        var server = player.level().getServer();
        int now = server.getTickCount();
        if (now - session.opened() >= LIFETIME || DatapackDefinitions.books(server).get(session.book()) != session.source()) {
            close(player);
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
