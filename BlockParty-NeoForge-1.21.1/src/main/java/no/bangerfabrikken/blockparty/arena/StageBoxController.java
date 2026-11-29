package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import no.bangerfabrikken.blockparty.BlockPartyMod;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Optional StageBox bridge. Reflection keeps StageBox optional at runtime.
 * BlockParty owns the show timing and colour; StageBox audio/speaker sync is never used.
 */
final class StageBoxController {
    private static final String LIGHT = "com.example.stagebox.block.entity.StageLightBlockEntity";
    private static final String SPOTLIGHT = "com.example.stagebox.block.entity.TrackingSpotlightBlockEntity";
    private static final String SETTINGS = "com.example.stagebox.spotlight.TrackingSpotlightSettings";

    private static boolean warnedMissing;
    private static boolean warnedLights;
    private static boolean warnedSpotlights;
    private static boolean reportedLightDiscovery;
    private static boolean reportedFountainDiscovery;
    private static int lastLoadedLightCount = -1;
    private static int lastManagedLightCount = -1;
    private static int lastLoadedFountainCount = -1;
    private static int lastManagedFountainCount = -1;
    private static final Map<String, Integer> LAST_BRIGHTNESS = new HashMap<>();
    private static final Map<String, Integer> LAST_COLOR = new HashMap<>();

    private StageBoxController() { }

    static void tick(ServerLevel level, BlockPos floorA, BlockPos floorB,
                     BlockPos regionA, BlockPos regionB, String phase,
                     int bpm, int targetRgb, UUID winnerId, ServerPlayer winner, long gameTick) {
        if (level == null || floorA == null || floorB == null) return;
        int minX = Math.min(floorA.getX(), floorB.getX()) - 12;
        int maxX = Math.max(floorA.getX(), floorB.getX()) + 12;
        int minZ = Math.min(floorA.getZ(), floorB.getZ()) - 12;
        int maxZ = Math.max(floorA.getZ(), floorB.getZ()) + 12;
        int minY = Math.min(floorA.getY(), floorB.getY()) - 10;
        int maxY = Math.max(floorA.getY(), floorB.getY()) + 40;
        if (regionA != null && regionB != null) {
            minX = Math.min(regionA.getX(), regionB.getX());
            maxX = Math.max(regionA.getX(), regionB.getX());
            minY = Math.min(regionA.getY(), regionB.getY()) - 2;
            maxY = Math.max(regionA.getY(), regionB.getY()) + 40;
            minZ = Math.min(regionA.getZ(), regionB.getZ());
            maxZ = Math.max(regionA.getZ(), regionB.getZ());
        }

        // Ordinary Stage Lights are the primary show and have their own isolated failure boundary.
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> lightClass = Class.forName(LIGHT, false, loader);
            List<?> lights = (List<?>) lightClass.getMethod("getLoadedLights",
                    net.minecraft.world.level.Level.class).invoke(null, level);

            // Keep every fixture dark in the lobby and during both countdown phases.
            // Lights are active only while a round is actually being played, plus the
            // winner presentation. Missing target RGB must not disable the light show.
            boolean floorGone = "FALL".equals(phase) || "WAITING_FOR_COLOR".equals(phase);
            boolean finishing = "FINISHING".equals(phase);
            boolean playablePhase = "PREPARE".equals(phase)
                    || "MEMORY_REVEAL".equals(phase) || "MEMORY_FIND".equals(phase);
            boolean showActive = playablePhase || finishing;
            int wantedColor = targetRgb >= 0 ? targetRgb & 0xFFFFFF : 0x16D9FF;
            if (finishing) wantedColor = 0xFFD84A;

            int managedLights = 0;
            for (Object light : lights) {
                BlockPos pos = (BlockPos) light.getClass().getMethod("getBlockPos").invoke(light);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                managedLights++;
                String key = level.dimension().location() + ":" + pos.asLong();

                // Never allow StageBox's own speaker/audio synchronization to drive BlockParty lights.
                invoke(light, "setSyncWithSpeaker",
                        new Class<?>[]{boolean.class, BlockPos.class, boolean.class}, false, pos, true);

                if (!showActive) {
                    int old = LAST_BRIGHTNESS.getOrDefault(key, 0);
                    int next = Math.max(0, old - 55); // fast blackout, normally within one controller update
                    if (next > 0) invoke(light, "setBrightnessPercent",
                            new Class<?>[]{int.class, BlockPos.class}, next, pos);
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class},
                            next > 0, pos);
                    LAST_BRIGHTNESS.put(key, next);
                    continue;
                }

                invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);

                // Stable position-derived offsets give every fixture its own movement and pulse timing.
                int seed = Math.floorMod(pos.hashCode(), 10_000);
                double phaseOffset = (seed % 1000) / 1000.0 * Math.PI * 2.0;
                double slowCycle = gameTick / (100.0 + (seed % 65));
                double breath = 0.5 + 0.5 * Math.sin(slowCycle + phaseOffset);
                double beatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
                double beatPhase = (gameTick / beatTicks) * Math.PI * 2.0 + phaseOffset * 0.35;
                // A short, clear beat accent on top of a slow independent breathing fade.
                double beatPulse = Math.pow(Math.max(0.0, Math.sin(beatPhase)), 5.0);
                int brightness = (int) Math.round(22 + breath * 15 + beatPulse * 18);
                brightness = Math.max(18, Math.min(55, brightness));

                int previousBrightness = LAST_BRIGHTNESS.getOrDefault(key, 0);
                // Fast attack when the floor returns; keep the fade-in short and visible.
                int smoothedBrightness = previousBrightness + Math.max(-55, Math.min(55, brightness - previousBrightness));
                LAST_BRIGHTNESS.put(key, smoothedBrightness);
                invoke(light, "setBrightnessPercent",
                        new Class<?>[]{int.class, BlockPos.class}, smoothedBrightness, pos);

                int previousColor = LAST_COLOR.getOrDefault(key, wantedColor);
                // Faster colour transitions make each newly selected target obvious.
                // Change colour every four musical beats, with a different hue offset
                // per fixture. This keeps the show tied to the selected track while
                // preventing every lamp from sitting on the floor's cyan/blue shade.
                double colorBeatTicks = bpm > 0 ? 1200.0 / bpm : 30.0;
                long colorCycle = (long) Math.floor(gameTick / (colorBeatTicks * 4.0));
                float fixtureHueOffset = (float) ((colorCycle * 0.125 + (seed % 1000) / 1000.0) % 1.0);
                int animatedColor = rotateHue(wantedColor, fixtureHueOffset);
                int blendedColor = blendColor(previousColor, animatedColor, 0.72);
                LAST_COLOR.put(key, blendedColor);
                invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, blendedColor, pos);

                // StageBox has three native motion patterns. Distribute them by fixture
                // position and vary speed so adjacent fixtures do not sweep in lockstep.
                // Rotate each fixture through StageBox's native movement patterns at
                // its own interval and offset. This breaks up synchronized sweeps.
                long movementCycle = gameTick / (90L + (seed % 7) * 20L);
                int effectMode = Math.floorMod((int) (seed + movementCycle), 3);
                int speed = 10 + Math.floorMod(seed * 3 + (int) movementCycle * 5, 23); // 10–32%, per-fixture variation
                invoke(light, "setEffectMode", new Class<?>[]{int.class, BlockPos.class}, effectMode, pos);
                invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class}, speed, pos);
                boolean wideSpread = Math.floorMod(seed + (int) (movementCycle / 2L), 2) == 0;
                invoke(light, "setDiscoWideSpread", new Class<?>[]{boolean.class, BlockPos.class},
                        wideSpread, pos);
                invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                        24 + (seed % 5) * 4, pos);
                // StageBox supports 32–256 blocks. Use a genuinely long throw so
                // beams can reach the dancefloor from high-mounted fixtures.
                invoke(light, "setBeamRangeBlocks", new Class<?>[]{int.class, BlockPos.class},
                        176 + (seed % 5) * 16, pos);
            }
            // Report discovery changes instead of silently assuming configured fixtures exist.
            if (!reportedLightDiscovery || lights.size() != lastLoadedLightCount || managedLights != lastManagedLightCount) {
                BlockPartyMod.LOGGER.info("StageBox lights: {} loaded, {} inside arena bounds (phase={}, active={}).",
                        lights.size(), managedLights, phase, showActive);
                reportedLightDiscovery = true;
                lastLoadedLightCount = lights.size();
                lastManagedLightCount = managedLights;
            }

            warnedMissing = false;
            warnedLights = false;
        } catch (ClassNotFoundException missing) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.info("StageBox not detected; BlockParty stage lighting remains disabled.");
                warnedMissing = true;
            }
        } catch (Throwable error) {
            if (!warnedLights) {
                BlockPartyMod.LOGGER.warn("StageBox stage-light control failed; BlockParty will continue.", error);
                warnedLights = true;
            }
        }

        // Spark Fountains are optional and independently isolated: a missing class,
        // unsupported settings API or fountain failure cannot interrupt ordinary lights.
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> fountainClass = Class.forName("com.example.stagebox.block.entity.SparkFountainBlockEntity", false, loader);
            Class<?> settingsClass = Class.forName("com.example.stagebox.spark.SparkFountainSettings", false, loader);
            List<?> fountains = (List<?>) fountainClass.getMethod("getLoadedFountains",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            Constructor<?> fountainCtor = settingsClass.getConstructor(boolean.class, boolean.class,
                    int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);
            int managedFountains = 0;
            boolean lobby = "WAITING".equals(phase);
            boolean floorGone = "FALL".equals(phase) || "WAITING_FOR_COLOR".equals(phase);
            boolean finishing = "FINISHING".equals(phase);
            boolean showActive = !lobby && !floorGone;
            int managedFountains = 0;
            for (Object fountain : fountains) {
                BlockPos pos = (BlockPos) fountain.getClass().getMethod("getBlockPos").invoke(fountain);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                managedFountains++;
                managedFountains++;
                String key = level.dimension().location() + ":fountain:" + pos.asLong();
                boolean enabled = showActive && targetRgb >= 0;
                int fountainColor = targetRgb >= 0 ? nearestFountainColor(loader, targetRgb) : 0x16D9FF;
                int seed = Math.floorMod(pos.hashCode(), 10_000);
                // Use restrained patterns and stagger their phases by fixture position.
                int mode = new int[]{0, 2, 5, 9, 6, 0, 2, 5}[seed % 8];
                int intensity = enabled ? 48 + seed % 13 : 0;
                Object settings = fountainCtor.newInstance(enabled, false, mode,
                        5 + seed % 3, 55 + seed % 16, intensity,
                        48 + seed % 18, 36, 35 + seed % 31,
                        30 + seed % 31, fountainColor);
                String signature = settings.toString();
                if (!signature.equals(LAST_FOUNTAIN_STATE.get(key))) {
                    invoke(fountain, "applySettings",
                            new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
                    LAST_FOUNTAIN_STATE.put(key, signature);
                }
            }

            if (!reportedFountainDiscovery || fountains.size() != lastLoadedFountainCount || managedFountains != lastManagedFountainCount) {
                BlockPartyMod.LOGGER.info("StageBox fountains: {} loaded, {} inside arena bounds (phase={}, active={}).",
                        fountains.size(), managedFountains, phase, showActive);
                reportedFountainDiscovery = true;
                lastLoadedFountainCount = fountains.size();
                lastManagedFountainCount = managedFountains;
            }
            if (!reportedFountainDiscovery || fountains.size() != lastLoadedFountainCount || managedFountains != lastManagedFountainCount) {
                BlockPartyMod.LOGGER.info("StageBox fountains: {} loaded, {} inside arena bounds (phase={}, active={}).",
                        fountains.size(), managedFountains, phase, showActive);
                reportedFountainDiscovery = true;
                lastLoadedFountainCount = fountains.size();
                lastManagedFountainCount = managedFountains;
            }
        } catch (ClassNotFoundException missingFountain) {
            if (!warnedMissing) {
                BlockPartyMod.LOGGER.info("StageBox Spark Fountains not detected; ordinary Stage Lights remain available.");
                warnedMissing = true;
            }
        } catch (Throwable fountainError) {
            BlockPartyMod.LOGGER.warn("StageBox Spark Fountain control failed; ordinary Stage Lights remain active.", fountainError);
        }


        // Tracking spotlights are deliberately isolated: a spotlight settings issue must never
        // disable the ordinary Stage Lights above.
        try {
            if (winnerId == null || winner == null || !"FINISHING".equals(phase)) return;
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> spotlightClass = Class.forName(SPOTLIGHT, false, loader);
            List<?> spotlights = (List<?>) spotlightClass.getMethod("getLoadedSpotlights",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            for (Object spotlight : spotlights) {
                BlockPos pos = (BlockPos) spotlight.getClass().getMethod("getBlockPos").invoke(spotlight);
                if (!inside(pos, Math.min(floorA.getX(), floorB.getX()) - 12,
                        Math.max(floorA.getX(), floorB.getX()) + 12,
                        Math.min(floorA.getY(), floorB.getY()) - 10,
                        Math.max(floorA.getY(), floorB.getY()) + 40,
                        Math.min(floorA.getZ(), floorB.getZ()) - 12,
                        Math.max(floorA.getZ(), floorB.getZ()) + 12)) continue;
                Object old = spotlight.getClass().getMethod("getSettings").invoke(spotlight);
                Class<?> settingsClass = Class.forName(SETTINGS, false, loader);
                Constructor<?> ctor = settingsClass.getConstructor(boolean.class, boolean.class, int.class,
                        UUID.class, String.class, int.class, int.class, int.class, int.class,
                        int.class, int.class, int.class, int.class);
                Object settings = ctor.newInstance(true, false, 2, winnerId,
                        winner.getGameProfile().getName(),
                        old.getClass().getMethod("trackingRangeBlocks").invoke(old),
                        35, 0xFFD84A, 65,
                        old.getClass().getMethod("beamSizePercent").invoke(old),
                        old.getClass().getMethod("beamRangeBlocks").invoke(old),
                        old.getClass().getMethod("homePanDegrees").invoke(old),
                        old.getClass().getMethod("homeTiltDegrees").invoke(old));
                invoke(spotlight, "applySettings",
                        new Class<?>[]{settingsClass, BlockPos.class, boolean.class}, settings, pos, true);
            }
            warnedSpotlights = false;
        } catch (Throwable error) {
            if (!warnedSpotlights) {
                BlockPartyMod.LOGGER.warn("StageBox tracking spotlight could not be updated; regular lights are unaffected.", error);
                warnedSpotlights = true;
            }
        }
    }

    private static final Map<String, String> LAST_FOUNTAIN_STATE = new HashMap<>();

    private static int nearestFountainColor(ClassLoader loader, int rgb) throws Exception {
        Class<?> colorClass = Class.forName("com.example.stagebox.spark.SparkFountainColor", false, loader);
        Object[] colors = (Object[]) colorClass.getMethod("values").invoke(null);
        int bestId = 0;
        long bestDistance = Long.MAX_VALUE;
        // RAINBOW is a special effect, not a solid colour; do not select it as the nearest match.
        for (int i = 0; i < colors.length - 1; i++) {
            Object color = colors[i];
            int candidate = (int) colorClass.getMethod("rgb").invoke(color);
            long dr = ((rgb >> 16) & 255) - ((candidate >> 16) & 255);
            long dg = ((rgb >> 8) & 255) - ((candidate >> 8) & 255);
            long db = (rgb & 255) - (candidate & 255);
            long distance = dr * dr + dg * dg + db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                bestId = i;
            }
        }
        return bestId;
    }

    private static int rotateHue(int rgb, float hueOffset) {
        int red = (rgb >> 16) & 255;
        int green = (rgb >> 8) & 255;
        int blue = rgb & 255;
        float[] hsb = Color.RGBtoHSB(red, green, blue, null);
        // Give very desaturated/near-white floor colours enough saturation to read as lighting.
        float saturation = Math.max(0.72F, hsb[1]);
        float hue = (hsb[0] + hueOffset) % 1.0F;
        return Color.HSBtoRGB(hue, saturation, Math.max(0.55F, hsb[2])) & 0xFFFFFF;
    }

    private static int blendColor(int from, int to, double amount) {
        int r = (int) Math.round(((from >> 16) & 255) * (1.0 - amount) + ((to >> 16) & 255) * amount);
        int g = (int) Math.round(((from >> 8) & 255) * (1.0 - amount) + ((to >> 8) & 255) * amount);
        int b = (int) Math.round((from & 255) * (1.0 - amount) + (to & 255) * amount);
        return (r << 16) | (g << 8) | b;
    }

    private static boolean inside(BlockPos pos, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        return pos.getX() >= minX && pos.getX() <= maxX && pos.getY() >= minY && pos.getY() <= maxY
                && pos.getZ() >= minZ && pos.getZ() <= maxZ;
    }

    private static void invoke(Object target, String name, Class<?>[] signature, Object... args) throws Exception {
        Method method = target.getClass().getMethod(name, signature);
        method.invoke(target, args);
    }
}
