package dev.skypocket.feature.modules;

import dev.skypocket.skyblock.mining.MiningAbilityTracker;
import dev.skypocket.skyblock.mining.MiningAreaTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.DropdownSetting;
import dev.skypocket.gui.setting.ActionSetting;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.MiningAbilityReminderConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.MiningAbilityHudElement;
import dev.skypocket.sound.SoundManager;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Reminds the player when the pickaxe ability comes off cooldown. SkyBlock-only. */
public final class MiningAbilityReminderFeature implements FeatureModule {

    @Override
    public String id() {
        return "mining_ability_reminder";
    }

    @Override
    public String name() {
        return "挖矿技能提醒";
    }

    @Override
    public Set<FeatureTag> functionalTags() {
        return Set.of(FeatureTag.NTF);
    }

    @Override
    public Category category() {
        return Category.MINING;
    }

    @Override
    public boolean skyBlockOnly() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().miningAbilityReminderBlock.miningAbilityReminderEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().miningAbilityReminderBlock.miningAbilityReminderEnabled = value;
    }

    @Override
    public boolean warningVisible() {
        return MiningAbilityTracker.needsWidgetHint();
    }

    @Override
    public String warningTooltip() {
        return "倒计时功能需要 /widgets 中的 Pickaxe Ability widget 为开启状态";
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        List<Setting> cooldown = new ArrayList<>();
        cooldown.add(new SliderSetting("冷却缩放", 0.25, 6.0,
                () -> cfg.miningAbilityReminderBlock.miningAbilityScale,
                v -> cfg.miningAbilityReminderBlock.miningAbilityScale = (float) v, "%.2f", ModConfig.SCALE_GRID));
        cooldown.add(new ActionSetting("Pickaxe Ability widget", "打开 /widgets",
                MiningAbilityReminderFeature::openWidgetsMenu));

        List<Setting> alert = new ArrayList<>();
        alert.add(new ColorSetting("技能名颜色",
                () -> cfg.miningAbilityReminderBlock.miningAbilityNameColor, v -> cfg.miningAbilityReminderBlock.miningAbilityNameColor = v));
        alert.add(new ColorSetting("可用颜色",
                () -> cfg.miningAbilityReminderBlock.miningAbilityAvailableColor, v -> cfg.miningAbilityReminderBlock.miningAbilityAvailableColor = v));
        alert.add(new SliderSetting("提醒缩放", 0.25, 6.0,
                () -> cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale,
                v -> cfg.miningAbilityReminderBlock.miningAbilitySubtitleScale = (float) v, "%.2f", ModConfig.SCALE_GRID));
        alert.add(new DropdownSetting("提醒音效", SoundManager::listAllSounds,
                () -> cfg.miningAbilityReminderBlock.miningAbilityReminderSound,
                v -> cfg.miningAbilityReminderBlock.miningAbilityReminderSound = v));
        // Volume is stored as a 0..2 gain and shown as 0..200%.
        alert.add(new SliderSetting("音量", 0, 200,
                () -> cfg.miningAbilityReminderBlock.miningAbilityReminderVolume * 100,
                v -> cfg.miningAbilityReminderBlock.miningAbilityReminderVolume = (float) (v / 100.0), "%.0f%%", 1));
        alert.add(new SliderSetting("音高", 0.5, 2.0,
                () -> cfg.miningAbilityReminderBlock.miningAbilityReminderPitch,
                v -> cfg.miningAbilityReminderBlock.miningAbilityReminderPitch = (float) v, "%.2f", 0.05));

        List<Setting> settings = new ArrayList<>();
        settings.add(new GroupSetting("冷却显示",
                () -> cfg.miningAbilityReminderBlock.miningAbilityCooldownEnabled,
                v -> cfg.miningAbilityReminderBlock.miningAbilityCooldownEnabled = v,
                cooldown)
                .subtitle("倒计时功能需要 /widgets 中的 Pickaxe Ability widget 为开启状态").hudTargets("MINING_ABILITY"));
        settings.add(new GroupSetting("技能提醒",
                () -> cfg.miningAbilityReminderBlock.miningAbilityAlertEnabled,
                v -> cfg.miningAbilityReminderBlock.miningAbilityAlertEnabled = v,
                alert)
                .subtitle("调整技能名与可用颜色、缩放和提醒音效").hudTargets("MINING_ABILITY_SUBTITLE"));
        return settings;
    }

    /** Closes the Click GUI and asks Hypixel to open the widget settings menu. */
    private static void openWidgetsMenu() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            return;
        }
        mc.schedule(() -> {
            // Closing the screen directly bypasses OneClickScreen.onClose(), which is where the
            // config is normally saved, so flush it here before leaving the GUI.
            ConfigManager.save();
            mc.gui.setScreen(null);
            if (mc.player != null && mc.getConnection() != null) {
                mc.player.connection.sendCommand("widgets");
            }
        });
    }

    /**
     * Two elements under one switch: the cooldown readout and the subtitle beneath it.
     *
     * <p>This is one of the two features that made {@link #hud()} a list. Both are positioned and
     * scaled independently in the editor - the subtitle defaults further right and above the
     * readout - while sharing the module's toggle and settings page.
     */
    @Override
    public List<HudSpec> hud() {
        return List.of(
                HudSpec.builder()
                        .label("冷却倒计时")
                        .moduleId(id())
                        .target("MINING_ABILITY")
                        .lines(MiningAbilityHudElement::previewLines)
                        .previewColor(c -> MiningAbilityTracker.hudColor())
                        .x(c -> cfg(c).miningAbilityX, (c, v) -> cfg(c).miningAbilityX = v)
                        .y(c -> cfg(c).miningAbilityY, (c, v) -> cfg(c).miningAbilityY = v)
                        .scale(c -> cfg(c).miningAbilityScale,
                                (c, v) -> cfg(c).miningAbilityScale = (float) v)
                        .defaults(10, 70)
                        .visibleWhen(c -> cfg(c).miningAbilityReminderEnabled
                                && cfg(c).miningAbilityCooldownEnabled)
                        .build(),
                HudSpec.builder()
                        .label("技能提醒")
                        .moduleId(id())
                        .target("MINING_ABILITY_SUBTITLE")
                        .lines(MiningAbilityHudElement::subtitlePreviewLines)
                        .preview((g, c) -> MiningAbilityHudElement.previewReminder(g, (ModConfig) c))
                        .x(c -> cfg(c).miningAbilitySubtitleX,
                                (c, v) -> cfg(c).miningAbilitySubtitleX = v)
                        .y(c -> cfg(c).miningAbilitySubtitleY,
                                (c, v) -> cfg(c).miningAbilitySubtitleY = v)
                        .scale(c -> cfg(c).miningAbilitySubtitleScale,
                                (c, v) -> cfg(c).miningAbilitySubtitleScale = (float) v)
                        .defaults(120, 90)
                        .visibleWhen(c -> cfg(c).miningAbilityReminderEnabled
                                && cfg(c).miningAbilityAlertEnabled)
                        .build());
    }

    /** The config object the spec accessors receive. */
    private static MiningAbilityReminderConfig cfg(Object ignored) {
        return ConfigManager.get().miningAbilityReminderBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(MiningAbilityHudElement::register);
        runtime.onInit(MiningAbilityTracker::init);
        runtime.onInit(MiningAreaTracker::init);
        runtime.onTick(MiningAreaTracker::tick);
        runtime.onTick(MiningAbilityTracker::tick);
    }
}
