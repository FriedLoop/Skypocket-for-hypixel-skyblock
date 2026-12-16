package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.render.gui.GuiCornerTextures;
import dev.skypocket.render.gui.GuiPixels;
import net.minecraft.client.Minecraft;

/**
 * Pre-bakes the ClickGUI's rounded-corner masks off the critical first frame.
 *
 * <p>The masks are keyed by device radius and baked on the client tick; a missing one makes that
 * rounded rect fall back to row-by-row drawing, which costs milliseconds per rect. Warming the whole
 * radius range a theme can ask for turns the first-open cost from hundreds of milliseconds into a
 * few, and lets every later change of theme or scale re-warm silently.
 */
public final class ClickGuiPrewarm {
    /** How far the shadow rings extend past a card/control radius, in design units. */
    private static final int SHADOW_EXTRA = 4;
    /**
     * Upper bound for the prewarm range. Theme radii are small; this keeps a pathological custom
     * radius from baking hundreds of masks at once. Anything beyond it still falls back as before.
     */
    private static final int MAX_PREWARM_RADIUS = 48;

    private static int lastCard = -1;
    private static int lastControl = -1;
    private static float lastStep = -1f;

    private ClickGuiPrewarm() {
    }

    /**
     * Queues every mask radius in the current theme/scale's range, and optionally bakes them now.
     *
     * <p>{@code bakeNow} must only be used from a safe point (screen init or client tick), never
     * from inside a paint pass: the first run creates the mask textures.
     */
    public static void ensure(boolean bakeNow) {
        rememberSignature();
        GuiCornerTextures.prewarmUpTo(maxDeviceRadius());
        if (bakeNow) {
            GuiCornerTextures.tick();
        }
    }

    /**
     * Silently re-warms when the theme radius or panel scale changed while the ClickGUI is open.
     *
     * <p>Runs from the client tick, so the bake happens outside the frame's GUI recording. A changed
     * theme that is painted before the next tick may still miss the new radii for one frame; this
     * path is for keeping later frames and later opens warm without showing the loading animation
     * again.
     */
    public static void tickWhileOpen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui == null || !(mc.gui.screen() instanceof OneClickScreen)) {
            return;
        }
        int card = ClickGuiStyle.cardRadius();
        int control = ClickGuiStyle.controlRadius();
        float step = GuiPixels.deviceStep();
        if (card != lastCard || control != lastControl || step != lastStep) {
            ensure(true);
        }
    }

    private static void rememberSignature() {
        lastCard = ClickGuiStyle.cardRadius();
        lastControl = ClickGuiStyle.controlRadius();
        lastStep = GuiPixels.deviceStep();
    }

    private static int maxDeviceRadius() {
        int maxDesign = Math.max(ClickGuiStyle.cardRadius(), ClickGuiStyle.controlRadius())
                + SHADOW_EXTRA;
        int device = (int) Math.ceil(maxDesign * GuiPixels.deviceStep());
        return Math.max(1, Math.min(MAX_PREWARM_RADIUS, device));
    }
}
