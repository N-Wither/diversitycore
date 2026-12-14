package net.aquiferic.diversitycore.network;

import java.util.List;
import net.aquiferic.diversitycore.DiversityCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** 按批同步创造栏，最后一批到达后才替换上一版。 */
public record SpawnEggPayload(boolean first, boolean last, List<ItemStack> eggs) implements CustomPacketPayload {
    public static final int BATCH = 64;
    public static final Type<SpawnEggPayload> TYPE =
        new Type<>(Identifier.fromNamespaceAndPath(DiversityCore.MODID, "spawn_eggs"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SpawnEggPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, SpawnEggPayload::first,
        ByteBufCodecs.BOOL, SpawnEggPayload::last,
        ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(BATCH)), SpawnEggPayload::eggs,
        SpawnEggPayload::new);

    @Override
    public Type<SpawnEggPayload> type() {
        return TYPE;
    }
}
