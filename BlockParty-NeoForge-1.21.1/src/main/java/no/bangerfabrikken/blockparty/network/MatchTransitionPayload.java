package no.bangerfabrikken.blockparty.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-to-client command for the full-screen pre-match teleport transition. */
public record MatchTransitionPayload(boolean fadeToBlack, String trackTitle, String artist,
                                     String brandTitle) implements CustomPacketPayload {
    public MatchTransitionPayload(boolean fadeToBlack) {
        this(fadeToBlack, "", "", "BlockParty");
    }

    public MatchTransitionPayload(boolean fadeToBlack, String trackTitle, String artist) {
        this(fadeToBlack, trackTitle, artist, "BlockParty");
    }

    public static final Type<MatchTransitionPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("blockparty", "match_transition"));

    public static final StreamCodec<ByteBuf, MatchTransitionPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, MatchTransitionPayload::fadeToBlack,
                    ByteBufCodecs.stringUtf8(256), MatchTransitionPayload::trackTitle,
                    ByteBufCodecs.stringUtf8(128), MatchTransitionPayload::artist,
                    ByteBufCodecs.stringUtf8(32), MatchTransitionPayload::brandTitle,
                    MatchTransitionPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
