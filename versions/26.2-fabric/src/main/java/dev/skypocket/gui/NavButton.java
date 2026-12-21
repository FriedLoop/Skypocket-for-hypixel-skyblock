package dev.skypocket.gui;

import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.ui.widget.WidgetPalette;

import java.util.function.BooleanSupplier;

/**
 * A back/forward arrow in the top bar.
 *
 * <p>Extracted from {@code ModulesPage} when the navigation moved out of the page tree and into the
 * top bar: the buttons are panel furniture, not page content, so they can no longer be a private
 * inner class of a page.
 *
 * <p>Disabled arrows stay hit-testable on purpose - a click is swallowed rather than falling through
 * to whatever is behind, so the arrow does not become a hole in the bar.
 */
final class NavButton extends Control {
    private final IconAtlas.Icon icon;
    private final BooleanSupplier enabled;
    private final Runnable action;
    private final BooleanSupplier selected;

    NavButton(IconAtlas.Icon icon, BooleanSupplier enabled, Runnable action,
              WidgetPalette palette, float x, float y) {
        this(icon, enabled, action, palette, x, y, () -> false);
    }

    NavButton(IconAtlas.Icon icon, BooleanSupplier enabled, Runnable action,
              WidgetPalette palette, float x, float y, BooleanSupplier selected) {
        super(Style.builder().position(Style.Position.ABSOLUTE)
                .left(x).top(y)
                .width(PanelGeometry.NAV_SIZE).height(PanelGeometry.NAV_SIZE).build(),
                palette);
        this.selected = selected;
        this.icon = icon;
        this.enabled = enabled;
        this.action = action;
    }

    @Override
    public boolean focusable() {
        return false;
    }

    @Override
    protected void activate() {
        if (enabled.getAsBoolean()) {
            action.run();
        }
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        if (!event.isLeft() || !enabled.getAsBoolean()) {
            return true;
        }
        pressed = true;
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        if (pressed && event.isLeft() && event.x() >= bounds().x() && event.x() < bounds().right()
                && event.y() >= bounds().y() && event.y() < bounds().bottom()) {
            activate();
        }
        pressed = false;
        return true;
    }

    @Override
    public void paint(UiPainter painter) {
        boolean on = enabled.getAsBoolean();
        boolean active = on && selected.getAsBoolean();
        int fill = pressed ? palette.pressed() : hovered && on ? palette.hover()
                : active ? dev.skypocket.gui.theme.ClickGuiStyle.alpha(palette.accent(), 0x30) : palette.background();
        painter.surface(bounds(), dev.skypocket.gui.theme.ClickGuiStyle.controlRadius(), fill, 0);
        float iconSize = PanelGeometry.NAV_ICON_SIZE;
        float iconX = bounds().x() + (bounds().width() - iconSize) / 2f;
        float iconY = bounds().y() + (bounds().height() - iconSize) / 2f;
        IconAtlas.paint(painter, icon, new Rect(iconX, iconY, iconSize, iconSize),
                !on ? palette.muted() : active && !pressed ? palette.accent() : palette.text());
    }
}
