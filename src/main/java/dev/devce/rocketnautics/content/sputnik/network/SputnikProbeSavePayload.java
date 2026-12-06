package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: save this graph (compressed NBT) as the probe's graph, and run it from now on. */
public record SputnikProbeSavePayload(BlockPos pos, int sputnikId, byte[] graph) implements CustomPacketPayload {
    public static final Type<SputnikProbeSavePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_probe_save"));

    public static final StreamCodec<FriendlyByteBuf, SputnikProbeSavePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SputnikProbeSavePayload::pos,
            ByteBufCodecs.VAR_INT,
            SputnikProbeSavePayload::sputnikId,
            ByteBufCodecs.BYTE_ARRAY,
            SputnikProbeSavePayload::graph,
            SputnikProbeSavePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
