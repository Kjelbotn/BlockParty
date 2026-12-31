package no.bangerfabrikken.blockparty.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client state for the compact segmented BlockParty countdown indicator. */
public record CountdownHudPayload(boolean visible, int totalSegments, int activeSegments) implements CustomPacketPayload {
    public static final Type<CountdownHudPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("blockparty", "countdown_hud"));

    public static final StreamCodec<ByteBuf, CountdownHudPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, CountdownHudPayload::visible,
                    ByteBufCodecs.VAR_INT, CountdownHudPayload::totalSegments,
                    ByteBufCodecs.VAR_INT, CountdownHudPayload::activeSegments,
                    CountdownHudPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
