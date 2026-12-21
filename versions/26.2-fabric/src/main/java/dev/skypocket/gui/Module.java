package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.i18n.Localization;

import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Default {@link Feature} implementation for the Click GUI. Its settings are a
 * declarative list of {@link Setting}s; the panel lays them out automatically and
 * derives the expanded height, so there are no hand-maintained heights.
 *
 * <p>Prefer this class over implementing {@link Feature} directly for concrete
 * features: the constructor wires the enabled getter/setter and the settings list in
 * one place, which is the standard feature template used by {@code ModuleAdapter}.
 */
public final class Module implements Feature {
    private final String id;
    private final String name;
    private final Category category;
    private final Set<FeatureTag> functionalTags;
    private final BooleanSupplier enabled;
    private final Consumer<Boolean> setEnabled;
    private final List<Setting> settings;
    private boolean skyBlockOnly;
    private boolean wip;
    private BooleanSupplier warningVisible = () -> false;
    private Supplier<String> warningTooltip = () -> null;

    public Module(String id, String name, Category category, BooleanSupplier enabled, Consumer<Boolean> setEnabled, List<Setting> settings) {
        this(id, name, category, enabled, setEnabled, settings, Set.of());
    }

    public Module(String id, String name, Category category, BooleanSupplier enabled, Consumer<Boolean> setEnabled,
                  List<Setting> settings, Set<FeatureTag> functionalTags) {
        this.functionalTags = Set.copyOf(functionalTags);
        this.id = id;
        this.name = name;
        this.category = category;
        this.enabled = enabled;
        // Bump the config revision so the Click GUI panel cache re-bakes: the definitions write a
        // plain config field without saving, and the cache key contains ConfigManager.revision().
        this.setEnabled = value -> {
            setEnabled.accept(value);
            ConfigManager.touch();
        };
        this.settings = settings;
    }

    @Override public String id() {
        return id;
    }

    @Override public String name() {
        return Localization.tr(name);
    }

    @Override public String rawName() {
        return name;
    }

    @Override public Set<FeatureTag> functionalTags() {
        return functionalTags;
    }

    @Override public Category category() {
        return category;
    }

    /** Marks this module as SkyBlock-only and returns it for fluent registration. */
    public Module markSkyBlockOnly() {
        this.skyBlockOnly = true;
        return this;
    }

    @Override public boolean skyBlockOnly() {
        return skyBlockOnly;
    }

    /** Marks this module as a work in progress and returns it for fluent registration. */
    public Module markWip() {
        this.wip = true;
        return this;
    }

    @Override public boolean wip() {
        return wip;
    }

    /** Wires the live warning icon state and its tooltip text. */
    public Module warning(BooleanSupplier visible, Supplier<String> tooltip) {
        this.warningVisible = visible == null ? () -> false : visible;
        this.warningTooltip = tooltip == null ? () -> null : tooltip;
        return this;
    }

    @Override public boolean warningVisible() {
        return warningVisible.getAsBoolean();
    }

    @Override public String warningTooltip() {
        String text = warningTooltip.get();
        return text == null ? null : Localization.tr(text);
    }

    @Override public boolean isEnabled() {
        return enabled.getAsBoolean();
    }

    @Override public void setEnabled(boolean value) {
        setEnabled.accept(value);
    }

    @Override public List<Setting> settings() {
        return settings;
    }
}
