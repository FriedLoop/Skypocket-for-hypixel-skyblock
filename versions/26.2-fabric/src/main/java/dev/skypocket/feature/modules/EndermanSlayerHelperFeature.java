package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.EndermanSlayerHelperConfig;
import dev.skypocket.hud.YangGlyphAlertHudElement;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.skyblock.slayer.VoidgloomLaserPredictor;

import java.util.ArrayList;
import java.util.List;

/**
 * Helps with the Enderman (Voidgloom Seraph) slayer fight.
 *
 * <p>Currently this hides Voidgloom Seraph lasers belonging to other players, leaving the local
 * player's own boss untouched. See {@code EndermanSlayerHelper} for how the boss and its Guardian
 * laser are matched.
 */
public final class EndermanSlayerHelperFeature implements FeatureModule {

    @Override
    public String id() {
        return "enderman_slayer_helper";
    }

    @Override
    public String name() {
        return "末影猎手帮手";
    }

    @Override
    public Category category() {
        return Category.COMBAT;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().endermanSlayerHelperBlock.endermanHelperEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().endermanSlayerHelperBlock.endermanHelperEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        List<Setting> radar = new ArrayList<>();
        radar.add(new BooleanSetting("追踪 Yang Glyph",
                () -> cfg.endermanSlayerHelperBlock.radarTrackYangGlyph,
                v -> cfg.endermanSlayerHelperBlock.radarTrackYangGlyph = v));
        radar.add(new BooleanSetting("追踪 Nukekubi 头颅",
                () -> cfg.endermanSlayerHelperBlock.radarTrackNukekubi,
                v -> cfg.endermanSlayerHelperBlock.radarTrackNukekubi = v)
                .hint("仅追踪可唯一匹配到自己 Voidgloom 的头颅"));
        radar.addAll(SlayerRadarSettings.appearance(cfg.slayerRadarBlock));
        return List.of(
                new Header("Voidgloom 激光", "隐藏其他玩家的 Boss 激光").moduleOnly(),
                new BooleanSetting("隐藏其他玩家的激光",
                        () -> cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers,
                        v -> cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers = v).moduleOnly()
                        .hint("通过 Boss 名牌上的玩家名判断归属；自己的激光保持可见"),
                new GroupSetting("零延迟激光预测",
                        () -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser,
                        v -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser = v,
                        List.of(
                                new BooleanSetting("对其他玩家的 Voidgloom 生效",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingOthers,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingOthers = v)
                                        .hint("被隐藏的其他玩家激光不会绘制预测面"),
                                new BooleanSetting("隐藏原版激光粒子",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingHideParticles,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingHideParticles = v)
                                        .hint("隐藏已绘制预测面的 Guardian 原版光束与气泡粒子"),
                                new ColorSetting("预测面颜色",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingColor,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperZeroPingColor = v)))
                        .subtitle("按当前延迟预测 Voidgloom 激光的真实旋转位置").moduleOnly(),
                new BooleanSetting("Yang Glyph 投掷提示",
                        () -> cfg.endermanSlayerHelperBlock.yangGlyphAlert,
                        v -> cfg.endermanSlayerHelperBlock.yangGlyphAlert = v).hudTargets("YANG_GLYPH_ALERT")
                        .hint("自己的 Voidgloom 扔出信标时显示 HUD 提示，无需开启雷达"),
                new GroupSetting("Boss 雷达",
                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled,
                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled = v,
                        radar)
                        .subtitle("显示自己的 Voidgloom 方位，外观与位置由所有猎手雷达共享").hudTargets(SlayerRadarSettings.TARGET));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("Yang Glyph 投掷提示")
                .moduleId(id())
                .target("YANG_GLYPH_ALERT")
                .lines(YangGlyphAlertHudElement::previewLines)
                .previewColor(c -> YangGlyphAlertHudElement.COLOR)
                .x(c -> helper(c).yangGlyphAlertX, (c, v) -> helper(c).yangGlyphAlertX = v)
                .y(c -> helper(c).yangGlyphAlertY, (c, v) -> helper(c).yangGlyphAlertY = v)
                .scale(c -> helper(c).yangGlyphAlertScale,
                        (c, v) -> helper(c).yangGlyphAlertScale = (float) v)
                .defaults(120, 90)
                .visibleWhen(c -> helper(c).endermanHelperEnabled && helper(c).yangGlyphAlert)
                .build());
    }

    private static EndermanSlayerHelperConfig helper(Object config) {
        return ((ModConfig) config).endermanSlayerHelperBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(EndermanSlayerHelper::init);
        runtime.onInit(YangGlyphAlertHudElement::register);
        runtime.onTick(EndermanSlayerHelper::scan);
        runtime.onInit(VoidgloomLaserPredictor::init);
        runtime.onTick(VoidgloomLaserPredictor::tick);
    }
}
