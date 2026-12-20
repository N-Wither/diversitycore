package net.aquiferic.diversitycore.network;

import java.util.List;
import net.aquiferic.diversitycore.DiversityCore;
import net.aquiferic.diversitycore.api.recipe.viewer.RecipeDisplay;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

record RecipeViewerPayload(Identifier category, boolean first, boolean last, List<RecipeDisplay> displays)
        implements CustomPacketPayload {
    static final int BATCH_SIZE = 64;
    static final Type<RecipeViewerPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "recipe_viewer"));
    private static final RecipeDisplay.Role[] ROLES = RecipeDisplay.Role.values();
    private static final StreamCodec<RegistryFriendlyByteBuf, RecipeDisplay.Slot> SLOT_CODEC = StreamCodec.composite(
        ByteBufCodecs.idMapper(index -> ROLES[index], RecipeDisplay.Role::ordinal), RecipeDisplay.Slot::role,
        ItemStack.STREAM_CODEC, RecipeDisplay.Slot::stack,
        RecipeDisplay.Slot::new);
    private static final StreamCodec<RegistryFriendlyByteBuf, RecipeDisplay> DISPLAY_CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, RecipeDisplay::id,
        SLOT_CODEC.apply(ByteBufCodecs.list(RecipeDisplay.MAX_SLOTS)), RecipeDisplay::slots,
        ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(RecipeDisplay.MAX_LINES)), RecipeDisplay::lines,
        ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.FLUID)), RecipeDisplay::fluid,
        RecipeDisplay::new);
    static final StreamCodec<RegistryFriendlyByteBuf, RecipeViewerPayload> CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, RecipeViewerPayload::category,
        ByteBufCodecs.BOOL, RecipeViewerPayload::first,
        ByteBufCodecs.BOOL, RecipeViewerPayload::last,
        DISPLAY_CODEC.apply(ByteBufCodecs.list(BATCH_SIZE)), RecipeViewerPayload::displays,
        RecipeViewerPayload::new);

    @Override public Type<RecipeViewerPayload> type() { return TYPE; }
}
