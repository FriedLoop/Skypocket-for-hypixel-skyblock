package dev.skypocket.feature;

import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HudSpec;

import java.util.List;

/**
 * One self-contained feature: its identity, its settings, its HUD element and its lifecycle.
 *
 * <p>This is the SPI that replaces the current arrangement, where adding a single feature means
 * touching six files - {@code ModuleDefinitions} (a register method plus a line in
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
 * <p>All 36 features implement this and register through {@link ModuleAdapter}, so
 * {@code ModuleDefinitions} no longer builds a {@code Module} by hand. {@link #hud()} is fully
 * wired: every one of the position editor's 22 targets comes from a feature's spec, and
 * {@code HudPositionSync} derives its fallback positions from the same declarations.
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
     * The feature's own config block, or {@code null} when it has no persisted state.
     *
     * <p>Returning a dedicated object instead of adding fields to {@code ModConfig} is the point:
     * Gson serialises a nested object natively, so each block can carry its own shape, its own
     * defaults and its own migration step without touching a 294-field class.
     *
     * <p>The framework writes the returned instance's fields into {@code skypocket.json} under
     * {@link #id()}. Features must therefore return a stable object (a field, not a fresh instance
     * per call) so in-place writes are observed.
     */
    default Object config() {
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
     * <p>Implementations must route the write through the config block so the panel cache
     * invalidates; {@link FeatureRegistry} wraps this call in {@code ConfigManager.touch()}, so an
     * implementation only has to store the value.
     *
     * @throws UnsupportedOperationException when the feature is not togglable
     */
    void setEnabled(boolean value);
}
