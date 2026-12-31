package dev.skypocket.feature.modules;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.feature.FeatureRuntime;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.render.world.SpiderSlayerRenderer;
import dev.skypocket.skyblock.slayer.SpiderSlayerHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class SpiderSlayerHelperFeature implements FeatureModule {
    @Override public String id() { return "spider_slayer_helper"; }
    @Override public String name() { return "蜘蛛猎手帮手"; }
    @Override public Category category() { return Category.COMBAT; }
    @Override public Set<FeatureTag> functionalTags() { return Set.of(FeatureTag.ESP); }
    @Override public boolean skyBlockOnly() { return true; }
    @Override public boolean isEnabled() { return ConfigManager.get().spiderSlayerHelperBlock.enabled; }
    @Override public void setEnabled(boolean value) {
        ConfigManager.get().spiderSlayerHelperBlock.enabled = value;
    }

    @Override public List<Setting> buildSettings(ModConfig cfg) {
        var s = cfg.spiderSlayerHelperBlock;
        List<Setting> radar = new ArrayList<>();
        radar.add(new BooleanSetting("追踪蜘蛛本体", () -> s.bossRadar, v -> s.bossRadar = v));
        radar.add(new BooleanSetting("追踪蜘蛛卵", () -> s.eggRadar, v -> s.eggRadar = v));
        radar.addAll(SlayerRadarSettings.appearance(cfg.slayerRadarBlock));
        return List.of(
                new GroupSetting("蜘蛛卵高亮", () -> s.highlight, v -> s.highlight = v, List.of(
                        new ColorSetting("蜘蛛卵颜色", () -> s.color, v -> s.color = v),
                        new BooleanSetting("半透明填充", () -> s.fill, v -> s.fill = v),
                        new BooleanSetting("标记穿墙显示", () -> s.throughWalls, v -> s.throughWalls = v)))
                        .subtitle("归属不明时先用主色标出，配对后用互补色区分另一组").moduleOnly(),
                new GroupSetting("Boss 雷达", () -> s.radar, v -> s.radar = v, radar)
                        .subtitle("追踪自己的蜘蛛猎手 Boss 和卵，外观与位置由所有猎手雷达共享")
                        .hudTargets(SlayerRadarSettings.TARGET));
    }

    @Override public void register(FeatureRuntime runtime) {
        runtime.onInit(SpiderSlayerHelper::init);
        runtime.onInit(SpiderSlayerRenderer::init);
        runtime.onTick(SpiderSlayerHelper::scan);
    }
}
