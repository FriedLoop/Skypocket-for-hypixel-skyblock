package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.i18n.Localization;
import dev.skypocket.ui.Box;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.ui.widget.WidgetPalette;

import static dev.skypocket.gui.PanelGeometry.SIDEBAR_ITEM_H;
import static dev.skypocket.gui.PanelGeometry.SIDEBAR_W;

/** One category row in the v2 homepage sidebar. */
final class SidebarRow extends Control {
    /** A label in the normal layout flow, with no input or count badge. */
    static final class Heading extends Box implements Painted {
        private static final float SCALE = 0.8f;
        private final String title;

        Heading(String title, boolean first) {
            super(Style.builder().width(SIDEBAR_W).height(first ? 34f : 46f).build());
            this.title = title;
        }

        @Override public void paint(UiPainter painter) {
            float y = bounds().bottom() - 17f - painter.lineHeight() * SCALE / 2f;
            painter.textWeighted(Localization.tr(title), bounds().x() + 25f, y,
                    ClickGuiStyle.sectionTitle(), SCALE, TextWeight.SEMIBOLD);
        }
    }

    /** Badge digits are drawn smaller than row labels so the count stays secondary. */
    private static final float BADGE_TEXT_SCALE = 0.8f;
    /** Low-opacity neutral fill: a quiet chip, not a button surface. */
    private static final int BADGE_BG_ALPHA = 0x14;
    /** Zero-match counts during a search are dimmed further and drop their background. */
    private static final int BADGE_MISS_TEXT_ALPHA = 0x66;

    private final Category category;
    private final float indent;
    private final boolean selected;
    private final Runnable action;
    private int count;
    private boolean searchActive;

    SidebarRow(Category category, float indent, boolean selected, Runnable action,
               WidgetPalette palette) {
        super(Style.builder().width(SIDEBAR_W).height(SIDEBAR_ITEM_H).build(), palette);
        this.category = category;
        this.indent = indent;
        this.selected = selected;
        this.action = action;
    }

    int count() { return count; }

    Category category() {
        return category;
    }

    /** Sets the count badge; while searching this is the number of matching modules. */
    void setCount(int count, boolean searchActive) {
        this.count = Math.max(0, count);
        this.searchActive = searchActive;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    @Override
    public boolean focusable() {
        return false;
    }

    @Override
    protected void activate() {
        action.run();
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        if (!event.isLeft()) {
            return true;
        }
        pressed = true;
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        if (event.isLeft() && pressed) {
            action.run();
        }
        pressed = false;
        return true;
    }

    @Override
    public void paint(UiPainter painter) {
        // The selected pill is drawn by ModulesPage so it can slide between rows. Keep this row's
        // hover surface inset horizontally only; no vertical padding, no accent stripe.
        //
        // Suppressed while baking: the static layer records with neutralPaint on, and a baked hover
        // surface stays in the texture forever - a row keeps a highlight the cursor left long ago.
        if (!selected && hovered && !neutralPaint()) {
            float hx = bounds().x() + 16f;
            float hw = bounds().width() - 32f;
            painter.fillRounded(new dev.skypocket.ui.Rect(hx, bounds().y(), hw,
                    bounds().height()), ClickGuiStyle.controlRadius(), ClickGuiStyle.sidebarHover());
        }

        int iconSize = PanelGeometry.SIDEBAR_ICON_SIZE;
        IconAtlas.Icon icon = category.icon();
        float iconX = bounds().x() + 25f + indent;
        if (icon != null) {
            float iconY = bounds().y() + (bounds().height() - iconSize) / 2f;
            IconAtlas.paint(painter, icon,
                    new dev.skypocket.ui.Rect(iconX, iconY, iconSize, iconSize),
                    selected ? ClickGuiStyle.text() : ClickGuiStyle.textDim());
        }
        float textX = iconX + iconSize + PanelGeometry.SIDEBAR_ICON_GAP;

        String label = Localization.tr(category.label());
        painter.text(label, textX,
                bounds().y() + (bounds().height() - painter.lineHeight()) / 2f,
                selected ? ClickGuiStyle.text() : ClickGuiStyle.textDim());

        // Count badge, right-aligned in the row. Its background is a fixed size tuned for two
        // digits ("00" plus 4px padding each side) so the badge never shifts with the value.
        String badge = count < 10 ? "0" + count : Integer.toString(count);
        boolean searchHit = searchActive && count > 0;
        boolean searchMiss = searchActive && count == 0;
        int badgeText = searchHit ? ClickGuiStyle.accent()
                : searchMiss ? withAlpha(ClickGuiStyle.textDim(), BADGE_MISS_TEXT_ALPHA)
                : ClickGuiStyle.textDim();
        float lineHeight = painter.lineHeight();
        float textLine = lineHeight * BADGE_TEXT_SCALE;
        float bgW = painter.textWidth("00") * BADGE_TEXT_SCALE + 8f;
        float bgH = textLine + 4f;
        float bgX = bounds().right() - 25f - bgW;
        float bgY = bounds().y() + (bounds().height() - bgH) / 2f;
        if (!searchMiss) {
            painter.surface(new Rect(bgX, bgY, bgW, bgH), ClickGuiStyle.controlRadius(),
                    withAlpha(ClickGuiStyle.text(), BADGE_BG_ALPHA), 0);
        }
        // Digits sit on the 7/9 baseline and have no descender, so the ink's centre is above the
        // line box's centre by lineHeight/12; shift it down so the badge padding is even top/bottom.
        float badgeTextY = bounds().y() + (bounds().height() - textLine) / 2f
                + textLine / 12f;
        float badgeTextX = bgX + (bgW - painter.textWidth(badge) * BADGE_TEXT_SCALE) / 2f;
        painter.textWeighted(badge, badgeTextX, badgeTextY, badgeText,
                BADGE_TEXT_SCALE, TextWeight.MEDIUM);
    }
}
