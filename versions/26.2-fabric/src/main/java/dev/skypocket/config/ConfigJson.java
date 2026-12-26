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
        if (root.has("updateCheckBlock")) {
            var block = root.get("updateCheckBlock");
            if (!block.isJsonObject()) root.remove("updateCheckBlock");
            else block.getAsJsonObject().entrySet().removeIf(e -> {
                if (!e.getValue().isJsonPrimitive()) return true;
                var value = e.getValue().getAsJsonPrimitive();
                return switch (e.getKey()) {
                    case "enabled", "chatNotification", "postUpdateNotification" -> !value.isBoolean()
                            && !"false".equalsIgnoreCase(value.getAsString()) && !"true".equalsIgnoreCase(value.getAsString());
                    default -> !value.isString();
                };
            });
        }
        if (!root.has("configVersion") || root.get("configVersion").getAsInt() < 20) {
            moveRadarSettings(root);
        }
        return gson.fromJson(root, ModConfig.class);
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
