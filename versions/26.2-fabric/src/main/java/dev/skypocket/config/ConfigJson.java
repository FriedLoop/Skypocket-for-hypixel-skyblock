package dev.skypocket.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.Reader;
import java.util.List;

/** Shape changes that must run before Gson discards unrecognised fields. */
final class ConfigJson {
    private ConfigJson() {
    }

    static ModConfig read(Gson gson, Reader reader) {
        JsonObject root = gson.fromJson(reader, JsonObject.class);
        if (root == null) {
            return null;
        }
        if (!root.has("configVersion") || root.get("configVersion").getAsInt() < 20) {
            moveRadarSettings(root);
        }
        return gson.fromJson(root, ModConfig.class);
    }

    private static void moveRadarSettings(JsonObject root) {
        JsonObject helper = root.getAsJsonObject("endermanSlayerHelperBlock");
        if (helper == null) {
            return;
        }
        JsonObject radar = root.getAsJsonObject("slayerRadarBlock");
        if (radar == null) {
            radar = new JsonObject();
            root.add("slayerRadarBlock", radar);
        }
        // Enabled stays with the helper. Preserve explicit shared values in mixed files.
        for (String key : List.of("autoCenter", "x", "y", "scale", "radius", "arcWidth",
                "triangleGap", "triangleSize", "headGap", "headSize", "nearDistance",
                "midDistance", "farDistance", "nearColor", "midColor", "farColor")) {
            String oldKey = "endermanHelperRadar" + Character.toUpperCase(key.charAt(0)) + key.substring(1);
            if (helper.has(oldKey) && !radar.has(key)) {
                radar.add(key, helper.remove(oldKey));
            }
        }
    }
}
