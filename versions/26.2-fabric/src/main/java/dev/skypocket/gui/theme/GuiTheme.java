package dev.skypocket.gui.theme;

/**
 * The Click GUI's semantic palette.
 *
 * <p>These are the only colours a theme exposes. Component states (hover, selected row,
 * disabled control, floating-card alpha, scrollbars, selection) are derived by
 * {@link ClickGuiStyle}; keeping them out of the record is what stops the token set from
 * growing back into one entry per widget.
 *
 * <p>{@code window}, {@code chrome} and {@code sidebar} are stored as RGB in spirit; their alpha is the
 * player's "background opacity" setting and is combined at draw time. The remaining tokens
 * carry their own alpha.
 */
public record GuiTheme(int window, int chrome, int sidebar, int surface, int popup, int control,
                       int field, int fieldInner,
                       int primary, int primaryHover, int onPrimary,
                       int textPrimary, int textSecondary, int textMuted,
                       int switchOn, int switchOff, int functionalTag) {

    /** Built-in dark palette. */
    public static final GuiTheme DARK = new GuiTheme(
            0xFF202020,   // panel body
            0xFF0B0B0B,   // top bar, footer, tab base
            0xFF141414,   // sidebar
            0xFF292929,   // cards / page surfaces
            0xFF333333,   // popup
            0xFF3A3A3A,   // buttons, normal controls, list rows
            0xFF1C1C1C,   // input fields
            0xFF141414,   // value box inside a field
            0xFF00C8FF,   // primary fill
            0xFF2FB1B1,   // primary fill hover
            0xFFFFFFFF,   // foreground on primary
            0xFFFFFFFF,   // primary text
            0xFFBBBBBB,   // secondary text / descriptions
            0xFF666666,   // muted text / disabled text
            0xFF00C8FF,   // switch track on
            0xFF232323,   // switch track off
            0xFFB69CFF);  // functional tags

    /** A light palette with the same semantic roles. */
    public static final GuiTheme LIGHT = new GuiTheme(
            0xFFEDEDED,
            0xFFD8D8D8,   // top bar, footer, tab base
            0xFFF5F5F5,   // sidebar
            0xFFFFFFFF,
            0xFFF5F5F5,   // popup
            0xFFE8E8E8,
            0xFFF7F7F7,
            0xFFF1F1F1,
            0xFF3A9E5F,
            0xFF4BC27A,
            0xFFFFFFFF,
            0xFF1A1A1A,
            0xFF4F4F4F,
            0xFF8A8A8A,
            0xFF2C7A49,
            0xFFCDCDCD,
            0xFF6D49AC);  // darker violet for contrast on light surfaces

    private static GuiTheme current = DARK;
    private static int generation;

    /** The palette in use. */
    public static GuiTheme current() {
        return current;
    }

    /** Bumped whenever the palette changes, so pages holding a palette snapshot rebuild. */
    public static int generation() {
        return generation;
    }

    /** Switches the palette; the next frame draws with it. */
    public static void use(GuiTheme theme) {
        current = theme == null ? DARK : theme;
        generation++;
    }
}
