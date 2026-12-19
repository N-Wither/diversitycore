package net.aquiferic.diversitycore.network;

import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** 已由服务端按当前玩家权限过滤的书本快照。 */
public record GuidebookOpenPayload(Identifier id, String definition) implements CustomPacketPayload {
    // Bound even three-byte UTF-8 text below the clientbound custom payload limit.
    public static final int MAX_CHARACTERS = 256 * 1024;
    public static final Type<GuidebookOpenPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "guidebook_open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuidebookOpenPayload> CODEC = StreamCodec.composite(
        Identifier.STREAM_CODEC, GuidebookOpenPayload::id,
        ByteBufCodecs.stringUtf8(MAX_CHARACTERS), GuidebookOpenPayload::definition,
        GuidebookOpenPayload::new);

    @Override
    public Type<GuidebookOpenPayload> type() {
        return TYPE;
    }
}
