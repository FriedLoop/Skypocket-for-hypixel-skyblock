package dev.skypocket.gui.setting;



/**
 * A section heading: a small title with an optional second line, drawn as one of the settings rows
 * so a long page can be read in blocks without folding anything.
 *
 * <p>It is deliberately not a {@code GroupSetting}: a group carries a switch and a collapse state,
 * while a heading is only a label. Use it when the rows below it are not a sub-feature of their own
 * - the sections of a page's settings that share a mode, say.
 */
public final class Header extends Setting {
    private static final int SECTION_GAP = 16;
    private static final int SECTION_TITLE_HEIGHT = 28;
    private final String subtitle;

    /** A heading is pure text, so the page draws it (and never builds a widget for it). */

    public String subtitle() { return subtitle; }

    public Header(String label) {
        this(label, null);
    }

    public Header(String label, String subtitle) {
        super(label);
        this.subtitle = subtitle;
    }

    /**
     * A gap above, then one title line: the gap is what separates sections now that rows have no
     * margin of their own.
     */
    @Override public int height() {
        return SECTION_GAP + SECTION_TITLE_HEIGHT;
    }

    /** A heading is not a setting: it never matches a search by itself. */
    @Override public boolean matches(String q) {
        return false;
    }
}
