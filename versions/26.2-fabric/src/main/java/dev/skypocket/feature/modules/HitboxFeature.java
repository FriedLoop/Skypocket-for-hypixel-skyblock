package dev.skypocket.feature.modules;

import dev.skypocket.render.world.HitboxRenderer;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.Setting;

import java.util.List;
import java.util.Set;

/** Draws entity hitboxes, optionally filtered by entity type and range. */
public final class HitboxFeature implements FeatureModule {

    @Override
    public String id() {
        return "hitbox";
    }

    @Override
    public String name() {
        return "碰撞箱";
    }

    @Override
    public Set<FeatureTag> functionalTags() {
        return Set.of(FeatureTag.ESP);
    }

    @Override
    public Category category() {
        return Category.VISIBILITY;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().hitboxBlock.hitboxEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().hitboxBlock.hitboxEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("显示", "调整碰撞箱颜色、线宽和视线"),
                new ColorSetting("颜色",
                        () -> cfg.hitboxBlock.hitboxColor, v -> cfg.hitboxBlock.hitboxColor = v),
                new SliderSetting("线宽", 0.5, 8.0,
                        () -> cfg.hitboxBlock.hitboxLineWidth,
                        v -> cfg.hitboxBlock.hitboxLineWidth = (float) v, "%.1f", 0.5),
                new BooleanSetting("实体视线",
                        () -> cfg.hitboxBlock.hitboxShowLineOfSight, v -> cfg.hitboxBlock.hitboxShowLineOfSight = v),
                new ColorSetting("视线颜色",
                        () -> cfg.hitboxBlock.lookRayColor, v -> cfg.hitboxBlock.lookRayColor = v),
                new SliderSetting("视线长度", 1.0, 64.0,
                        () -> cfg.hitboxBlock.lookRayLength,
                        v -> cfg.hitboxBlock.lookRayLength = (float) v, "%.1f", 0.5),

                new Header("过滤", "选择要显示碰撞箱的实体类型"),
                new BooleanSetting("玩家",
                        () -> cfg.hitboxBlock.hitboxShowPlayer, v -> cfg.hitboxBlock.hitboxShowPlayer = v),
                new BooleanSetting("箭矢",
                        () -> cfg.hitboxBlock.hitboxShowProjectile, v -> cfg.hitboxBlock.hitboxShowProjectile = v),
                new BooleanSetting("敌对生物",
                        () -> cfg.hitboxBlock.hitboxShowHostile, v -> cfg.hitboxBlock.hitboxShowHostile = v),
                new BooleanSetting("中立生物",
                        () -> cfg.hitboxBlock.hitboxShowNeutral, v -> cfg.hitboxBlock.hitboxShowNeutral = v),
                new BooleanSetting("箱子",
                        () -> cfg.hitboxBlock.hitboxShowContainer, v -> cfg.hitboxBlock.hitboxShowContainer = v),
                new BooleanSetting("其他",
                        () -> cfg.hitboxBlock.hitboxShowOther, v -> cfg.hitboxBlock.hitboxShowOther = v),

                new Header("范围", "控制碰撞箱的显示距离"),
                new BooleanSetting("不限距离",
                        () -> cfg.hitboxBlock.hitboxUnlimitedRange, v -> cfg.hitboxBlock.hitboxUnlimitedRange = v),
                new SliderSetting("范围", 1.0, 128.0,
                        () -> cfg.hitboxBlock.hitboxRange,
                        v -> cfg.hitboxBlock.hitboxRange = (float) v, "%.0f", 1));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(HitboxRenderer::init);
    }
}
