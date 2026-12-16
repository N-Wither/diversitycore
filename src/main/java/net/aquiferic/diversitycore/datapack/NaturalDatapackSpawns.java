package net.aquiferic.diversitycore.datapack;

import java.util.ArrayList;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.datapack.EntityDefinition;
import net.aquiferic.diversitycore.api.datapack.EntitySpawnRules;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = DiversityCore.MODID)
public final class NaturalDatapackSpawns {
    private record Candidate(Identifier id, EntityDefinition definition, EntitySpawnRules rules, int max) {}

    private NaturalDatapackSpawns() {}

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 100 != 0
            || level.players().isEmpty() || !level.getGameRules().get(GameRules.SPAWN_MOBS)) return;
        var random = level.getRandom();
        var player = level.players().get(random.nextInt(level.players().size()));
        if (player.isSpectator()) return;

        var column = player.blockPosition().offset(random.nextInt(97) - 48, 0, random.nextInt(97) - 48);
        attemptAt(level, column, random);
    }

    /** 在已加载的候选列上执行一次生产自然生成采样。 */
    public static int attemptAt(ServerLevel level, BlockPos column, net.minecraft.util.RandomSource random) {
        if (!level.getGameRules().get(GameRules.SPAWN_MOBS)) return 0;
        var center = surface(level, column);
        if (center == null || !farFromPlayers(level, center)) return 0;

        var candidates = new ArrayList<Candidate>();
        var populations = new java.util.HashMap<Identifier, Integer>();
        long totalWeight = 0;
        boolean countPopulation = true;
        for (var entry : DatapackDefinitions.entities(level.getServer()).entrySet()) {
            var definition = entry.getValue();
            var rules = definition.naturalSpawn().orElse(null);
            if (rules == null || !allowed(level, definition, rules, center)) continue;
            if (countPopulation) {
                countPopulation = false;
                for (var mob : level.getEntitiesOfClass(DatapackMob.class, new AABB(center).inflate(96), DatapackMob::isAlive)) {
                    mob.logicalId().ifPresent(id -> populations.merge(id, 1, Integer::sum));
                }
            }
            int max = Math.min(rules.maxGroup(), rules.populationLimit() - populations.getOrDefault(entry.getKey(), 0));
            if (max < rules.minGroup()) continue;
            candidates.add(new Candidate(entry.getKey(), definition, rules, max));
            totalWeight += rules.weight();
        }
        if (totalWeight == 0) return 0;

        long draw = (long) (random.nextDouble() * totalWeight);
        for (var candidate : candidates) {
            draw -= candidate.rules.weight();
            if (draw < 0) return spawnGroup(level, center, candidate, random);
        }
        return 0;
    }

    private static int spawnGroup(ServerLevel level, BlockPos center, Candidate candidate,
                                  net.minecraft.util.RandomSource random) {
        var rules = candidate.rules;
        int min = rules.minGroup();
        int count = min + random.nextInt(candidate.max - min + 1);
        int spawned = 0;
        var visited = new java.util.HashSet<BlockPos>();
        // 每个成员最多额外采样三列，碰撞或重复候选不会无限重试。
        for (int attempt = 0; attempt < count * 4 && spawned < count; attempt++) {
            var column = attempt == 0 ? center : center.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
            if (!visited.add(column.atY(0))) continue;
            var pos = attempt == 0 ? center : surface(level, column);
            if (pos != null && farFromPlayers(level, pos) && allowed(level, candidate.definition, rules, pos)
                && DatapackEntities.spawn(level, candidate.id, Vec3.atBottomCenterOf(pos), EntitySpawnReason.NATURAL).isPresent()) {
                spawned++;
            }
        }
        return spawned;
    }

    private static BlockPos surface(ServerLevel level, BlockPos column) {
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) return null;
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }

    private static boolean farFromPlayers(ServerLevel level, BlockPos pos) {
        var point = Vec3.atBottomCenterOf(pos);
        return level.players().stream().noneMatch(player -> !player.isSpectator() && player.distanceToSqr(point) < 576);
    }

    private static boolean allowed(ServerLevel level, EntityDefinition definition, EntitySpawnRules rules, BlockPos pos) {
        boolean monster = definition.hostile() || definition.effectiveCategory() == MobCategory.MONSTER;
        if (monster && (level.getDifficulty() == Difficulty.PEACEFUL
            || !level.getGameRules().get(GameRules.SPAWN_MONSTERS))) return false;
        if (pos.getY() < rules.minY() || pos.getY() > rules.maxY() || !level.isInWorldBounds(pos)) return false;
        if (!rules.dimensions().isEmpty() && !rules.dimensions().contains(level.dimension().identifier())) return false;
        int light = level.getMaxLocalRawBrightness(pos);
        if (light < rules.minLight() || light > rules.maxLight() || !level.getFluidState(pos).isEmpty()) return false;
        if (!rules.biomes().isEmpty() && rules.biomes().stream().noneMatch(selector ->
            matches(level.getBiome(pos), Registries.BIOME, selector))) return false;
        var below = pos.below();
        var substrate = level.getBlockState(below);
        return substrate.isFaceSturdy(level, below, Direction.UP) && (rules.substrates().isEmpty()
            || rules.substrates().stream().anyMatch(selector ->
                matches(substrate.getBlock().builtInRegistryHolder(), Registries.BLOCK, selector)));
    }

    private static <T> boolean matches(Holder<T> holder, ResourceKey<net.minecraft.core.Registry<T>> registry,
                                       String selector) {
        return selector.startsWith("#")
            ? holder.is(TagKey.create(registry, Identifier.parse(selector.substring(1))))
            : holder.is(Identifier.parse(selector));
    }
}
