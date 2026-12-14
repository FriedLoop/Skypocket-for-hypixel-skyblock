package dev.skypocket.gui;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.PaintPass;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.UiPlatform;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.PreeditEvent;
import dev.skypocket.ui.input.TextInputEvent;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;
import dev.skypocket.ui.mc.McUiPainter;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The search box and the back/forward buttons, in the top bar.
 *
 * <p>They used to be children of {@link ModulesPage}, which meant they existed twice - the homepage
 * page and the sidebar-only chrome each built their own - and they scrolled with content they do not
 * belong to. They are identity-of-panel furniture, not page content: they stay put across every page
 * and describe where you are, not what you are looking at.
 *
 * <p>Being in the top bar means they are outside the content area's scissor, so they cannot be part of
 * a page's tree. They get their own tree and their own {@link InputRouter} here, drawn at panel
 * coordinates instead of page-local ones.
 *
 * <p>The tree is built once: the widgets are stable, and only their text and enabled state change.
 * That is deliberate - a page rebuilds its tree on config changes, but these controls hold focus and
 * caret state that a rebuild would discard mid-typing.
 */
final class TopBarControls implements PaneLayer.Pane {
    private static final TextMeasurer MEASURER = (text, maxWidth) ->
            new Size(UiPlatform.textWidth(text), UiPlatform.lineHeight());

    private final ModulesPage.Host host;
    private final WidgetPalette palette;
    private final Box root;
    private final InputRouter input;
    private final TextField search;
    private final NavButton back;
    private final NavButton forward;

    TopBarControls(ModulesPage.Host host, WidgetPalette palette) {
        this.host = host;
        this.palette = palette;
        root = new Box(Style.builder()
                .width(Dimension.points(PanelGeometry.PANEL_W))
                .height(Dimension.points(PanelGeometry.TAB_BAR_H))
                .build());

        back = new NavButton(IconAtlas.Icon.CHEVRON_LEFT, host::canGoBack, host::goBack, palette,
                PanelGeometry.NAV_X, PanelGeometry.SEARCH_Y);
        forward = new NavButton(IconAtlas.Icon.CHEVRON_RIGHT, host::canGoForward, host::goForward,
                palette, PanelGeometry.NAV_X + PanelGeometry.NAV_SIZE + PanelGeometry.NAV_GAP,
                PanelGeometry.SEARCH_Y);
        root.add(back);
        root.add(forward);

        search = new TextField(dev.skypocket.i18n.Localization.tr("搜索..."), null,
                Style.builder().position(Style.Position.ABSOLUTE)
                        .left(PanelGeometry.SEARCH_X).top(PanelGeometry.SEARCH_Y)
                        .width(PanelGeometry.SEARCH_W).height(PanelGeometry.SEARCH_H).build(),
                palette);
        search.leadingInset(PanelGeometry.SEARCH_ICON_SIZE + PanelGeometry.SEARCH_ICON_GAP);
        search.text(host.search());
        search.onChange(host::setSearch);
        root.add(search);

        input = new InputRouter(root);
    }

    /** Re-reads the model. Called when the screen's state changed in a way these controls show. */
    void sync() {
        if (!search.isFocused() && !search.text().equals(host.search())) {
            search.text(host.search());
        }
    }

    void layout() {
        // The search box is the only thing here whose width could change, and it does not: it is
        // fixed by the sidebar's column. Layout still runs because the controls read their bounds
        // during paint and hit testing.
        root.offset(0f, 0f);
        LayoutEngine.layout(root, PanelGeometry.PANEL_W, PanelGeometry.TAB_BAR_H, MEASURER);
    }

    void draw(GuiGraphicsExtractor graphics) {
        // The bar draws at panel coordinates under the panel's own pose. Do not pin the render
        // scale to 1 here: that changes GuiPixels.deviceStep() as well as the glyph atlas, making
        // the navigation/search corner masks use a different radius and resolution than the rest
        // of the panel (visible as jagged, asymmetric corners).
        McUiPainter painter = new McUiPainter(graphics);
        PaintPass.paintStatic(painter, root);
        // The hint icon is deliberately outside the field's widget tree: it must not take clicks or
        // focus, and TopBarControls draws it directly over the reserved leading inset.
        Rect field = search.bounds();
        float iconX = field.x() + PanelGeometry.SEARCH_ICON_INSET;
        float iconY = field.y() + (field.height() - PanelGeometry.SEARCH_ICON_SIZE) / 2f;
        IconAtlas.paint(painter, IconAtlas.Icon.SEARCH,
                new Rect(iconX, iconY, PanelGeometry.SEARCH_ICON_SIZE, PanelGeometry.SEARCH_ICON_SIZE),
                palette.muted());
    }

    // ---- input ---------------------------------------------------------------------------

    /**
     * Panel-local point to these controls' space.
     *
     * <p>They live at the panel origin, so nothing has to be subtracted - but the method exists so a
     * future move of the bar does not silently break every hit test.
     */
    private static float localX(double x) {
        return (float) x;
    }

    private static float localY(double y) {
        return (float) y;
    }

    /** Only within the top bar: everything below belongs to the page. */
    private static boolean inBar(double x, double y) {
        return x >= 0 && x < PanelGeometry.PANEL_W && y >= 0 && y < PanelGeometry.TAB_BAR_H;
    }

    @Override
    public boolean pointerDown(float x, float y, int button, int modifiers) {
        if (!inBar(x, y)) {
            return false;
        }
        input.pointerDown(new PointerEvent(localX(x), localY(y), button, modifiers));
        return true;
    }

    @Override
    public boolean pointerMove(float x, float y, int modifiers) {
        if (!inBar(x, y)) {
            return false;
        }
        input.pointerMove(new PointerEvent(localX(x), localY(y), 0, modifiers));
        return true;
    }

    @Override
    public boolean pointerUp(float x, float y, int button, int modifiers) {
        if (!inBar(x, y)) {
            return false;
        }
        input.pointerUp(new PointerEvent(localX(x), localY(y), button, modifiers));
        return true;
    }

    @Override
    public boolean hasFocus() {
        return input.focused() != null;
    }

    /** True while a drag started inside the bar is still in progress. */
    @Override
    public boolean hasPointerCapture() {
        return input.captured() != null;
    }

    @Override
    public void clearFocus() {
        input.focus(null);
    }

    @Override
    public boolean keyDown(KeyEvent event) {
        if (!hasFocus()) {
            return false;
        }
        // ESC is the host's to interpret, not this pane's. Reporting it as consumed while the caret
        // is still in the search box meant the host never got the chance to clear focus, so the first
        // ESC appeared to do nothing at all.
        if (event.key() == dev.skypocket.ui.input.Keys.ESCAPE) {
            return false;
        }
        input.keyDown(event);
        return true;
    }

    @Override
    public boolean keyUp(KeyEvent event) {
        if (!hasFocus()) {
            return false;
        }
        input.keyUp(event);
        return true;
    }

    @Override
    public boolean textInput(String text) {
        if (!hasFocus()) {
            return false;
        }
        input.textInput(new TextInputEvent(text));
        return true;
    }

    @Override
    public boolean preedit(PreeditEvent event) {
        if (!hasFocus()) {
            return false;
        }
        input.preedit(event);
        return true;
    }
    @Override
    public float scale() {
        // The bar is drawn 1:1 in panel design units; nothing scales inside it.
        return 1f;
    }

    @Override
    public void paint(UiPainter painter) {
        // The bar paints itself with the MC painter in draw(); this entry point exists so a host
        // that already holds a pose can paint it without knowing the concrete type.
        dev.skypocket.ui.mc.McUiPainter mc = (dev.skypocket.ui.mc.McUiPainter) painter;
        draw(mc.graphics());
    }

    @Override
    public boolean wheel(float x, float y, float delta, int modifiers) {
        // Nothing in the bar scrolls: the search field is single-line and the arrows are buttons.
        return false;
    }
}
