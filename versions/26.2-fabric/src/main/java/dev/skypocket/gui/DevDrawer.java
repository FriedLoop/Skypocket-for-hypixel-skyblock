package dev.skypocket.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.theme.GuiTheme;
import dev.skypocket.gui.theme.ThemeStore;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.gui.ClickGuiMetrics;
import dev.skypocket.util.FileName;
import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.Insets;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.PaintPass;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.Text;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.UiPlatform;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.TextInputEvent;
import dev.skypocket.ui.input.WheelEvent;
import dev.skypocket.ui.mc.InputBridge;
import dev.skypocket.ui.mc.McUiPainter;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.ui.widget.Card;
import dev.skypocket.ui.widget.ColorEditor;
import dev.skypocket.ui.widget.Control;
import dev.skypocket.ui.widget.Slider;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;
import dev.skypocket.util.GuiMetrics;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * The theme editor, as a drawer beside the real panel.
 *
 * <p>This replaces the old studio screen, which rendered a miniature copy of the panel next to the
 * editor. That copy was a second implementation of the panel and kept drifting from the real one.
 * Here there is nothing to reproduce: edits go straight into the live palette, and the panel beside
 * the drawer is the result.
 *
 * <p>Because edits are live, closing the drawer without saving restores the snapshot taken when it
 * opened. Built-ins are read-only and can be copied into new user files.
 *
 * <h2>Built on the v2 kernel</h2>
 *
 * <p>The drawer used to hand-compose every row, button and scrollbar with immediate-mode calls. It is
 * now a retained element tree: {@link LayoutEngine} places it, {@link InputRouter} routes input to it,
 * and {@link PaintPass} draws it.
 *
 * <p>It is deliberately not a {@link dev.skypocket.ui.mc.host.UiPage}. The drawer floats above the panel
 * rather than occupying a page, and it is never cached: theme editing repaints continuously, so a
 * cache would only add invalidation bugs. ADR-0004 applies the same reasoning to {@code ModulesPage}.
 */
final class DevDrawer {
    private static final int WIDTH = 416;
    private static final int PAD = 12;
    private static final int TITLE_H = 28;
    private static final int THEME_ROW = 26;
    /** Height reserved for the editor under the theme row; a colour picker is taller than a slider. */
    private static final int PICKER_H = 156;
    private static final int METRIC_H = 44;
    private static final int LIST_ROW_H = 24;
    private static final int BUTTON_H = 20;

    private static final TextMeasurer MEASURER = (text, maxWidth) ->
            new Size(UiPlatform.textWidth(Localization.auto(text)), UiPlatform.lineHeight());

    private WidgetPalette palette;
    private int colorGeneration;
    private int metricGeneration;
    private final List<String> tokens = new ArrayList<>();
    private final List<Boolean> isColor = new ArrayList<>();
    private final List<String> themes = new ArrayList<>();

    private boolean open;
    private String selected;
    private String target = "";
    private int themeIndex;
    private String status = "";
    private long statusUntil;
    private int left = -1;
    private int top = -1;
    private boolean dragging;
    private double grabX;
    private double grabY;
    /** Modal shown over the drawer: naming a new theme, or confirming a delete. */
    private static final int MODAL_NONE = 0;
    private static final int MODAL_NAME = 1;
    private static final int MODAL_DELETE = 2;

    private int modal = MODAL_NONE;
    private String nameDraft = "";
    private GuiTheme snapshotColors;
    private GuiMetrics snapshotMetrics;
    private String snapshotName;

    // The retained tree. Rebuilt when the selection, theme or modal changes.
    private Box root;
    /** The token list's scroll view, kept so its wheel animation can be advanced before painting. */
    private ScrollView tokenScroll;
    private InputRouter input;
    private boolean treeDirty = true;
    private Text statusText;
    private int layoutHeight = -1;
    private float layoutScale;
    private Text metricsText;
    private ColorEditor activeColorEditor;

    DevDrawer() {
        rebuildTokenList();
    }

    // ---- public surface, unchanged so OneClickScreen keeps compiling ----------------------

    boolean isOpen() {
        return open;
    }

    boolean blocksSearchShortcut() {
        return open && (modal != MODAL_NONE || dragging || input != null
                && (input.captured() != null || input.focused() instanceof TextField));
    }

    void clearFocus() {
        if (input != null) input.focus(null);
    }

    void open() {
        open(ThemeStore.names());
    }

    void open(List<String> available) {
        if (!open) {
            modal = MODAL_NONE;
            snapshotColors = GuiTheme.current();
            snapshotMetrics = GuiMetrics.current();
            snapshotName = ConfigManager.get().clickGuiTheme;
            target = snapshotName;
            // Open with nothing selected: a selected colour token used to reserve the picker's height
            // while drawing the metric editor.
            selected = null;
            themes.clear();
            themes.addAll(available);
            themeIndex = Math.max(0, themes.indexOf(target));
        }
        open = true;
        invalidate();
    }

    void close() {
        if (!open) {
            return;
        }
        open = false;
        restore();
        hint(Localization.tr("已还原未保存的改动"));
    }

    void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, int screenW, int screenH) {
        if (!open) {
            return;
        }
        int x = x(screenW);
        int y = y(screenH);
        int h = height(screenH);

        ensureLayout(h);
        if (activeColorEditor != null) activeColorEditor.syncFields();
        if (tokenScroll != null) {
            tokenScroll.advance(System.nanoTime());
        }
        String summary = ClickGuiPerfMetrics.summary();
        if (!metricsText.value().equals(summary)) {
            metricsText.value(summary);
        }

        // The drawer is one design canvas scaled by the same factor as the panel, so its text is the
        // same size and rasterised for the same pixel grid. Two earlier attempts got this wrong in
        // different ways: drawing at 1:1 with the panel's render scale made glyphs oversized (the
        // atlas is built for DESIGN_SIZE × renderScale, so drawing it unscaled stretches it), and
        // setting the render scale to 1 for this draw made them sharp but 1/renderScale too large,
        // because the geometry around them stayed at screen pixels.
        //
        float scale = scale();
        McUiPainter painter = new McUiPainter(graphics);
        org.joml.Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        PaintPass.paintStatic(painter, root);
        pose.popMatrix();
    }

    /** Whether a screen-space point lies on the drawer, when open. */
    boolean containsScreen(double mx, double my, int screenW, int screenH) {
        if (!open) {
            return false;
        }
        int x = x(screenW);
        int y = y(screenH);
        // Bounds are compared in screen units: mx/my arrive in screen space, and the drawer's
        // on-screen extent is its design size times the pose scale.
        int wScreen = Math.round(widthDesign() * scale());
        int hScreen = heightScreen(screenH);
        return mx >= x && mx < x + wScreen && my >= y && my < y + hScreen;
    }

    boolean mouseClicked(double mx, double my, int screenW, int screenH, boolean shift, boolean ctrl) {
        if (!open) {
            return false;
        }
        int x = x(screenW);
        int y = y(screenH);
        int h = height(screenH);
        if (!containsScreen(mx, my, screenW, screenH)) {
            return false;
        }
        // Dragging the title bar, in screen units. Claimed before the tree sees the press, except
        // over the title buttons, which need their own clicks, and except while a modal is open - the
        // modal is then the only interactive thing.
        float titleScreen = TITLE_H * scale();
        if (modal == MODAL_NONE && my < y + titleScreen && !insideTitleButton(mx - x)) {
            dragging = true;
            grabX = mx - x;
            grabY = my - y;
            return true;
        }
        ensureLayout(h);
        input.pointerDown(new PointerEvent(designX(mx, x), designY(my, y), 0,
                shift ? Modifiers.SHIFT : 0));
        return true;
    }

    /** True inside the title-bar buttons, which occupy the right end of the bar. */
    private static boolean insideTitleButton(double localScreenX) {
        // Converted to design units first: the button row is laid out in design space, so comparing
        // against a screen distance would make the excluded zone drift with the window scale.
        double localDesignX = localScreenX / scale();
        return localDesignX >= WIDTH - PAD - 140;
    }

    boolean mouseDragged(double mx, double my, int screenW, int screenH) {
        if (!open) {
            return false;
        }
        if (dragging) {
            left = (int) Math.round(mx - grabX);
            top = (int) Math.round(my - grabY);
            return true;
        }
        int x = x(screenW);
        int y = y(screenH);
        if (input != null) {
            input.pointerMove(new PointerEvent(designX(mx, x), designY(my, y), 0, 0));
        }
        return true;
    }

    /**
     * Hover updates while the cursor moves and no button is held.
     *
     * <p>Separate from {@link #mouseDragged}: the host receives these as different events, and the
     * screen used to forward only the drag one. The drawer's router therefore never saw a pointer
     * move, so a row's hover state stayed at whatever it was last set to - the row under the cursor
     * only highlighted after a scroll happened to re-run hover detection.
     */
    void mouseMoved(double mx, double my, int screenW, int screenH) {
        if (!open) {
            return;
        }
        int x = x(screenW);
        int y = y(screenH);
        ensureLayout(height(screenH));
        input.pointerMove(new PointerEvent(designX(mx, x), designY(my, y), 0, 0));
    }

    void mouseReleased() {
        if (!open) {
            return;
        }
        dragging = false;
        if (input != null) {
            input.pointerUp(new PointerEvent(0f, 0f, 0, 0));
        }
    }

    boolean mouseScrolled(double mx, double my, double amount, int screenW, int screenH) {
        if (!open) {
            return false;
        }
        int x = x(screenW);
        int y = y(screenH);
        ensureLayout(height(screenH));
        input.wheel(new WheelEvent(designX(mx, x), designY(my, y), (float) amount, 0));
        return true;
    }

    /**
     * Takes the platform event rather than a bare key code.
     *
     * <p>A raw int is not enough to translate into the kernel's canonical key: 26.2 reports GLFW
     * codes and 26.3 reports SDL codes, so the same physical key is a different number, and the only
     * reliable way to map one to the other is through the platform's own predicates ({@code
     * isEscape}, {@code isCycleFocus}, ...). The previous signature forced this method to compare
     * against {@code InputConstants.KEY_ESCAPE} directly, which silently stopped matching on 26.3 -
     * the same reason Backspace did nothing in the picker's fields.
     */
    boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return keyDown(InputBridge.toKernel(event, true));
    }

    boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
        return keyUp(InputBridge.toKernel(event, false));
    }

    /** Kernel-key entry used when the drawer is dispatched as a {@code Layer}. */
    boolean keyDown(KeyEvent event) {
        if (!open) {
            return false;
        }
        if (event.key() == Keys.ESCAPE) {
            close();
            return true;
        }
        if (input != null) {
            // Carries the modifiers too: the router hands them to the focused control, and text
            // fields read Ctrl to decide whether a letter means "select all" or "type an A".
            input.keyDown(event);
        }
        return true;
    }

    boolean keyUp(KeyEvent event) {
        if (!open || input == null) {
            return false;
        }
        input.keyUp(event);
        return true;
    }

    boolean charTyped(char c) {
        if (!open) {
            return false;
        }
        if (input != null) {
            input.textInput(new TextInputEvent(String.valueOf(c)));
        }
        return true;
    }

    /** IME composition; four of the five hosts never forwarded this. */
    boolean preedit(String text) {
        if (!open || input == null) {
            return false;
        }
        input.preedit(new dev.skypocket.ui.input.PreeditEvent(text, text == null ? 0 : text.length()));
        return true;
    }

    // ---- tree construction --------------------------------------------------------------

    private void rebuildTokenList() {
        tokens.clear();
        isColor.clear();
        for (String name : ThemeStore.colorNames()) {
            // Preserve the JSON token for legacy themes until a primary hover surface uses it.
            if ("primaryHover".equals(name)) continue;
            tokens.add(name);
            isColor.add(true);
        }
        for (String name : ThemeStore.metricNames()) {
            tokens.add(name);
            isColor.add(false);
        }
    }

    /** Forces a rebuild on the next frame. */
    private void invalidate() {
        treeDirty = true;
    }

    /** Recolor attached drawer widgets in place so pointer capture, focus and drafts survive. */
    private void applyPalette(UiElement node) {
        if (node instanceof Control control) control.palette(palette);
        if (node instanceof Card card) card.palette(palette);
        if (node instanceof Text label) label.color(palette.text());
        for (UiElement child : node.children()) applyPalette(child);
    }

    Box ensureLayout(int height) {
        // The settings dropdown can also change the theme while the drawer is visible.
        if (open && !target.equals(ConfigManager.get().clickGuiTheme)) {
            open = false;
            open();
        }
        boolean changed = palette == null || colorGeneration != GuiTheme.generation()
                || metricGeneration != GuiMetrics.generation();
        if (changed) {
            palette = Ui2Theme.floatingPalette();
            colorGeneration = GuiTheme.generation();
            metricGeneration = GuiMetrics.generation();
        }
        boolean rebuild = treeDirty;
        float previousScroll = rebuild && tokenScroll != null ? tokenScroll.scrollY() : 0f;
        if (rebuild) {
            build();
            treeDirty = false;
            layoutHeight = -1;
        }
        if (changed || rebuild) applyPalette(root);
        statusText.value(System.currentTimeMillis() <= statusUntil ? status : "");
        float currentScale = scale();
        if (layoutHeight != height || layoutScale != currentScale) {
            LayoutEngine.layout(root, WIDTH, height, MEASURER);
            tokenScroll.refresh();
            if (rebuild) tokenScroll.scrollTo(previousScroll);
            layoutHeight = height;
            layoutScale = currentScale;
        }
        return root;
    }

    private void build() {
        activeColorEditor = null;
        Box page = new Box(Style.builder()
                .width(Dimension.points(WIDTH))
                .direction(Style.Direction.COLUMN)
                .build());
        // A Box paints nothing, so the surface has to be a Card.
        Card shell = new Card(Style.builder()
                .width(Dimension.points(WIDTH))
                .height(Dimension.percent(100f))
                .direction(Style.Direction.COLUMN)
                .build(), palette);
        page.add(shell);

        shell.add(titleBar());
        metricsText = new Text(ClickGuiPerfMetrics.summary(),
                Style.builder().width(Dimension.percent(100f)).height(Dimension.points(18f))
                        .padding(new Insets(0f, PAD, 0f, PAD)).build(),
                0.65f, TextWeight.REGULAR);
        shell.add(metricsText);
        shell.add(themeRow());

        int editorH = selected != null && isColorToken(selected) ? PICKER_H : METRIC_H;
        // flexShrink(0) on both boxes. A column shrinks its children when they overflow by default,
        // and the token list below grows into whatever is left - without this the fixed-height editor
        // was compressed from 156 to 118 and the picker was cut off mid-row. The editor's height is a
        // design constraint, not a preference.
        Box editor = new Box(Style.builder()
                .width(Dimension.percent(100f))
                .height(Dimension.points(editorH))
                .flexShrink(0f)
                .padding(new Insets(PAD, PAD, 0f, PAD))
                .direction(Style.Direction.COLUMN)
                .build());
        if (ThemeStore.builtIn(target)) {
            editor.add(new Text(Localization.tr("内置主题只读，点 + 创建可编辑副本"),
                    Style.builder().height(22f).build(), 0.78f, TextWeight.REGULAR));
        } else if (selected != null) {
            Box slot = new Box(Style.builder()
                    .width(Dimension.percent(100f))
                    .height(Dimension.points(isColorToken(selected)
                            ? ColorEditor.CONTENT_H : METRIC_H))
                    .flexShrink(0f)
                    .direction(Style.Direction.COLUMN)
                    .build());
            slot.add(isColorToken(selected) ? colorEditor(selected) : metricEditor(selected));
            editor.add(slot);
        }
        shell.add(editor);

        shell.add(tokenList());

        // Expiry changes only this label, never the field currently receiving input.
        statusText = new Text("", Style.builder().position(Style.Position.ABSOLUTE)
                .left(PAD).bottom(PAD).width(WIDTH - 2f * PAD).height(18f).build(),
                0.65f, TextWeight.REGULAR);
        shell.add(statusText);

        if (modal != MODAL_NONE) {
            page.add(modalLayer());
        }

        root = page;
        input = new InputRouter(root);
        // The name field is the reason this modal exists; focusing it means the user can type
        // immediately rather than having to click the field first.
        if (modal == MODAL_NAME) {
            TextField name = findNameField(root);
            if (name != null) input.focus(name);
        }
    }

    /**
     * The modal over the drawer: a scrim, a centred card, a title, and either a name field or a pair
     * of buttons.
     *
     * <p>Everything is absolutely positioned against the drawer, and the scrim is the first child so
     * it sits under the card. While a modal is open it covers the drawer, so clicks that miss the
     * card land on the scrim - which accepts no pointer and therefore does nothing, matching the
     * original behaviour where the confirmation was the only clickable thing.
     */
    private UiElement modalLayer() {
        Box layer = new Box(Style.builder()
                .position(Style.Position.ABSOLUTE)
                .left(0f).top(0f).right(0f).bottom(0f)
                .build());
        // Scrim. A Card rather than a Box because a Box paints nothing.
        layer.add(new Card(Style.builder()
                .position(Style.Position.ABSOLUTE)
                .left(0f).top(0f).right(0f).bottom(0f)
                .build(), palette));

        float cardW = WIDTH - 48f;
        float cardH = modal == MODAL_NAME ? 108f : 88f;
        // Centred horizontally by left + width; vertically by top and bottom both set to a
        // fraction of the layer, plus a fixed height. Absolute positioning resolves the pair
        // against the content box, so equal insets centre the card without knowing its height.
        Box card = new Box(Style.builder()
                .position(Style.Position.ABSOLUTE)
                .left((WIDTH - cardW) / 2f)
                .top(Dimension.percent(50f))
                .width(Dimension.points(cardW))
                .height(Dimension.points(cardH))
                .direction(Style.Direction.COLUMN)
                .padding(Insets.all(12f))
                .gap(8f)
                .build());
        card.add(new Text(modal == MODAL_NAME
                ? Localization.tr("另存为主题")
                : Localization.tr("删除主题 ") + target,
                Style.builder().width(Dimension.percent(100f)).build(),
                0.75f, TextWeight.SEMIBOLD));

        if (modal == MODAL_NAME) {
            TextField field = new TextField(Localization.tr("名称"),
                    Style.builder().width(Dimension.percent(100f))
                            .height(Dimension.points(24f)).build(), palette);
            field.text(nameDraft);
            field.onChange(text -> nameDraft = text);
            card.add(field);
        }

        Box buttons = new Box(Style.builder()
                .width(Dimension.percent(100f))
                .height(Dimension.points(BUTTON_H))
                .direction(Style.Direction.ROW)
                .justify(Style.Justify.END)
                .gap(8f)
                .build());
        buttons.add(menuButton(Localization.tr("取消"), 56f, this::cancelModal));
        buttons.add(menuButton(modal == MODAL_NAME ? Localization.tr("确认") : Localization.tr("删除"),
                56f,
                modal == MODAL_NAME ? this::confirmCreate : this::confirmDelete));
        card.add(buttons);
        layer.add(card);
        return layer;
    }

    /** First TextField in the subtree, used to focus the modal's name input. */
    private static TextField findNameField(UiElement element) {
        if (element instanceof TextField field) {
            return field;
        }
        for (UiElement child : element.children()) {
            TextField found = findNameField(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private UiElement titleBar() {
        Box bar = new Box(Style.builder()
                .width(Dimension.percent(100f))
                .height(Dimension.points(TITLE_H))
                .flexShrink(0f)
                .direction(Style.Direction.ROW)
                .alignItems(Style.Align.CENTER)
                .padding(new Insets(0f, PAD, 0f, PAD))
                .gap(6f)
                .build());
        bar.add(new Text(PanelSettings.themeGroup(target),
                Style.builder().width(Dimension.points(120f)).build(),
                0.75f, TextWeight.SEMIBOLD));
        bar.add(new Box(Style.builder().width(Dimension.points(0f)).flexGrow(1f).build()));
        bar.add(menuButton(ThemeStore.builtIn(target) ? Localization.tr("应用") : Localization.tr("保存"), 52f, this::save));
        bar.add(menuButton(Localization.tr("还原"), 52f, this::restore));
        bar.add(menuButton("×", 24f, this::close));
        return bar;
    }

    private UiElement themeRow() {
        Box row = new Box(Style.builder()
                .width(Dimension.percent(100f))
                .height(Dimension.points(THEME_ROW))
                .flexShrink(0f)
                .direction(Style.Direction.ROW)
                .alignItems(Style.Align.CENTER)
                .padding(new Insets(0f, PAD, 0f, PAD))
                .gap(6f)
                .build());
        row.add(menuButton("‹", 22f, () -> cycleTheme(-1)));
        String label = ThemeStore.label(target);
        String display = dev.skypocket.ui.TextWrap.wrap(label, 240f,
                text -> (int) Math.ceil(UiPlatform.textWidthRaw(text) * 0.75f), 1)
                .stream().findFirst().orElse("");
        row.add(new Text(display,
                Style.builder().width(Dimension.points(240f)).build(),
                0.75f, TextWeight.MEDIUM));
        row.add(menuButton("›", 22f, () -> cycleTheme(1)));
        row.add(menuButton("+", 22f, this::createTheme));
        if (deletable()) row.add(menuButton("−", 22f, this::deleteTheme));
        return row;
    }

    private Button menuButton(String label, float width, Runnable action) {
        return new Button(label, action,
                Style.builder().width(Dimension.points(width))
                        .height(Dimension.points(BUTTON_H)).build(),
                palette, Button.SurfaceMode.MENU_ONLY);
    }

    private ColorEditor colorEditor(String token) {
        // Keep the picker's static cache off under the drawer's scaled pose.
        activeColorEditor = new ColorEditor(() -> ThemeStore.color(token), value -> {
            ThemeStore.setColor(token, value);
            ConfigManager.touch();
        }, palette, false);
        return activeColorEditor;
    }

    private UiElement metricEditor(String token) {
        // Metric values are doubles all the way through ThemeStore, so they pass straight through.
        return new Slider(token, 0, 100, () -> ThemeStore.metric(token),
                value -> {
                    ThemeStore.setMetric(token, value);
                    ConfigManager.touch();
                }, "%.0f", 1,
                Style.builder().width(Dimension.percent(100f))
                        .height(Dimension.points(28f)).build(),
                palette);
    }

    private UiElement tokenList() {
        Box content = new Box(Style.builder()
                .width(Dimension.percent(100f))
                .direction(Style.Direction.COLUMN)
                .build());
        for (String token : tokens) {
            // TokenRow rather than Button: a button has no selected state - only hover and press -
            // and no room for the swatch and hex code that make a colour token recognisable.
            content.add(new TokenRow(token, isColorToken(token), token.equals(selected),
                    Dimension.percent(100f), Dimension.points(LIST_ROW_H),
                    () -> select(token), palette));
        }
        tokenScroll = new ScrollView(Style.builder()
                .width(Dimension.percent(100f))
                .flexGrow(1f)
                .padding(new Insets(0f, PAD, PAD, PAD))
                .build(), content, 24f, true, palette);
        return tokenScroll;
    }

    // ---- behaviour ----------------------------------------------------------------------

    private void select(String token) {
        if (ThemeStore.builtIn(target)) return;
        selected = token;
        invalidate();
    }

    private boolean isColorToken(String token) {
        int index = tokens.indexOf(token);
        return index >= 0 && isColor.get(index);
    }

    private void cycleTheme(int direction) {
        if (themes.isEmpty()) {
            return;
        }
        themeIndex = Math.floorMod(themeIndex + direction, themes.size());
        switchTo(themes.get(themeIndex));
    }

    private void switchTo(String name) {
        // Loading from disk discards unsaved edits, which is the point of switching.
        ThemeStore.apply(name);
        invalidate();
        target = name;
        selected = null;
        ConfigManager.get().clickGuiTheme = name;
        ConfigManager.touch();
        hint(Localization.tr("已切换到 ") + ThemeStore.label(name));
    }

    private void createTheme() {
        // Naming happens in a modal: the drawer has no inline input row, and asking for a name is a
        // decision that should be visible rather than a keystroke that silently renames a copy.
        nameDraft = suggestThemeName();
        modal = MODAL_NAME;
        invalidate();
    }

    /** A free name based on the current one, so confirming without editing still does something. */
    private String suggestThemeName() {
        String base = ThemeStore.label(target);
        String name = base + "-copy";
        int suffix = 2;
        while (containsName(name)) {
            name = base + "-copy" + suffix++;
        }
        return name;
    }

    private boolean containsName(String name) {
        return themes.stream().anyMatch(id -> id.equalsIgnoreCase(name));
    }

    private void confirmCreate() {
        invalidate();
        String name = nameDraft == null ? "" : nameDraft.trim();
        modal = MODAL_NONE;
        if (name.isEmpty()) {
            hint(Localization.tr("名称不能为空"));
            return;
        }
        if (!FileName.usable(name)) {
            hint(Localization.tr("名称包含非法字符"));
            return;
        }
        if (containsName(name)) {
            hint(Localization.tr("主题名称已存在"));
            return;
        }
        if (ThemeStore.create(name)) {
            themes.clear();
            themes.addAll(ThemeStore.names());
            // Even an identical copy needs a new dropdown snapshot containing its filename.
            switchTo(name);
            themeIndex = Math.max(0, themes.indexOf(name));
            commitSelection();
            hint(Localization.tr("已另存为 ") + name);
        } else {
            hint(Localization.tr("另存失败，见日志"));
        }
    }

    private void deleteTheme() {
        if (!deletable()) {
            hint(Localization.tr("内置主题不可删除"));
            return;
        }
        modal = MODAL_DELETE;
        invalidate();
    }

    private void confirmDelete() {
        invalidate();
        modal = MODAL_NONE;
        if (ThemeStore.delete(target)) {
            themes.clear();
            themes.addAll(ThemeStore.names());
            themeIndex = 0;
            switchTo(ModConfig.DARK_THEME);
            commitSelection();
            hint(Localization.tr("已删除"));
        } else {
            hint(Localization.tr("删除失败，见日志"));
        }
    }

    private void cancelModal() {
        modal = MODAL_NONE;
        invalidate();
    }

    /** Built-in themes are the fallback when everything else is gone, so they stay. */
    private boolean deletable() {
        return !ThemeStore.builtIn(target) && FileName.usable(target);
    }

    private void restore() {
        if (snapshotColors != null && snapshotMetrics != null) {
            ThemeStore.apply(snapshotColors, snapshotMetrics);
            target = snapshotName;
            selected = null;
            themeIndex = Math.max(0, themes.indexOf(target));
            ConfigManager.get().clickGuiTheme = snapshotName;
            ConfigManager.touch();
        }
        invalidate();
    }

    private void commitSelection() {
        snapshotColors = GuiTheme.current();
        snapshotMetrics = GuiMetrics.current();
        snapshotName = target;
        ConfigManager.get().clickGuiTheme = target;
        ConfigManager.touch();
    }

    private void save() {
        if (ThemeStore.builtIn(target)) {
            ThemeStore.apply(target);
            commitSelection();
            hint(Localization.tr("已切换到 ") + ThemeStore.label(target));
        } else if (ThemeStore.save(target)) {
            commitSelection();
            hint(Localization.tr("已保存到 ") + target + ".json");
        } else {
            hint(Localization.tr("保存失败，见日志"));
        }
    }

    private void hint(String text) {
        status = text;
        statusUntil = System.currentTimeMillis() + 3000;
    }

    // ---- coordinate conversion ----------------------------------------------------------

    /** Pose scale the drawer is drawn at; input divides by the same factor. */
    private static float scale() {
        return Math.max(0.05f, ClickGuiMetrics.effectiveScale());
    }

    /** Screen point -> drawer design coordinates. */
    private static float designX(double screenX, int drawerX) {
        return (float) ((screenX - drawerX) / scale());
    }

    private static float designY(double screenY, int drawerY) {
        return (float) ((screenY - drawerY) / scale());
    }

    // ---- geometry -----------------------------------------------------------------------
    //
    // Two unit systems meet here. The tree is laid out in design units (WIDTH, the editor sizes),
    // and drawn through pose.scale(scale), so its on-screen size is design × scale. Positions and
    // the drag rectangle are in *screen* units, because that is what the host passes in and what
    // the pose origin needs. height() returns design units for the layout, heightOnScreen() the
    // matching screen extent.

    /** Drawer width in design units. */
    private static float widthDesign() {
        return WIDTH;
    }

    /** Drawer height in design units, for layout. */
    static int height(int screenH) {
        return (int) Math.max(120f, Math.min((screenH - 24) / scale(), 460f));
    }

    /** Drawer height in screen units, for positioning and hit bounds. */
    private static int heightScreen(int screenH) {
        return Math.round(height(screenH) * scale());
    }

    int x(int screenW) {
        int docked = Math.round(screenW - widthDesign() * scale() - 12);
        int value = left >= 0 ? left : docked;
        // Clamped on read as well as on write: a window resize can leave a dragged position outside.
        return Math.max(12, Math.min(Math.max(12, docked), value));
    }

    int y(int screenH) {
        int hScreen = heightScreen(screenH);
        int docked = Math.max(12, (screenH - hScreen) / 2);
        int value = top >= 0 ? top : docked;
        return Math.max(12, Math.min(Math.max(12, screenH - hScreen - 12), value));
    }
}
