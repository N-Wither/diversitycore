package net.aquiferic.diversitycore.content.item;

import net.aquiferic.diversitycore.datapack.Guidebooks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public final class GuidebookItem extends Item {
    public GuidebookItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        var id = Guidebooks.stackBookId(player.getItemInHand(hand));
        if (id.isPresent() && Guidebooks.open(serverPlayer, id.orElseThrow(), hand)) {
            return InteractionResult.SUCCESS;
        }
        player.sendSystemMessage(Component.translatable("message.diversitycore.guidebook_unavailable"));
        return InteractionResult.FAIL;
    }
}
