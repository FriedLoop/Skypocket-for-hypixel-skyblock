package dev.skypocket.ui.input;

/**
 * Platform mouse-button numbers and their kernel equivalents.
 *
 * <p>26.2 numbers buttons like GLFW (left 0, right 1, middle 2); 26.3 renumbered them
 * (left 1, middle 2, right 3). Screens that inspect a raw platform event still use
 * {@link #isLeft(int)} / {@link #isRight(int)}; everything inside the UI kernel receives a
 * {@link PointerEvent} button already mapped by {@code InputBridge}.
 */
public final class MouseButtons {

    private MouseButtons() {
    }

    /** True when this platform button number is the left button. */
    public static boolean isLeft(int platformButton) {
//#if MC>=260300
        return platformButton == 1;
//#else
        return platformButton == 0;
//#endif
    }

    /** True when this platform button number is the right button. */
    public static boolean isRight(int platformButton) {
//#if MC>=260300
        return platformButton == 3;
//#else
        return platformButton == 1;
//#endif
    }

    /** Maps a platform button number onto {@link PointerEvent}'s kernel button constants. */
    public static int toKernel(int platformButton) {
        if (isLeft(platformButton)) {
            return PointerEvent.LEFT;
        }
        if (isRight(platformButton)) {
            return PointerEvent.RIGHT;
        }
        return platformButton == 2 ? PointerEvent.MIDDLE : platformButton;
    }
}
