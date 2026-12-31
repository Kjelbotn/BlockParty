package no.bangerfabrikken.blockparty.client;

import net.minecraft.client.Minecraft;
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
 * Renders a true pitch-black, full-screen transition around the initial lobby-to-floor teleport.
 * The fade is driven by monotonic wall-clock time so it remains smooth independently of FPS.
 */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class MatchTransitionController {
    private static final long FADE_DURATION_NANOS = 2_000_000_000L;

    private static boolean active;
    private static long fadeStartedAtNanos;
    private static float startAlpha;
    private static float targetAlpha;

    private MatchTransitionController() { }

    public static void handle(MatchTransitionPayload payload) {
        long now = System.nanoTime();

        if (payload.fadeToBlack()) {
            // Normally this begins at zero. Preserve the current level if a transition
            // is ever restarted while one is already in progress.
            startAlpha = active ? currentAlpha(now) : 0.0F;
            targetAlpha = 1.0F;
        } else {
            // The server sends this only after issuing the player's floor teleport.
            // Start from fully opaque black so no intermediate frame can reveal the move.
            startAlpha = 1.0F;
            targetAlpha = 0.0F;
        }

        fadeStartedAtNanos = now;
        active = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderHud(RenderGuiEvent.Post event) {
        // If a screen is open, ScreenEvent.Render.Post draws the overlay after that screen.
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

        if (alpha > 0.0F) {
            int alphaChannel = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
            int blackWithAlpha = alphaChannel << 24;
            guiGraphics.fill(
                    0, 0,
                    minecraft.getWindow().getGuiScaledWidth(),
                    minecraft.getWindow().getGuiScaledHeight(),
                    blackWithAlpha
            );
        }

        // Hold the fully opaque layer after fade-in. Only release it after the
        // complete two-second fade-out has finished.
        if (targetAlpha == 0.0F && now - fadeStartedAtNanos >= FADE_DURATION_NANOS) {
            active = false;
            startAlpha = 0.0F;
            targetAlpha = 0.0F;
        }
    }

    private static float currentAlpha(long now) {
        if (!active) return 0.0F;

        float progress = Math.max(0.0F, Math.min(1.0F,
                (float) (now - fadeStartedAtNanos) / (float) FADE_DURATION_NANOS));

        // Smoothstep: gentle acceleration and deceleration, with no abrupt start or stop.
        float eased = progress * progress * (3.0F - 2.0F * progress);
        return startAlpha + (targetAlpha - startAlpha) * eased;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = false;
        fadeStartedAtNanos = 0L;
        startAlpha = 0.0F;
        targetAlpha = 0.0F;
    }
}
