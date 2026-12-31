package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.network.RoundEventIntroPayload;

/** A single, compact intro style shared by all special rounds. */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class RoundEventIntroController {
    private static final long FADE_IN_NANOS = 240_000_000L;
    private static final long FADE_OUT_NANOS = 420_000_000L;

    private static boolean active;
    private static String title = "";
    private static String subtitle = "";
    private static int accentColor = 0x55FFFF;
    private static boolean lowerPlacement;
    private static long startedAtNanos;
    private static long durationNanos;

    private RoundEventIntroController() { }

    public static void handle(RoundEventIntroPayload payload) {
        title = safeText(payload.title(), 80);
        subtitle = safeText(payload.subtitle(), 180);
        lowerPlacement = "COLOR INFECTION".equalsIgnoreCase(title);
        accentColor = payload.accentColor() & 0xFFFFFF;
        durationNanos = Math.max(20, Math.min(100, payload.durationTicks())) * 50_000_000L;
        startedAtNanos = System.nanoTime();
        active = true;
    }

    private static String safeText(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!active || minecraft.player == null || minecraft.level == null) return;

        long now = System.nanoTime();
        long elapsed = Math.max(0L, now - startedAtNanos);
        if (elapsed >= durationNanos) {
            active = false;
            title = "";
            subtitle = "";
            lowerPlacement = false;
            return;
        }

        float fadeIn = Math.min(1.0F, elapsed / (float) FADE_IN_NANOS);
        float fadeOut = Math.min(1.0F, Math.max(0L, durationNanos - elapsed) / (float) FADE_OUT_NANOS);
        float alpha = Math.min(fadeIn, fadeOut);
        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 210.0F)));

        Font font = minecraft.font;
        GuiGraphics gui = event.getGuiGraphics();
        int screenWidth = minecraft.getWindow().getGuiScaledWidth();
        int maxTextWidth = Math.max(140, screenWidth - 36);
        int titleWidth = font.width(title);
        int subtitleWidth = font.width(subtitle);
        float titleScale = Math.min(1.0F, maxTextWidth / (float) Math.max(1, titleWidth));
        float subtitleScale = Math.min(0.9F, maxTextWidth / (float) Math.max(1, subtitleWidth));

        // Most special-round intros stay below the bossbar. COLOR INFECTION is
        // intentionally moved down to the former pickup-toast area, just above the hotbar.
        int top = lowerPlacement ? Math.max(48, minecraft.getWindow().getGuiScaledHeight() - 126) : 38;
        gui.pose().pushPose();
        gui.pose().translate(screenWidth / 2.0F, top, 0.0F);
        gui.pose().scale(titleScale, titleScale, 1.0F);
        gui.drawString(font, title, -titleWidth / 2, 0, withAlpha(accentColor, alphaByte), true);
        gui.pose().popPose();

        if (!subtitle.isBlank()) {
            gui.pose().pushPose();
            gui.pose().translate(screenWidth / 2.0F, top + 13.0F, 0.0F);
            gui.pose().scale(subtitleScale, subtitleScale, 1.0F);
            gui.drawString(font, subtitle, -subtitleWidth / 2, 0,
                    withAlpha(0xDDE3EA, alphaByte), true);
            gui.pose().popPose();
        }
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
        title = "";
        subtitle = "";
        lowerPlacement = false;
        startedAtNanos = 0L;
        durationNanos = 0L;
    }
}
