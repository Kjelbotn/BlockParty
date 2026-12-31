package no.bangerfabrikken.blockparty.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-authoritative state for BlockParty's single top-of-screen bossbar HUD. */
public record MatchBossbarPayload(
        boolean visible,
        String label,
        String timeText,
        int accentColor,
        int progressUnits
) implements CustomPacketPayload {
    public static final Type<MatchBossbarPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("blockparty", "match_bossbar"));

    public static final StreamCodec<ByteBuf, MatchBossbarPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, MatchBossbarPayload::visible,
                    ByteBufCodecs.stringUtf8(128), MatchBossbarPayload::label,
                    ByteBufCodecs.stringUtf8(24), MatchBossbarPayload::timeText,
                    ByteBufCodecs.VAR_INT, MatchBossbarPayload::accentColor,
                    ByteBufCodecs.VAR_INT, MatchBossbarPayload::progressUnits,
                    MatchBossbarPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
