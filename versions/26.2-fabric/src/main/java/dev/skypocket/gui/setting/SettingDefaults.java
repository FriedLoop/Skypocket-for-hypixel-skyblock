package dev.skypocket.gui.setting;

import dev.skypocket.SkyPocketLog;
import dev.skypocket.config.ModConfig;
import dev.skypocket.i18n.Localization;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** A reset plan built from the rows actually supplied to a page, including a filtered HUD popup. */
public final class SettingDefaults {
    private final List<Setting> actions = new ArrayList<>();
    private boolean shared;

    public SettingDefaults(List<Setting> rows) {
        collect(rows);
    }

    private void collect(List<Setting> rows) {
        for (Setting row : rows) {
            if (row.preserve) continue;
            if (row.restore != null) {
                actions.add(row);
                shared |= row.shared;
            }
            // Visibility is mode-dependent. Hidden variants still belong to this page.
            if (row instanceof GroupSetting group) collect(group.children());
        }
    }

    public boolean available() { return !actions.isEmpty(); }

    public boolean shared() { return shared; }

    public void restore() {
        for (Setting row : actions) row.restore.run();
    }

    public boolean modified() {
        return actions.stream().anyMatch(row -> row.modified != null && row.modified.getAsBoolean());
    }

    /**
     * Run the same declaration against an isolated factory config once during registration.
     * Capture only scalar defaults, in UI units. Never swap ConfigManager's live instance.
     */
    public static List<Setting> build(ModConfig live, Function<ModConfig, List<Setting>> factory) {
        List<Setting> rows = factory.apply(live);
        if (rows.isEmpty()) return rows;
        try {
            bind(rows, factory.apply(new ModConfig()));
        } catch (RuntimeException failure) {
            // A partially bound tree is unsafe even if a popup takes just one of its children.
            disable(rows);
            SkyPocketLog.of("settings").warn("Disabled reset for inconsistent settings", failure);
        }
        return rows;
    }

    private static void disable(List<Setting> rows) {
        for (Setting row : rows) {
            row.restore = null;
            row.modified = null;
            row.factoryValue = null;
            if (row instanceof GroupSetting group) disable(group.children());
        }
    }

    private static void bind(List<Setting> rows, List<Setting> defaults) {
        if (rows.size() != defaults.size()) {
            throw new IllegalArgumentException("Settings structure depends on config; use visibleWhen");
        }
        for (int i = 0; i < rows.size(); i++) {
            Setting row = rows.get(i);
            Setting source = defaults.get(i);
            if (row.getClass() != source.getClass() || !Objects.equals(row.label(), source.label())) {
                throw new IllegalArgumentException("Mismatched default for " + row.label());
            }
            if (row.preserve) continue;
            switch (row) {
                case BooleanSetting b -> bindValue(b, b::value, b::restoreValue, ((BooleanSetting) source).value());
                case SliderSetting s -> bindValue(s, s::value, s::restoreValue, ((SliderSetting) source).value());
                case ColorSetting c -> bindValue(c, c::value, c::setValue, ((ColorSetting) source).value());
                case ChoiceSetting c -> bindValue(c, c::selected, c::select, ((ChoiceSetting) source).selected());
                case SoundSetting s -> bindValue(s, s::value, s::select, ((SoundSetting) source).value());
                case DropdownSetting d -> bindValue(d, d::value, d::restoreValue, ((DropdownSetting) source).value());
                case TextFieldSetting t -> bindValue(t, t::value, t::setValue, ((TextFieldSetting) source).value());
                case GroupSetting g -> {
                    GroupSetting other = (GroupSetting) source;
                    if (g.hasSwitch() != other.hasSwitch()) {
                        throw new IllegalArgumentException("Mismatched switch for " + g.label());
                    }
                    if (g.hasSwitch()) bindValue(g, g::switchValue, g::restoreValue, other.switchValue());
                    bind(g.children(), other.children());
                }
                // Headers and actions are inert. Custom widgets opt in via onReset.
                default -> { }
            }
        }
    }

    /** A shared field or preset selector is never an independent edit. */
    public static boolean independent(Setting row) {
        return row.modified != null && row.restore != null && !row.shared && !row.preserve
                && row.factoryValue != null && !(row instanceof GroupSetting)
                && (!(row instanceof ChoiceSetting choice) || (int) row.factoryValue < choice.options().size())
                && (!(row instanceof DropdownSetting dropdown) || dropdown.independent());
    }

    public static boolean canRestore(Setting row) {
        return independent(row) && row.modified.getAsBoolean();
    }

    public static boolean restoreOne(Setting row) {
        if (!canRestore(row) || !row.isVisible()) return false;
        try {
            row.restore.run();
            return !row.modified.getAsBoolean();
        } catch (RuntimeException failure) {
            SkyPocketLog.of("settings").warn("Could not reset " + row.label(), failure);
            return false;
        }
    }

    public static String defaultText(Setting row) {
        if (!canRestore(row)) return null;
        Object value = row.factoryValue;
        return switch (row) {
            case BooleanSetting b -> Localization.tr((boolean) value ? "启用" : "禁用");
            case SliderSetting s -> String.format(s.format(), value);
            case ColorSetting c -> (int) value >>> 24 == 255
                    ? String.format("#%06X", (int) value & 0xFFFFFF) : String.format("#%08X", value);
            case ChoiceSetting c -> Localization.tr(c.options().get((int) value));
            case SoundSetting s -> (String) value;
            case DropdownSetting d -> Localization.tr((String) value);
            case TextFieldSetting t -> value.toString().isEmpty() ? Localization.tr("空文本") : value.toString();
            default -> null;
        };
    }

    private static <T> void bindValue(Setting row, Supplier<T> read, Consumer<T> write, T value) {
        row.factoryValue = value;
        row.modified = () -> !Objects.equals(read.get(), value);
        row.restore = () -> {
            // Read at execution time: applying a preset can already have restored later sliders.
            if (row.modified.getAsBoolean()) write.accept(value);
        };
    }
}
