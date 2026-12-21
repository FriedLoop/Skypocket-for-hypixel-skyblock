package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.widget.SwitchIndicator;
import dev.skypocket.render.font.AtlasText.Ink;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.font.FontWeight;
import dev.skypocket.render.gui.GuiCardMasks;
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
import java.util.Set;

import static dev.skypocket.gui.PanelGeometry.CARD_BTN_H;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_W;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_X;
import static dev.skypocket.gui.PanelGeometry.CARD_BTN_Y;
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
import static dev.skypocket.gui.PanelGeometry.ICON_SIZE;
import dev.skypocket.util.GuiMetrics;

/** One module card in the v2 homepage grid. */
final class ModuleCard extends Control {
    private static final int COMPACT_TITLE_X = 70;
    private static final int GEAR_X = 218;
    private final CardLayout layout;
    private final SwitchIndicator indicator;
    private Caption caption;
    private final Feature feature;
    private final Runnable open;
    private final Runnable toggle;
    ModuleCard(Feature feature, CardLayout layout, Runnable open, Runnable toggle, Style style,
               WidgetPalette palette) {
        super(style, palette);
        this.feature = feature;
        this.layout = layout;
        this.indicator = layout == CardLayout.COMPACT ? new SwitchIndicator() : null;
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
        if (inside(x, y, layout.toggleX, layout.toggleY, layout.toggleWidth, layout.toggleHeight)) {
            boolean before = feature.isEnabled();
            toggle.run();
            if (indicator != null) indicator.change(before, feature.isEnabled(), motionEnabled());
            return true;
        }
        if (feature.hasSettings() && inside(x, y, 0, 0, CARD_W, layout.height)) open.run();
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        pressed = false;
        return true;
    }

    boolean warningAt(float x, float y) {
        return warningActive() && inside(x - ancestorOffsetX(), y - ancestorOffsetY(),
                layout.warningX, layout.warningY, CARD_WARN_SIZE, CARD_WARN_SIZE);
    }

    String warningTooltip() { return feature.warningTooltip(); }

    @Override
    public boolean dynamicOverlay() {
        return warningActive() || (indicator != null && indicator.animating(motionEnabled()));
    }

    private static boolean motionEnabled() {
        return ConfigManager.get().clickGuiAnimDuration > 0;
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
        // The cached card already contains its resting controls. Once the pointer leaves,
        // only the moving track/knob and the live warning can differ from that base.
        if (overlayPaint() && !hovered) {
            if (indicator != null && indicator.animating(motionEnabled())) paintSwitch(painter);
            paintWarning(painter);
            return;
        }
        McUiPainter mc = (McUiPainter) painter;
        // Hover is live state and must not be baked. The static layer is recorded with
        // neutralPaint on, so reading the flag unconditionally would freeze whichever card the
        // cursor happened to be over into the cached texture - showing a highlight that never
        // clears, and a second one when something else becomes hovered.
        boolean live = hovered && !neutralPaint();
        int cardColor = live ? ClickGuiStyle.cardHover() : ClickGuiStyle.card();
        int cardRadius = GuiMetrics.current().cardRadius();
        if (!GuiCardMasks.draw(mc.graphics(), Math.round(bounds().x()), Math.round(bounds().y()),
                Math.round(bounds().width()), Math.round(bounds().height()), cardRadius, cardColor)) {
            painter.shadow(bounds(), cardRadius);
            // The second fill seals the antialiased edge against the shadow.
            painter.fillRounded(bounds(), cardRadius, cardColor);
            painter.fillRounded(bounds(), cardRadius, cardColor);
        }

        boolean compact = layout == CardLayout.COMPACT;
        int iconSize = compact ? 40 : ICON_SIZE;
        Rect iconBox = new Rect(bounds().x() + (compact ? 16 : CARD_PAD),
                bounds().y() + (compact ? (layout.height - iconSize) / 2f : CARD_PAD), iconSize, iconSize);
        // Atlas first, then a per-module texture if one was dropped in, then the letter tile. The
        // atlas covers every module that ships an icon, so the middle step only runs for a module
        // someone added with its own artwork - see ModuleIcon.texture.
        if (!ModuleIcons.paint(painter, feature.id(), iconBox, ClickGuiStyle.text())) {
            Identifier tex = ModuleIcon.texture(feature.id());
            if (!Minecraft.getInstance().getResourceManager().getResourceStack(tex).isEmpty()) {
                mc.graphics().blit(RenderPipelines.GUI_TEXTURED, tex,
                        (int) iconBox.x(), (int) iconBox.y(), 0, 0,
                        iconSize, iconSize, iconSize, iconSize);
            } else {
                // Neither the atlas nor a per-module texture: a letter tile, so a newly added module
                // is still identifiable before anyone gives it an icon.
                painter.fill(iconBox, ClickGuiStyle.accent());
                String letter = feature.name().isEmpty() ? "?" : feature.name().substring(0, 1);
                painter.text(letter,
                        iconBox.x() + (iconSize - painter.textWidth(letter)) / 2f,
                        iconBox.y() + (iconSize - painter.lineHeight()) / 2f,
                        ClickGuiStyle.text());
            }
        }

        paintName(painter, cardColor, compact);
        if (compact) paintCompactControls(painter, live);
        else paintStandardControls(painter, live);

        paintWarning(painter);
    }

    private void paintWarning(UiPainter painter) {
        if (!neutralPaint() && warningActive()) {
            Rect warnBox = new Rect(bounds().x() + layout.warningX, bounds().y() + layout.warningY,
                    CARD_WARN_SIZE, CARD_WARN_SIZE);
            IconAtlas.paint(painter, IconAtlas.Icon.CIRCLE_EXCLAMATION, warnBox, ClickGuiStyle.tagWip());
        }
    }

    record Badge(FeatureTags.Tag tag, float x, int rowY, float width, float textOffset, float scale,
                 int capTop, int capHeight) {
        // Match McUiPainter.surface: round the design origin, then snap BOTH edges to pixels.
        // Leave any odd spare pixel below the capitals, independent of title wrapping.
        float textY(int top, float factor) {
            int first = Math.round(top * factor);
            int height = Math.round((top + CARD_TAG_H) * factor) - first;
            return (first + (height - capHeight) / 2 - capTop) / factor;
        }
    }

    /** Only relative positions and font measurements survive scrolling, never the live tint. */
    record Caption(String name, Category category, boolean skyBlock, boolean wip,
                   Set<FeatureTag> functions, float factor,
                   float lineHeight, List<String> lines, float scale, float top, List<Badge> badges,
                   float tagY) {}

    @FunctionalInterface
    interface Measure {
        float width(String text, float scale);
    }

    @FunctionalInterface
    interface BadgeInk {
        Ink measure(String text, float scale);
    }

    private static final Measure FONT = ClickGuiFonts::widthScaled;
    private static final BadgeInk TAG_INK =
            (text, scale) -> ClickGuiFonts.inkScaled(text, scale, FontWeight.MEDIUM);

    Caption caption(float factor, float lineHeight, Measure measure, BadgeInk inkFor) {
        String name = feature.name();
        if (caption != null && caption.name.equals(name) && caption.category == feature.category()
                && caption.skyBlock == feature.skyBlockOnly() && caption.wip == feature.wip()
                && caption.functions.equals(feature.functionalTags())
                && caption.factor == factor && caption.lineHeight == lineHeight) return caption;

        boolean compact = layout == CardLayout.COMPACT;
        List<FeatureTags.Tag> tags = FeatureTags.of(feature);
        int gap = compact ? 6 : CARD_TAG_ROW_GAP;
        int budget = compact || tags.isEmpty() ? CARD_TITLE_MAX_LINES : CARD_TITLE_MAX_LINES_WITH_TAGS;
        float available = compact ? GEAR_X - COMPACT_TITLE_X - 6 : CARD_TITLE_MAX_W;
        float scale = compact ? 0.94f : 1f;
        List<String> lines = wrap(name, available, scale, budget, measure);
        if (compact && lines.size() > 2) {
            scale = 0.83f;
            lines = wrap(name, available, scale, budget, measure);
        }
        float titleHeight = lines.size() * lineHeight * scale;
        float x = compact ? COMPACT_TITLE_X : CARD_TITLE_X;
        var badges = layoutBadges(tags, x, available, factor, inkFor);
        float blockHeight = titleHeight + (badges.isEmpty() ? 0 : gap + badges.getLast().rowY + CARD_TAG_H);
        float center = compact ? layout.height / 2f : CARD_PAD + ICON_SIZE / 2f;
        float top = center - blockHeight / 2f;
        caption = new Caption(name, feature.category(), feature.skyBlockOnly(), feature.wip(),
                feature.functionalTags(), factor, lineHeight, lines, scale, top, badges, top + titleHeight + gap);
        return caption;
    }

    /** Fit the row once per caption, reserving the same right edge as the title. */
    private static List<Badge> layoutBadges(List<FeatureTags.Tag> tags, float x, float available,
                                            float factor, BadgeInk inkFor) {
        if (tags.isEmpty()) return List.of();
        int count = tags.size();
        Ink[] inks = new Ink[count];
        float scale = CARD_TAG_SCALE;
        int gap = CARD_TAG_GAP;
        int pad = CARD_TAG_PAD_X;
        while (true) {
            int textWidth = 0;
            for (int i = 0; i < count; i++) {
                Ink ink = inks[i] = inkFor.measure(tags.get(i).text(), scale);
                textWidth += Math.ceil(ink.right() - ink.left());
            }
            if (textWidth + 2 * pad * count + gap * (count - 1) <= available) break;
            gap = 2;
            pad = Math.min(pad, (int) (available - textWidth - gap * (count - 1)) / (2 * count));
            if (pad >= 2) break;
            pad = 2;
            if (scale <= 0.60f) break;
            scale = Math.max(0.60f, scale - 0.04f);
        }
        // At the minimum readable size, wrap additional capabilities instead of covering controls.
        // Flat capitals share a baseline. Curved letters can extend beyond the cap line
        // by a raster pixel, so use each label's ink for horizontal placement only.
        Ink cap = inkFor.measure("H", scale);
        int capTop = Math.round(cap.top() * factor);
        int capHeight = Math.round(cap.bottom() * factor) - capTop;
        float start = x;
        int rowY = 0;
        var badges = new java.util.ArrayList<Badge>(count);
        for (int i = 0; i < count; i++) {
            Ink ink = inks[i];
            float width = (float) Math.ceil(ink.right() - ink.left()) + 2 * pad;
            if (x > start && x + width > start + available) {
                x = start;
                rowY += CARD_TAG_H + 2;
            }
            badges.add(new Badge(tags.get(i), x, rowY, width, pad - ink.left(), scale, capTop, capHeight));
            x += width + gap;
        }
        return List.copyOf(badges);
    }

    Badge badgeAt(float x, float y) {
        if (caption == null) return null;
        float localY = y - ancestorOffsetY() - Math.round(bounds().y() + caption.tagY);
        if (localY < 0) return null;
        float localX = x - visualX();
        for (Badge badge : caption.badges) {
            if (localY >= badge.rowY && localY < badge.rowY + CARD_TAG_H
                    && localX >= badge.x && localX < badge.x + badge.width) return badge;
        }
        return null;
    }

    private static List<String> wrap(String text, float available, float scale, int budget, Measure measure) {
        return TextWrap.wrap(text, available, s -> (int) measure.width(s, scale), budget);
    }

    private void paintName(UiPainter painter, int cardColor, boolean compact) {
        Caption c = caption(ClickGuiFonts.deviceFactor(), painter.lineHeight(), FONT, TAG_INK);
        float x = bounds().x() + (compact ? COMPACT_TITLE_X : CARD_TITLE_X);
        float y = bounds().y() + c.top;
        for (String line : c.lines) {
            if (compact) painter.textScaled(line, x, y, ClickGuiStyle.text(), c.scale);
            else painter.text(line, x, y, ClickGuiStyle.text());
            y += c.lineHeight * c.scale;
        }
        int firstY = Math.round(bounds().y() + c.tagY);
        for (Badge badge : c.badges) {
            int tagY = firstY + badge.rowY;
            float tagX = bounds().x() + badge.x;
            int color = badge.tag.color();
            painter.surface(new Rect(tagX, tagY, badge.width, CARD_TAG_H), CARD_TAG_RADIUS, cardColor, color);
            painter.textWeighted(badge.tag.text(), tagX + badge.textOffset,
                    badge.textY(tagY, c.factor),
                    color, badge.scale, TextWeight.MEDIUM);
        }
    }

    private void paintCompactControls(UiPainter painter, boolean live) {
        float center = bounds().y() + layout.height / 2f;
        if (feature.hasSettings()) {
            IconAtlas.paint(painter, IconAtlas.Icon.GEAR,
                    new Rect(bounds().x() + GEAR_X, center - 10, 20, 20),
                    live ? palette.text() : palette.muted());
        }
        paintSwitch(painter);
    }

    private void paintSwitch(UiPainter painter) {
        indicator.paint(painter, palette, bounds().x() + layout.toggleX,
                bounds().y() + layout.height / 2f, layout.toggleWidth,
                feature.isEnabled(), neutralPaint(), motionEnabled());
    }

    private void paintStandardControls(UiPainter painter, boolean live) {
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
    }
}
