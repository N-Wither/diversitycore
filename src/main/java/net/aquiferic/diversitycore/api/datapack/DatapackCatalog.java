package net.aquiferic.diversitycore.api.datapack;

import java.util.Map;
import java.util.Optional;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.aquiferic.diversitycore.datapack.DatapackDefinitions;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.aquiferic.diversitycore.datapack.Guidebooks;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;

/** 生物和手册的服务端查询与交互入口。所有操作在指定服务器的主线程调用。 */
public final class DatapackCatalog {
    private DatapackCatalog() {}

    public static Map<Identifier, EntityDefinition> entities(MinecraftServer server) {
        return DatapackDefinitions.entities(server);
    }

    public static Map<Identifier, GuidebookDefinition> books(MinecraftServer server) {
        return DatapackDefinitions.books(server);
    }

    public static Optional<EntityDefinition> entity(MinecraftServer server, Identifier id) {
        return Optional.ofNullable(entities(server).get(id));
    }

    public static Optional<net.minecraft.world.item.ItemStack> spawnEgg(MinecraftServer server, Identifier id) {
        return entity(server, id).map(definition -> definition.spawnEgg().create(id, definition.name()));
    }

    public static Optional<GuidebookDefinition> book(MinecraftServer server, Identifier id) {
        return Optional.ofNullable(books(server).get(id));
    }

    public static Optional<Identifier> logicalEntityId(Entity entity) {
        return entity instanceof DatapackMob mob ? mob.logicalId() : Optional.empty();
    }

    /** 生成服务端实体。调用方负责在调用前检查权限。 */
    public static Optional<PathfinderMob> spawn(ServerLevel level, Identifier id, Vec3 position, EntitySpawnReason reason) {
        return DatapackEntities.spawn(level, id, position, reason).map(PathfinderMob.class::cast);
    }

    public static boolean openBook(ServerPlayer player, Identifier id) {
        return Guidebooks.open(player, id);
    }

    /** 注册表就绪后可用。书 ID 可在后续数据包重载中提供。 */
    public static net.minecraft.world.item.ItemStack createBookStack(Identifier id) {
        return Guidebooks.createStack(id);
    }

    /** 返回通用手册物品绑定的逻辑 ID。 */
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
