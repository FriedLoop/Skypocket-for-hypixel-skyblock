package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.render.world.WolfSlayerMarkerRenderer;

import dev.skypocket.skyblock.slayer.WolfSlayerHelper;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

/**
 * Tracks the local wolf boss on the shared radar at T1–T5.
 *
 * <p>T5 also has two independent assists: hiding the summons the boss is not currently riding, and marking the boss
 * itself so it can be told apart from them once it steps out.
 *
 * <p>The boss hides by taking a summon over, so its hitbox sits on top of one wolf while the other
 * three stay visible and dangerous. Which three those are changes twice per fight, and is worked out
 * from that overlap - see {@code WolfSlayerHelper}.
 */
public final class WolfSlayerHelperFeature implements FeatureModule {

    @Override
    public String id() {
        return "wolf_slayer_helper";
    }

    @Override
    public String name() {
        return "狼猎手帮手";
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
        return ConfigManager.get().wolfSlayerHelperBlock.wolfHelperEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().wolfSlayerHelperBlock.wolfHelperEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("召唤物",
                        "只对 Packmaster T5 生效；T1-T4 的召唤物结构不同").moduleOnly(),
                new BooleanSetting("隐藏未被附身的召唤物",
                        () -> cfg.wolfSlayerHelperBlock.wolfHelperHideSummons,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperHideSummons = v).moduleOnly()
                        .hint("本体附身的那只保留，另外三只隐藏；本体不再附身时四只全隐藏"),

                new Header("本体标记", "在 boss 碰撞箱上方画一个箭头").moduleOnly(),
                new BooleanSetting("显示标记",
                        () -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerEnabled,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerEnabled = v).moduleOnly()
                        .hint("穿透方块显示，本体被附身隐藏时也能看到位置"),
                new SliderSetting("缩放", 0.5, 3.0,
                        () -> (double) cfg.wolfSlayerHelperBlock.wolfHelperMarkerScale,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerScale = (float) v,
                        "%.2f", 0.05).moduleOnly(),
                new SliderSetting("高度偏移", -0.5, 2.0,
                        () -> (double) cfg.wolfSlayerHelperBlock.wolfHelperMarkerHeightOffset,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerHeightOffset = (float) v,
                        "%.2f", 0.05).moduleOnly()
                        .hint("相对碰撞箱顶部，默认 +0.25 格"),
                new SliderSetting("浮动幅度", 0.0, 0.5,
                        () -> (double) cfg.wolfSlayerHelperBlock.wolfHelperMarkerBob,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerBob = (float) v,
                        "%.2f", 0.02).moduleOnly()
                        .hint("上下浮动的高度，0 关闭"),
                new ColorSetting("标记颜色",
                        () -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerColor,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperMarkerColor = v).moduleOnly(),
                new GroupSetting("Boss 雷达",
                        () -> cfg.wolfSlayerHelperBlock.wolfHelperRadarEnabled,
                        v -> cfg.wolfSlayerHelperBlock.wolfHelperRadarEnabled = v,
                        SlayerRadarSettings.appearance(cfg.slayerRadarBlock))
                        .subtitle("仅追踪自己的 T1–T5 狼猎手 Boss 本体，外观与位置由所有猎手雷达共享").hudTargets(SlayerRadarSettings.TARGET));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(WolfSlayerHelper::init);
        runtime.onInit(WolfSlayerMarkerRenderer::init);
        runtime.onTick(WolfSlayerHelper::scan);
    }
}
