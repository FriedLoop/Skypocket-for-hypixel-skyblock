package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.render.font.HudText;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.List;

public final class YangGlyphAlertHudElement {
    public static final int COLOR = 0xFFFF5555;
    private static final String TEXT = "Yang Glyph!";

    private YangGlyphAlertHudElement() {
    }

    public static List<String> previewLines() {
        return List.of(TEXT);
    }

    public static void register() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("skypocket", "yang_glyph_alert"),
                (graphics, delta) -> {
                    var config = ConfigManager.get();
                    var helper = config.endermanSlayerHelperBlock;
                    if (!helper.endermanHelperEnabled || !helper.yangGlyphAlert || !SkyBlockDetector.isActive()) return;
                    long remaining = EndermanSlayerHelper.glyphAlertRemainingMs();
                    if (remaining <= 0) return;
                    HudPositionSync.sync(Minecraft.getInstance(), config);
                    int alpha = (int) Math.min(255, 255 * remaining / 500);
                    float scale = helper.yangGlyphAlertScale;
                    var pose = graphics.pose();
                    pose.pushMatrix();
                    pose.translate(helper.yangGlyphAlertX, helper.yangGlyphAlertY);
                    pose.scale(scale, scale);
                    HudText.draw(graphics, config, TEXT, 0, 0, (alpha << 24) | (COLOR & 0xFFFFFF), true, scale);
                    pose.popMatrix();
                });
    }
}
