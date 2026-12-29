package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.feature.SoundSettings;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.BlazeCombatHud;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.render.world.BlazeSlayerRenderer;
import dev.skypocket.skyblock.BlazeDaggers;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper;
import dev.skypocket.skyblock.slayer.QuaziiLaser;

import java.util.ArrayList;
import java.util.List;

public final class BlazeSlayerHelperFeature implements FeatureModule {
    @Override public String id() { return "blaze_slayer_helper"; }
    @Override public String name() { return "烈焰人猎手帮手"; }
    @Override public Category category() { return Category.COMBAT; }
    @Override public boolean skyBlockOnly() { return true; }
    @Override public boolean isEnabled() { return ConfigManager.get().blazeSlayerHelperBlock.enabled; }
    @Override public void setEnabled(boolean value) { ConfigManager.get().blazeSlayerHelperBlock.enabled = value; }
    @Override public List<HudSpec> hud() { return List.of(BlazeCombatHud.spec()); }

    @Override public List<Setting> buildSettings(ModConfig cfg) {
        var b = cfg.blazeSlayerHelperBlock;
        List<Setting> radar = new ArrayList<>();
        radar.add(new BooleanSetting("追踪本体及可攻击分身", () -> b.bossRadar, v -> b.bossRadar = v));
        radar.add(new BooleanSetting("追踪免疫分身", () -> b.immuneRadar, v -> b.immuneRadar = v));
        radar.add(new BooleanSetting("追踪火柱", () -> b.pillarRadar, v -> b.pillarRadar = v));
        radar.addAll(SlayerRadarSettings.appearance(cfg.slayerRadarBlock));
        List<Setting> switchRows = new ArrayList<>(List.of(
                new BooleanSetting("切换武器提示", () -> b.switchWeapon, v -> b.switchWeapon = v),
                new BooleanSetting("切换模式提示", () -> b.switchMode, v -> b.switchMode = v),
                new BooleanSetting("匕首图标", () -> b.icon, v -> b.icon = v),
                new BooleanSetting("显示绑定按键", () -> b.keys, v -> b.keys = v),
                new BooleanSetting("剩余攻击次数", () -> b.hits, v -> b.hits = v),
                new BooleanSetting("八格次数条", () -> b.hitBar, v -> b.hitBar = v),
                new BooleanSetting("正确时隐藏操作提示", () -> b.hideCorrect, v -> b.hideCorrect = v),
                new BooleanSetting("切换提示音", () -> b.switchSound, v -> b.switchSound = v)
                        .hint("所需模式变化且需要切换武器或模式时播放。")));
        SoundSettings.add(switchRows, b.switchAudio, "切换音效", "切换音量", "切换音高");

        List<Setting> pillarRows = new ArrayList<>(List.of(
                new BooleanSetting("火柱范围高亮", () -> b.pillarBox, v -> b.pillarBox = v),
                new BooleanSetting("火柱倒计时", () -> b.pillarTimer, v -> b.pillarTimer = v),
                new BooleanSetting("火柱剩余次数", () -> b.pillarHits, v -> b.pillarHits = v),
                new BooleanSetting("最后三秒提醒", () -> b.urgent, v -> b.urgent = v),
                new BooleanSetting("火柱提示音", () -> b.pillarSound, v -> b.pillarSound = v)
                        .hint("火柱进入最后三秒时播放一次，需要开启「最后三秒提醒」。")));
        SoundSettings.add(pillarRows, b.pillarAudio, "火柱音效", "火柱音量", "火柱音高");
        pillarRows.add(new ColorSetting("火柱颜色", () -> b.pillarColor, v -> b.pillarColor = v));

        List<Setting> pitRows = new ArrayList<>(List.of(
                new BooleanSetting("预测后续火坑", () -> b.predict, v -> b.predict = v),
                new BooleanSetting("点燃倒计时", () -> b.pitTimer, v -> b.pitTimer = v),
                new BooleanSetting("脚下危险提醒", () -> b.underfoot, v -> b.underfoot = v),
                new BooleanSetting("火坑提示音", () -> b.pitSound, v -> b.pitSound = v)
                        .hint("进入危险区域时播放一次，独立于脚下危险文字提醒。")));
        SoundSettings.add(pitRows, b.pitAudio, "火坑音效", "火坑音量", "火坑音高");
        pitRows.add(new ColorSetting("火坑预警颜色", () -> b.warningColor, v -> b.warningColor = v));
        pitRows.add(new ColorSetting("火坑危险颜色", () -> b.dangerColor, v -> b.dangerColor = v));

        return List.of(
                new BooleanSetting("战斗提示自动居中", () -> b.center, v -> b.center = v).hudTargets("BLAZE_COMBAT").preserveOnReset()
                        .hint("关闭后可在 HUD 编辑器中移动战斗提示"),
                new GroupSetting("匕首提示", () -> b.dagger, v -> b.dagger = v, switchRows).hudTargets("BLAZE_COMBAT"),
                new GroupSetting("攻击目标", List.of(
                        new BooleanSetting("头顶指示标记", () -> b.marker, v -> b.marker = v),
                        new BooleanSetting("标记显示武器模式", () -> b.markerMode, v -> b.markerMode = v),
                        new BooleanSetting("标记穿墙显示", () -> b.throughWalls, v -> b.throughWalls = v),
                        new ColorSetting("目标标记颜色", () -> b.markerColor, v -> b.markerColor = v),
                        new BooleanSetting("误击免疫分身提醒", () -> b.immuneWarning, v -> b.immuneWarning = v))).moduleOnly(),
                new GroupSetting("Quazii 零延迟激光预测", () -> b.quaziiLaser, v -> b.quaziiLaser = v, List.of(
                        new BooleanSetting("隐藏 Quazii 原版激光", () -> b.hideQuaziiBeam, v -> b.hideQuaziiBeam = v)
                                .hint("仅在预测面可见时隐藏已匹配的光束与粒子"),
                        new ColorSetting("预测面颜色", () -> b.quaziiLaserColor, v -> b.quaziiLaserColor = v)))
                        .subtitle("按当前延迟预测自己 Quazii 的单向激光，免疫期间继续显示").moduleOnly(),
                new GroupSetting("Boss 雷达", () -> b.radar, v -> b.radar = v, radar)
                        .subtitle("此处的雷达外观由所有猎手模块共享").hudTargets(SlayerRadarSettings.TARGET),
                new GroupSetting("火柱", () -> b.pillar, v -> b.pillar = v, pillarRows).moduleOnly(),
                new GroupSetting("火坑", () -> b.pits, v -> b.pits = v, pitRows).moduleOnly());
    }

    @Override public void register(FeatureRuntime runtime) {
        runtime.onInit(BlazeSlayerHelper::init);
        runtime.onInit(BlazeDaggers::init);
        runtime.onInit(BlazeCombatHud::register);
        runtime.onInit(BlazeSlayerRenderer::init);
        runtime.onTick(() -> {
            BlazeSlayerHelper.scan();
            var target = BlazeSlayerHelper.target();
            var cfg = ConfigManager.get().blazeSlayerHelperBlock;
            QuaziiLaser.tick(cfg.enabled && cfg.quaziiLaser ? BlazeSlayerHelper.quazii() : null);
            BlazeDaggers.update(cfg.dagger && target != null && target.shield() != null
                    ? target.shield().mode() : null, cfg);
        });
    }
}
