package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.i18n.Localization;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.render.font.HudText;
import dev.skypocket.skyblock.mining.MiningAbility;
import dev.skypocket.skyblock.mining.MiningAbilityTracker;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * Draggable HUD element showing the pickaxe ability state:
 * {@code "<ability name>: <n>s"} while cooling, {@code "<ability name>: available"}
 * once ready (auto-hidden after the 30s grace period without a use). Registered like
 * the clock; the position/scale are edited in the unified HUD position editor.
 */
public final class MiningAbilityHudElement {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "mining_ability");

    private MiningAbilityHudElement() {
    }

    public static void register() {
        HudElementRegistry.addLast(ID, MiningAbilityHudElement::render);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig cfg = ConfigManager.get();
        HudPositionSync.sync(mc, cfg);
        if (!cfg.miningAbilityReminderBlock.miningAbilityReminderEnabled) {
            return;
        }
        if (cfg.miningAbilityReminderBlock.miningAbilityCooldownEnabled && SkyBlockDetector.isActive()) {
            String line = MiningAbilityTracker.hudLine();
            if (line != null) {
                Matrix3x2fStack pose = graphics.pose();
                pose.pushMatrix();
                pose.translate(cfg.miningAbilityReminderBlock.miningAbilityX, cfg.miningAbilityReminderBlock.miningAbilityY);
                pose.scale(cfg.miningAbilityReminderBlock.miningAbilityScale, cfg.miningAbilityReminderBlock.miningAbilityScale);
                HudText.draw(graphics, cfg, line, 0, 0, MiningAbilityTracker.hudColor(), true,
                        cfg.miningAbilityReminderBlock.miningAbilityScale);
                pose.popMatrix();
            }
        }
        if (cfg.miningAbilityReminderBlock.miningAbilityAlertEnabled) {
            renderReminder(graphics, cfg);
        }
    }

    /**
     * Draws the colored reminder ("<name> available!") at its own draggable
     * position, fading out over the last 500ms of the 3s window.
     */
    private static void renderReminder(GuiGraphicsExtractor graphics, ModConfig cfg) {
        long remaining = MiningAbilityTracker.reminderRemainingMs();
        MiningAbility ability = MiningAbilityTracker.reminderAbility();
        if (remaining <= 0 || ability == null) {
            return;
        }
        int fade = remaining < 500 ? (int) (255 * remaining / 500) : 255;
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cfg.miningAbilityReminderBlock.miningAbilitySubtitleX, cfg.miningAbilityReminderBlock.miningAbilitySubtitleY);
        pose.scale(cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale, cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale);
        drawReminder(graphics, cfg, ability, fade);
        pose.popMatrix();
    }

    public static void previewReminder(GuiGraphicsExtractor graphics, ModConfig cfg) {
        drawReminder(graphics, cfg, previewAbility(), 255);
    }

    private static void drawReminder(GuiGraphicsExtractor graphics, ModConfig cfg, MiningAbility ability, int fade) {
        var settings = cfg.miningAbilityReminderBlock;
        float scale = settings.miningAbilitySubtitleScale;
        String name = ability.matchName + " ";
        HudText.draw(graphics, cfg, name, 0, 0, faded(settings.miningAbilityNameColor, fade), true, scale);
        HudText.draw(graphics, cfg, Localization.tr("可用!"), HudText.width(cfg, name, scale), 0,
                faded(settings.miningAbilityAvailableColor, fade), true, scale);
    }

    static int faded(int color, int fade) {
        return ((color >>> 24) * fade / 255 << 24) | (color & 0xFFFFFF);
    }

    private static MiningAbility previewAbility() {
        MiningAbility ability = MiningAbilityTracker.reminderAbility();
        return ability != null ? ability : MiningAbility.MINING_SPEED_BOOST;
    }

    /** Current HUD text (or a sample) for the HUD position editor preview. */
    public static List<String> previewLines() {
        String line = MiningAbilityTracker.hudLine();
        if (line != null) {
            return List.of(line);
        }
        return List.of(MiningAbility.MINING_SPEED_BOOST.matchName + ": 60s");
    }

    /** Reminder text (or a sample) for the HUD position editor preview. */
    public static List<String> subtitlePreviewLines() {
        return List.of(previewAbility().matchName + " " + Localization.tr("可用!"));
    }
}
