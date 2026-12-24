package dev.skypocket.hud.editor;

import dev.skypocket.gui.Feature;
import dev.skypocket.gui.SettingsPage;
import dev.skypocket.gui.ClickGuiTooltip;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.gui.ClickGuiMetrics;
import dev.skypocket.render.gui.GuiPixels;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.PreeditEvent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;


/**
 * The settings card of the HUD position editor: right-clicking an element opens the module settings
 * for that element. The body is a full UI v2 {@link SettingsPage}, so rows, dropdowns, segmented
 * choices and colour pickers look and behave exactly like the main settings pages.
 */
final class HudSettingsCard {
    private static final int WIDTH = 380;
    private static final int TITLE_H = 22;
    private static final int PAD = 6;
    private static final int HEIGHT = 280;
    private static final int MARGIN = 8;

    /**
     * Scale the card's contents are drawn at.
     *
     * <p>The HUD editor works in screen units at 1:1, but the settings controls inside this card are
     * sized for the ClickGUI design canvas. Drawing them at 1:1 made every row far too tall for its
     * text - a 52px row wrapped around 9px glyphs. The card used to compensate by shrinking only the
     * text ({@code pushScreenTextScale}), which left the geometry untouched and produced exactly that
     * mismatch.
     *
     * <p>Scaling the whole content block fixes it: a row becomes 52 × this many screen pixels and its
     * text 18 × this many, so the ratio matches the main panel. The rasterisation scale is set to the
     * same value through {@link ClickGuiMetrics#withScale}; those two must agree or the glyphs get
     * resampled and go soft.
     */
    private static final float CONTENT_SCALE = 0.5f;

    private String title = "";
    private SettingsPage page;
    private final ClickGuiTooltip tooltip = new ClickGuiTooltip();
    private int popupWidth = WIDTH;
    private int bodyH = HEIGHT - TITLE_H - PAD;
    private int screenWidth;
    private int screenHeight;

    private boolean open;
    private int x;
    private int y;
    private boolean dragging;
    private boolean refreshHover;
    private double grabX;
    private double grabY;

    boolean isOpen() {
        return open;
    }

    // ---- opening --------------------------------------------------------------------------

    void open(String title, Feature feature, String element, int left, int right, int nearY,
              int screenW, int screenH) {
        tooltip.clear();
        this.title = title;
        close();
        resize(screenW, screenH);
        page = SettingsPage.hud(feature, element, designWidth(), bodyH / CONTENT_SCALE);
        page.layout();

        this.open = true;
        refreshHover = true;
        this.dragging = false;
        int preferX = right + 24;
        this.x = preferX + width() <= screenW - MARGIN || screenW - right >= left
                ? preferX : left - width() - 24;
        this.y = nearY;
        clampPosition();
    }

    private float designWidth() {
        return Math.max(1, popupWidth - PAD * 2) / CONTENT_SCALE;
    }

    void resize(int screenW, int screenH) {
        screenWidth = screenW;
        screenHeight = screenH;
        popupWidth = Math.max(1, Math.min(WIDTH, screenW - MARGIN * 2));
        bodyH = Math.max(1, Math.min(HEIGHT, screenH - MARGIN * 2) - TITLE_H - PAD);
        if (page != null) {
            refreshHover = true;
            page.resizeHud(designWidth(), bodyH / CONTENT_SCALE);
            page.layout();
            clampPosition();
        }
    }

    void close() {
        if (page != null) {
            page.closePopups();
            page.releaseCache();
            page = null;
        }
        open = false;
        dragging = false;
    }

    // ---- geometry -------------------------------------------------------------------------

    private int width() {
        return popupWidth;
    }

    private int height() {
        return TITLE_H + bodyH + PAD;
    }

    private int pageX() {
        return x + PAD;
    }

    private int pageY() {
        return y + TITLE_H;
    }

    boolean inside(double mx, double my) {
        return open && mx >= x && mx <= x + width() && my >= y && my <= y + height();
    }

    private void clampPosition() {
        x = Math.max(MARGIN, Math.min(screenWidth - width() - MARGIN, x));
        y = Math.max(MARGIN, Math.min(screenHeight - height() - MARGIN, y));
    }

    // ---- drawing --------------------------------------------------------------------------

    void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!open || page == null) {
            return;
        }
        clampPosition();
        int w = width();
        int h = height();
        int radius = 6;
        ClickGuiStyle.shadow(graphics, x, y, w, h, radius);
        GuiPixels.fillRoundedRect(graphics, x, y, w, h, radius,
                (0xF0 << 24) | (ClickGuiStyle.cardFloat() & 0xFFFFFF));
        GuiPixels.fillRoundedTopRect(graphics, x, y, w, TITLE_H, radius,
                (0xF0 << 24) | (ClickGuiStyle.cardFloatTitle() & 0xFFFFFF));

        // Everything inside the shell is drawn under one scale, and the rasterisation scale is set to
        // match it - see CONTENT_SCALE. withScale restores the previous raster scale afterwards, so
        // the HUD editor's own 1:1 text is unaffected.
        //
        // The title bar is inside that scale too. It used to be drawn before the pose was scaled
        // while the rasterisation scale was already lowered, so its glyphs were rasterised at
        // CONTENT_SCALE and then drawn at 1:1 - stretched 2x and soft. Anything drawn inside this
        // block must go through the same pose.
        ClickGuiMetrics.withScale(CONTENT_SCALE, () -> {
            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            // Translate first, then scale: the title is drawn in the card's own coordinate space, so
            // without the translate it landed at the screen origin. Its coordinates below are relative
            // to the card, which is why the bar's metrics are divided by CONTENT_SCALE.
            pose.translate(x, y);
            pose.scale(CONTENT_SCALE, CONTENT_SCALE);
            float barH = TITLE_H / CONTENT_SCALE;
            float pad = PAD / CONTENT_SCALE;
            float fullW = w / CONTENT_SCALE;
            float lineH = ClickGuiFonts.lineHeight();
            ClickGuiFonts.drawText(graphics, title, pad,
                    (barH - lineH) / 2, ClickGuiStyle.text(), true);
            String close = "x";
            ClickGuiFonts.drawText(graphics, close,
                    fullW - pad - ClickGuiFonts.width(close),
                    (barH - lineH) / 2, ClickGuiStyle.textDim(), true);
            pose.popMatrix();

            int clipTop = pageY();
            int clipBottom = y + TITLE_H + bodyH;
            graphics.enableScissor(x, clipTop, x + w, clipBottom);
            page.layout();
            if (refreshHover && !dragging && !page.hasPointerCapture()) {
                mouseMoved(mouseX, mouseY);
                refreshHover = false;
            }
            pose.pushMatrix();
            pose.translate(pageX(), pageY());
            // Design units -> screen: the page is laid out at CONTENT_SCALE of its authored size, so
            // its rows and its text shrink together instead of the text shrinking alone.
            pose.scale(CONTENT_SCALE, CONTENT_SCALE);
            // The page is drawn under the same CONTENT_SCALE pose; tell its cache the matching
            // design-to-GUI scale so the baked texture, blit and live overlay all agree.
            page.draw(graphics, CONTENT_SCALE, CONTENT_SCALE, false);
            if (dragging) tooltip.clear();
            else page.drawHint(graphics, tooltip, pageX(mouseX), pageY(mouseY));
            pose.popMatrix();
            graphics.disableScissor();
        });
    }

    // ---- interaction ----------------------------------------------------------------------

    boolean mouseMoved(double mx, double my) {
        if (!open || page == null || dragging || page.hasPointerCapture()) return false;
        boolean body = mx >= pageX() && mx < x + width() - PAD
                && my >= pageY() && my < pageY() + bodyH;
        if (body) page.mouseMoved(pageX(mx), pageY(my));
        else page.mouseMoved(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        return inside(mx, my);
    }

    boolean mouseClicked(double mx, double my, int button, int modifiers) {
        if (!open || !inside(mx, my) || page == null) {
            return false;
        }
        if (my < y + TITLE_H) {
            if (mx >= x + width() - PAD - 12) {
                close();
                return true;
            }
            mouseMoved(mx, my);
            dragging = true;
            grabX = mx - x;
            grabY = my - y;
            return true;
        }
        page.pointerDown(pageX(mx), pageY(my), button, modifiers);
        return true;
    }

    boolean mouseDragged(double mx, double my) {
        if (!open) {
            return false;
        }
        if (dragging) {
            x = (int) Math.round(mx - grabX);
            y = (int) Math.round(my - grabY);
            clampPosition();
            return true;
        }
        if (page != null) {
            page.pointerMove(pageX(mx), pageY(my), 0);
        }
        return true;
    }

    boolean mouseReleased(double mx, double my, int button, int modifiers) {
        if (!open || page == null) {
            return false;
        }
        if (!dragging) page.pointerUp(pageX(mx), pageY(my), button, modifiers);
        dragging = false;
        refreshHover = true;
        return true;
    }

    boolean charTyped(char c) {
        return open && page != null && page.textInput(String.valueOf(c));
    }

    boolean preedit(String text) {
        return open && page != null
                && page.preedit(new PreeditEvent(text == null ? "" : text, text == null ? 0 : text.length()));
    }

    boolean keyPressed(int key, boolean shift, boolean ctrl) {
        if (!open || page == null) {
            return false;
        }
        // SettingsPage consumes ESC for an inner popup. Only an unclaimed ESC closes the card.
        refreshHover = true;
        // Shared modifier bitfield: the ad-hoc version here was the same shape as the theme
        // drawer's, and that one forgot Ctrl entirely. One definition keeps them from drifting.
        return page.keyDown(new KeyEvent(key, 0,
                dev.skypocket.ui.mc.InputBridge.modifiersOf(shift, ctrl, false), true));
    }

    boolean keyReleased(int key, boolean shift, boolean ctrl) {
        if (!open || page == null) {
            return false;
        }
        int modifiers = shift ? dev.skypocket.ui.input.Modifiers.SHIFT : 0;
        if (ctrl) {
            modifiers |= dev.skypocket.ui.input.Modifiers.CONTROL;
        }
        return page.keyUp(new KeyEvent(key, 0, modifiers, false));
    }

    /** Wheel: scroll the v2 page; true when it handled the event. */
    boolean mouseScrolled(double mx, double my, double amount) {
        if (!open || !inside(mx, my) || page == null) {
            return false;
        }
        refreshHover = true;
        page.wheel(pageX(mx), pageY(my), (float) amount, 0);
        return true;
    }

    /**
     * Screen point -> page (design) coordinates.
     *
     * <p>Divides by {@link #CONTENT_SCALE} because the page is drawn under {@code pose.scale}, so one
     * page unit covers fewer than one screen pixel. Subtracting the page origin is not enough on its
     * own: without the division every click would land further from the card's corner than the cursor,
     * which is the same class of error as forgetting an ancestor offset.
     */
    private float pageX(double mx) {
        return (float) ((mx - pageX()) / CONTENT_SCALE);
    }

    private float pageY(double my) {
        return (float) ((my - pageY()) / CONTENT_SCALE);
    }
}
