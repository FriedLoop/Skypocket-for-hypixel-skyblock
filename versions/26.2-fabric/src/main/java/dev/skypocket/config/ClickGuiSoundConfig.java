package dev.skypocket.config;

/** All automatic ClickGUI cues and their previews share the interface volume. */
public final class ClickGuiSoundConfig implements ConfigSection {
    public static final String OPEN = SoundDefaults.MENU_OPEN;
    public static final String CLICK = SoundDefaults.BUTTON_CLICK;
    public static final String SLIDER = SoundDefaults.SLIDER_TICK;

    public boolean enabled;
    public float volume = .25f;
    public Cue open = new Cue(OPEN);
    public Cue click = new Cue(CLICK);
    public Cue slider = new Cue(SLIDER);

    public static final class Cue {
        public boolean enabled = true;
        public String sound;
        public float pitch = 1f;

        public Cue() {}
        private Cue(String sound) { this.sound = sound; }
    }

    @Override public void sanitize() {
        volume = Float.isFinite(volume) ? Math.clamp(volume, 0f, 1f) : .25f;
        open = repair(open, OPEN);
        click = repair(click, CLICK);
        slider = repair(slider, SLIDER);
    }

    private static Cue repair(Cue cue, String fallback) {
        if (cue == null) return new Cue(fallback);
        cue.pitch = Float.isFinite(cue.pitch) ? Math.clamp(cue.pitch, .5f, 2f) : 1f;
        if (!AlertSoundConfig.validSound(cue.sound)) cue.sound = fallback;
        return cue;
    }
}
