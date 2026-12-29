package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.ModuleAdapter;
import dev.skypocket.feature.modules.BlazeSlayerHelperFeature;
import dev.skypocket.feature.modules.ClockFeature;
import dev.skypocket.feature.modules.CrosshairFeature;
import dev.skypocket.feature.modules.FpsTpsPingFeature;
import dev.skypocket.feature.modules.HeldItemNameFeature;
import dev.skypocket.feature.modules.MentionAlertFeature;
import dev.skypocket.feature.modules.PostProcessFeature;
import dev.skypocket.feature.modules.StatsDisplayFeature;
import dev.skypocket.gui.setting.ActionSetting;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.V2CustomSetting;
import org.junit.jupiter.api.Test;
import org.junit.platform.commons.support.ReflectionSupport;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PageResetTest {
    private final ModConfig live = new ModConfig();
    private final ModConfig factory = new ModConfig();

    private List<Setting> rows(FeatureModule module) {
        return SettingDefaults.build(live, module::buildSettings);
    }

    private static List<SearchResult> search(List<Setting> rows, String query) {
        Feature feature = new Module("test", "test", Category.HUD, () -> true, ignored -> {}, rows);
        return SearchResult.find(List.of(feature), query);
    }

    @Test
    void allBuiltinPagesBindWithoutRegisteringGlobalModules() throws ReflectiveOperationException {
        var classes = ReflectionSupport.findAllClassesInPackage(ClockFeature.class.getPackageName(),
                FeatureModule.class::isAssignableFrom, name -> name.endsWith("Feature"));
        assertTrue(classes.contains(ClockFeature.class));
        for (Class<?> type : classes) {
            var feature = (FeatureModule) type.getDeclaredConstructor().newInstance();
            var page = ModuleAdapter.adapt(feature).settings();
            boolean editable = page.stream().anyMatch(row -> !(row instanceof Header || row instanceof ActionSetting));
            assertEquals(editable, new SettingDefaults(page).available(), feature.id());
        }
    }

    @Test
    void mismatchedDeclarationDisablesEvenPreviouslyBoundChildren() {
        live.clockBlock.clockFormat24h = false;
        var page = SettingDefaults.build(live, cfg -> List.of(
                new GroupSetting("group", List.of(new BooleanSetting("time",
                        () -> cfg.clockBlock.clockFormat24h, v -> cfg.clockBlock.clockFormat24h = v))),
                new Header(cfg == live ? "different" : "factory", "")));
        var popup = new SettingDefaults(((GroupSetting) page.getFirst()).children());
        assertFalse(new SettingDefaults(page).available());
        assertFalse(popup.available());
        popup.restore();
        assertFalse(live.clockBlock.clockFormat24h);
    }

    @Test
    void colorGradingResetDoesNotReapplyPresetsOrMarkRestoredValuesCustom() {
        var post = live.postProcessBlock;
        post.postProcessEnabled = true;
        post.colorGradeExposure = 1.6f;
        post.colorGradePreset = "custom";
        var plan = new SettingDefaults(rows(new PostProcessFeature()));
        plan.restore();
        assertEquals(factory.postProcessBlock.colorGradeExposure, post.colorGradeExposure);
        assertEquals(factory.postProcessBlock.colorGradePreset, post.colorGradePreset);
        post.colorGradeLift = 0.02f;
        plan.restore();
        assertEquals(factory.postProcessBlock.colorGradeLift, post.colorGradeLift);
        assertEquals(factory.postProcessBlock.colorGradePreset, post.colorGradePreset);
        assertTrue(post.postProcessEnabled);
    }

    @Test
    void clockRestoresOnlyItsRowsAndKeepsLiveReferences() {
        var clock = live.clockBlock;
        clock.clockEnabled = true;
        clock.clockFormat24h = false;
        clock.clockScale = 3f;
        clock.clockX = -47;
        clock.clockY = 599;
        live.language = "en_us";
        live.fpsTpsPingBlock.fpsTpsPingScale = 2f;
        live.configVersion = 22;
        var plan = new SettingDefaults(rows(new ClockFeature()));
        long before = ConfigManager.revision();
        plan.restore();
        assertTrue(ConfigManager.revision() > before);
        assertSame(clock, live.clockBlock);
        assertEquals(factory.clockBlock.clockFormat24h, clock.clockFormat24h);
        assertEquals(factory.clockBlock.clockScale, clock.clockScale);
        assertTrue(clock.clockEnabled);
        assertEquals(-47, clock.clockX);
        assertEquals(599, clock.clockY);
        assertEquals("en_us", live.language);
        assertEquals(2f, live.fpsTpsPingBlock.fpsTpsPingScale);
        assertEquals(22, live.configVersion);
        clock.clockScale = 4f;
        plan.restore();
        assertEquals(1f, clock.clockScale);
    }

    @Test
    void evenEditableHudOffsetsArePreserved() {
        var hud = live.heldItemNameBlock;
        hud.heldItemNameOffsetX = 176;
        hud.heldItemNameOffsetY = -39;
        hud.heldItemNameScale = 2f;
        new SettingDefaults(rows(new HeldItemNameFeature())).restore();
        assertEquals(176, hud.heldItemNameOffsetX);
        assertEquals(-39, hud.heldItemNameOffsetY);
        assertEquals(factory.heldItemNameBlock.heldItemNameScale, hud.heldItemNameScale);
    }

    @Test
    void popupSubsetCannotResetSiblingRows() {
        var fps = live.fpsTpsPingBlock;
        fps.fpsTpsPingShowFps = false;
        fps.fpsTpsPingShowPing = false;
        fps.fpsTpsPingVertical = false;
        var all = rows(new FpsTpsPingFeature());
        new SettingDefaults(all.stream().filter(s -> "FPS".equals(s.label())).toList()).restore();
        assertTrue(fps.fpsTpsPingShowFps);
        assertFalse(fps.fpsTpsPingShowPing);
        assertFalse(fps.fpsTpsPingVertical);
        new SettingDefaults(all).restore();
        assertTrue(fps.fpsTpsPingVertical);
    }

    @Test
    void hiddenRowsResetButPositionActionsNeverRun() {
        var stats = live.statsDisplayBlock;
        stats.statsEnabled = true;
        stats.statsModernStyle = false;
        stats.statsHealthColor = 123;
        stats.statsHealthBarScale = 4f;
        stats.statsHealthBarX = 903;
        stats.statsHealthBarY = -78;
        new SettingDefaults(rows(new StatsDisplayFeature())).restore();
        assertEquals(factory.statsDisplayBlock.statsHealthColor, stats.statsHealthColor);
        assertEquals(factory.statsDisplayBlock.statsHealthBarScale, stats.statsHealthBarScale);
        assertEquals(903, stats.statsHealthBarX);
        assertEquals(-78, stats.statsHealthBarY);
        assertTrue(stats.statsEnabled);
    }

    @Test
    void sharedAppearanceAndGroupFlagsRestoreWithoutMovingEitherHud() {
        var blaze = live.blazeSlayerHelperBlock;
        var radar = live.slayerRadarBlock;
        blaze.enabled = true;
        blaze.center = false;
        blaze.x = 76;
        blaze.y = 403;
        blaze.dagger = false;
        blaze.switchWeapon = false;
        radar.autoCenter = false;
        radar.x = -500;
        radar.y = 22;
        radar.radius = 40;
        radar.nearColor = 123;
        var plan = new SettingDefaults(rows(new BlazeSlayerHelperFeature()));
        assertTrue(plan.shared());
        plan.restore();
        assertTrue(blaze.enabled);
        assertFalse(blaze.center);
        assertEquals(76, blaze.x);
        assertEquals(403, blaze.y);
        assertTrue(blaze.dagger);
        assertTrue(blaze.switchWeapon);
        assertFalse(radar.autoCenter);
        assertEquals(-500, radar.x);
        assertEquals(22, radar.y);
        assertEquals(factory.slayerRadarBlock.radius, radar.radius);
        assertEquals(factory.slayerRadarBlock.nearColor, radar.nearColor);
    }

    @Test
    void searchSkipsUnlabelledRowsAndResetUsesSoundIdAndUiUnits() {
        var mention = live.mentionAlertBlock;
        mention.mentionAlertCustomText = "sample";
        mention.mentionAlertVolume = 0.13f;
        mention.mentionAlertSound = "other";
        var list = rows(new MentionAlertFeature());
        assertEquals("自定义提醒文本", search(list, "自定义提醒文本").getFirst().setting().label());
        new SettingDefaults(list).restore();
        assertEquals(factory.mentionAlertBlock.mentionAlertCustomText, mention.mentionAlertCustomText);
        assertEquals(factory.mentionAlertBlock.mentionAlertVolume, mention.mentionAlertVolume);
        assertEquals(factory.mentionAlertBlock.mentionAlertSound, mention.mentionAlertSound);
    }

    @Test
    void crosshairGridOptsInAndSearchCanTraverseCustomWidget() {
        var crosshair = live.crosshairBlock;
        crosshair.crosshairEnabled = true;
        crosshair.crosshairGrid[0] = !factory.crosshairBlock.crosshairGrid[0];
        var list = rows(new CrosshairFeature());
        assertEquals("准星颜色", search(list, "准星颜色").getFirst().setting().label());
        assertTrue(search(list, "missing").isEmpty());
        var plan = new SettingDefaults(list);
        assertTrue(plan.modified());
        plan.restore();
        assertFalse(plan.modified());
        assertArrayEquals(factory.crosshairBlock.crosshairGrid, crosshair.crosshairGrid);
        assertTrue(crosshair.crosshairEnabled);
    }

    @Test
    void panelOnlyChangesItsOwnFields() {
        live.clickGuiAnimDuration = 330;
        live.clickGuiBackgroundAlpha = 170;
        live.clockBlock.clockScale = 4f;
        var list = SettingDefaults.build(live, cfg -> PanelSettings.rows(cfg, () -> fail("drawer opened"), dev.skypocket.feature.SoundSettings.panel()));
        new SettingDefaults(list).restore();
        assertEquals(factory.clickGuiAnimDuration, live.clickGuiAnimDuration);
        assertEquals(factory.clickGuiBackgroundAlpha, live.clickGuiBackgroundAlpha);
        assertEquals(4f, live.clockBlock.clockScale);
    }

    @Test
    void noResetForHeadersActionsOrUnboundWidgets() {
        var plan = new SettingDefaults(List.of(new Header("title", "body"),
                new ActionSetting("button", "run", () -> fail("action executed")),
                new V2CustomSetting(10, (row, palette) -> fail("widget built"))));
        assertFalse(plan.available());
        plan.restore();
    }

    @Test
    void confirmationExpiresAndDoesNotSurviveOtherEdits() {
        var action = new PageReset(new SettingDefaults(rows(new ClockFeature())));
        live.clockBlock.clockScale = 2f;
        action.click(0);
        assertEquals(PageReset.Status.CONFIRM, action.status(1));
        assertEquals(PageReset.Status.IDLE, action.status(5_000_000_000L));
        action.click(6_000_000_000L);
        ConfigManager.touch();
        action.click(6_000_000_001L);
        assertEquals(2f, live.clockBlock.clockScale);
        action.click(6_000_000_002L);
        assertEquals(1f, live.clockBlock.clockScale);
        assertEquals(PageReset.Status.DONE, action.status(6_000_000_003L));
        assertEquals(PageReset.Status.IDLE, action.status(8_000_000_002L));
    }

    @Test
    void setterFailureCannotReportSuccess() {
        var rows = SettingDefaults.build(live, cfg -> List.of(new GroupSetting("outer", List.of(
                new BooleanSetting("24h", () -> cfg.clockBlock.clockFormat24h,
                        v -> { throw new IllegalStateException("test failure"); })))));
        live.clockBlock.clockFormat24h = false;
        var action = new PageReset(new SettingDefaults(rows));
        action.click(0);
        action.click(1);
        assertEquals(PageReset.Status.FAILED, action.status(2));
    }
}
