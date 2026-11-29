package no.bangerfabrikken.blockparty.arena;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import no.bangerfabrikken.blockparty.BlockPartyMod;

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
    private static final Map<String, Integer> LAST_BRIGHTNESS = new HashMap<>();
    private static final Map<String, Integer> LAST_COLOR = new HashMap<>();

    private StageBoxController() { }

    static void tick(ServerLevel level, BlockPos floorA, BlockPos floorB,
                     BlockPos regionA, BlockPos regionB, String phase,
                     int bpm, int targetRgb, UUID winnerId, ServerPlayer winner, long gameTick) {
        if (level == null || floorA == null || floorB == null) return;
        try {
            ClassLoader loader = StageBoxController.class.getClassLoader();
            Class<?> lightClass = Class.forName(LIGHT, false, loader);
            List<?> lights = (List<?>) lightClass.getMethod("getLoadedLights",
                    net.minecraft.world.level.Level.class).invoke(null, level);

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

            boolean lobby = "WAITING".equals(phase);
            boolean floorGone = "FALL".equals(phase) || "WAITING_FOR_COLOR".equals(phase);
            boolean showActive = !lobby && !floorGone;
            int wantedColor = targetRgb >= 0 ? targetRgb & 0xFFFFFF : 0x16D9FF;
            if ("COUNTDOWN".equals(phase) || "TELEPORT_COUNTDOWN".equals(phase)) wantedColor = 0x16D9FF;
            if ("FINISHING".equals(phase)) wantedColor = 0xFFD84A;

            for (Object light : lights) {
                BlockPos pos = (BlockPos) light.getClass().getMethod("getBlockPos").invoke(light);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                String key = level.dimension().location() + ":" + pos.asLong();

                // Never allow StageBox's own speaker/audio synchronization to drive BlockParty lights.
                invoke(light, "setSyncWithSpeaker",
                        new Class<?>[]{boolean.class, BlockPos.class, boolean.class}, false, pos, true);

                if (!showActive) {
                    int old = LAST_BRIGHTNESS.getOrDefault(key, 0);
                    int next = Math.max(0, old - 12); // gentle blackout over a few controller ticks
                    invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class},
                            next > 0, pos);
                    if (next > 0) invoke(light, "setBrightnessPercent",
                            new Class<?>[]{int.class, BlockPos.class}, next, pos);
                    LAST_BRIGHTNESS.put(key, next);
                    continue;
                }

                invoke(light, "applyPowerCommand", new Class<?>[]{boolean.class, BlockPos.class}, true, pos);

                // Stable position-derived offsets give every fixture its own movement and pulse timing.
                int seed = Math.floorMod(pos.hashCode(), 10_000);
                double phaseOffset = (seed % 1000) / 1000.0 * Math.PI * 2.0;
                double slowCycle = gameTick / (100.0 + (seed % 65));
                double breath = 0.5 + 0.5 * Math.sin(slowCycle + phaseOffset);
                double beatSeconds = bpm > 0 ? 1200.0 / bpm : 30.0;
                double beatPhase = (gameTick / beatSeconds) * Math.PI * 2.0 + phaseOffset * 0.35;
                // A restrained pulse on the beat, layered over a slower independent breathing fade.
                double beatPulse = 0.5 + 0.5 * Math.sin(beatPhase);
                int brightness = (int) Math.round(24 + breath * 20 + beatPulse * 9);
                brightness = Math.max(18, Math.min(55, brightness));

                int previousBrightness = LAST_BRIGHTNESS.getOrDefault(key, 18);
                int smoothedBrightness = previousBrightness + Math.max(-6, Math.min(6, brightness - previousBrightness));
                LAST_BRIGHTNESS.put(key, smoothedBrightness);
                invoke(light, "setBrightnessPercent",
                        new Class<?>[]{int.class, BlockPos.class}, smoothedBrightness, pos);

                int previousColor = LAST_COLOR.getOrDefault(key, wantedColor);
                int blendedColor = blendColor(previousColor, wantedColor, 0.28);
                LAST_COLOR.put(key, blendedColor);
                invoke(light, "setColorRgb", new Class<?>[]{int.class, BlockPos.class}, blendedColor, pos);

                // Each fixture gets a slightly different, deliberately slow movement rate.
                int speed = 28 + (seed % 5) * 5; // 28–48%, instead of the previous fast scanner motion
                invoke(light, "setSpeedPercent", new Class<?>[]{int.class, BlockPos.class}, speed, pos);
                invoke(light, "setBeamSizePercent", new Class<?>[]{int.class, BlockPos.class},
                        28 + (seed % 4) * 5, pos);
                invoke(light, "setBeamRangeBlocks", new Class<?>[]{int.class, BlockPos.class},
                        18 + (seed % 5) * 2, pos);
            }
            // Spark Fountains are independently discovered by BlockParty; no Speaker/Wire is needed.
            Class<?> fountainClass = Class.forName("com.example.stagebox.block.entity.SparkFountainBlockEntity", false, loader);
            Class<?> settingsClass = Class.forName("com.example.stagebox.spark.SparkFountainSettings", false, loader);
            List<?> fountains = (List<?>) fountainClass.getMethod("getLoadedFountains",
                    net.minecraft.world.level.Level.class).invoke(null, level);
            Constructor<?> fountainCtor = settingsClass.getConstructor(boolean.class, boolean.class,
                    int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);
            for (Object fountain : fountains) {
                BlockPos pos = (BlockPos) fountain.getClass().getMethod("getBlockPos").invoke(fountain);
                if (!inside(pos, minX, maxX, minY, maxY, minZ, maxZ)) continue;
                String key = level.dimension().location() + ":fountain:" + pos.asLong();
                boolean enabled = showActive && targetRgb >= 0;
                int fountainColor = targetRgb >= 0 ? nearestFountainColor(loader, targetRgb) : 0;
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
        // RAINBOW is a special effect, not a solid colour; do not select it as the nearest match.\n        for (int i = 0; i < colors.length - 1; i++) {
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
