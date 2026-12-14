package net.aquiferic.diversitycore.content.item;

import net.aquiferic.diversitycore.datapack.DatapackDefinitions;
import net.aquiferic.diversitycore.datapack.DatapackEntities;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public final class DatapackSpawnEgg extends Item {
    public DatapackSpawnEgg(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var components = context.getItemInHand().get(DataComponents.CUSTOM_DATA);
        if (components == null) return InteractionResult.FAIL;
        var id = components.copyTag().getString("entity").map(Identifier::tryParse).orElse(null);
        if (id == null) return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        var player = context.getPlayer();
        var pos = context.getClickedPos().relative(context.getClickedFace());
        if (player == null || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(),
            context.getItemInHand())) return InteractionResult.FAIL;
        if (!DatapackDefinitions.entities(level.getServer()).containsKey(id)) {
            player.sendSystemMessage(Component.literal("Unknown datapack entity: " + id));
            return InteractionResult.FAIL;
        }
        if (DatapackEntities.spawn(level, id, Vec3.atBottomCenterOf(pos), EntitySpawnReason.SPAWN_ITEM_USE).isEmpty()) {
            return InteractionResult.FAIL;
        }
        context.getItemInHand().consume(1, player);
        return InteractionResult.SUCCESS;
    }
}
