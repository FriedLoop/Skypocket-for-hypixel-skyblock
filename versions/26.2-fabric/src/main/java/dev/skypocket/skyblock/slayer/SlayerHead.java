package dev.skypocket.skyblock.slayer;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

final class SlayerHead {
    private SlayerHead() {}

    static boolean hasSkin(ItemStack stack, String skin) {
        if (!stack.is(Items.PLAYER_HEAD)) return false;
        var profile = stack.get(DataComponents.PROFILE);
        return profile != null && profile.partialProfile().properties().get("textures").stream()
                .anyMatch(p -> matchesTexture(p.value(), skin));
    }

    static boolean matchesTexture(String encoded, String skin) {
        try {
            String json = new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
            String suffix = "/texture/" + skin;
            if (json.startsWith("https://") || json.startsWith("http://")) return json.endsWith(suffix);
            var value = JsonParser.parseString(json);
            for (String key : java.util.List.of("textures", "SKIN", "url")) {
                if (!value.isJsonObject() || !value.getAsJsonObject().has(key)) return false;
                value = value.getAsJsonObject().get(key);
            }
            return value.isJsonPrimitive() && value.getAsString().endsWith(suffix);
        } catch (IllegalArgumentException | JsonParseException invalid) {
            return false;
        }
    }
}
