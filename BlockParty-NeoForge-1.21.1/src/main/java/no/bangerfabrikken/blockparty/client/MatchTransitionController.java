package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.network.MatchTransitionPayload;

/**
 * Renders a pitch-black, full-screen transition and a compact BlockParty music intro.
 * The fade is driven by monotonic wall-clock time so it remains smooth independently of FPS.
 */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class MatchTransitionController {
    private static final long FADE_IN_DURATION_NANOS = 3_000_000_000L;
    private static final long FADE_OUT_DURATION_NANOS = 2_000_000_000L;
    private static final int MAX_TEXT_WIDTH_MARGIN = 32;

    private static boolean active;
    private static long fadeStartedAtNanos;
    private static long fadeDurationNanos;
    private static float startAlpha;
    private static float targetAlpha;
    private static String trackTitle = "";
    private static String artist = "";

    private MatchTransitionController() { }

    public static void handle(MatchTransitionPayload payload) {
        long now = System.nanoTime();

        if (payload.fadeToBlack()) {
            startAlpha = active ? currentAlpha(now) : 0.0F;
            targetAlpha = 1.0F;
            fadeDurationNanos = FADE_IN_DURATION_NANOS;
            trackTitle = safeText(payload.trackTitle());
            artist = safeText(payload.artist());
        } else {
            // This packet is sent only after the server has issued the floor teleport.
            // Keep the intro text visible while the black screen fades out.
            startAlpha = 1.0F;
            targetAlpha = 0.0F;
            fadeDurationNanos = FADE_OUT_DURATION_NANOS;
        }

        fadeStartedAtNanos = now;
        active = true;
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderHud(RenderGuiEvent.Post event) {
        if (Minecraft.getInstance().screen != null) return;
        renderBlackOverlay(event.getGuiGraphics());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderScreen(ScreenEvent.Render.Post event) {
        renderBlackOverlay(event.getGuiGraphics());
    }

    private static void renderBlackOverlay(GuiGraphics guiGraphics) {
        if (!active) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;

        long now = System.nanoTime();
        float alpha = currentAlpha(now);
        int alphaChannel = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        if (alphaChannel > 0) {
            int blackWithAlpha = alphaChannel << 24;
            guiGraphics.fill(
                    0, 0,
                    minecraft.getWindow().getGuiScaledWidth(),
                    minecraft.getWindow().getGuiScaledHeight(),
                    blackWithAlpha
            );
        }

        // The logo and track details fade with the black layer and remain visible at full black.
        if (alphaChannel > 0) {
            renderIntroText(guiGraphics, minecraft, alphaChannel);
        }

        if (targetAlpha == 0.0F && now - fadeStartedAtNanos >= fadeDurationNanos) {
            active = false;
            startAlpha = 0.0F;
            targetAlpha = 0.0F;
            trackTitle = "";
            artist = "";
        }
    }

    private static void renderIntroText(GuiGraphics guiGraphics, Minecraft minecraft, int alpha) {
        Font font = minecraft.font;
        int centerX = minecraft.getWindow().getGuiScaledWidth() / 2;
        int topY = minecraft.getWindow().getGuiScaledHeight() - 86;
        int maxWidth = Math.max(1, minecraft.getWindow().getGuiScaledWidth() - MAX_TEXT_WIDTH_MARGIN);

        drawBrand(guiGraphics, font, centerX, topY, maxWidth, alpha);
        if (!trackTitle.isBlank()) {
            drawCenteredFit(guiGraphics, font, trackTitle, centerX, topY + 13,
                    withAlpha(0x55FFFF, alpha), maxWidth);
        }
        if (!artist.isBlank()) {
            drawCenteredFit(guiGraphics, font, artist, centerX, topY + 25,
                    withAlpha(0xD3D3D3, alpha), maxWidth);
        }
    }

    private static void drawBrand(GuiGraphics guiGraphics, Font font, int centerX, int y,
                                  int maxWidth, int alpha) {
        String[] pieces = {"B", "l", "o", "c", "k", "Party"};
        int[] colors = {0x55FFFF, 0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555, 0x00AAAA};
        int textWidth = 0;
        for (String piece : pieces) textWidth += font.width(piece);
        float scale = Math.min(1.15F, maxWidth / (float) Math.max(1, textWidth));

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(centerX, y, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);
        int cursor = -textWidth / 2;
        for (int i = 0; i < pieces.length; i++) {
            guiGraphics.drawString(font, pieces[i], cursor, 0, withAlpha(colors[i], alpha), false);
            cursor += font.width(pieces[i]);
        }
        guiGraphics.pose().popPose();
    }

    private static void drawCenteredFit(GuiGraphics guiGraphics, Font font, String text,
                                        int centerX, int y, int color, int maxWidth) {
        int textWidth = font.width(text);
        if (textWidth <= 0) return;
        float scale = Math.min(1.0F, maxWidth / (float) textWidth);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(centerX, y, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);
        guiGraphics.drawString(font, text, -textWidth / 2, 0, color, false);
        guiGraphics.pose().popPose();
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    private static float currentAlpha(long now) {
        if (!active || fadeDurationNanos <= 0L) return 0.0F;

        float progress = Math.max(0.0F, Math.min(1.0F,
                (float) (now - fadeStartedAtNanos) / (float) fadeDurationNanos));
        float eased = progress * progress * (3.0F - 2.0F * progress);
        return startAlpha + (targetAlpha - startAlpha) * eased;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
        fadeStartedAtNanos = 0L;
        fadeDurationNanos = 0L;
        startAlpha = 0.0F;
        targetAlpha = 0.0F;
        trackTitle = "";
        artist = "";
    }
}
