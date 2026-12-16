package dev.skypocket.ui.input;

/** Pointer event in design coordinates. Button -1 means movement without a pressed button. */
public record PointerEvent(float x, float y, int button, int modifiers) {
    /** Kernel button values; platform numbering is translated once in InputBridge. */
    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int MIDDLE = 2;

    public static PointerEvent move(float x, float y, int modifiers) {
        return new PointerEvent(x, y, -1, modifiers);
    }

    public boolean isLeft() {
        return button == LEFT;
    }

    public boolean isRight() {
        return button == RIGHT;
    }

    public boolean isMiddle() {
        return button == MIDDLE;
    }
}
