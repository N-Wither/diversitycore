package net.aquiferic.diversitycore.api.datapack;

import java.util.Map;
import java.util.Optional;
import net.aquiferic.diversitycore.datapack.DatapackDefinitions;
import net.aquiferic.diversitycore.datapack.Guidebooks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** 手册的服务端查询与交互入口。所有操作在指定服务器的主线程调用。 */
public final class DatapackCatalog {
    private DatapackCatalog() {}

    public static Map<Identifier, GuidebookDefinition> books(MinecraftServer server) {
        return DatapackDefinitions.books(server);
    }

    public static Optional<GuidebookDefinition> book(MinecraftServer server, Identifier id) {
        return Optional.ofNullable(books(server).get(id));
    }

    public static boolean openBook(ServerPlayer player, Identifier id) {
        return Guidebooks.open(player, id);
    }

    /** 优先使用与书 ID 同名的 GuidebookItem，否则使用携带书 ID 的通用手册。注册表就绪后可用。 */
    public static net.minecraft.world.item.ItemStack createBookStack(Identifier id) {
        return Guidebooks.createStack(id);
    }

    /** 返回专用或通用手册物品绑定的逻辑 ID。 */
    public static Optional<Identifier> bookId(net.minecraft.world.item.ItemStack stack) {
        return Guidebooks.stackBookId(stack);
    }

    public static void registerBookCondition(Identifier id, java.util.function.Predicate<ServerPlayer> condition) {
        Guidebooks.registerCondition(id, condition);
    }

    /** 游戏事件总线事件。STARTED 和 RELOADED 阶段可以查询该次已应用的定义。 */
    public static final class LifecycleEvent extends Event {
        public enum Phase { STARTED, RELOADED, STOPPING }
        private final MinecraftServer server;
        private final Phase phase;

        public LifecycleEvent(MinecraftServer server, Phase phase) {
            this.server = server;
            this.phase = phase;
        }

        public MinecraftServer server() {
            return server;
        }

        public Phase phase() {
            return phase;
        }
    }
}
