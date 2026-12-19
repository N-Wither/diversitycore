package net.aquiferic.diversitycore.network;

import java.util.UUID;
import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record GuidebookReadPayload(UUID session, Identifier entry) implements CustomPacketPayload {
    public static final Type<GuidebookReadPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "guidebook_read"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuidebookReadPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, GuidebookReadPayload::session,
        Identifier.STREAM_CODEC, GuidebookReadPayload::entry, GuidebookReadPayload::new);

    @Override
    public Type<GuidebookReadPayload> type() {
        return TYPE;
    }
}
