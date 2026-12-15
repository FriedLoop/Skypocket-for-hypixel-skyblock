package dev.skypocket.gui;

import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.i18n.Localization;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.render.ClickGuiFonts;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.render.GuiPanelCache;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Box;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Dimension;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Insets;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Rect;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Size;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.Style;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.UiElement;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.PreeditEvent;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.TextInputEvent;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.input.WheelEvent;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.mc.McUiPainter;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import dev.skypocket.ui.widget.WidgetPalette;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import org.joml.Matrix3x2fStack;

import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import java.util.ArrayList;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;
import java.util.List;
import dev.skypocket.util.Easing;
import dev.skypocket.gui.PanelGeometry;

/** The homepage's v2 element tree: the sidebar and the module cards. */
final class ModulesPage implements PaneLayer.Pane {
    interface Host {
        String search();

        void setSearch(String value);

        Category selected();

        void setSelected(Category category);

        boolean canGoBack();

        boolean canGoForward();

        void goBack();

        void goForward();

        void open(Feature feature);

        void toggle(Feature feature);
    }

    private static final int SIDEBAR_TOP_LOCAL = PanelGeometry.SIDEBAR_TOP - PanelGeometry.TAB_BAR_H;
    private static final int CARDS_TOP = PanelGeometry.CONTENT_TOP - PanelGeometry.TAB_BAR_H;
    private static final int HIGHLIGHT_MS = 160;

    private final Host host;
    private final WidgetPalette palette;
    private final float width;
    private final float height;
    /**
     * Whether this instance builds the card area.
     *
     * <p>Build-time only. The homepage draws sidebar and cards; while a module's settings are open
     * the same sidebar is shown alone beside the settings pane, so the second instance simply never
     * creates the grid and the scroll view. Nothing downstream has to ask: a tree without cards
     * paints no cards, and {@link #refreshCards()} exits early on the missing grid.
     *
     * <p>It used to be a paint-time switch as well, with the card-less instance bypassing the cache
     * because caching two pages in one frame was said to make them fight over a render target. That
     * stopped being true when each page got its own slot and target, so the bypass - and the second
     * copy of the draw path it carried - is gone.
     */
    private final boolean withCards;

    private final List<SidebarRow> rows = new ArrayList<>();
    private final GuiPanelCache.Slot pageCache = new GuiPanelCache.Slot();
    private Box root;
    private Box grid;
    private ScrollView scroll;
    /**
     * The sidebar subtree, kept separately from {@link #root}.
     *
     * <p>Its rows are repainted live on top of the cached page rather than baked into it, because the
     * sliding selection plate has to sit <em>under</em> them and <em>over</em> the sidebar background.
     * Baking the rows would put them below the plate; baking the plate would freeze it. Keeping the
     * rows out of the bake is what lets the plate animate without invalidating the page. See
     * {@code draw}.
     */
    private Box sidebar;
    private InputRouter input;
    private UiElement lastFocused;
    private long renderRevision;
    private float renderScaleX = 1f;
    private float renderScaleY = 1f;
    private int highlightIndex;
    private float highlightY;
    private float highlightFromY;
    private float highlightToY;
    private long highlightStartMs;
    private boolean highlightInitialized;

    ModulesPage(Host host, WidgetPalette palette, float width, float height) {
        this(host, palette, width, height, true);
    }

    ModulesPage(Host host, WidgetPalette palette, float width, float height, boolean withCards) {
        this.host = host;
        this.palette = palette;
        this.width = width;
        this.height = height;
        this.withCards = withCards;
        rebuild();
    }

    void rebuild() {
        Box page = new Box(Style.builder().width(width).height(height)
                .direction(Style.Direction.COLUMN).build());

        boolean hadHighlight = highlightInitialized;
        float previousHighlight = highlightY;
        Box sidebar = new Box(Style.builder()
                .position(Style.Position.ABSOLUTE)
                .left(0f).top(0f).width(PanelGeometry.SIDEBAR_W).height(height)
                .direction(Style.Direction.COLUMN)
                .padding(new Insets(SIDEBAR_TOP_LOCAL, 0f, 0f, 0f))
                .build());
        rows.clear();
        highlightIndex = 0;
        addSidebarRow(sidebar, Category.ALL, 0f, host.selected() == null,
                () -> host.setSelected(null));
        for (Category category : Category.topLevel()) {
            boolean expanded = host.selected() != null && category.contains(host.selected());
            boolean selected = category.isContainer() ? expanded : category == host.selected();
            addSidebarRow(sidebar, category, 0f, selected,
                    () -> host.setSelected(category));
            if (expanded) {
                for (Category child : category.children()) {
                    addSidebarRow(sidebar, child, 28f, child == host.selected(),
                            () -> host.setSelected(child));
                }
            }
        }
        refreshSidebarCounts();
        float targetHighlight = SIDEBAR_TOP_LOCAL + highlightIndex * PanelGeometry.SIDEBAR_ITEM_H;
        if (!hadHighlight) {
            highlightY = targetHighlight;
            highlightFromY = targetHighlight;
            highlightToY = targetHighlight;
            highlightStartMs = System.currentTimeMillis();
        } else {
            highlightFromY = previousHighlight;
            highlightToY = targetHighlight;
            highlightStartMs = System.currentTimeMillis();
        }
        highlightInitialized = true;
        this.sidebar = sidebar;
        page.add(sidebar);

        if (withCards) {
            grid = new Box(Style.builder().width(PanelGeometry.contentWidth())
                    .height(Math.max(1f, cardContentHeight())).build());
            scroll = new ScrollView(Style.builder()
                    .position(Style.Position.ABSOLUTE)
                    .left(PanelGeometry.SIDEBAR_W).top(CARDS_TOP)
                    .width(PanelGeometry.contentWidth()).height(height - CARDS_TOP)
                    .build(), grid, 53f, true, palette);
            page.add(scroll);
        } else {
            grid = null;
            scroll = null;
        }
        root = page;
        input = new InputRouter(root);
        refreshCards();
        renderRevision++;
    }

    private void addSidebarRow(Box sidebar, Category category, float indent, boolean selected,
                               Runnable action) {
        SidebarRow row = new SidebarRow(category, indent, selected, action, palette);
        if (selected) {
            highlightIndex = rows.size();
        }
        rows.add(row);
        sidebar.add(row);
    }

    /** Recomputes the sidebar count badges against the current search text. */
    void refreshSidebarCounts() {
        String query = host.search();
        boolean searching = query != null && !query.trim().isEmpty();
        List<Feature> features = ModuleRegistry.features();
        for (SidebarRow row : rows) {
            row.setCount(PanelGeometry.countFeatures(row.category(), query, features), searching);
        }
    }

    private float cardContentHeight() {
        int count = visibleFeatures(host.search(), host.selected()).size();
        int cols = PanelGeometry.columns();
        int rows = (count + cols - 1) / cols;
        return Math.max(1f, rows * (PanelGeometry.CARD_H + PanelGeometry.CARD_GAP));
    }

    /** Rebuilds only the card children. */
    void refreshCards() {
        if (grid == null) {
            return;
        }
        grid.clearChildren();
        List<Feature> visible = visibleFeatures(host.search(), host.selected());
        int cols = PanelGeometry.columns();
        for (int i = 0; i < visible.size(); i++) {
            Feature feature = visible.get(i);
            int row = i / cols;
            int col = i % cols;
            int rowCount = Math.min(cols, visible.size() - row * cols);
            float x = PanelGeometry.cardRowLeft(rowCount) - PanelGeometry.SIDEBAR_W
                    + col * (PanelGeometry.CARD_W + PanelGeometry.CARD_GAP);
            float y = row * (PanelGeometry.CARD_H + PanelGeometry.CARD_GAP);
            ModuleCard card = new ModuleCard(feature, () -> host.open(feature),
                    () -> host.toggle(feature), Style.builder()
                    .position(Style.Position.ABSOLUTE)
                    .left(x).top(y)
                    .width(PanelGeometry.CARD_W).height(PanelGeometry.CARD_H).build(), palette);
            grid.add(card);
        }
        grid.style(Style.builder().from(grid.style())
                .height(Math.max(1f, cardContentHeight())).build());
        layout();
        if (scroll != null) {
            scroll.scrollTo(0f);
        }
    }

    private static List<Feature> visibleFeatures(String query, Category selected) {
        return dev.skypocket.gui.PanelGeometry.visibleFeatures(
                new PanelView(null, selected, 0, query, ModuleRegistry.features()));
    }

    void layout() {
        TextMeasurer measurer = (text, maxWidth) ->
                new Size(ClickGuiFonts.width(Localization.auto(text)), ClickGuiFonts.lineHeight());
        LayoutEngine.layout(root, width, height, measurer);
        if (scroll != null) {
            scroll.refresh();
        }
    }

    /** Transition drawing: chrome stays fixed while only the card pane slides. */
    void drawTransition(GuiGraphicsExtractor graphics, float cardOffsetX) {
        if (root == null) {
            return;
        }
        if (scroll != null) {
            scroll.advance(System.nanoTime());
        }
        updateHighlight();
        McUiPainter painter = new McUiPainter(graphics);
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(0f, PanelGeometry.TAB_BAR_H);
        drawHighlight(painter);
        // Draw the sidebar without the scroll pane.
        boolean scrollVisible = scroll != null && scroll.visible();
        if (scroll != null) {
            scroll.visible(false);
        }
        dev.skypocket.ui.PaintPass.paintStatic(painter, root);
        if (scroll != null) {
            scroll.visible(scrollVisible);
            painter.pushClip(new Rect(PanelGeometry.SIDEBAR_W, CARDS_TOP,
                    PanelGeometry.contentWidth(), height - CARDS_TOP));
            pose.pushMatrix();
            pose.translate(cardOffsetX, 0f);
            dev.skypocket.ui.PaintPass.paintStatic(painter, scroll);
            pose.popMatrix();
            painter.popClip();
        }
        pose.popMatrix();
    }

    void draw(GuiGraphicsExtractor graphics, float scaleX, float scaleY, boolean animating) {
        if (scroll != null) {
            scroll.advance(System.nanoTime());
        }
        UiElement focused = input.focused();
        if (focused != lastFocused) {
            lastFocused = focused;
            renderRevision++;
        }
        updateHighlight();
        McUiPainter painter = new McUiPainter(graphics);
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        // Keep the cached page blit, the selection plate and the live sidebar rows in separate
        // strata. MC sorts elements inside a stratum by scissor/pipeline/texture, and the plate and
        // the translucent count badge use different corner-mask textures and different scissors in
        // the cached path; sharing a stratum let those batches reorder at the mask seam.
        graphics.nextStratum();
        boolean cached = pageCache.draw(graphics, pageCacheKey(),
                Math.max(1, Math.round(width)), Math.max(1, Math.round(height)),
                scaleX, scaleY, animating,
                (pageGraphics, pageMouseX, pageMouseY, pageDelta) -> drawBase(pageGraphics),
                0, 0, 0f);
        renderScaleX = cached ? pageCache.lastBlitScaleX() : 1f;
        renderScaleY = cached ? pageCache.lastBlitScaleY() : 1f;
        if (!cached) {
            // Full live draw: the plate first so the rows land on top of it.
            drawHighlight(painter);
            dev.skypocket.ui.PaintPass.paintStatic(painter, root);
        } else {
            graphics.nextStratum();
            pose.scale(renderScaleX, renderScaleY);
            // The baked page holds everything except the sidebar rows, so the plate can go down
            // first and the rows on top of it. That ordering is the whole point: it lets the plate
            // animate without the page cache noticing, because neither the plate nor the rows are
            // in the cache any more.
            graphics.nextStratum();
            drawHighlight(painter);
            graphics.nextStratum();
            paintSidebar(painter);
            // Repaint the controls whose appearance is live, the same way UiPage does. The baked
            // layer was recorded with neutralPaint on, so hover and press are missing from it by
            // design; leaving them out here means a hovered card or nav button shows nothing until
            // something else invalidates the cache. That is exactly what hoverHash() in the cache
            // key used to work around, at the cost of walking every control each frame.
            java.util.Set<UiElement> dynamic = dev.skypocket.ui.PaintPass.collectDynamic(root);
            if (!dynamic.isEmpty()) {
                // paintSidebar already painted the sidebar with its live state; hide it from the
                // dynamic pass or a hovered/pressed row gets painted a second time (which double-
                // blends the translucent count badge).
                boolean sidebarVisible = sidebar != null && sidebar.visible();
                if (sidebar != null) {
                    sidebar.visible(false);
                }
                // An opaque live row must cover the baked text beneath it.
                Control.overlayPaint(true);
                try {
                    dev.skypocket.ui.PaintPass.paintDynamic(painter, root, dynamic);
                } finally {
                    Control.overlayPaint(false);
                    if (sidebar != null) {
                        sidebar.visible(sidebarVisible);
                    }
                }
            }
        }
        pose.popMatrix();
    }

    /**
     * Repaints the sidebar rows over the cached page.
     *
     * <p>Clipped to the sidebar column: the rows are absolutely positioned at x=0 and a wider row
     * would otherwise paint over the card area, which is already correct in the cache.
     */
    private void paintSidebar(McUiPainter painter) {
        if (sidebar == null) {
            return;
        }
        painter.pushClip(new Rect(0f, 0f, PanelGeometry.SIDEBAR_W, height));
        try {
            dev.skypocket.ui.PaintPass.paintStatic(painter, sidebar);
        } finally {
            painter.popClip();
        }
    }

    private long pageCacheKey() {
        long hash = System.identityHashCode(this) * 1_000_003L;
        hash = hash * 31 + renderRevision;
        hash = hash * 31 + Float.floatToIntBits(scroll == null ? 0f : scroll.scrollY());
        hash = hash * 31 + host.search().hashCode();
        hash = hash * 31 + (host.selected() == null ? 0 : host.selected().hashCode());
        hash = hash * 31 + ConfigManager.revision();
        hash = hash * 31 + (host.canGoBack() ? 1 : 0);
        hash = hash * 31 + (host.canGoForward() ? 1 : 0);
        // highlightY is deliberately absent: the plate is painted live over the cache, so its
        // animation must not invalidate the page. Including it meant the key differed every frame
        // for the 160ms of the slide, re-baking the whole page each time.
        hash = hash * 31 + (input.focused() == null ? 0 : input.focused().hashCode());
        return hash;
    }

    private void updateHighlight() {
        if (!highlightInitialized) {
            return;
        }
        long elapsed = System.currentTimeMillis() - highlightStartMs;
        if (elapsed >= HIGHLIGHT_MS) {
            highlightY = highlightToY;
            return;
        }
        float t = Math.max(0f, elapsed / (float) HIGHLIGHT_MS);
        highlightY = highlightFromY + (highlightToY - highlightFromY)
                * Easing.EASE_OUT.apply(t);
    }

    private void drawHighlight(McUiPainter painter) {
        if (!highlightInitialized) {
            return;
        }
        painter.fillRounded(new Rect(16f, highlightY, PanelGeometry.SIDEBAR_W - 32f,
                PanelGeometry.SIDEBAR_ITEM_H), dev.skypocket.gui.widget.ClickGuiStyle.controlRadius(),
                dev.skypocket.gui.widget.ClickGuiStyle.sidebarSelected());
    }



    private void drawBase(GuiGraphicsExtractor graphics) {
        dev.skypocket.render.ScissorTracker.reset(graphics);
        McUiPainter painter = new McUiPainter(graphics);
        Control.neutralPaint(true);
        // Neither the selection plate nor the sidebar rows are baked: the plate slides and the rows
        // have to stay above it. Hiding the subtree is the same trick drawTransition uses for the
        // scroll pane, and paintStatic already skips invisible elements.
        boolean sidebarVisible = sidebar != null && sidebar.visible();
        try {
            if (sidebar != null) {
                sidebar.visible(false);
            }
            dev.skypocket.ui.PaintPass.paintStatic(painter, root);
        } finally {
            if (sidebar != null) {
                sidebar.visible(sidebarVisible);
            }
            Control.neutralPaint(false);
        }
    }

    @Override
    public boolean pointerDown(float x, float y, int button, int modifiers) {
        input.pointerDown(new PointerEvent(x, y, button, modifiers));
        return true;
    }

    @Override
    public boolean pointerMove(float x, float y, int modifiers) {
        input.pointerMove(PointerEvent.move(x, y, modifiers));
        return true;
    }

    /** Releases hover, focus and pointer capture before the page is hidden or re-shown. */
    void clearHover() {
        if (input != null) {
            // pointerMove is not enough: a card click can navigate away before pointerUp, so the
            // router may still be captured and would ignore the synthetic out-of-bounds move.
            input.clear();
        }
    }

    @Override
    public boolean pointerUp(float x, float y, int button, int modifiers) {
        input.pointerUp(new PointerEvent(x, y, button, modifiers));
        return true;
    }

    @Override
    public boolean wheel(float x, float y, float delta, int modifiers) {
        input.wheel(new WheelEvent(x, y, delta, modifiers));
        return true;
    }

    @Override
    public boolean keyDown(KeyEvent event) {
        input.keyDown(event);
        return true;
    }

    @Override
    public boolean keyUp(KeyEvent event) {
        input.keyUp(event);
        return true;
    }

    @Override
    public boolean hasFocus() {
        return input.focused() != null;
    }

    @Override
    public boolean hasPointerCapture() {
        return input.captured() != null;
    }

    @Override
    public boolean textInput(String value) {
        input.textInput(new TextInputEvent(value));
        return true;
    }

    @Override
    public boolean preedit(PreeditEvent event) {
        input.preedit(event);
        return true;
    }

    @Override
    public void clearFocus() {
        input.focus(null);
    }


    // ---- PaneLayer.Pane --------------------------------------------------------------------

    /**
     * Paints through a painter the host already prepared.
     *
     * <p>The host's pose and scale are already applied, so this forwards straight to the existing
     * draw path. The scale is passed as 1 because the pose carries it - the cache is keyed on the
     * raster scale rather than on a second multiplicative factor.
     */
    @Override
    public void paint(dev.skypocket.ui.UiPainter painter) {
        draw(((dev.skypocket.ui.mc.McUiPainter) painter).graphics(), 1f, 1f, false);
    }

    @Override
    public float scale() {
        return 1f;
    }
}
