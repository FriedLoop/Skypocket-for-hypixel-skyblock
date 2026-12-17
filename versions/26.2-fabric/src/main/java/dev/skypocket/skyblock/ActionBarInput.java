package dev.skypocket.skyblock;

import dev.skypocket.chat.ChatText;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.feature.SkillDisplayConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.mining.DrillFuelTracker;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

/** Reads the server's action bar once, before Fabric passes it to display modifiers. */
public final class ActionBarInput {
    private ActionBarInput() {}

    public static void init() {
        // MODIFY_GAME can remove the very fields these trackers read.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
                read(message, overlay, SkyBlockDetector::isActive, DrillFuelTracker::holdingDrill,
                        ConfigManager.get().skillDisplayBlock));
    }

    /** An observer always lets the original message proceed to MODIFY_GAME. */
    static boolean read(Component original, boolean overlay, BooleanSupplier inScope,
                        BooleanSupplier holdingDrill, SkillDisplayConfig skillConfig) {
        if (!overlay) {
            return true;
        }
        if (!inScope.getAsBoolean()) {
            DrillFuelTracker.reset();
            PlayerStatsTracker.reset();
            SkillDisplayTracker.reset();
            return true;
        }

        String formatted = ChatText.formatted(original);
        if (holdingDrill.getAsBoolean()) {
            DrillFuelTracker.acceptFormatted(formatted);
        } else {
            DrillFuelTracker.reset();
        }
        PlayerStatsTracker.accept(formatted);
        if (skillConfig.skillDisplayEnabled) {
            SkillDisplayTracker.accept(original.getString(), skillConfig.skillDisplayDurationMs);
        } else {
            SkillDisplayTracker.reset();
        }
        return true;
    }
}
