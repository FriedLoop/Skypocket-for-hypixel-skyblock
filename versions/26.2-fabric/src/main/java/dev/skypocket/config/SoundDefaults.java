package dev.skypocket.config;

/** Stable event IDs shared by configuration defaults and the built-in sound picker. */
public final class SoundDefaults {
    private SoundDefaults() {}

    public static final String MENU_OPEN = "skypocket:builtin.menu_open";
    public static final String BUTTON_CLICK = "skypocket:builtin.button_click";
    public static final String SLIDER_TICK = "skypocket:builtin.slider_tick";
    public static final String CHAT_MENTION = "skypocket:builtin.chat_mention";
    public static final String MINING_READY = "skypocket:builtin.mining_ready";
    public static final String BLOCK_BREAK = "skypocket:builtin.block_break";
    public static final String SEA_CREATURE = "skypocket:builtin.sea_creature";
    public static final String DAGGER_SWITCH = "skypocket:builtin.dagger_switch";
    public static final String PILLAR_ALERT = "skypocket:builtin.pillar_alert";
    public static final String FIRE_PIT = "skypocket:builtin.fire_pit";

    // Legacy "ding", the native sound probe and the HUD editor's independent warning.
    public static final String EXPERIENCE_ORB = "minecraft:entity.experience_orb.pickup";
}
