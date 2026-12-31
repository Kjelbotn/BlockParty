package no.bangerfabrikken.blockparty.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client, consistently styled special-round introduction. */
public record RoundEventIntroPayload(String title, String subtitle, int accentColor, int durationTicks)
        implements CustomPacketPayload {
    public static final Type<RoundEventIntroPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("blockparty", "round_event_intro"));

    public static final StreamCodec<ByteBuf, RoundEventIntroPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(80), RoundEventIntroPayload::title,
                    ByteBufCodecs.stringUtf8(180), RoundEventIntroPayload::subtitle,
                    ByteBufCodecs.VAR_INT, RoundEventIntroPayload::accentColor,
                    ByteBufCodecs.VAR_INT, RoundEventIntroPayload::durationTicks,
                    RoundEventIntroPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
