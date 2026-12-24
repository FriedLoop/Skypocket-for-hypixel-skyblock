package dev.skypocket.feature.modules;

import dev.skypocket.render.world.StatsBarTexture;

import dev.skypocket.skyblock.PlayerStatsTracker;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.ActionSetting;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ColorDefaults;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.StatsDisplayConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.OneClickScreen;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.StatTextHudElement;
import dev.skypocket.hud.StatsBarHudElement;
import dev.skypocket.i18n.Localization;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * SkyBlock's own numbers over the vanilla health area (see {@code StatsOverlayRenderer}): the classic
 * style redraws them with the HUD's own vocabulary, the modern one as bars.
 *
 * <p>The first setting is the switch between the two styles; everything after it is geometry, colours
 * and the plain-text rows. Rows that only belong to one style are gated with {@code visibleWhen} and
 * live in contiguous blocks at the end, because a conditional block sitting between two unconditional
 * ones makes everything below it shift when the style changes.
 *
 * <p>The rows share their colour with the matching bar (defence / speed / vitality), which is why there
 * is one colour per value rather than one per style. SkyBlock-only.
 */
public final class StatsDisplayFeature implements FeatureModule {

    @Override
    public String id() {
        return "stats_display";
    }

    @Override
    public String name() {
        return "玩家数值显示";
    }

    @Override
    public Category category() {
        return Category.HUD;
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
        return ConfigManager.get().statsDisplayBlock.statsEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().statsDisplayBlock.statsEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("显示风格",
                        "经典沿用原版图标，现代改用条；切换后只显示对应风格的设置"),
                new ChoiceSetting("风格", List.of("经典", "现代"),
                        () -> cfg.statsDisplayBlock.statsModernStyle ? 1 : 0,
                        index -> {
                            cfg.statsDisplayBlock.statsModernStyle = index == 1;
                            // The write above is not the only effect: the whole page changes shape,
                            // so it is rebuilt. The revision bump comes from ChoiceSetting's setter
                            // wrapper, not from here.
                            rebuildPanelAfterStyleChange();
                        }, true).moduleOnly(),

                // The vanilla HUD is its own card: the style switch above only chooses this module's
                // presentation and must not visually own the vanilla-element toggles.
                new Header("原版元素", "隐藏原版元素，避免和本模块重复绘制"),
                new BooleanSetting("隐藏原版生命条",
                        () -> cfg.statsDisplayBlock.statsHideVanillaHealth, v -> cfg.statsDisplayBlock.statsHideVanillaHealth = v).moduleOnly()
                        .hint("本模块会自己画血量，留着会两层叠在一起"),
                new BooleanSetting("隐藏原版饥饿条",
                        () -> cfg.statsDisplayBlock.statsHideVanillaFood, v -> cfg.statsDisplayBlock.statsHideVanillaFood = v).moduleOnly()
                        .hint("饥饿那一行被法力占用"),
                new BooleanSetting("隐藏原版空气泡",
                        () -> cfg.statsDisplayBlock.statsHideVanillaAir, v -> cfg.statsDisplayBlock.statsHideVanillaAir = v).moduleOnly()
                        .hint("它会正好落在法力的第二行上"),
                new BooleanSetting("隐藏原版盔甲条",
                        () -> cfg.statsDisplayBlock.statsHideVanillaArmor, v -> cfg.statsDisplayBlock.statsHideVanillaArmor = v).moduleOnly()
                        .hint("它和本模块的布局不冲突，所以默认留着"),
                // The action bar has no switch: hiding it wholesale lost the fields this module does
                // not replace (Soulflow armour, bow tiers, secrets). It is now rewritten per field, so
                // a header explains that instead of offering a toggle that cannot express it.
                new Header("动作栏",
                        "本模块接管了哪个数值，动作栏里对应的那一段就自动隐去；"
                                + "没接管的（净魂护甲、弓 T1-T3、秘密数）照常显示").moduleOnly(),

                // Style-independent rows first, style-specific blocks last.
                new Header("颜色", "现代风格的条与经典风格的数值文字共用同一套"),
                new ColorSetting("生命颜色",
                        () -> cfg.statsDisplayBlock.statsHealthColor, v -> cfg.statsDisplayBlock.statsHealthColor = v).hudTargets("BAR_HEALTH", "STAT_HEALTH"),
                new ColorSetting("吸收颜色",
                        () -> cfg.statsDisplayBlock.statsAbsorptionColor, v -> cfg.statsDisplayBlock.statsAbsorptionColor = v).hudTargets("BAR_HEALTH", "STAT_HEALTH"),
                new ColorSetting("法力颜色",
                        () -> cfg.statsDisplayBlock.statsManaColor, v -> cfg.statsDisplayBlock.statsManaColor = v).hudTargets("BAR_MANA", "STAT_MANA"),
                new ColorSetting("溢出法力颜色",
                        () -> cfg.statsDisplayBlock.statsOverflowColor, v -> cfg.statsDisplayBlock.statsOverflowColor = v).hudTargets("BAR_MANA", "STAT_MANA"),
                new ColorSetting("空气颜色",
                        () -> cfg.statsDisplayBlock.statsAirColor, v -> cfg.statsDisplayBlock.statsAirColor = v).hudTargets("BAR_AIR"),
                new ColorSetting("防御颜色",
                        () -> cfg.statsDisplayBlock.statsDefenseColor, v -> cfg.statsDisplayBlock.statsDefenseColor = v).hudTargets("BAR_DEFENSE", "STAT_DEFENSE"),
                new ColorSetting("速度颜色",
                        () -> cfg.statsDisplayBlock.statsSpeedColor, v -> cfg.statsDisplayBlock.statsSpeedColor = v).hudTargets("BAR_SPEED", "STAT_SPEED"),
                new ColorSetting("活力颜色",
                        () -> cfg.statsDisplayBlock.statsVitalityColor, v -> cfg.statsDisplayBlock.statsVitalityColor = v).hudTargets("BAR_VITALITY", "STAT_VITALITY"),

                // Classic-only: the modern style renders these values inside its bars, so separate
                // text rows would duplicate the same responsibility.
                new Header("经典文字行", "仅经典风格；现代风格的条已经直接显示这些数值")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("防御文字",
                        () -> cfg.statsDisplayBlock.statsDefenseEnabled, v -> cfg.statsDisplayBlock.statsDefenseEnabled = v).hudTargets("STAT_DEFENSE")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("速度文字",
                        () -> cfg.statsDisplayBlock.statsSpeedEnabled, v -> cfg.statsDisplayBlock.statsSpeedEnabled = v).hudTargets("STAT_SPEED")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("活力文字",
                        () -> cfg.statsDisplayBlock.statsVitalityEnabled, v -> cfg.statsDisplayBlock.statsVitalityEnabled = v).hudTargets("STAT_VITALITY")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("防御文字大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsDefenseScale,
                        v -> cfg.statsDisplayBlock.statsDefenseScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("STAT_DEFENSE")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("速度文字大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsSpeedScale,
                        v -> cfg.statsDisplayBlock.statsSpeedScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("STAT_SPEED")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("活力文字大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsVitalityScale,
                        v -> cfg.statsDisplayBlock.statsVitalityScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("STAT_VITALITY")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),

                new Header("经典布局",
                        "原版图标 + 精确数值；两行文字的位置在「HUD 位置调整」页里拖")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("法力不足时闪烁",
                        () -> cfg.statsDisplayBlock.statsManaBlink, v -> cfg.statsDisplayBlock.statsManaBlink = v).hudTargets("STAT_MANA")
                        .hint("剩余不足两格时按原版节奏闪烁")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("生命数值",
                        () -> cfg.statsDisplayBlock.statsHealthTextEnabled, v -> cfg.statsDisplayBlock.statsHealthTextEnabled = v).hudTargets("STAT_HEALTH")
                        .hint("20 格图标表达不了一个点；这里给出精确值与吸收量")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("生命数值大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsHealthTextScale,
                        v -> cfg.statsDisplayBlock.statsHealthTextScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("STAT_HEALTH")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("法力数值",
                        () -> cfg.statsDisplayBlock.statsManaTextEnabled, v -> cfg.statsDisplayBlock.statsManaTextEnabled = v).hudTargets("STAT_MANA")
                        .hint("精确值与溢出法力")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("法力数值大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsManaTextScale,
                        v -> cfg.statsDisplayBlock.statsManaTextScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("STAT_MANA")
                        .visibleWhen(() -> !cfg.statsDisplayBlock.statsModernStyle),

                // Modern-only: the geometry all six bars share, then a switch and a size for each.
                // Position comes from the HUD position editor, where every bar is its own target.
                new Header("现代条",
                        "位置在「HUD 位置调整」页里逐条拖拽与缩放，这里只管粗细与开关")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("条上显示数值",
                        () -> cfg.statsDisplayBlock.statsBarShowValues, v -> cfg.statsDisplayBlock.statsBarShowValues = v).moduleOnly()
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("生命条",
                        () -> cfg.statsDisplayBlock.statsHealthBarEnabled, v -> cfg.statsDisplayBlock.statsHealthBarEnabled = v).hudTargets("BAR_HEALTH")
                        .hint("吸收血量作为第二层叠在它上面")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("生命条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsHealthBarScale,
                        v -> cfg.statsDisplayBlock.statsHealthBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_HEALTH")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("法力条",
                        () -> cfg.statsDisplayBlock.statsManaBarEnabled, v -> cfg.statsDisplayBlock.statsManaBarEnabled = v).hudTargets("BAR_MANA")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("法力条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsManaBarScale,
                        v -> cfg.statsDisplayBlock.statsManaBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_MANA")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("防御条",
                        () -> cfg.statsDisplayBlock.statsDefenseBarEnabled, v -> cfg.statsDisplayBlock.statsDefenseBarEnabled = v).hudTargets("BAR_DEFENSE")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("防御条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsDefenseBarScale,
                        v -> cfg.statsDisplayBlock.statsDefenseBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_DEFENSE")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("速度条",
                        () -> cfg.statsDisplayBlock.statsSpeedBarEnabled, v -> cfg.statsDisplayBlock.statsSpeedBarEnabled = v).hudTargets("BAR_SPEED")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("速度条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsSpeedBarScale,
                        v -> cfg.statsDisplayBlock.statsSpeedBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_SPEED")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("活力条",
                        () -> cfg.statsDisplayBlock.statsVitalityBarEnabled, v -> cfg.statsDisplayBlock.statsVitalityBarEnabled = v).hudTargets("BAR_VITALITY")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("活力条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsVitalityBarScale,
                        v -> cfg.statsDisplayBlock.statsVitalityBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_VITALITY")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new BooleanSetting("空气条",
                        () -> cfg.statsDisplayBlock.statsAirBarEnabled, v -> cfg.statsDisplayBlock.statsAirBarEnabled = v).hudTargets("BAR_AIR")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new SliderSetting("空气条大小", 0.25, 6.0,
                        () -> cfg.statsDisplayBlock.statsAirBarScale,
                        v -> cfg.statsDisplayBlock.statsAirBarScale = (float) v, "%.2f", ModConfig.SCALE_GRID).hudTargets("BAR_AIR")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),

                // Advanced is its own card: a different kind of operation from the bar switches above.
                new Header("重置与恢复", "重置条位置与恢复默认颜色")
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new ActionSetting("条位置", "重置",
                        () -> StatsBarHudElement.resetToDefaults(cfg)).moduleOnly()
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle),
                new ActionSetting("颜色设置", "恢复默认",
                        () -> {
                            cfg.statsDisplayBlock.statsHealthColor = ColorDefaults.STATS_HEALTH;
                            cfg.statsDisplayBlock.statsAbsorptionColor = ColorDefaults.STATS_ABSORPTION;
                            cfg.statsDisplayBlock.statsManaColor = ColorDefaults.STATS_MANA;
                            cfg.statsDisplayBlock.statsOverflowColor = ColorDefaults.STATS_OVERFLOW;
                            cfg.statsDisplayBlock.statsAirColor = ColorDefaults.STATS_AIR;
                            cfg.statsDisplayBlock.statsDefenseColor = ColorDefaults.STATS_DEFENSE;
                            cfg.statsDisplayBlock.statsSpeedColor = ColorDefaults.STATS_SPEED;
                            cfg.statsDisplayBlock.statsVitalityColor = ColorDefaults.STATS_VITALITY;
                            rebuildPanelAfterStyleChange();
                        }).moduleOnly()
                        .visibleWhen(() -> cfg.statsDisplayBlock.statsModernStyle));
    }

    /**
     * The five classic-style value rows.
     *
     * <p>They are one feature with five elements, which is why {@link #hud()} returns a list. Each row
     * is a separate entry in the position editor - independently draggable and scalable - while they
     * share this module's toggle and its colour settings.
     *
     * <p>Only the active style contributes targets, even when the inactive style's individual
     * toggles are still enabled. An element can still be edited before server data arrives.
     */
    @Override
    public List<HudSpec> hud() {
        return List.of(
                statRow("STAT_HEALTH", StatTextHudElement.Kind.HEALTH, "生命数值", 100, 221,
                        c -> cfg(c).statsHealthTextEnabled),
                statRow("STAT_MANA", StatTextHudElement.Kind.MANA, "法力数值", 335, 221,
                        c -> cfg(c).statsManaTextEnabled),
                statRow("STAT_DEFENSE", StatTextHudElement.Kind.DEFENSE, "防御", 10, 70,
                        c -> cfg(c).statsDefenseEnabled),
                statRow("STAT_SPEED", StatTextHudElement.Kind.SPEED, "速度", 10, 90,
                        c -> cfg(c).statsSpeedEnabled),
                statRow("STAT_VITALITY", StatTextHudElement.Kind.VITALITY, "活力", 10, 110,
                        c -> cfg(c).statsVitalityEnabled),
                bar("BAR_HEALTH", StatsBarHudElement.Kind.HEALTH),
                bar("BAR_MANA", StatsBarHudElement.Kind.MANA),
                bar("BAR_DEFENSE", StatsBarHudElement.Kind.DEFENSE),
                bar("BAR_SPEED", StatsBarHudElement.Kind.SPEED),
                bar("BAR_VITALITY", StatsBarHudElement.Kind.VITALITY),
                bar("BAR_AIR", StatsBarHudElement.Kind.AIR));
    }

    /**
     * One modern-style bar.
     *
     * <p>Bars differ from the text rows in three ways the spec has to carry, which is why they were
     * the last group to migrate: their box starts one icon-width to the left of the stored position,
     * they are resizable in width and height rather than only scalable, and they are visible only in
     * the modern style. The first two are declared through {@link HudSpec.Bounds} and
     * {@link HudSpec.Resizable}; without them the editor had to recognise a bar by name.
     */
    private HudSpec bar(String target, StatsBarHudElement.Kind kind) {
        return HudSpec.builder()
                .label(StatsBarHudElement.label(kind))
                .moduleId(id())
                .target(target)
                // A bar has no text: its box is the bar plus the icon beside it.
                .lines(List::of)
                .x(c -> StatsBarHudElement.x(ConfigManager.get(), kind),
                        (c, v) -> StatsBarHudElement.setX(ConfigManager.get(), kind, v))
                .y(c -> StatsBarHudElement.y(ConfigManager.get(), kind),
                        (c, v) -> StatsBarHudElement.setY(ConfigManager.get(), kind, v))
                .scale(c -> StatsBarHudElement.scale(ConfigManager.get(), kind),
                        (c, v) -> StatsBarHudElement.setScale(ConfigManager.get(), kind, (float) v))
                // The bars keep the editor's own defaults table; these are the fallbacks it uses.
                .defaults(0, 0)
                .visibleWhen(c -> cfg(c).statsEnabled && cfg(c).statsModernStyle
                        && StatsBarHudElement.enabled((ModConfig) c, kind))
                .bounds((c, ox, oy, lines, scale, out) -> {
                    ModConfig cfg = ConfigManager.get();
                    // The icon sits to the left of the bar and belongs to the element's box, so the
                    // frame and the hit test cover it; the stored x stays the bar's own left edge.
                    int icon = Math.round(StatsBarHudElement.iconWidth(cfg, kind) * scale);
                    out[0] = ox - icon;
                    out[1] = oy;
                    out[2] = icon + Math.round(StatsBarHudElement.width(cfg, kind) * scale);
                    out[3] = Math.round(StatsBarHudElement.height(cfg, kind) * scale);
                })
                .resizable(new HudSpec.Resizable() {
                    @Override public int width(Object c) {
                        return StatsBarHudElement.width(ConfigManager.get(), kind);
                    }
                    @Override public void setWidth(Object c, int value) {
                        ModConfig cfg = ConfigManager.get();
                        StatsBarHudElement.setSize(cfg, kind, value,
                                StatsBarHudElement.height(cfg, kind));
                    }
                    @Override public int height(Object c) {
                        return StatsBarHudElement.height(ConfigManager.get(), kind);
                    }
                    @Override public void setHeight(Object c, int value) {
                        ModConfig cfg = ConfigManager.get();
                        StatsBarHudElement.setSize(cfg, kind,
                                StatsBarHudElement.width(cfg, kind), value);
                    }
                    @Override public int minWidth() { return ModConfig.BAR_MIN_W; }
                    @Override public int maxWidth() { return ModConfig.BAR_MAX_W; }
                    @Override public int minHeight() { return ModConfig.BAR_MIN_H; }
                    @Override public int maxHeight() { return ModConfig.BAR_MAX_H; }
                })
                .preview((graphics, c) -> {
                    ModConfig cfg = ConfigManager.get();
                    graphics.pose().translate((float) StatsBarHudElement.iconWidth(cfg, kind), 0f);
                    StatsBarHudElement.preview(graphics, cfg, kind);
                })
                .build();
    }

    /**
     * One classic-style value row.
     *
     * <p>The five rows share {@code StatTextHudElement}'s kind-keyed accessors, so the only thing that
     * differs between them is which kind they pass. Building them through one helper keeps the
     * {@code Kind} out of five copies of the same lambda.
     */
    private HudSpec statRow(String target, StatTextHudElement.Kind kind, String label,
                            int defaultX, int defaultY, HudSpec.Visibility visible) {
        return HudSpec.builder()
                .label(label)
                .moduleId(id())
                .target(target)
                // Same fallback the editor shows when the tracker has no data yet, so the frame has
                // something to measure before SkyBlock sends a number.
                .lines(() -> List.of(StatTextHudElement.lineOrPlaceholder(kind)))
                .x(c -> StatTextHudElement.x(ConfigManager.get(), kind),
                        (c, v) -> StatTextHudElement.setX(ConfigManager.get(), kind, v))
                .y(c -> StatTextHudElement.y(ConfigManager.get(), kind),
                        (c, v) -> StatTextHudElement.setY(ConfigManager.get(), kind, v))
                .scale(c -> StatTextHudElement.scale(ConfigManager.get(), kind),
                        (c, v) -> StatTextHudElement.setScale(ConfigManager.get(), kind, (float) v))
                .defaults(defaultX, defaultY)
                .previewColor(c -> StatTextHudElement.color(ConfigManager.get(), kind))
                .visibleWhen(c -> cfg(c).statsEnabled && !cfg(c).statsModernStyle && visible.isVisible(c))
                .build();
    }

    /** The config block the spec accessors receive. */
    private static StatsDisplayConfig cfg(Object config) {
        return ((ModConfig) config).statsDisplayBlock;
    }

    /**
     * Rebuilds the settings page after the style changed.
     *
     * <p>The rows belonging to the other style are hidden through {@code Setting#visibleWhen}, and the
     * widgets are built once rather than every frame, so the panel has to be laid out again for the
     * change to show.
     */
    private static void rebuildPanelAfterStyleChange() {
        Minecraft mc = Minecraft.getInstance();
        mc.schedule(() -> {
            if (mc.gui.screen() instanceof OneClickScreen screen) {
                screen.rebuildAfterSettingChange();
            }
        });
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(StatTextHudElement::register);
        runtime.onInit(StatsBarHudElement::register);
        runtime.onInit(PlayerStatsTracker::init);
        runtime.onTick(StatsBarTexture::ensureRegistered);
    }
}
