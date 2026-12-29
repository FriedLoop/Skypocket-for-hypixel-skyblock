package dev.skypocket.ui.widget;

/** Complete immutable snapshot. Containers and the controls they host have separate surfaces. */
public record WidgetPalette(int surface, int popup, int background, int hover, int pressed, int outline, int focus,
                            int text, int muted, int accent, int field, int fieldInner, int sliderTrack,
                            int switchOn, int switchOff, int onAccent, int description,
                            int scrollbarTrack, int scrollbarThumb, int selection,
                            float cardRadius, float controlRadius, float pillRadius) {
    public WidgetPalette forPopup() {
        return popupPalette(background);
    }

    /** Let the parent paint the popup once, even for translucent themes. */
    public WidgetPalette menuRows() {
        return popupPalette(0);
    }

    private WidgetPalette popupPalette(int rowBackground) {
        return new WidgetPalette(popup, popup, rowBackground, hover, pressed, outline, focus, text, muted, accent,
                field, fieldInner, sliderTrack, switchOn, switchOff, onAccent, description,
                scrollbarTrack, scrollbarThumb, selection, cardRadius, controlRadius, pillRadius);
    }

    public static final WidgetPalette DARK = new WidgetPalette(
            0xFF2A2F39, 0xFF333333, 0xFF2A2F39, 0xFF3A4356, 0xFF536B9C, 0xFF434B5A, 0xFF9FB7FF,
            0xFFFFFFFF, 0xFFB8C0CF, 0xFF6F8FD8, 0xFF20242C, 0xFF20242C, 0xFF434B5A,
            0xFF3A9E5F, 0xFF434B5A, 0xFFFFFFFF, 0xFFB8C0CF,
            0x552A2F39, 0xFF6F7A8C, 0x803A9E5F, 4f, 4f, 2f);
}
