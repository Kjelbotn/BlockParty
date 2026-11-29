package no.bangerfabrikken.blockparty.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Audio-derived lighting direction for the main playlist.
 * The bundled tracks are sampled in ten-second windows; the normalized RMS
 * envelope drives the show's energy, while each song gets a distinct colour
 * family and movement character. Energy labels are intentionally not called
 * verse/chorus: loudness alone cannot prove lyrical song structure.
 */
final class MusicShowDirector {
    private static final int WINDOW_TICKS = 10 * 20;
    private static final Map<String, int[]> ENERGY = new HashMap<>();
    private static boolean loaded;

    private MusicShowDirector() { }

    static synchronized void load() {
        if (loaded) return;
        loaded = true;
        try (InputStream input = MusicShowDirector.class.getResourceAsStream(
                "/assets/blockparty/music_show_profiles.json")) {
            if (input == null) {
                BlockPartyMod.LOGGER.warn("BlockParty music show profiles are missing; using generic lighting.");
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            JsonObject tracks = root.getAsJsonObject("tracks");
            if (tracks == null) return;
            for (Map.Entry<String, JsonElement> entry : tracks.entrySet()) {
                JsonElement values = entry.getValue().getAsJsonObject().get("energy");
                if (values == null || !values.isJsonArray()) continue;
                int[] envelope = new int[values.getAsJsonArray().size()];
                for (int i = 0; i < envelope.length; i++) {
                    envelope[i] = Math.max(0, Math.min(100, values.getAsJsonArray().get(i).getAsInt()));
                }
                if (envelope.length > 0) ENERGY.put(entry.getKey(), envelope);
            }
            BlockPartyMod.LOGGER.info("Loaded {} per-track BlockParty lighting profiles.", ENERGY.size());
        } catch (Exception error) {
            BlockPartyMod.LOGGER.warn("Could not load BlockParty music show profiles; using generic lighting.", error);
        }
    }

    static int energy(String trackId, long elapsedTicks) {
        load();
        int[] envelope = ENERGY.get(trackId);
        if (envelope == null || envelope.length == 0) return 55;
        double position = Math.max(0L, elapsedTicks) / (double) WINDOW_TICKS;
        int index = (int) Math.floor(position);
        if (index >= envelope.length - 1) return envelope[envelope.length - 1];
        double fraction = position - index;
        return (int) Math.round(envelope[index] * (1.0 - fraction) + envelope[index + 1] * fraction);
    }

    /** Stable per-track variation, not random flicker: the same song keeps its identity. */
    static int style(String trackId) {
        return trackId == null ? 0 : Math.floorMod(trackId.hashCode(), 6);
    }
}
