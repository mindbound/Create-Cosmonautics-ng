package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client: open the LDLib2 probe editor on this graph (compressed NBT; empty for a new graph). */
public record SputnikProbeEditorPayload(BlockPos pos, int sputnikId, byte[] graph) implements CustomPacketPayload {
    public static final Type<SputnikProbeEditorPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_probe_editor"));

    public static final StreamCodec<FriendlyByteBuf, SputnikProbeEditorPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SputnikProbeEditorPayload::pos,
            ByteBufCodecs.VAR_INT,
            SputnikProbeEditorPayload::sputnikId,
            ByteBufCodecs.BYTE_ARRAY,
            SputnikProbeEditorPayload::graph,
            SputnikProbeEditorPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
