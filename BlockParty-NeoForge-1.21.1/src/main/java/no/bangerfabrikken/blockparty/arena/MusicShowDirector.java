package no.bangerfabrikken.blockparty.arena;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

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
    private static final Map<String, List<Section>> SECTIONS = new HashMap<>();
    private static final Map<String, List<Double>> ACCENTS = new HashMap<>();
    private static final Map<String, List<LightingCue>> LIGHTING_CUES = new HashMap<>();
    private record LightingCue(double flashSeconds, double blackoutSeconds, double endSeconds) { }
    private record Section(double startSeconds, double endSeconds, String type, double energyStart, double energyEnd) { }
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

                JsonElement cueElement = entry.getValue().getAsJsonObject().get("cues");
                if (cueElement != null && cueElement.isJsonArray()) {
                    List<Double> cues = new ArrayList<>();
                    for (JsonElement cue : cueElement.getAsJsonArray()) {
                        if (!cue.isJsonObject()) continue;
                        JsonElement time = cue.getAsJsonObject().get("time");
                        if (time != null && time.isJsonPrimitive()) {
                            double seconds = time.getAsDouble();
                            if (Double.isFinite(seconds) && seconds >= 0.0) cues.add(seconds);
                        }
                    }
                    if (!cues.isEmpty()) {
                        cues.sort(Double::compareTo);
                        ACCENTS.put(entry.getKey(), List.copyOf(cues));
                    }
                }

                JsonElement lightingCueElement = entry.getValue().getAsJsonObject().get("lightingCues");
                if (lightingCueElement != null && lightingCueElement.isJsonArray()) {
                    List<LightingCue> lightingCues = new ArrayList<>();
                    for (JsonElement cueValue : lightingCueElement.getAsJsonArray()) {
                        if (!cueValue.isJsonObject()) continue;
                        JsonObject cue = cueValue.getAsJsonObject();
                        double flash = cue.get("flash").getAsDouble();
                        double blackout = cue.get("blackout").getAsDouble();
                        double end = cue.has("end") ? cue.get("end").getAsDouble() : Double.POSITIVE_INFINITY;
                        if (flash >= 0.0 && blackout >= flash && end > blackout) {
                            lightingCues.add(new LightingCue(flash, blackout, end));
                        }
                    }
                    if (!lightingCues.isEmpty()) {
                        lightingCues.sort((a, b) -> Double.compare(a.flashSeconds(), b.flashSeconds()));
                        LIGHTING_CUES.put(entry.getKey(), List.copyOf(lightingCues));
                    }
                }

                JsonElement sectionElement = entry.getValue().getAsJsonObject().get("sections");
                if (sectionElement != null && sectionElement.isJsonArray()) {
                    List<Section> sections = new ArrayList<>();
                    for (JsonElement sectionValue : sectionElement.getAsJsonArray()) {
                        if (!sectionValue.isJsonObject()) continue;
                        JsonObject section = sectionValue.getAsJsonObject();
                        double start = section.get("start").getAsDouble();
                        double end = section.get("end").getAsDouble();
                        double energyStart = Math.max(0.0, Math.min(100.0, section.get("energyStart").getAsDouble()));
                        double energyEnd = Math.max(0.0, Math.min(100.0, section.get("energyEnd").getAsDouble()));
                        if (start >= 0.0 && end > start) {
                            String type = section.has("type") ? section.get("type").getAsString() : "GENERIC";
                            sections.add(new Section(start, end, type, energyStart, energyEnd));
                        }
                    }
                    if (!sections.isEmpty()) {
                        sections.sort((a, b) -> Double.compare(a.startSeconds(), b.startSeconds()));
                        SECTIONS.put(entry.getKey(), List.copyOf(sections));
                    }
                }
            }
            BlockPartyMod.LOGGER.info("Loaded {} per-track BlockParty lighting profiles.", ENERGY.size());
        } catch (Exception error) {
            BlockPartyMod.LOGGER.warn("Could not load BlockParty music show profiles; using generic lighting.", error);
        }
    }

    static int energy(String trackId, long elapsedTicks) {
        load();
        List<Section> sections = SECTIONS.get(trackId);
        if (sections != null && !sections.isEmpty()) {
            double seconds = Math.max(0L, elapsedTicks) / 20.0;
            for (Section section : sections) {
                if (seconds >= section.startSeconds() && seconds < section.endSeconds()) {
                    double progress = (seconds - section.startSeconds())
                            / (section.endSeconds() - section.startSeconds());
                    return (int) Math.round(section.energyStart()
                            + (section.energyEnd() - section.energyStart()) * progress);
                }
            }
            if (seconds < sections.get(0).startSeconds()) return (int) Math.round(sections.get(0).energyStart());
            return (int) Math.round(sections.get(sections.size() - 1).energyEnd());
        }

        int[] envelope = ENERGY.get(trackId);
        if (envelope == null || envelope.length == 0) return 55;
        double position = Math.max(0L, elapsedTicks) / (double) WINDOW_TICKS;
        int index = (int) Math.floor(position);
        if (index >= envelope.length - 1) return envelope[envelope.length - 1];
        double fraction = position - index;
        return (int) Math.round(envelope[index] * (1.0 - fraction) + envelope[index + 1] * fraction);
    }

    /** Returns the hand-authored structural section active at the selected song clock. */
    static String sectionType(String trackId, long elapsedTicks) {
        load();
        List<Section> sections = SECTIONS.get(trackId);
        if (sections == null || sections.isEmpty()) return "GENERIC";
        double seconds = Math.max(0L, elapsedTicks) / 20.0;
        for (Section section : sections) {
            if (seconds >= section.startSeconds() && seconds < section.endSeconds()) return section.type();
        }
        if (seconds < sections.get(0).startSeconds()) return sections.get(0).type();
        return sections.get(sections.size() - 1).type();
    }

    /** A short timecoded accent for each individual vocal word. */
    static boolean isAccent(String trackId, long elapsedTicks) {
        load();
        List<Double> cues = ACCENTS.get(trackId);
        if (cues == null || cues.isEmpty()) return false;
        double seconds = Math.max(0L, elapsedTicks) / 20.0;
        for (double cue : cues) {
            if (seconds >= cue && seconds < cue + 0.22) return true;
            if (cue > seconds) break;
        }
        return false;
    }

    /**
     * Returns 1 during the brief white flash, 2 during the following blackout,
     * and 0 during normal choreography. A missing end means blackout to song end.
     */
    static int lightingCueState(String trackId, long elapsedTicks) {
        load();
        List<LightingCue> cues = LIGHTING_CUES.get(trackId);
        if (cues == null || cues.isEmpty()) return 0;
        double seconds = Math.max(0L, elapsedTicks) / 20.0;
        for (LightingCue cue : cues) {
            if (seconds >= cue.flashSeconds() && seconds < cue.blackoutSeconds()) return 1;
            if (seconds >= cue.blackoutSeconds() && seconds < cue.endSeconds()) return 2;
            if (cue.flashSeconds() > seconds) break;
        }
        return 0;
    }

    /** Stable per-track variation, not random flicker: the same song keeps its identity. */
    static int style(String trackId) {
        return trackId == null ? 0 : Math.floorMod(trackId.hashCode(), 6);
    }
}
