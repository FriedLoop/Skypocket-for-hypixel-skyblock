package dev.skypocket.sound;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.ModConfig;
import dev.skypocket.util.FileName;
import net.minecraft.resources.Identifier;

import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;

/** Legacy config stores either an explicit event key or a single MP3 file name. */
record SoundRequest(String id, Identifier event, float volume, float pitch) {
    static final String INTERNAL = "skypocket:custom_stream";

    static boolean isFileName(String id) {
        return FileName.usable(id) && id.length() > 4 && id.toLowerCase(Locale.ROOT).endsWith(".mp3");
    }

    static Set<String> configuredFiles(ModConfig cfg) {
        var files = new LinkedHashSet<String>();
        var chat = cfg.mentionAlertBlock;
        var skill = cfg.miningAbilityReminderBlock;
        var mining = cfg.miningBreakPredictBlock;
        if (chat.mentionAlertVolume > 0 && isFileName(chat.mentionAlertSound)) files.add(chat.mentionAlertSound);
        if (skill.miningAbilityReminderVolume > 0 && isFileName(skill.miningAbilityReminderSound))
            files.add(skill.miningAbilityReminderSound);
        if (mining.miningBreakSoundVolume > 0 && isFileName(mining.miningBreakSound)) files.add(mining.miningBreakSound);
        // Like other modules, a disabled warning can still be previewed.
        addFile(files, cfg.legendarySeaCreatureWarningBlock.warningAudio);
        var blaze = cfg.blazeSlayerHelperBlock;
        addFile(files, blaze.switchAudio);
        addFile(files, blaze.pillarAudio);
        addFile(files, blaze.pitAudio);
        var ui = cfg.clickGuiSounds;
        if (ui.enabled && ui.volume > 0 && ui.open.enabled && isFileName(ui.open.sound)) files.add(ui.open.sound);
        if (ui.enabled && ui.volume > 0 && ui.click.enabled && isFileName(ui.click.sound)) files.add(ui.click.sound);
        if (ui.enabled && ui.volume > 0 && ui.slider.enabled && isFileName(ui.slider.sound)) files.add(ui.slider.sound);
        return files;
    }

    private static void addFile(Set<String> files, AlertSoundConfig audio) {
        if (audio.volume > 0 && isFileName(audio.sound)) files.add(audio.sound);
    }

    static SoundRequest parse(String id, float volume, float pitch) {
        if (id == null || !Float.isFinite(volume) || !Float.isFinite(pitch) || volume <= 0) return null;
        Identifier event = null;
        int colon = id.indexOf(':');
        if (colon >= 0) {
            if (colon == 0 || colon == id.length() - 1 || INTERNAL.equals(id)) return null;
            event = Identifier.tryParse(id);
            if (event == null) return null;
        } else if (!isFileName(id)) {
            return null;
        }
        return new SoundRequest(id, event, Math.min(volume, 2f), Math.clamp(pitch, 0.5f, 2f));
    }
}
