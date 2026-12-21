package dev.skypocket.feature.modules;

import dev.skypocket.config.ModConfig;
import dev.skypocket.skyblock.SkyBlockNpcTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;

import java.util.List;

/** Hides players near SkyBlock NPCs. SkyBlock-only. */
public final class HidePlayersNearNpcsFeature implements FeatureModule {

    @Override
    public String id() {
        return "hide_players_near_npcs";
    }

    @Override
    public String name() {
        return "隐藏 NPC 附近玩家";
    }

    @Override
    public Category category() {
        return Category.VISIBILITY;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().hidePlayersNearNpcsBlock.hidePlayersNearNpcs;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().hidePlayersNearNpcsBlock.hidePlayersNearNpcs = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("行为", "隐藏站在 SkyBlock NPC 附近的真实玩家"),
                new SliderSetting("NPC 附近范围", 0.5, 8.0,
                        () -> cfg.hidePlayersNearNpcsBlock.hidePlayersNearNpcsRange,
                        v -> cfg.hidePlayersNearNpcsBlock.hidePlayersNearNpcsRange = (float) v, "%.1f", 0.5));
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onTick(SkyBlockNpcTracker::tick);
    }
}
