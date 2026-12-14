package net.aquiferic.diversitycore.network;

import java.util.UUID;
import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record GuidebookActionPayload(UUID session, Identifier entry, int page, Identifier action, String arguments)
    implements CustomPacketPayload {
    public static final int MAX_ARGUMENTS = 2048;
    public static final Type<GuidebookActionPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "guidebook_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GuidebookActionPayload> CODEC = StreamCodec.composite(
        UUIDUtil.STREAM_CODEC, GuidebookActionPayload::session,
        Identifier.STREAM_CODEC, GuidebookActionPayload::entry,
        ByteBufCodecs.VAR_INT, GuidebookActionPayload::page,
        Identifier.STREAM_CODEC, GuidebookActionPayload::action,
        ByteBufCodecs.stringUtf8(MAX_ARGUMENTS), GuidebookActionPayload::arguments,
        GuidebookActionPayload::new);

    @Override
    public Type<GuidebookActionPayload> type() {
        return TYPE;
    }
}
