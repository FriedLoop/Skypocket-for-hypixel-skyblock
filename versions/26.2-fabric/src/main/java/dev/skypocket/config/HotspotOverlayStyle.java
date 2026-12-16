package dev.skypocket.config;

import java.util.List;

/** How a fishing hotspot is drawn. */
public enum HotspotOverlayStyle {
    CYLINDER("cylinder", "无底圆柱（侧面）"),
    FILLED_CIRCLE("filled_circle", "实心圆"),
    HOLLOW_CIRCLE("hollow_circle", "空心圆");

    /**
     * What gets written to the config file.
     *
     * <p>Separate from {@link #label}, which is what the player reads. Storing the label made the
     * persisted value depend on the wording: renaming a style silently invalidated every config that
     * had it, and a file written under one language read back as the fallback under another.
     */
    private final String id;

    /** What the settings screen shows. Never persisted. */
    private final String label;

    HotspotOverlayStyle(String id, String label) {
        this.id = id;
        this.label = label;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public boolean isCylinder() {
        return this == CYLINDER;
    }

    /** The ids, in the order the settings screen offers them. */
    public static List<String> ids() {
        return List.of(CYLINDER.id, FILLED_CIRCLE.id, HOLLOW_CIRCLE.id);
    }

    /** The labels, matching {@link #ids()} position for position. */
    public static List<String> labels() {
        return List.of(CYLINDER.label, FILLED_CIRCLE.label, HOLLOW_CIRCLE.label);
    }

    /**
     * Resolves a stored value, accepting both the id and the old Chinese label.
     *
     * <p>The label form is what older configs hold, since that is what used to be written. Reading both
     * means such a file keeps working and is rewritten as an id the first time it is saved.
     */
    public static HotspotOverlayStyle byId(String value) {
        if (value == null) {
            return CYLINDER;
        }
        for (HotspotOverlayStyle style : values()) {
            if (style.id.equals(value) || style.label.equals(value)) {
                return style;
            }
        }
        return CYLINDER;
    }

    /** The label for an id, or the id itself when it names no style. */
    public static String labelOf(String id) {
        return byId(id).label;
    }
}
