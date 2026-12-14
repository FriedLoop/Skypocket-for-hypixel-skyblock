package dev.skypocket.gui;

/**
 * One-per-launch state for the ClickGUI's first-open loading animation.
 *
 * <p>The animation is shown exactly once per game launch: the first time the ClickGUI is opened
 * after the first world/server join. Everything after that is warmed silently, without replaying
 * the animation.
 */
public final class ClickGuiStartup {
    private static boolean firstJoinSeen;
    private static boolean animationUsed;

    private ClickGuiStartup() {
    }

    /** Called on every world/server join; only the first one after launch arms the animation. */
    public static void onWorldJoin() {
        if (!animationUsed) {
            firstJoinSeen = true;
        }
    }

    /** Consumes the first-open animation slot, if this launch has one. */
    public static boolean takeLoadingAnimation() {
        if (firstJoinSeen && !animationUsed) {
            animationUsed = true;
            return true;
        }
        return false;
    }
}
