package dev.skypocket.gui.setting;

import dev.skypocket.i18n.Localization;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/**
 * A slider over [min, max]. <b>Every slider has a step</b>: a continuous one makes the value
 * unreadable (the formatted number jitters with every pixel of drag) and lets two sliders over the
 * same range behave differently for no reason. Pass one explicitly when the range's units suggest
 * it (a pixel count steps by 1, a scale factor by 0.05); otherwise the constructor derives a step
 * of about a hundredth of the range.
 */
public final class SliderSetting extends Setting {
    private final double min;
    private final double max;
    private final DoubleSupplier getter;
    private final DoubleConsumer setter;
    private DoubleConsumer restoreSetter;
    private final String format;
    private final double step;

    public SliderSetting(String label, double min, double max, DoubleSupplier getter, DoubleConsumer setter, String format) {
        this(label, min, max, getter, setter, format, defaultStep(min, max));
    }

    public SliderSetting(String label, double min, double max, DoubleSupplier getter, DoubleConsumer setter, String format, double step) {
        super(label);
        this.min = min;
        this.max = max;
        this.getter = getter;
        this.setter = touch(setter);
        this.restoreSetter = this.setter;
        this.format = format;
        this.step = step;
    }

    @Override public int height() { return rowHeight(); }

    public double min() { return min; }

    public double max() { return max; }

    public double step() { return step; }

    public String format() { return format; }

    public double value() { return getter.getAsDouble(); }

    /** The row text, exactly as the widget composed it. */
    public String display() {
        return Localization.tr(label) + ": " + String.format(format, value());
    }

    /** A manual edit may have side effects on other controls that reset must skip. */
    public SliderSetting restoreWith(DoubleConsumer setter) {
        restoreSetter = touch(setter);
        return this;
    }

    /** A factory value may be between UI steps. Preserve it exactly. */
    void restoreValue(double value) {
        restoreSetter.accept(value);
    }

    /** Clamps, snaps to the step and writes. */
    public void setValue(double v) {
        double clamped = Math.max(min, Math.min(max, v));
        if (step > 0) {
            clamped = Math.round(clamped / step) * step;
            clamped = Math.max(min, Math.min(max, clamped));
        }
        setter.accept(clamped);
    }

    /**
     * A step of about a hundredth of the range, rounded down to a whole number of decimals - so a
     * 0-200 slider steps by 1 and a 0-1 slider by 0.01, and no slider is ever continuous.
     */
    private static double defaultStep(double min, double max) {
        double range = Math.abs(max - min);
        if (!(range > 0.0) || !Double.isFinite(range)) {
            return 1.0;
        }
        return Math.max(1.0e-4, Math.pow(10.0, Math.floor(Math.log10(range / 100.0))));
    }
}
