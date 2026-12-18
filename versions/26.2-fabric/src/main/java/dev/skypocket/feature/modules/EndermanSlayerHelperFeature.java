package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.hud.EndermanSlayerRadarHudElement;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.render.world.VoidgloomLaserPredictionRenderer;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.skyblock.slayer.VoidgloomLaserPredictor;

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
    public boolean wip() {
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
    public List<Setting> settings() {
        var cfg = ConfigManager.get();
        return List.of(
                new Header("Voidgloom 激光", "隐藏其他玩家的 Boss 激光"),
                new BooleanSetting("隐藏其他玩家的激光",
                        () -> cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers,
                        v -> cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers = v)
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
                        .subtitle("按当前延迟预测 Voidgloom 激光的真实旋转位置"),
                new GroupSetting("Boss 雷达",
                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled,
                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled = v,
                        List.of(
                                new BooleanSetting("自动居中",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarAutoCenter,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarAutoCenter = v)
                                        .hint("将雷达固定在屏幕中央；关闭后可手动摆放位置"),
                                new SliderSetting("轨道半径", 16, 160,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarRadius,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarRadius = v,
                                        "%.0f", 1),
                                new SliderSetting("圆弧线宽", 1, 12,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarArcWidth,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarArcWidth = v,
                                        "%.0f", 1),
                                new SliderSetting("三角形与圆弧间距", 0, 40,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarTriangleGap,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarTriangleGap = v,
                                        "%.0f", 1),
                                new SliderSetting("三角形大小", 4, 48,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarTriangleSize,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarTriangleSize = v,
                                        "%.0f", 1),
                                new SliderSetting("头像大小", 4, 64,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarHeadSize,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarHeadSize =
                                                (int) Math.round(v),
                                        "%.0f", 1),
                                new SliderSetting("头像与三角形间距", 0, 40,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarHeadGap,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarHeadGap = v,
                                        "%.0f", 1),
                                new SliderSetting("绿色距离上限", 0.5, 64,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarNearDistance,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarNearDistance = v,
                                        "%.1f", 0.5),
                                new SliderSetting("黄色距离", 1, 64,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarMidDistance,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarMidDistance = v,
                                        "%.1f", 0.5),
                                new SliderSetting("红色距离下限", 1, 64,
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarFarDistance,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarFarDistance = v,
                                        "%.1f", 0.5),
                                new ColorSetting("近距颜色",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarNearColor,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarNearColor = v),
                                new ColorSetting("中距颜色",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarMidColor,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarMidColor = v),
                                new ColorSetting("远距颜色",
                                        () -> cfg.endermanSlayerHelperBlock.endermanHelperRadarFarColor,
                                        v -> cfg.endermanSlayerHelperBlock.endermanHelperRadarFarColor = v)))
                        .subtitle("跟随玩家朝向，显示归属本地玩家的 Voidgloom 方位；红黄绿表示距离"));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("Boss 雷达")
                .moduleId(id())
                .target("ENDERMAN_SLAYER_RADAR")
                .lines(List::of)
                .x(c -> cfg(c).endermanHelperRadarX, (c, v) -> cfg(c).endermanHelperRadarX = v)
                .y(c -> cfg(c).endermanHelperRadarY, (c, v) -> cfg(c).endermanHelperRadarY = v)
                .scale(c -> cfg(c).endermanHelperRadarScale,
                        (c, v) -> cfg(c).endermanHelperRadarScale = (float) v)
                .defaults(10, 10)
                .visibleWhen(c -> cfg(c).endermanHelperEnabled && cfg(c).endermanHelperRadarEnabled)
                .bounds((c, ox, oy, lines, scale, out) ->
                        EndermanSlayerRadarHudElement.measure(ConfigManager.get(), ox, oy, scale, out))
                .preview((graphics, c) ->
                        EndermanSlayerRadarHudElement.preview(graphics, ConfigManager.get()))
                .build());
    }

    /** The config object the spec accessors receive. */
    private static dev.skypocket.config.feature.EndermanSlayerHelperConfig cfg(Object ignored) {
        return ConfigManager.get().endermanSlayerHelperBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(EndermanSlayerHelper::init);
        runtime.onTick(EndermanSlayerHelper::scan);
        runtime.onInit(VoidgloomLaserPredictor::init);
        runtime.onTick(VoidgloomLaserPredictor::tick);
        runtime.onInit(VoidgloomLaserPredictionRenderer::init);
        runtime.onInit(EndermanSlayerRadarHudElement::register);
    }
}
