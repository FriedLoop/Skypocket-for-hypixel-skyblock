package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ModConfig;

import java.util.ArrayList;
import java.util.List;

/** One HUD consumes the current helper snapshots, with no separate master switch. */
public final class SlayerRadar {
    private SlayerRadar() {}

    public static boolean endermanEnabled(ModConfig config) {
        var helper = config.endermanSlayerHelperBlock;
        return helper.endermanHelperEnabled && helper.endermanHelperRadarEnabled;
    }

    public static boolean wolfEnabled(ModConfig config) {
        var helper = config.wolfSlayerHelperBlock;
        return helper.wolfHelperEnabled && helper.wolfHelperRadarEnabled;
    }

    public static boolean blazeEnabled(ModConfig config) {
        var helper = config.blazeSlayerHelperBlock;
        return helper.enabled && helper.radar;
    }

    public static boolean preferBlaze(ModConfig config) {
        return blazeEnabled(config) && ((!wolfEnabled(config) && !endermanEnabled(config))
                || !BlazeSlayerHelper.radarTargets().isEmpty());
    }

    public static boolean enabled(ModConfig config) {
        return endermanEnabled(config) || wolfEnabled(config) || blazeEnabled(config);
    }

    /** Prefer the active fight for editor navigation. Keep the historical default when idle. */
    public static boolean preferWolf(ModConfig config) {
        return wolfEnabled(config) && (!endermanEnabled(config)
                || (!WolfSlayerHelper.radarTargets().isEmpty() && EndermanSlayerHelper.radarTargets().isEmpty()));
    }

    public static List<SlayerRadarTarget> targets(ModConfig config) {
        var others = combine(config, EndermanSlayerHelper.radarTargets(), WolfSlayerHelper.radarTargets());
        if (!blazeEnabled(config) || BlazeSlayerHelper.radarTargets().isEmpty()) return others;
        if (others.isEmpty()) return BlazeSlayerHelper.radarTargets();
        var all = new ArrayList<>(others);
        all.addAll(BlazeSlayerHelper.radarTargets());
        return List.copyOf(all);
    }

    static List<SlayerRadarTarget> combine(ModConfig config, List<SlayerRadarTarget> enderman,
                                           List<SlayerRadarTarget> wolf) {
        if (!endermanEnabled(config)) return wolfEnabled(config) ? wolf : List.of();
        if (!wolfEnabled(config) || wolf.isEmpty()) return enderman;
        if (enderman.isEmpty()) return wolf;
        var combined = new ArrayList<>(enderman);
        combined.addAll(wolf);
        return List.copyOf(combined);
    }
}
