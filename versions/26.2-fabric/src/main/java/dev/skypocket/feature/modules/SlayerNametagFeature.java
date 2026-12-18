package dev.skypocket.feature.modules;

import dev.skypocket.render.world.SlayerNametagRenderer;

import dev.skypocket.skyblock.slayer.SlayerNametagTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

/**
 * Redraws Hypixel slayer boss nametags in a compact, readable format.
 *
 * <p>SkyBlock-only. The boss's floating text is replaced by a card carrying the countdown, the boss
 * name with its tier, the shield counter and the health.
 *
 * <p>Health is read from the entity rather than parsed out of the text: the entity's own health field
 * is the value the server produced. The shield counter and the countdown exist nowhere else, so those
 * two are read from the nametag lines - see {@code SlayerNametagTracker}.
 */
public final class SlayerNametagFeature implements FeatureModule {

    @Override
    public String id() {
        return "slayer_nametag";
    }

    @Override
    public String name() {
        return "猎手名牌";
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
        return ConfigManager.get().slayerNametagBlock.slayerNametagEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().slayerNametagBlock.slayerNametagEnabled = value;
    }

    @Override
    public List<Setting> settings() {
        var cfg = ConfigManager.get();
        return List.of(
                new Header("显示",
                        "重绘 boss 头顶的名牌；倒计时在最上面一行"),
                new BooleanSetting("隐藏原版名牌与倒计时",
                        () -> cfg.slayerNametagBlock.slayerNametagHideOriginal,
                        v -> cfg.slayerNametagBlock.slayerNametagHideOriginal = v)
                        .hint("同时隐藏原版的名字行和倒计时行；只隐藏已经成功重绘的那些，"
                                + "解析失败时保留原版，免得什么都看不到"),
                new BooleanSetting("显示计时",
                        () -> cfg.slayerNametagBlock.slayerNametagShowTimer,
                        v -> cfg.slayerNametagBlock.slayerNametagShowTimer = v)
                        .hint("直接取服务器名牌上的倒计时，服务器卡顿时不会跑偏"),
                new BooleanSetting("显示血量",
                        () -> cfg.slayerNametagBlock.slayerNametagShowHealth,
                        v -> cfg.slayerNametagBlock.slayerNametagShowHealth = v),
                new BooleanSetting("显示护盾层数",
                        () -> cfg.slayerNametagBlock.slayerNametagShowHits,
                        v -> cfg.slayerNametagBlock.slayerNametagShowHits = v)
                        .hint("只有 Voidgloom 会有，护盾开启时顶替倒计时那一行"),

                new Header("其他玩家的 boss", "默认也重绘别人的 boss"),
                new BooleanSetting("解析其他玩家的 boss",
                        () -> cfg.slayerNametagBlock.slayerNametagOthersEnabled,
                        v -> cfg.slayerNametagBlock.slayerNametagOthersEnabled = v)
                        .hint("关闭后只重绘你自己的 boss，靠名牌上的 \"玩家名's SLAYER BOSS\" 那一行判断"),

                new Header("外观", "行间距跟随缩放，不单独设置"),
                new SliderSetting("缩放", 0.5, 2.0,
                        () -> (double) cfg.slayerNametagBlock.slayerNametagScale,
                        v -> cfg.slayerNametagBlock.slayerNametagScale = (float) v,
                        "%.2f", 0.05),
                new ColorSetting("名字颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagNameColor,
                        v -> cfg.slayerNametagBlock.slayerNametagNameColor = v),
                new ColorSetting("血量颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagHealthColor,
                        v -> cfg.slayerNametagBlock.slayerNametagHealthColor = v),
                new ColorSetting("护盾层数颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagHitsColor,
                        v -> cfg.slayerNametagBlock.slayerNametagHitsColor = v),
                new ColorSetting("计时颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagTimerColor,
                        v -> cfg.slayerNametagBlock.slayerNametagTimerColor = v),
                // The Sven countdown line carries three optional state segments in front of the clock;
                // each gets its own colour so the line can be read at a glance instead of parsed.
                new ColorSetting("易伤颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagVulnerableColor,
                        v -> cfg.slayerNametagBlock.slayerNametagVulnerableColor = v)
                        .hint("仅猎手 T1-T5 的倒计时行有这一段"),
                new ColorSetting("减伤颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagProtectedColor,
                        v -> cfg.slayerNametagBlock.slayerNametagProtectedColor = v),
                new ColorSetting("阶段标记颜色",
                        () -> cfg.slayerNametagBlock.slayerNametagPhaseColor,
                        v -> cfg.slayerNametagBlock.slayerNametagPhaseColor = v));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(SlayerNametagTracker::init);
        runtime.onInit(SlayerNametagRenderer::init);
        runtime.onTick(SlayerNametagTracker::scan);
    }
}
