package dev.skypocket.ui.widget;

import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** A labelled on/off switch. */
public final class Switch extends Control {
    private final SwitchIndicator indicator = new SwitchIndicator();
    private BooleanSupplier motion = () -> true;

    private final String label;
    private final BooleanSupplier value;
    private final Consumer<Boolean> onChange;

    public Switch animateWhen(BooleanSupplier enabled) {
        motion = Objects.requireNonNull(enabled);
        return this;
    }

    @Override
    public boolean dynamicOverlay() {
        return indicator.animating(motion.getAsBoolean());
    }

    public Switch(String label, BooleanSupplier value, Consumer<Boolean> onChange, Style style,
                  WidgetPalette palette) {
        super(style, palette);
        this.label = Objects.requireNonNull(label);
        this.value = Objects.requireNonNull(value);
        this.onChange = Objects.requireNonNull(onChange);
    }

    @Override
    protected void activate() {
        boolean before = value.getAsBoolean();
        onChange.accept(!before);
        boolean after = value.getAsBoolean();
        indicator.change(before, after, motion.getAsBoolean());
        if (before != after) emitClick();
    }

    @Override
    public void paint(UiPainter painter) {
        paintRowBackground(painter);
        paintFocus(painter);
        boolean on = value.getAsBoolean();
        indicator.paint(painter, palette, bounds().right() - 62f, bounds().y() + bounds().height() / 2f,
                54f, on, neutralPaint(), motion.getAsBoolean());
        painter.text(label, bounds().x() + 11f,
                bounds().y() + (bounds().height() - painter.lineHeight()) / 2f,
                on || liveHover() ? palette.text() : palette.muted());
    }
}
