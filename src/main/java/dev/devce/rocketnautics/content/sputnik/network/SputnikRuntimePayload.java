package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The server's answer to {@link SputnikRuntimeRequestPayload}: node outputs from the probe's last run. */
public record SputnikRuntimePayload(BlockPos pos, int sputnikId, CompoundTag outputs) implements CustomPacketPayload {
    public static final Type<SputnikRuntimePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_runtime"));

    public static final StreamCodec<FriendlyByteBuf, SputnikRuntimePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SputnikRuntimePayload::pos,
            ByteBufCodecs.VAR_INT,
            SputnikRuntimePayload::sputnikId,
            ByteBufCodecs.COMPOUND_TAG,
            SputnikRuntimePayload::outputs,
            SputnikRuntimePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
