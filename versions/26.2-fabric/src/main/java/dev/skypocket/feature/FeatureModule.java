package dev.skypocket.feature;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.FeatureTag;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;

import java.util.List;
import java.util.Set;

/**
 * One self-contained feature: its identity, its settings, its HUD element and its lifecycle.
 *
 * <p>This is the SPI that replaces the current arrangement, where adding a single feature means
 * touching six files - {@code FeatureCatalog} (a register method plus a line in
 * {@code registerAll}), {@code ModConfig} (fields plus clamps), {@code HudPositionEditorScreen} (an
 * enum constant, a {@code SPECS} entry and two switch arms), {@code HudPositionSync} (a position
 * mapping), {@code SkyPocketMod} (register/init/tick), and the element's own class. Measured on the
 * {@code thunder_bottle} feature: 7 files and 28 wiring edits around ~120 lines of real logic.
 *
 * <p>The intent is that a feature declares itself here and the framework derives everything else.
 * A feature that overrides nothing beyond the required members is a toggle-only feature.
 *
 * <h2>Status</h2>
 *
 * <p>All built-in features implement this and register through {@link ModuleAdapter} from
 * {@link FeatureCatalog} at client init. {@link #hud()} is fully wired: every one of the position
 * editor's 23 targets comes from a feature's spec, and {@code HudPositionSync} derives its
 * fallback positions from the same declarations.
 *
 * <p><b>What this interface deliberately does not have: lifecycle hooks.</b> It used to declare
 * {@code init()} and {@code tick()}, meant to replace the hand-written registration lines in
 * {@code SkyPocketMod}. Nothing ever implemented or called them, so they were removed rather than
 * left as a promise the framework does not keep. Feature startup and per-tick work is still
 * registered by hand there, which is honest about where the wiring lives.
 */
public interface FeatureModule {

    /**
     * Stable identifier, also the config key and the icon texture name.
     *
     * <p>Must not change once released: it is written to disk and used to look up the feature by
     * name ({@code ModuleRegistry.byId}, the HUD editor's settings card).
     */
    String id();

    /**
     * Display name as a Chinese literal, the i18n key.
     *
     * <p>Passed through {@code Localization.tr} by the framework, so it must match an entry in
     * {@code Localization.EN} when English is active.
     */
    String name();

    /** Which sidebar node the feature's card appears under. */
    Category category();

    /** Optional cross-category capabilities, fixed for the lifetime of this module. */
    default Set<FeatureTag> functionalTags() {
        return Set.of();
    }

    /**
     * Whether the feature only means anything on Hypixel SkyBlock.
     *
     * <p>Drives the SB badge on the card. It does <b>not</b> gate the feature's logic: a SkyBlock
     * feature must still call {@code SkyBlockDetector.isActive()} itself, exactly as before.
     */
    default boolean skyBlockOnly() {
        return false;
    }

    /**
     * Whether the feature is still being worked on; drives the WIP badge on its card.
     *
     * <p>Like {@link #skyBlockOnly()}, this is a declaration the UI reads, not a switch: marking a
     * feature WIP does not disable it or change its behaviour. It is how a half-finished feature
     * ships without pretending to be finished.
     */
    default boolean wip() {
        return false;
    }

    /**
     * Whether the module card should show a live warning icon right now.
     *
     * <p>Unlike {@link #skyBlockOnly()} and {@link #wip()}, this is live runtime state, not a
     * declaration: the card asks it every frame and repaints when the warning is active.
     */
    default boolean warningVisible() {
        return false;
    }

    /** Tooltip text for the warning icon, or null when there is no warning. */
    default String warningTooltip() {
        return null;
    }

    /**
     * Declarative settings, rendered into the shared settings page.
     *
     * <p>Same contract as today: a {@link Setting} list, and every setter must go through the
     * {@code ConfigManager.touch()} wrapper or the panel cache will keep showing stale values
     * (DEVELOPMENT.md 5, "the toggle updates very slowly").
     */
    default List<Setting> settings() {
        return SettingDefaults.build(ConfigManager.get(), this::buildSettings);
    }

    /** Build the same rows for live and factory configs. Use visibleWhen for conditional rows. */
    default List<Setting> buildSettings(ModConfig cfg) {
        return List.of();
    }

    /**
     * The HUD elements this feature owns, empty when it has none.
     *
     * <p>When present, the framework derives the position-editor target, the position-sync mapping
     * and the HUD registration from them, so none of those tables need a hand-written entry.
     *
     * <h2>Why a list</h2>
     *
     * <p>Most features own exactly one element, which is why this was a single {@code HudSpec} at
     * first. Two already own more: {@code stats_display} has eleven (five classic value rows plus
     * six modern bars) and {@code mining_ability_reminder} has two (the cooldown readout and the
     * subtitle under it). A single-valued accessor would have forced those two back onto the
     * hand-written tables, which is the arrangement this interface exists to remove.
     *
     * <p>Each spec names its own {@code target}, so the elements of one feature are independent as
     * far as the editor is concerned: they can be enabled, positioned and sized separately. What
     * they share is the owning feature, and that is already carried by {@link HudSpec#moduleId()}.
     */
    default List<HudSpec> hud() {
        return List.of();
    }

    /**
     * Attaches runtime callbacks (startup, tick, session) for this feature.
     *
     * <p>Most features need nothing here. Keep the registration list free of per-feature wiring:
     * a feature that needs startup work calls {@code runtime.onInit(...)} instead of adding a line
     * to {@code SkyPocketMod}.
     */
    default void register(FeatureRuntime runtime) {
    }

    /**
     * Whether the feature is currently on.
     *
     * <p>Most features read one boolean out of their config block, so this is the single hook they
     * override rather than writing the getter themselves. Implementations that need more than a
     * field (a computed state, say) may override {@link #isEnabled()} directly instead.
     */
    boolean isEnabled();

    /**
     * Toggles the feature.
     *
     * <p>Implementations only have to store the value; the {@code Module} adapter wraps the call in
     * {@code ConfigManager.touch()} so the panel cache invalidates.
     *
     * @throws UnsupportedOperationException when the feature is not togglable
     */
    void setEnabled(boolean value);
}
