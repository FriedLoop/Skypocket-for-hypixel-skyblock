package dev.skypocket.config.feature;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.ConfigSection;
import dev.skypocket.config.SoundDefaults;
import dev.skypocket.util.ColorUtil;

/**
 * Persisted state for the <code>mention_alert</code> feature.
 *
 * <p>Fields keep the names they had on ModConfig so the rewrite of every read site is an
 * insertion rather than a rename.
 */
public final class MentionAlertConfig implements ConfigSection {
    public String mentionAlertCustomText = "";
    public boolean mentionAlertEnabled = false;
    public int mentionAlertNameLength = 16;
    public float mentionAlertPitch = 1.0f;
    public String mentionAlertSound = SoundDefaults.CHAT_MENTION;
    public float mentionAlertVolume = 1.0f;
    /**

     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        mentionAlertNameLength = ColorUtil.clamp(mentionAlertNameLength, 1, 16);

        mentionAlertVolume = ColorUtil.clamp(mentionAlertVolume, 0f, 2f);

        mentionAlertPitch = ColorUtil.clamp(mentionAlertPitch, 0.5f, 2f);

        if ("ding".equals(mentionAlertSound)) {
            mentionAlertSound = SoundDefaults.EXPERIENCE_ORB;
        } else if (!AlertSoundConfig.validSound(mentionAlertSound)) {
            mentionAlertSound = SoundDefaults.CHAT_MENTION;
        }
    }
}
