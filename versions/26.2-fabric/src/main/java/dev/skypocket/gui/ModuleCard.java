package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.font.FontWeight;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.mc.McUiPainter;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.TextWrap;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.ui.widget.WidgetPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.List;

import static dev.skypocket.gui.PanelGeometry.CARD_BTN_H;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_W;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_X;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_Y;
import static dev.skypocket.gui.PanelGeometry.CARD_H;
import static dev.skypocket.gui.PanelGeometry.CARD_PAD;
import static dev.skypocket.gui.PanelGeometry.CARD_STATUS_H;
import static dev.skypocket.gui.PanelGeometry.CARD_STATUS_W;
import static dev.skypocket.gui.PanelGeometry.CARD_STATUS_X;
import static dev.skypocket.gui.PanelGeometry.CARD_STATUS_Y;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_GAP;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_H;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_PAD_X;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_RADIUS;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_ROW_GAP;
import static dev.skypocket.gui.PanelGeometry.CARD_TAG_SCALE;
import static dev.skypocket.gui.PanelGeometry.CARD_TITLE_MAX_LINES;
import static dev.skypocket.gui.PanelGeometry.CARD_TITLE_MAX_LINES_WITH_TAGS;
import static dev.skypocket.gui.PanelGeometry.CARD_TITLE_MAX_W;
import static dev.skypocket.gui.PanelGeometry.CARD_TITLE_X;
import static dev.skypocket.gui.PanelGeometry.CARD_W;
import static dev.skypocket.gui.PanelGeometry.CARD_WARN_SIZE;
import static dev.skypocket.gui.PanelGeometry.CARD_WARN_X;
import static dev.skypocket.gui.PanelGeometry.CARD_WARN_Y;
import static dev.skypocket.gui.PanelGeometry.ICON_SIZE;
import dev.skypocket.util.GuiMetrics;

/** One module card in the v2 homepage grid. */
final class ModuleCard extends Control {
    private final Feature feature;
    private final Runnable open;
    private final Runnable toggle;
    /** Whether the pointer is currently over the warning badge (live hover state). */
    private boolean warningHovered;

    ModuleCard(Feature feature, Runnable open, Runnable toggle, Style style,
               WidgetPalette palette) {
        super(style, palette);
        this.feature = feature;
        this.open = open;
        this.toggle = toggle;
    }

    Feature feature() {
        return feature;
    }

    @Override
    public boolean focusable() {
        return false;
    }

    @Override
    protected void activate() {
        // Pointer handling decides between opening and toggling.
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        if (!event.isLeft()) {
            return true;
        }
        float x = event.x() - ancestorOffsetX();
        float y = event.y() - ancestorOffsetY();
        if (inside(x, y, CARD_STATUS_X, CARD_STATUS_Y, CARD_STATUS_W, CARD_STATUS_H)) {
            toggle.run();
            return true;
        }
        boolean configurable = feature.hasSettings();
        if (!configurable) {
            return true;
        }
        if (inside(x, y, CARD_BTN_X, CARD_BTN_Y, CARD_BTN_W, CARD_BTN_H)
                || inside(x, y, 0, 0, CARD_W, CARD_H)) {
            open.run();
            return true;
        }
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        pressed = false;
        return true;
    }

    @Override
    public boolean onPointerMove(PointerEvent event) {
        if (!warningActive()) {
            warningHovered = false;
            return false;
        }
        float x = event.x() - ancestorOffsetX();
        float y = event.y() - ancestorOffsetY();
        warningHovered = inside(x, y, CARD_WARN_X, CARD_WARN_Y, CARD_WARN_SIZE, CARD_WARN_SIZE);
        return false;
    }

    @Override
    public void onHoverChanged(boolean hovered) {
        super.onHoverChanged(hovered);
        if (!hovered) {
            warningHovered = false;
        }
    }

    @Override
    public boolean dynamicOverlay() {
        // The warning is live runtime state, not config, so it must not be baked into the page
        // cache. While it is visible the dynamic pass repaints this card with its badge and
        // tooltip on top of the cached page.
        return warningActive();
    }

    private boolean warningActive() {
        return feature.warningVisible();
    }

    private boolean inside(float x, float y, float rx, float ry, float rw, float rh) {
        float lx = x - bounds().x();
        float ly = y - bounds().y();
        return lx >= rx && lx < rx + rw && ly >= ry && ly < ry + rh;
    }

    @Override
    public void paint(UiPainter painter) {
        McUiPainter mc = (McUiPainter) painter;
        // Hover is live state and must not be baked. The static layer is recorded with
        // neutralPaint on, so reading the flag unconditionally would freeze whichever card the
        // cursor happened to be over into the cached texture - showing a highlight that never
        // clears, and a second one when something else becomes hovered.
        boolean live = hovered && !neutralPaint();
        int cardColor = live ? ClickGuiStyle.cardHover() : ClickGuiStyle.card();
        int cardRadius = GuiMetrics.current().cardRadius();
        painter.shadow(bounds(), cardRadius);
        // Close the antialiased mask edge so the shadow cannot show as a dark 1px line.
        painter.fillRounded(bounds(), cardRadius, cardColor);
        painter.fillRounded(bounds(), cardRadius, cardColor);

        Rect iconBox = new Rect(bounds().x() + CARD_PAD, bounds().y() + CARD_PAD,
                ICON_SIZE, ICON_SIZE);
        // Atlas first, then a per-module texture if one was dropped in, then the letter tile. The
        // atlas covers every module that ships an icon, so the middle step only runs for a module
        // someone added with its own artwork - see ModuleIcon.texture.
        if (!ModuleIcons.paint(painter, feature.id(), iconBox, ClickGuiStyle.text())) {
            Identifier tex = ModuleIcon.texture(feature.id());
            if (!Minecraft.getInstance().getResourceManager().getResourceStack(tex).isEmpty()) {
                mc.graphics().blit(RenderPipelines.GUI_TEXTURED, tex,
                        (int) iconBox.x(), (int) iconBox.y(), 0, 0,
                        ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
            } else {
                // Neither the atlas nor a per-module texture: a letter tile, so a newly added module
                // is still identifiable before anyone gives it an icon.
                painter.fill(iconBox, ClickGuiStyle.accent());
                String letter = feature.name().isEmpty() ? "?" : feature.name().substring(0, 1);
                painter.text(letter,
                        iconBox.x() + (ICON_SIZE - painter.textWidth(letter)) / 2f,
                        iconBox.y() + (ICON_SIZE - painter.lineHeight()) / 2f,
                        ClickGuiStyle.text());
            }
        }

        // Tags sit on their own row under the title, not beside it: three of them would take more
        // than half the title column and leave the name unreadable. On their own row the title keeps
        // the full card width and the tags cost only vertical space.
        //
        // The title and the tag row are one block centred on the icon's vertical midpoint, so the
        // name reads as belonging to the artwork rather than floating above it.
        //
        // The height comes from the lines actually wrapped, not from the line budget: a one-line
        // name that reserved two would leave a 20px hole between itself and the tags, and the block
        // would no longer look like one unit.
        List<FeatureTags.Tag> tags = FeatureTags.of(feature);
        int lineBudget = tags.isEmpty() ? CARD_TITLE_MAX_LINES : CARD_TITLE_MAX_LINES_WITH_TAGS;
        // Wrapped rather than truncated: a title that does not fit the column continues on the next
        // line, so the reader still sees the whole name.
        List<String> titleLines = wrapTitle(feature.name(), CARD_TITLE_MAX_W, lineBudget);
        float lineHeight = painter.lineHeight();
        float tagBlock = tags.isEmpty() ? 0f : CARD_TAG_ROW_GAP + CARD_TAG_H;
        float blockHeight = titleLines.size() * lineHeight + tagBlock;
        // Absolute: bounds().y() is included here so the two callers below do not add it again.
        float blockTop = bounds().y() + CARD_PAD + ICON_SIZE / 2f - blockHeight / 2f;

        float titleY = blockTop;
        for (String line : titleLines) {
            painter.text(line, bounds().x() + CARD_TITLE_X, titleY, ClickGuiStyle.text());
            titleY += lineHeight;
        }
        paintTags(painter, tags, blockTop + titleLines.size() * lineHeight + CARD_TAG_ROW_GAP,
                cardColor);

        float btnX = bounds().x() + CARD_BTN_X;
        float btnY = bounds().y() + CARD_BTN_Y;
        boolean configurable = feature.hasSettings();
        String options = dev.skypocket.i18n.Localization.tr(configurable ? "设置" : "无设置");
        if (configurable) {
            painter.surface(new Rect(btnX, btnY, CARD_BTN_W, CARD_BTN_H),
                    ClickGuiStyle.controlRadius(),
                    live ? ClickGuiStyle.buttonHover() : ClickGuiStyle.button(), 0);
        } else {
            painter.surface(new Rect(btnX, btnY, CARD_BTN_W, CARD_BTN_H),
                    ClickGuiStyle.controlRadius(), ClickGuiStyle.disabled(), 0);
        }
        painter.text(options, btnX + (CARD_BTN_W - painter.textWidth(options)) / 2f,
                btnY + 9f, configurable ? ClickGuiStyle.text() : ClickGuiStyle.disabledText());

        float stX = bounds().x() + CARD_STATUS_X;
        float stY = bounds().y() + CARD_STATUS_Y;
        painter.surface(new Rect(stX, stY, CARD_STATUS_W, CARD_STATUS_H),
                ClickGuiStyle.controlRadius(),
                feature.isEnabled() ? ClickGuiStyle.switchOn() : ClickGuiStyle.switchOff(), 0);
        String status = feature.isEnabled() ? "ENABLED" : "DISABLED";
        painter.text(status, stX + (CARD_STATUS_W - painter.textWidth(status)) / 2f,
                stY + 7f, feature.isEnabled() ? ClickGuiStyle.text() : ClickGuiStyle.textMuted());

        // The warning badge is drawn only in the live pass: the static bake has neutralPaint on,
        // and baking a transient warning into the cached page would leave it stuck there after
        // the widget is enabled. dynamicOverlay() makes sure the live pass repaints this card.
        if (warningActive() && !neutralPaint()) {
            Rect warnBox = new Rect(bounds().x() + CARD_WARN_X, bounds().y() + CARD_WARN_Y,
                    CARD_WARN_SIZE, CARD_WARN_SIZE);
            IconAtlas.paint(painter, IconAtlas.Icon.CIRCLE_EXCLAMATION, warnBox,
                    ClickGuiStyle.tagWip());
            if (warningHovered) {
                paintWarningTooltip(painter);
            }
        }
    }

    /** A small rounded tooltip below the warning badge, wrapping the hint to the card width. */
    private void paintWarningTooltip(UiPainter painter) {
        String text = feature.warningTooltip();
        if (text == null || text.isEmpty()) {
            return;
        }
        float scale = 0.82f;
        float maxW = CARD_W - CARD_PAD * 2f;
        List<String> lines = TextWrap.wrap(text, maxW / scale, ClickGuiFonts::width);
        if (lines.isEmpty()) {
            return;
        }
        float lineH = Math.max(12f, ClickGuiFonts.lineHeight() * scale);
        float lineGap = 1f;
        float padX = 8f;
        float padY = 6f;
        float textW = 0f;
        for (String line : lines) {
            textW = Math.max(textW, ClickGuiFonts.width(line) * scale);
        }
        float boxW = Math.min(maxW, textW) + padX * 2f;
        float boxH = lines.size() * lineH
                + Math.max(0, lines.size() - 1) * lineGap + padY * 2f;
        float x = bounds().x() + CARD_W - CARD_PAD - boxW;
        float y = bounds().y() + CARD_WARN_Y + CARD_WARN_SIZE + 6f;
        painter.surface(new Rect(x, y, boxW, boxH), ClickGuiStyle.controlRadius(),
                ClickGuiStyle.field(), ClickGuiStyle.button());
        float ty = y + padY;
        for (String line : lines) {
            painter.textScaled(line, x + padX, ty, ClickGuiStyle.text(), scale);
            ty += lineH + lineGap;
        }
    }

    /**
     * The card's title, wrapped to the space the card actually has.
     *
     * <p>This replaced an ellipsis truncation. Truncation made a long name indistinguishable from a
     * short one - "Bottomless Cylinder (Side)" and "Bottomless Cylinder (Sid..." are the same string to
     * a reader - and the card has the vertical room for it: the title block is centred on the icon
     * and, at {@link dev.skypocket.render.font.ClickGuiFonts#lineHeight()} = 18, is 54px tall either as
     * three lines or as two plus the tag row. The longest shipped name needs three, so that is the
     * budget ({@link PanelGeometry#CARD_TITLE_MAX_LINES}) and only a longer name falls back to an
     * ellipsis.
     *
     * <p>The break rules live in {@link TextWrap}, which is pure string arithmetic and therefore
     * testable; this method only supplies the font's width function and the budget.
     */
    private static List<String> wrapTitle(String text, float maxWidth, int maxLines) {
        return TextWrap.wrap(text, maxWidth, ClickGuiFonts::width, maxLines);
    }

    /**
     * Paints the tag row left to right from the title's column.
     *
     * <p>Each tag is a hollow pill sized to its text: a one-design-unit ring in the tag's colour
     * with the label centred inside.
     *
     * <p>The ring is drawn as two rounded fills - the tag colour outside, the card colour inside -
     * rather than through {@code strokeRounded}. That matters for how it looks: {@code strokeRounded}
     * reaches {@code GuiPixels.strokeRoundedRect}, which builds the outline from whole-pixel rows and
     * floors the corner arc's inset per row, so its edges carry no fractional coverage and read as
     * staircases. Both fills here go through {@code fillRoundedDevice}, which blits the pre-baked
     * anti-aliased corner mask, so the ring is smooth on both its outer and inner edge. The interior
     * is painted in the card's own colour, which is exact because the card behind it is a flat fill.
     *
     * @param rowY      the row's top edge, in screen units; the caller derives it from the centred block
     * @param cardColor the colour to paint the ring's interior with, so the tag reads as hollow
     */
    private void paintTags(UiPainter painter, List<FeatureTags.Tag> tags, float rowY,
                           int cardColor) {
        if (tags.isEmpty()) {
            return;
        }
        float x = bounds().x() + CARD_TITLE_X;
        float y = rowY;
        // The scale shrinks both the glyphs and their advance, so the measured width is the
        // unscaled width multiplied by the same factor. Measured at the same weight it is drawn at,
        // so the ring hugs the text whatever the global weight setting is.
        float lineHeight = painter.lineHeight() * CARD_TAG_SCALE;
        for (FeatureTags.Tag tag : tags) {
            float textWidth = ClickGuiFonts.widthWeighted(tag.text(), FontWeight.MEDIUM)
                    * CARD_TAG_SCALE;
            float tagWidth = textWidth + CARD_TAG_PAD_X * 2f;
            Rect box = new Rect(x, y, tagWidth, CARD_TAG_H);
            painter.surface(box, CARD_TAG_RADIUS, cardColor, tag.color());
            painter.textWeighted(tag.text(),
                    x + CARD_TAG_PAD_X,
                    y + (CARD_TAG_H - lineHeight) / 2f,
                    tag.color(), CARD_TAG_SCALE, TextWeight.MEDIUM);
            x += tagWidth + CARD_TAG_GAP;
        }
    }
}
