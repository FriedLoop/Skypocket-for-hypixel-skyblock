package dev.skypocket.feature.modules;

import dev.skypocket.render.world.TpsEstimator;

import dev.skypocket.net.PingMonitor;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.FpsTpsPingConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.FpsTpsPingHudElement;
import dev.skypocket.hud.HudSpec;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Shows FPS, TPS and ping, horizontally or vertically. */
public final class FpsTpsPingFeature implements FeatureModule {

    @Override
    public String id() {
        return "fps_tps_ping";
    }

    @Override
    public String name() {
        return "FPS/TPS/Ping";
    }

    @Override
    public Category category() {
        return Category.HUD;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().fpsTpsPingBlock.fpsTpsPingEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().fpsTpsPingBlock.fpsTpsPingEnabled = value;
    }

    @Override
    public List<Setting> settings() {
        ModConfig cfg = ConfigManager.get();
        return List.of(
                new Header("显示", "选择显示项目、大小与排版"),
                new BooleanSetting("FPS",
                        () -> cfg.fpsTpsPingBlock.fpsTpsPingShowFps, v -> cfg.fpsTpsPingBlock.fpsTpsPingShowFps = v),
                new BooleanSetting("TPS",
                        () -> cfg.fpsTpsPingBlock.fpsTpsPingShowTps, v -> cfg.fpsTpsPingBlock.fpsTpsPingShowTps = v),
                new BooleanSetting("Ping",
                        () -> cfg.fpsTpsPingBlock.fpsTpsPingShowPing, v -> cfg.fpsTpsPingBlock.fpsTpsPingShowPing = v),
                new SliderSetting("大小", 0.25, 6.0,
                        () -> cfg.fpsTpsPingBlock.fpsTpsPingScale,
                        v -> cfg.fpsTpsPingBlock.fpsTpsPingScale = (float) v, "%.2f", ModConfig.SCALE_GRID),
                // A boolean field shown as a two-option choice: index 0 is vertical.
                new ChoiceSetting("排版", List.of("竖向排版", "横向排版"),
                        () -> cfg.fpsTpsPingBlock.fpsTpsPingVertical ? 0 : 1,
                        index -> cfg.fpsTpsPingBlock.fpsTpsPingVertical = index == 0));
    }

    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("FPS/TPS/Ping")
                .moduleId(id())
                .target("FPS_TPS_PING")
                // The supplier runs from the editor's draw path, on the render thread, so reading
                // Minecraft here is safe - and it has to be lazy: the layout depends on the frame
                // counter and on the chosen orientation.
                .lines(() -> List.of(
                        FpsTpsPingHudElement.layoutLines(Minecraft.getInstance(), ConfigManager.get())))
                .x(c -> cfg(c).fpsTpsPingX, (c, v) -> cfg(c).fpsTpsPingX = v)
                .y(c -> cfg(c).fpsTpsPingY, (c, v) -> cfg(c).fpsTpsPingY = v)
                .scale(c -> cfg(c).fpsTpsPingScale, (c, v) -> cfg(c).fpsTpsPingScale = (float) v)
                .defaults(4, 4)
                .lineHeight(c -> FpsTpsPingHudElement.lineHeight(Minecraft.getInstance(), ConfigManager.get()))
                .visibleWhen(c -> cfg(c).fpsTpsPingEnabled)
                .build());
    }

    /** The config object the spec accessors receive. */
    private static FpsTpsPingConfig cfg(Object ignored) {
        return ConfigManager.get().fpsTpsPingBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(FpsTpsPingHudElement::register);
        runtime.onInit(PingMonitor::init);
        runtime.onInit(TpsEstimator::init);
        runtime.onTick(PingMonitor::onClientTick);
    }
}
