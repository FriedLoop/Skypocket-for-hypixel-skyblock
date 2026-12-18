package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.render.world.VoidgloomLaserPredictionRenderer;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.Setting;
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
                new Header("虚空格鲁姆激光", "隐藏其他玩家的 Boss 激光"),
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
                        .subtitle("按当前延迟预测 Voidgloom 激光的真实旋转位置"));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(EndermanSlayerHelper::init);
        runtime.onTick(EndermanSlayerHelper::scan);
        runtime.onInit(VoidgloomLaserPredictor::init);
        runtime.onTick(VoidgloomLaserPredictor::tick);
        runtime.onInit(VoidgloomLaserPredictionRenderer::init);
    }
}
