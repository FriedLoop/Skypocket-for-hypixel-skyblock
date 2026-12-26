package dev.skypocket.gui;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.PaintPass;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.UiPlatform;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.PreeditEvent;
import dev.skypocket.ui.input.TextInputEvent;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;
import dev.skypocket.i18n.Localization;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.mc.McUiPainter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.List;

/**
 * Top bar controls, including the version target painted by the panel title.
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
    private final NavButton close;
    private final NavButton density;
    private static final int WINDOW = 5;
    private static final float ROW = 32f;
    private static final float PAD = 6f;
    private List<SearchResult> hits = List.of();
    private int first;
    private int selected;
    private boolean overlayPress;
    private Rect versionBounds = Rect.ZERO;
    private boolean layoutDirty = true;

    TopBarControls(ModulesPage.Host host, WidgetPalette palette) {
        this.host = host;
        this.palette = palette;
        root = new Box(Style.builder()
                .width(Dimension.points(PanelGeometry.PANEL_W))
                .height(Dimension.points(PanelGeometry.TAB_BAR_H))
                .build());

        NavButton back = new NavButton(IconAtlas.Icon.CHEVRON_LEFT, host::canGoBack, host::goBack, palette,
                PanelGeometry.NAV_X, PanelGeometry.SEARCH_Y);
        NavButton forward = new NavButton(IconAtlas.Icon.CHEVRON_RIGHT, host::canGoForward, host::goForward,
                palette, PanelGeometry.NAV_X + PanelGeometry.NAV_SIZE + PanelGeometry.NAV_GAP,
                PanelGeometry.SEARCH_Y);
        root.add(back);
        root.add(forward);
        close = new NavButton(IconAtlas.Icon.X, () -> true, host::closePanel, palette,
                PanelGeometry.CLOSE_X, PanelGeometry.SEARCH_Y);
        root.add(close);
        density = new NavButton(IconAtlas.Icon.LAYOUT_GRID, () -> true, host::toggleCardLayout, palette,
                PanelGeometry.LAYOUT_X, PanelGeometry.SEARCH_Y, () -> CardLayout.current() == CardLayout.COMPACT);
        root.add(density);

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
    boolean canFocusSearch() {
        return !search.composing() && !hasPointerCapture();
    }

    void focusSearch() {
        if (!canFocusSearch()) return;
        sync();
        input.focus(search);
        search.selectAll();
    }

    boolean overLayout(float x, float y) {
        return inside(density.bounds(), x, y);
    }

    String layoutHint() {
        return CardLayout.current() == CardLayout.COMPACT
                ? Localization.tr("切换至标准卡片布局") : Localization.tr("切换至紧凑卡片布局");
    }

    boolean overClose(float x, float y) {
        return inside(close.bounds(), x, y);
    }

    boolean overSearch(float x, float y) {
        return inside(search.bounds(), x, y);
    }

    PaneLayer layer() {
        return new PaneLayer(() -> new Rect(0f, 0f, PanelGeometry.PANEL_W, interactiveHeight()),
                () -> true, this, this::inBar);
    }

    void versionBounds(Rect bounds) {
        versionBounds = bounds;
    }

    boolean overVersion(float x, float y) {
        return PanelInput.overVersion(versionBounds, x, y);
    }

    void sync() {
        if (!search.isFocused() && !search.text().equals(host.search())) {
            search.text(host.search());
        }
    }

    void layout() {
        if (!layoutDirty) return;
        // The search box is the only thing here whose width could change, and it does not: it is
        // fixed by the sidebar's column. Layout still runs because the controls read their bounds
        // during paint and hit testing.
        root.offset(0f, 0f);
        LayoutEngine.layout(root, PanelGeometry.PANEL_W, PanelGeometry.TAB_BAR_H, MEASURER);
        layoutDirty = false;
    }

    void invalidateLayout() {
        layoutDirty = true;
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
        if (!overlayOpen()) return;
        Rect overlay = overlayBounds();
        graphics.nextStratum();
        painter.shadow(overlay, ClickGuiStyle.cardRadius());
        painter.surface(overlay, ClickGuiStyle.cardRadius(), ClickGuiStyle.card(), 0);
        float x = overlay.x() + 14f;
        float y = overlay.y() + PAD;
        if (hits.isEmpty()) {
            painter.text(Localization.tr("没有找到匹配结果"), x, y + 3f, ClickGuiStyle.text());
            painter.text(Localization.tr("点击此处清空搜索"), x, y + 26f, ClickGuiStyle.textDim());
            return;
        }
        for (int i = first; i < Math.min(first + WINDOW, hits.size()); i++, y += ROW) {
            if (i == selected) {
                painter.surface(new Rect(overlay.x() + PAD, y, overlay.width() - PAD * 2, ROW),
                        ClickGuiStyle.cardRadius(), ClickGuiStyle.cardHover(), 0);
            }
            painter.text(fitTitle(hits.get(i).title(), overlay.width() - 28f), x, y + (ROW - UiPlatform.lineHeight()) / 2f, ClickGuiStyle.text());
        }
        if (hits.size() > WINDOW) {
            float unit = ROW * WINDOW / hits.size();
            painter.surface(new Rect(overlay.right() - 5f, overlay.y() + PAD + first * unit,
                    3f, Math.max(3f, unit * WINDOW)), 1f, ClickGuiStyle.textDim(), 0);
        }
    }

    /** Keep the target visible even when its breadcrumb is longer than the field. */
    static String fitTitle(String title, float width) {
        if (UiPlatform.textWidth(title) <= width) return title;
        String separator = "  ›  ";
        int split = title.indexOf(separator);
        while (split >= 0) {
            title = title.substring(split + separator.length());
            String tail = "…" + separator + title;
            if (UiPlatform.textWidth(tail) <= width) return tail;
            split = title.indexOf(separator);
        }
        return dev.skypocket.ui.TextWrap.wrap(title, width, s -> (int) Math.ceil(UiPlatform.textWidth(s)), 1)
                .stream().findFirst().orElse("");
    }

    boolean overlayOpen() {
        return search.isFocused() && !search.text().isBlank();
    }

    Rect overlayBounds() {
        if (!overlayOpen()) return Rect.ZERO;
        List<SearchResult> current = host.searchIndex().hits();
        if (hits != current) {
            hits = current;
            first = selected = 0;
        }
        Rect field = search.bounds();
        return new Rect(field.x(), field.bottom() + 6f, field.width(),
                2 * PAD + (hits.isEmpty() ? 48f : ROW * Math.min(WINDOW, hits.size())));
    }

    private int hit(float y, Rect bounds) {
        float local = y - bounds.y() - PAD;
        return local >= 0 && local < bounds.height() - PAD * 2 ? first + (int) (local / ROW) : -1;
    }

    private void activate(int index) {
        if (hits.isEmpty()) {
            search.text("");
            host.setSearch("");
        } else if (index >= 0 && index < hits.size()) {
            SearchResult result = hits.get(index);
            clearFocus();
            if (result.feature().hasSettings()) {
                host.openSearchResult(result);
            } else {
                // Reveal the card using the same localized name as the result, without toggling it.
                host.setSelected(null);
                host.setSearch(result.feature().name());
            }
            sync();
        }
        hits = List.of();
    }

    // ---- input ---------------------------------------------------------------------------

    boolean inBar(float x, float y) {
        return (x >= 0 && x < PanelGeometry.PANEL_W && y >= 0 && y < PanelGeometry.TAB_BAR_H)
                || inside(overlayBounds(), x, y);
    }

    private static boolean inside(Rect rect, float x, float y) {
        return x >= rect.x() && x < rect.right() && y >= rect.y() && y < rect.bottom();
    }

    float interactiveHeight() {
        return Math.max(PanelGeometry.TAB_BAR_H, overlayBounds().bottom());
    }

    @Override
    public boolean pointerDown(float x, float y, int button, int modifiers) {
        if (!inBar(x, y)) return false;
        Rect overlay = overlayBounds();
        if (inside(overlay, x, y)) {
            overlayPress = true;
            if (button == PointerEvent.LEFT) activate(hit(y, overlay));
            return true;
        }
        // The bar consumes its entire strip. Dispatch the title here before the generic tree.
        if (overVersion(x, y)) {
            if (button == PointerEvent.LEFT && !hasPointerCapture()) {
                boolean dismissOnly = overlayOpen();
                clearFocus();
                if (!dismissOnly) host.openUpdateDetails();
            }
            return true;
        }
        input.pointerDown(new PointerEvent(x, y, button, modifiers));
        return true;
    }

    @Override
    public boolean pointerMove(float x, float y, int modifiers) {
        if (!inBar(x, y)) {
            return false;
        }
        Rect overlay = overlayBounds();
        if (inside(overlay, x, y)) {
            int index = hit(y, overlay);
            if (index >= 0 && index < hits.size()) selected = index;
            return true;
        }
        input.pointerMove(new PointerEvent(x, y, 0, modifiers));
        return true;
    }

    @Override
    public boolean pointerUp(float x, float y, int button, int modifiers) {
        if (overlayPress) {
            overlayPress = false;
            return true;
        }
        if (!inBar(x, y) && input.captured() == null) return false;
        input.pointerUp(new PointerEvent(x, y, button, modifiers));
        return true;
    }

    @Override
    public boolean hasFocus() {
        return input.focused() != null;
    }

    /** True while a drag started inside the bar is still in progress. */
    @Override
    public boolean hasPointerCapture() {
        return overlayPress || input.captured() != null;
    }

    @Override
    public void clearFocus() {
        hits = List.of();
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
        if (event.key() == Keys.ESCAPE) {
            return false;
        }
        if (overlayOpen() && !search.composing()) {
            overlayBounds();
            switch (event.key()) {
                case Keys.ENTER -> { activate(selected); return true; }
                case Keys.DOWN, Keys.UP -> {
                    selected = Math.max(0, Math.min(hits.size() - 1, selected + (event.key() == Keys.UP ? -1 : 1)));
                    first = Math.max(selected - WINDOW + 1, Math.min(first, selected));
                    return true;
                }
            }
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
        Rect overlay = overlayBounds();
        if (!inside(overlay, x, y)) return false;
        first = Math.max(0, Math.min(hits.size() - WINDOW, first - (int) Math.signum(delta)));
        selected = Math.max(first, Math.min(first + WINDOW - 1, hit(y, overlay)));
        return true;
    }
}
