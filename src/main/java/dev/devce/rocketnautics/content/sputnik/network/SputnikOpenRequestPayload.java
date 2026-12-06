package dev.devce.rocketnautics.content.sputnik.network;

import dev.devce.rocketnautics.RocketNautics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client to server: open this probe's editor. {@code legacyEditor}: the old ImGui editor (sneak + use) instead of the new one. */
public record SputnikOpenRequestPayload(BlockPos pos, boolean legacyEditor) implements CustomPacketPayload {
    public static final Type<SputnikOpenRequestPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RocketNautics.MODID, "sputnik_open_request"));

    public static final StreamCodec<FriendlyByteBuf, SputnikOpenRequestPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SputnikOpenRequestPayload::pos,
            ByteBufCodecs.BOOL,
            SputnikOpenRequestPayload::legacyEditor,
            SputnikOpenRequestPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
