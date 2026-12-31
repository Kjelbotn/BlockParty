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
import no.bangerfabrikken.blockparty.network.MatchToastPayload;

import java.util.ArrayDeque;
import java.util.Deque;

/** Small queued notifications that fade in/out instead of adding routine chat lines. */
@EventBusSubscriber(modid = BlockPartyMod.MOD_ID, value = Dist.CLIENT)
public final class MatchToastController {
    private static final long FADE_IN_NANOS = 260_000_000L;
    private static final long FADE_OUT_NANOS = 440_000_000L;
    private static final int PANEL_WIDTH = 250;
    private static final int PANEL_HEIGHT = 34;

    private static final Deque<Toast> QUEUE = new ArrayDeque<>();
    private static Toast active;

    private MatchToastController() { }

    public static void handle(MatchToastPayload payload) {
        int durationTicks = Math.max(20, Math.min(100, payload.durationTicks()));
        Toast toast = new Toast(
                safeText(payload.heading(), 80),
                safeText(payload.message(), 200),
                payload.accentColor() & 0xFFFFFF,
                durationTicks * 50_000_000L,
                System.nanoTime()
        );
        if (active == null) {
            active = toast;
        } else {
            if (QUEUE.size() >= 4) QUEUE.removeLast();
            QUEUE.addLast(toast);
        }
    }

    private static String safeText(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || active == null) return;

        long now = System.nanoTime();
        long elapsed = Math.max(0L, now - active.startedAtNanos);
        if (elapsed >= active.durationNanos) {
            active = QUEUE.pollFirst();
            if (active == null) return;
            active.startedAtNanos = now;
            elapsed = 0L;
        }

        float fadeIn = Math.min(1.0F, elapsed / (float) FADE_IN_NANOS);
        float fadeOut = Math.min(1.0F, Math.max(0L, active.durationNanos - elapsed) / (float) FADE_OUT_NANOS);
        float alpha = Math.min(fadeIn, fadeOut);
        int alphaByte = Math.max(0, Math.min(255, Math.round(alpha * 224.0F)));
        int accent = withAlpha(active.accentColor, alphaByte);
        int background = withAlpha(0x10141D, alphaByte);
        int foreground = withAlpha(0xF2F4F8, alphaByte);

        GuiGraphics gui = event.getGuiGraphics();
        Font font = minecraft.font;
        int left = (minecraft.getWindow().getGuiScaledWidth() - PANEL_WIDTH) / 2;
        // Stack toasts just above the special-round card, both above the hotbar HUD.
        int top = Math.max(18, minecraft.getWindow().getGuiScaledHeight() - 178);
        gui.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, background);
        gui.fill(left, top, left + 3, top + PANEL_HEIGHT, accent);
        gui.drawString(font, active.heading, left + 11, top + 5, accent, false);

        String message = active.message;
        int maxTextWidth = PANEL_WIDTH - 22;
        while (font.width(message) > maxTextWidth && message.length() > 4) {
            message = message.substring(0, message.length() - 2) + "…";
        }
        gui.drawString(font, message, left + 11, top + 18, foreground, false);
    }

    private static int withAlpha(int rgb, int alpha) {
        return ((alpha & 0xFF) << 24) | (rgb & 0xFFFFFF);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        active = null;
        QUEUE.clear();
    }

    private static final class Toast {
        private final String heading;
        private final String message;
        private final int accentColor;
        private final long durationNanos;
        private long startedAtNanos;

        private Toast(String heading, String message, int accentColor, long durationNanos, long startedAtNanos) {
            this.heading = heading;
            this.message = message;
            this.accentColor = accentColor;
            this.durationNanos = durationNanos;
            this.startedAtNanos = startedAtNanos;
        }
    }
}
