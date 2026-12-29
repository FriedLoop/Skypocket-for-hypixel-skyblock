package dev.skypocket.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.Reader;
import java.util.List;

/** Shape changes that must run before Gson discards unrecognised fields. */
final class ConfigJson {
    private ConfigJson() {
    }

    static ModConfig read(Gson gson, Reader reader) {
        JsonObject root = gson.fromJson(reader, JsonObject.class);
        if (root == null) throw new JsonParseException("Expected a configuration object");
        // Gson runs ModConfig's initializers for missing fields, but explicit null replaces
        // an entire block. Restore missing-field semantics before even the first migration.
        root.entrySet().removeIf(entry -> entry.getValue().isJsonNull());
        if (!root.has("configVersion") || root.get("configVersion").getAsInt() < 20) {
            moveRadarSettings(root);
        }
        // A malformed optional audio block must not reset unrelated modules.
        var sounds = root.remove("clickGuiSounds");
        var sea = optionalBlock(root, "legendarySeaCreatureWarningBlock");
        isolateAlerts(sea, "warningAudio");
        isolateAlerts(optionalBlock(root, "blazeSlayerHelperBlock"), "switchAudio", "pillarAudio", "pitAudio");
        if (sea != null && sea.has("warningSoundEnabled")) {
            var enabled = sea.get("warningSoundEnabled");
            if (!enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) sea.remove("warningSoundEnabled");
        }
        var config = gson.fromJson(root, ModConfig.class);
        if (sounds != null && sounds.isJsonObject()) {
            try {
                config.clickGuiSounds = gson.fromJson(sounds, ClickGuiSoundConfig.class);
            } catch (JsonParseException | NumberFormatException invalid) {
                config.clickGuiSounds = new ClickGuiSoundConfig();
            }
        }
        return config;
    }

    // Reject malformed audio fields before Gson can discard unrelated settings on a type error.
    private static void isolateAlerts(JsonObject block, String... keys) {
        if (block == null) return;
        for (String key : keys) {
            var value = block.get(key);
            if (value == null) continue;
            if (!value.isJsonObject()) {
                block.remove(key);
                continue;
            }
            var audio = value.getAsJsonObject();
            for (String field : List.of("volume", "pitch", "sound")) {
                var item = audio.get(field);
                if (item == null) continue;
                if (!item.isJsonPrimitive() || !(field.equals("sound")
                        ? item.getAsJsonPrimitive().isString() : item.getAsJsonPrimitive().isNumber())) {
                    audio.remove(field);
                }
            }
        }
    }

    private static JsonObject optionalBlock(JsonObject root, String key) {
        var value = root.get(key);
        if (value == null) return null;
        if (!value.isJsonObject()) throw new JsonParseException("Expected an object for " + key);
        return value.getAsJsonObject();
    }

    private static void moveRadarSettings(JsonObject root) {
        JsonObject helper = optionalBlock(root, "endermanSlayerHelperBlock");
        if (helper == null) {
            return;
        }
        JsonObject radar = optionalBlock(root, "slayerRadarBlock");
        if (radar == null) {
            radar = new JsonObject();
            root.add("slayerRadarBlock", radar);
        }
        // Enabled stays with the helper. Preserve explicit shared values in mixed files.
        for (String key : List.of("autoCenter", "x", "y", "scale", "radius", "arcWidth",
                "triangleGap", "triangleSize", "headGap", "headSize", "nearDistance",
                "midDistance", "farDistance", "nearColor", "midColor", "farColor")) {
            String oldKey = "endermanHelperRadar" + Character.toUpperCase(key.charAt(0)) + key.substring(1);
            if (helper.has(oldKey) && (!radar.has(key) || radar.get(key).isJsonNull())) {
                radar.add(key, helper.remove(oldKey));
            }
        }
    }
}
