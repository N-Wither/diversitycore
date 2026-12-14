package net.aquiferic.diversitycore.datapack;

import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Optional;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.command.CommandRegistry;
import net.aquiferic.diversitycore.content.entity.DatapackMob;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DatapackEntities {
    private static final DeferredRegister<EntityType<?>> TYPES =
        DeferredRegister.create(Registries.ENTITY_TYPE, DiversityCore.MODID);
    public static final java.util.function.Supplier<EntityType<DatapackMob>> CARRIER = TYPES.register("datapack_mob",
        id -> EntityType.Builder.of(DatapackMob::new, MobCategory.CREATURE).sized(0.6F, 1.8F)
            .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DiversityCore.MODID);
    public static final net.neoforged.neoforge.registries.DeferredItem<net.aquiferic.diversitycore.content.item.DatapackSpawnEgg> SPAWN_EGG =
        ITEMS.registerItem("datapack_spawn_egg", net.aquiferic.diversitycore.content.item.DatapackSpawnEgg::new);

    private DatapackEntities() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        ITEMS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(CARRIER.get(),
            DatapackMob.createMobAttributes().add(Attributes.ATTACK_DAMAGE).add(Attributes.FLYING_SPEED).build()));
        new CommandRegistry().add("diversitycore", () -> Commands.literal("diversitycore")
            .then(Commands.literal("entity").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("spawn").then(Commands.argument("id", IdentifierArgument.id())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                        DatapackDefinitions.entities(context.getSource().getServer()).keySet(), builder))
                    .executes(context -> spawnCommand(context.getSource().getLevel(),
                        IdentifierArgument.getId(context, "id"), context.getSource().getPosition()))
                    .then(Commands.argument("position", Vec3Argument.vec3())
                        .executes(context -> spawnCommand(context.getSource().getLevel(),
                            IdentifierArgument.getId(context, "id"), Vec3Argument.getVec3(context, "position"))))))))
            .register(NeoForge.EVENT_BUS);
    }

    private static int spawnCommand(ServerLevel level, Identifier id, Vec3 position)
        throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        if (!DatapackDefinitions.entities(level.getServer()).containsKey(id)) {
            throw new SimpleCommandExceptionType(Component.literal("Unknown datapack entity: " + id)).create();
        }
        if (spawn(level, id, position, EntitySpawnReason.COMMAND).isEmpty()) {
            throw new SimpleCommandExceptionType(Component.literal("Cannot spawn datapack entity at this position")).create();
        }
        return 1;
    }

    /** 生成属于该世界的有效数据包实体。调用方负责处理权限。 */
    public static Optional<DatapackMob> spawn(ServerLevel level, Identifier id, Vec3 position, EntitySpawnReason reason) {
        var definition = DatapackDefinitions.entities(level.getServer()).get(id);
        var block = BlockPos.containing(position);
        if (definition == null || !level.isInWorldBounds(block) || !level.getWorldBorder().isWithinBounds(block)
            || !level.hasChunkAt(block)) return Optional.empty();
        var mob = CARRIER.get().create(level, reason);
        if (mob == null) return Optional.empty();
        mob.snapTo(position.x, position.y, position.z, 0, 0);
        mob.initialize(id, definition);
        if (!level.noCollision(mob) || !level.addFreshEntity(mob)) return Optional.empty();
        return Optional.of(mob);
    }
}
