package no.bangerfabrikken.blockparty.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client notification displayed as a short, softly fading match toast. */
public record MatchToastPayload(String heading, String message, int accentColor, int durationTicks)
        implements CustomPacketPayload {
    public static final Type<MatchToastPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("blockparty", "match_toast"));

    public static final StreamCodec<ByteBuf, MatchToastPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(80), MatchToastPayload::heading,
                    ByteBufCodecs.stringUtf8(200), MatchToastPayload::message,
                    ByteBufCodecs.VAR_INT, MatchToastPayload::accentColor,
                    ByteBufCodecs.VAR_INT, MatchToastPayload::durationTicks,
                    MatchToastPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
