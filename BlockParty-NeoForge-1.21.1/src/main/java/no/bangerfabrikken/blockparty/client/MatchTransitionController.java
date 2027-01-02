package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import no.bangerfabrikken.blockparty.BlockPartyMod;
import no.bangerfabrikken.blockparty.network.MatchTransitionPayload;

/**
 * Renders a pitch-black, full-screen transition and a centered BlockParty music intro.
 * The fade is driven by monotonic wall-clock time so it remains smooth independently of FPS.
 */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class MatchTransitionController {
    private static final long FADE_IN_DURATION_NANOS = 3_000_000_000L;
    private static final long FADE_OUT_DURATION_NANOS = 2_000_000_000L;
    private static final long POST_TELEPORT_BLACK_HOLD_NANOS = 1_500_000_000L;
    private static final int MAX_TEXT_WIDTH_MARGIN = 48;
    private static final float LOGO_SCALE = 1.80F;
    private static final float TRACK_SCALE = 1.50F;
    private static final float ARTIST_SCALE = 1.25F;

    private static boolean active;
    private static long fadeStartedAtNanos;
    private static long fadeDurationNanos;
    private static float startAlpha;
    private static float targetAlpha;
    private static String trackTitle = "";
    private static String artist = "";
    private static String brandTitle = "BlockParty";
    /** Intro text is hidden during the initial fade and revealed only after teleport. */
    private static boolean introTextVisible;
    private static long introHoldUntilNanos;

    private MatchTransitionController() { }

    public static void handle(MatchTransitionPayload payload) {
        long now = System.nanoTime();

        if (payload.fadeToBlack()) {
            startAlpha = active ? currentAlpha(now) : 0.0F;
            targetAlpha = 1.0F;
            fadeDurationNanos = FADE_IN_DURATION_NANOS;
            trackTitle = safeText(payload.trackTitle());
            artist = safeText(payload.artist());
            brandTitle = "Spleef".equalsIgnoreCase(safeText(payload.brandTitle()))
                    ? "Spleef" : "BlockParty";
            // Do not reveal a BlockParty label during the blackout and then replace it
            // with Spleef a moment later. The intro is revealed atomically after teleport.
            introTextVisible = false;
            introHoldUntilNanos = Long.MAX_VALUE;
            fadeStartedAtNanos = now;
        } else {
            // The server sends this only after teleporting to the dancefloor. Apply the
            // destination brand now, while the screen is still fully black, so it changes
            // at the exact teleport handoff rather than when the fade begins.
            String requestedBrand = safeText(payload.brandTitle());
            brandTitle = "Spleef".equalsIgnoreCase(requestedBrand) ? "Spleef" : "BlockParty";
            introTextVisible = true;
            // Hold full black for 1.5 seconds so the logo/track metadata can be read, then hide
            // it completely before the first frame of the two-second fade-out appears.
            startAlpha = 1.0F;
            targetAlpha = 0.0F;
            fadeDurationNanos = FADE_OUT_DURATION_NANOS;
            introHoldUntilNanos = now + POST_TELEPORT_BLACK_HOLD_NANOS;
            fadeStartedAtNanos = introHoldUntilNanos;
        }

        active = true;
    }

    private static String safeText(String value) {
        return value == null ? "" : value;
    }

    /**
     * Suppress the normal HUD for the entire cinematic transition, not just the instant
     * of full blackout. The overall RenderGuiEvent is left active so BlockParty's own
     * intro text and segmented countdown can still render above the world.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (active) {
            event.setCanceled(true);
        }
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
            if (alphaChannel == 255 && introTextVisible && now < introHoldUntilNanos) {
                renderIntroText(guiGraphics, minecraft, alphaChannel);
            }
        }

        if (targetAlpha == 0.0F && now - fadeStartedAtNanos >= fadeDurationNanos) {
            active = false;
            startAlpha = 0.0F;
            targetAlpha = 0.0F;
            trackTitle = "";
            artist = "";
            introTextVisible = false;
            introHoldUntilNanos = 0L;
        }
    }

    private static void renderIntroText(GuiGraphics guiGraphics, Minecraft minecraft, int alpha) {
        Font font = minecraft.font;
        int centerX = minecraft.getWindow().getGuiScaledWidth() / 2;
        int centerY = minecraft.getWindow().getGuiScaledHeight() / 2;
        int maxWidth = Math.max(1, minecraft.getWindow().getGuiScaledWidth() - MAX_TEXT_WIDTH_MARGIN);

        // The entire three-line group is centered on the actual screen midpoint,
        // with extra breathing room between the BlockParty logo and track metadata.
        drawBrand(guiGraphics, font, centerX, centerY - 29, maxWidth, alpha, brandTitle);
        if (!trackTitle.isBlank()) {
            drawCenteredFit(guiGraphics, font, trackTitle, centerX, centerY - 3,
                    withAlpha(0x55FFFF, alpha), maxWidth, TRACK_SCALE);
        }
        if (!artist.isBlank()) {
            drawCenteredFit(guiGraphics, font, artist, centerX, centerY + 19,
                    withAlpha(0xD3D3D3, alpha), maxWidth, ARTIST_SCALE);
        }
    }

    private static void drawBrand(GuiGraphics guiGraphics, Font font, int centerX, int y,
                                  int maxWidth, int alpha, String brandTitle) {
        String[] pieces = "Spleef".equals(brandTitle)
                ? new String[] {"S", "p", "l", "e", "e", "f"}
                : new String[] {"B", "l", "o", "c", "k", "Party"};
        // Both mode titles use the exact same six-colour BlockParty brand sequence.
        int[] colors = {0x55FFFF, 0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555, 0x00AAAA};
        int textWidth = 0;
        for (String piece : pieces) textWidth += font.width(piece);
        float scale = Math.min(LOGO_SCALE, maxWidth / (float) Math.max(1, textWidth));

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
                                        int centerX, int y, int color, int maxWidth, float preferredScale) {
        int textWidth = font.width(text);
        if (textWidth <= 0) return;
        float scale = Math.min(preferredScale, maxWidth / (float) textWidth);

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
        // Smoothstep easing keeps both directions soft without changing their duration.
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
        brandTitle = "BlockParty";
        introTextVisible = false;
        introHoldUntilNanos = 0L;
    }
}
