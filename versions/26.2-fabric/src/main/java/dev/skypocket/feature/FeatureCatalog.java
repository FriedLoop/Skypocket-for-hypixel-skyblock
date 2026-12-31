package dev.skypocket.feature;

import java.util.ArrayList;
import java.util.List;

/**
 * The built-in features, registered once at client init.
 *
 * <p>This is the single registration entry. Each feature declares its own settings, config block
 * and HUD specs; this file only lists the feature classes.
 */
public final class FeatureCatalog {
    private static final List<FeatureModule> MODULES = new ArrayList<>();
    private static boolean registered;

    private FeatureCatalog() {
    }

    public static List<FeatureModule> modules() {
        return List.copyOf(MODULES);
    }

    public static void registerAll() {
        if (registered) {
            return;
        }
        registered = true;
        add(new dev.skypocket.feature.modules.CrosshairFeature());
        add(new dev.skypocket.feature.modules.BlockOutlineFeature());
        add(new dev.skypocket.feature.modules.ThirdPersonFeature());
        add(new dev.skypocket.feature.modules.NoHurtCameraFeature());
        add(new dev.skypocket.feature.modules.MentionAlertFeature());
        add(new dev.skypocket.feature.modules.ChatCompactFeature());
        add(new dev.skypocket.feature.modules.DamageSplashFeature());
        add(new dev.skypocket.feature.modules.PlayerGlowFeature());
        add(new dev.skypocket.feature.modules.ItemGlowFeature());
        add(new dev.skypocket.feature.modules.DragonGlowFeature());
        add(new dev.skypocket.feature.modules.HidePlayersFeature());
        add(new dev.skypocket.feature.modules.HideSpawnPointPlayersFeature());
        add(new dev.skypocket.feature.modules.HidePlayersNearNpcsFeature());
        add(new dev.skypocket.feature.modules.HideOtherPlayersPresentsFeature());
        add(new dev.skypocket.feature.modules.HitboxFeature());
        add(new dev.skypocket.feature.modules.HideLandedArrowsFeature());
        add(new dev.skypocket.feature.modules.HideStuckArrowsFeature());
        add(new dev.skypocket.feature.modules.HideGrassFeature());
        add(new dev.skypocket.feature.modules.FishingHotspotOverlayFeature());
        add(new dev.skypocket.feature.modules.LegendarySeaCreatureWarningFeature());
        add(new dev.skypocket.feature.modules.DrillFuelFeature());
        add(new dev.skypocket.feature.modules.SlayerNametagFeature());
        add(new dev.skypocket.feature.modules.SpiderSlayerHelperFeature());
        add(new dev.skypocket.feature.modules.WolfSlayerHelperFeature());
        add(new dev.skypocket.feature.modules.EndermanSlayerHelperFeature());
        add(new dev.skypocket.feature.modules.BlazeSlayerHelperFeature());
        add(new dev.skypocket.feature.modules.MiningAbilityReminderFeature());
        add(new dev.skypocket.feature.modules.MiningBreakPredictFeature());
        add(new dev.skypocket.feature.modules.CommissionsFeature());
        add(new dev.skypocket.feature.modules.PostProcessFeature());
        add(new dev.skypocket.feature.modules.TimeChangerFeature());
        add(new dev.skypocket.feature.modules.WeatherChangerFeature());
        add(new dev.skypocket.feature.modules.ItemModelFeature());
        add(new dev.skypocket.feature.modules.ClockFeature());
        add(new dev.skypocket.feature.modules.DayCountFeature());
        add(new dev.skypocket.feature.modules.FpsTpsPingFeature());
        add(new dev.skypocket.feature.modules.HeldItemNameFeature());
        add(new dev.skypocket.feature.modules.StatsDisplayFeature());
        add(new dev.skypocket.feature.modules.SkillDisplayFeature());
        add(new dev.skypocket.feature.modules.ThunderBottleFeature());
        add(new dev.skypocket.feature.modules.ItemPickupLogFeature());
        add(new dev.skypocket.feature.modules.ToggleSprintFeature());
        add(new dev.skypocket.feature.modules.ScrollableTooltipsFeature());
    }

    private static void add(FeatureModule feature) {
        MODULES.add(feature);
        ModuleAdapter.register(feature);
    }
}
