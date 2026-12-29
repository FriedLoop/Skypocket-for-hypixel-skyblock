package dev.skypocket.hud;

import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.config.feature.LegendarySeaCreatureWarningConfig;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.i18n.Localization;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.render.font.HudText;
import dev.skypocket.skyblock.fishing.SeaCreatureMessages;
import dev.skypocket.sound.SoundManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Centre-screen warning when a Legendary/Mythic sea creature spawn message arrives. */
public final class LegendarySeaCreatureWarningHudElement {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "legendary_sea_creature");
    private static volatile long visibleUntilMs;

    private LegendarySeaCreatureWarningHudElement() {
    }

    public static void register() {
        HudElementRegistry.addLast(ID, LegendarySeaCreatureWarningHudElement::render);
        ClientReceiveMessageEvents.GAME.register(LegendarySeaCreatureWarningHudElement::onMessage);
    }

    private static void onMessage(Component message, boolean overlay) {
        var cfg = ConfigManager.get().legendarySeaCreatureWarningBlock;
        if (!accepts(cfg, overlay, SkyBlockDetector::isActive)) return;
        warn(cfg, message.getString(), System.currentTimeMillis(), SoundManager::play);
    }

    static boolean accepts(LegendarySeaCreatureWarningConfig cfg, boolean overlay, BooleanSupplier active) {
        return !overlay && cfg.legendarySeaCreatureWarning && active.getAsBoolean();
    }

    static void warn(LegendarySeaCreatureWarningConfig cfg, String text, long now,
                     Consumer<AlertSoundConfig> player) {
        // Match the exact spawn message. Neither the rarity nor "sea creature" is required in the text.
        if (!SeaCreatureMessages.isLegendaryOrAbove(text)) return;
        visibleUntilMs = now + cfg.legendaryWarningDurationMs;
        if (cfg.warningSoundEnabled && cfg.warningAudio.volume > 0) player.accept(cfg.warningAudio);
    }

    static boolean visible(long now) { return now < visibleUntilMs; }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        ModConfig cfg = ConfigManager.get();
        if (!cfg.legendarySeaCreatureWarningBlock.legendarySeaCreatureWarning || !visible(System.currentTimeMillis())) {
            return;
        }
        String text = Localization.tr("传奇海怪出现!");
        float scale = 2.0f;
        int width = HudText.width(cfg, text, scale);
        int x = (graphics.guiWidth() - Math.round(width * scale)) / 2;
        int y = graphics.guiHeight() / 2 - 24;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        HudText.draw(graphics, cfg, text, 0, 0, cfg.legendarySeaCreatureWarningBlock.legendaryWarningColor, true, scale);
        pose.popMatrix();
    }
}
