package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sent by an open Sputnik editor a few times a second: asks the server for the probe's current node outputs. */
public record SputnikRuntimeRequestPayload(BlockPos pos) implements CustomPacketPayload {
    public static final Type<SputnikRuntimeRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_runtime_request"));

    public static final StreamCodec<FriendlyByteBuf, SputnikRuntimeRequestPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SputnikRuntimeRequestPayload::pos,
            SputnikRuntimeRequestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
