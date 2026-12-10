package dev.skypocket.gui;

/**
 * The built-in features, registered once at client init.
 *
 * <p>Each line is one feature; everything else about it - its settings, its config block, its HUD
 * elements - is declared by the feature itself through {@code FeatureModule}. This file used to hold
 * those declarations inline, which is why it still has a hand-written list: the SPI replaced the
 * bodies, not the list. Adding a feature still means adding one line here.
 *
 * <p>Settings themselves are rendered from {@code FeatureModule#settings()}; this file no longer
 * knows what a setting is.
 */
final class ModuleDefinitions {

    private ModuleDefinitions() {
    }

    static void registerAll() {
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.CrosshairFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.BlockOutlineFeature());
        // Phase 1 of the feature SPI: these three migrated off the hand-written registrations.
        // They still register into the same ModuleRegistry the panel reads, so nothing visible
        // changes - see dev.skypocket.feature.ModuleAdapter.
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ThirdPersonFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.NoHurtCameraFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.MentionAlertFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ChatCompactFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.DamageSplashFeature());
        // Phase 4 batch 1: the ESP family, all toggle + zero-or-one setting.
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.PlayerGlowFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ItemGlowFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.DragonGlowFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HidePlayersFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HideSpawnPointPlayersFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HidePlayersNearNpcsFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HideOtherPlayersPresentsFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HitboxFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HideLandedArrowsFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HideStuckArrowsFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HideGrassFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.FishingHotspotOverlayFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.LegendarySeaCreatureWarningFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.DrillFuelFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.SlayerNametagFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.WolfSlayerHelperFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.MiningAbilityReminderFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.MiningBreakPredictFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.CommissionsFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.PostProcessFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ItemModelFeature());
        // Phase 2: these two also own a HUD element, so their HudSpec replaces the editor's
        // hand-written entry for that target.
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ClockFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.DayCountFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.FpsTpsPingFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.HeldItemNameFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.StatsDisplayFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.SkillDisplayFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ThunderBottleFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ItemPickupLogFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.AutoSprintFeature());
        dev.skypocket.feature.ModuleAdapter.register(new dev.skypocket.feature.modules.ScrollableTooltipsFeature());
    }

}
