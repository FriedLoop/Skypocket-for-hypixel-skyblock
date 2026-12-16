package dev.skypocket.render.font;

/**
 * The bundled Inter weight faces the glyph atlas can rasterise.
 *
 * <p>The face choice is part of the caller's typography (headings and tags ask for heavier
 * weights); it is not a user-facing experiment knob.
 */
public enum FontWeight {
    REGULAR("assets/skypocket/font/inter-regular.otf"),
    MEDIUM("assets/skypocket/font/inter-medium.ttf"),
    SEMIBOLD("assets/skypocket/font/inter-semibold.ttf");

    public final String asset;

    FontWeight(String asset) {
        this.asset = asset;
    }
}
