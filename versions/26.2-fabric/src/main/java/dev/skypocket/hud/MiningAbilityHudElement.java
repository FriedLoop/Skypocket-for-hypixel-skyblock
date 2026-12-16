package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.font.HudText;
import dev.skypocket.skyblock.MiningAbility;
import dev.skypocket.skyblock.MiningAbilityTracker;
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
        // Poll first (throttled inside) so reminders fire even while the HUD is hidden.
        MiningAbilityTracker.update(mc);
        ModConfig cfg = ConfigManager.get();
        HudPositionSync.sync(mc, cfg);
        if (!cfg.miningAbilityReminderBlock.miningAbilityReminderEnabled) {
            return;
        }
        if (cfg.miningAbilityReminderBlock.miningAbilityCooldownEnabled) {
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
        int nameAlpha = (cfg.miningAbilityReminderBlock.miningAbilityNameColor >>> 24) * fade / 255;
        int availAlpha = (cfg.miningAbilityReminderBlock.miningAbilityAvailableColor >>> 24) * fade / 255;
        String name = ability.matchName + " ";
        String avail = Localization.tr("可用!");
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cfg.miningAbilityReminderBlock.miningAbilitySubtitleX, cfg.miningAbilityReminderBlock.miningAbilitySubtitleY);
        pose.scale(cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale, cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale);
        HudText.draw(graphics, cfg, name, 0, 0,
                (nameAlpha << 24) | (cfg.miningAbilityReminderBlock.miningAbilityNameColor & 0xFFFFFF), true,
                cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale);
        HudText.draw(graphics, cfg, avail,
                HudText.width(cfg, name, cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale), 0,
                (availAlpha << 24) | (cfg.miningAbilityReminderBlock.miningAbilityAvailableColor & 0xFFFFFF), true,
                cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale);
        pose.popMatrix();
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
        MiningAbility ability = MiningAbilityTracker.reminderAbility();
        String name = (ability != null ? ability : MiningAbility.MINING_SPEED_BOOST).matchName;
        return List.of(name + " " + Localization.tr("可用!"));
    }
}
