package net.aquiferic.diversitycore.network;

import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 单个模型或动画的公共数据包定义，空字符串表示清空会话。 */
public record EntityVisualPayload(Identifier id, String definition) implements CustomPacketPayload {
    public static final int MAX_CHARACTERS = 131072;
    public static final Type<EntityVisualPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "entity_visual"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EntityVisualPayload> CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, EntityVisualPayload::id,
        ByteBufCodecs.stringUtf8(MAX_CHARACTERS), EntityVisualPayload::definition,
        EntityVisualPayload::new);

    @Override
    public Type<EntityVisualPayload> type() {
        return TYPE;
    }
}
