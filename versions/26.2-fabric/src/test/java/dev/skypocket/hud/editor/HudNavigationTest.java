package dev.skypocket.hud.editor;

import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.ModuleAdapter;
import dev.skypocket.feature.modules.BlazeSlayerHelperFeature;
import dev.skypocket.feature.modules.WolfSlayerHelperFeature;
import dev.skypocket.feature.modules.StatsDisplayFeature;
import dev.skypocket.gui.HudEditorLauncher;
import dev.skypocket.hud.HudSpec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HudNavigationTest {
    private static HudSpec spec(String target, String module, boolean visible) {
        return HudSpec.builder().label(target).target(target).moduleId(module)
                .visibleWhen(c -> visible).lines(List::of)
                .x(c -> 0, (c, x) -> {}).y(c -> 0, (c, y) -> {})
                .scale(c -> 1, (c, s) -> {}).build();
    }

    @Test void statsTargetsRespectTheMasterSwitchStyleAndIndividualToggles() {
        var live = new ModConfig();
        var stats = live.statsDisplayBlock;
        var source = new StatsDisplayFeature();
        var feature = ModuleAdapter.adapt(source);
        var specs = source.hud();
        assertEquals(11, specs.size());
        stats.statsDefenseEnabled = stats.statsDefenseBarEnabled = true;
        stats.statsModernStyle = true;
        stats.statsEnabled = false;
        assertTrue(specs.stream().noneMatch(s -> s.visible(live)));
        stats.statsEnabled = true;
        stats.statsManaBarEnabled = false;
        var bars = HudPositionEditorScreen.targets(feature, specs, live).stream()
                .filter(HudEditorLauncher.Target::visible).map(HudEditorLauncher.Target::id).toList();
        assertTrue(bars.contains("BAR_DEFENSE"));
        assertFalse(bars.contains("BAR_MANA"));
        assertTrue(bars.stream().allMatch(id -> id.startsWith("BAR_")));
        stats.statsModernStyle = false;
        var text = specs.stream().filter(s -> s.visible(live)).map(HudSpec::targetName).toList();
        assertTrue(text.contains("STAT_DEFENSE"));
        assertTrue(text.stream().allMatch(id -> id.startsWith("STAT_")));
    }

    @Test void visibleSharedRadarCanBeOpenedFromEveryOwnerWithoutEnablingHiddenCombatHud() {
        var live = new ModConfig();
        var specs = List.of(spec("BLAZE_COMBAT", "blaze_slayer_helper", false),
                spec("ENDERMAN_SLAYER_RADAR", "enderman_slayer_helper", true),
                spec("CLOCK", "clock", true));
        var blaze = ModuleAdapter.adapt(new BlazeSlayerHelperFeature());
        var wolf = ModuleAdapter.adapt(new WolfSlayerHelperFeature());
        var targets = HudPositionEditorScreen.targets(blaze, specs, live);
        assertEquals(2, targets.size());
        assertEquals(List.of("ENDERMAN_SLAYER_RADAR"), targets.stream()
                .filter(HudEditorLauncher.Target::visible).map(HudEditorLauncher.Target::id).toList());
        assertEquals(List.of(targets.getLast()), HudPositionEditorScreen.targets(wolf, specs, live));
        assertFalse(live.blazeSlayerHelperBlock.enabled);
    }
}
