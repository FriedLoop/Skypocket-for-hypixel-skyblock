package dev.skypocket.hud.editor;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.Feature;
import dev.skypocket.gui.HudEditorLauncher;
import dev.skypocket.gui.ModuleRegistry;
import dev.skypocket.gui.WarningToast;
import dev.skypocket.sound.SoundManager;
import dev.skypocket.config.ModConfig;

import dev.skypocket.hud.HudPositionSync;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.hud.HudSpecRegistry;
import dev.skypocket.hud.StatsBarHudElement;
import dev.skypocket.i18n.Localization;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.host.Layer;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.PreeditEvent;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.gui.GuiPixels;
import dev.skypocket.render.font.HudText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import dev.skypocket.ui.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Unified drag editor for the HUD elements (clock / world day / FPS-TPS-Ping / the stat rows and bars).
 *
 * <p>Every element is drawn at its real HUD position and can be selected by clicking it, dragged,
 * resized (bars: the edge handles; everything else: the wheel) and nudged with the arrow keys. The
 * controls live in a floating card that can be dragged out of the way, because the bottom of the screen
 * is exactly where HUD elements tend to be placed.
 */
public class HudPositionEditorScreen extends dev.skypocket.ui.mc.host.UiHost {

    private final Screen parent;
    private final EditorLayer editorLayer = new EditorLayer();
    private boolean pointerCaptured;
    private int hoverX;
    private int hoverY;
    private HudSpec selected;    /** Right-click settings card: the selected element's module settings (see {@link HudSettingsCard}). */
    private final HudSettingsCard settingsCard = new HudSettingsCard();
    private boolean dragging;
    private final WarningToast warning = new WarningToast();
    private final LockedDrag lockedDrag = new LockedDrag();

    /** One warning attempt per drag. WarningToast separately suppresses rapid repeat attempts. */
    static final class LockedDrag {
        private double pressX, pressY;
        private boolean warned;

        void begin(double x, double y) {
            pressX = x;
            pressY = y;
            warned = false;
        }

        boolean shouldWarn(double x, double y) {
            if (warned || Math.hypot(x - pressX, y - pressY) < 1) return false;
            warned = true;
            return true;
        }
    }
    /**
     * The floating panel: a draggable card that shows the current selection and the hints.
     *
     * <p>It replaced the row of controls pinned to the bottom of the screen. That row sat exactly where
     * HUD elements usually go, so placing anything near the bottom meant fighting the UI; a card the
     * player can drag out of the way solves it without hiding the information.
     */
    private int panelX;
    private int panelY;
    private boolean panelPlaced;
    private boolean panelDragging;
    private double panelGrabX;
    private double panelGrabY;
    /** The card sizes itself to its widest row, within these bounds. */
    private static final int PANEL_MIN_W = 180;
    private static final int PANEL_MAX_W = 360;
    private int panelW = 250;
    /** Height of the title strip - the part you grab to move the panel. */
    private static final int PANEL_TITLE_H = 16;
    private static final int PANEL_PAD = 8;
    private static final int PANEL_LINE_H = 11;

    /**
     * Scale applied to this card's text.
     *
     * <p>ClickGuiFonts lays text out at a design size of 18; the card was drawn with Minecraft's own
     * Font at about 9, and its row height is 11. Drawing at the design size put 18px glyphs on an 11px
     * row, so consecutive lines overlapped. Half the design size is the same number of pixels the card
     * used to use, which is why the layout numbers below did not have to change.
     */
    private static final float CARD_TEXT_SCALE = 0.5f;
    /** Selection, position, size, then two or three context-sensitive hints. */
    private int panelRowsCount = 6;
    /** Grid spacing in GUI pixels, and the colour of a normal line. */
    private static final int GRID = 20;
    private static final int GRID_COLOR = 0x14FFFFFF;
    /**
     * 0 = moving, 1 = dragging the right edge (width), 2 = the bottom edge (height), 3 = the corner.
     *
     * <p>Bars are the only targets with an independent width and height, so only they can be resized;
     * every other element's size is either its text's or a single scale factor.
     */
    private int resizeMode;
    /**
     * The element being resized, when it declares independent width and height.
     *
     * <p>Replaces a {@code StatsBarHudElement.Kind} field: the editor used to know that a bar's size
     * lived in that class's arrays, so resizing anything else needed a new branch. Now the spec hands
     * over a {@link dev.skypocket.hud.HudSpec.Resizable} and the editor just calls setWidth/setHeight.
     */
    private dev.skypocket.hud.HudSpec.Resizable resizeResizable;
    private HudSpec resizeTarget;
    private int resizeOriginX;
    private int resizeOriginY;
    private HudSpec dragTarget;
    /**
     * How far outside a box a click may land and still select it (GUI px). Some elements are only a
     * few pixels tall - a bar is 6 by default - so an exact hit is not something to require.
     */
    private static final int GRAB_SLACK = 8;
    /** What the player sees: a small square, 3 px across. */
    private static final int HANDLE_DOT = 3;
    /** What the mouse tests against - larger than the dot, so a 3 px square is still easy to grab. */
    private static final int HANDLE_HIT = 7;

    /** What one wheel notch changes the scale by: the same grid the sliders snap to. */
    private static final float WHEEL_STEP = ModConfig.SCALE_GRID;
    /** Resize mode 4: dragging a non-bar element's corner scales it. */
    private static final int MODE_SCALE = 4;
    private float resizeStartScale;
    private int resizeStartW;
    private int resizeStartH;
    private double dragOffsetX;
    private double dragOffsetY;
    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("hudEditor");
    /** Targets already reported as unresponsive, so a drag logs once instead of once per frame. */
    private final Set<HudSpec> ignored = new HashSet<>();

    /**
     * Per-frame measurement caches.
     *
     * <p>{@code bounds()} runs for every target and internally asks for that target's lines and text
     * width; drawing then asks for the same lines again. Without this every string is built twice per
     * target per frame. The caches only live while {@code extractRenderState} runs - the mouse handlers
     * measure live values, where a stale box would show as a frame that lags behind the cursor.
     */
    private final Map<HudSpec, List<String>> linesCache = new HashMap<>();
    private final Map<HudSpec, int[]> boundsCache = new HashMap<>();
    private boolean renderPass;

    private String pendingTarget;
    private final String sourceModule;

    /** A shared HUD can be opened from any contributing module, even if the live owner differs. */
    public static List<HudEditorLauncher.Target> targets(Feature module) {
        return targets(module, HudSpecRegistry.all(), ConfigManager.get());
    }

    static List<HudEditorLauncher.Target> targets(Feature module, List<HudSpec> specs, ModConfig cfg) {
        return specs.stream().filter(spec -> module.id().equals(spec.moduleId())
                        || module.settings().stream().anyMatch(row -> row.explicitlyTargets(spec.targetName())))
                .map(spec -> new HudEditorLauncher.Target(spec.targetName(),
                        Localization.tr(spec.label()), spec.visible(cfg)))
                .toList();
    }

    public HudPositionEditorScreen(Screen parent, String moduleId, String target) {
        super(Component.literal(Localization.tr("HUD 位置调整")));
        this.parent = parent;
        sourceModule = moduleId;
        pendingTarget = target;
    }

    @Override
    protected void init() {
        // Register for text input. Without this the screen never receives charTyped at all, so the
        // settings card's TextFields - hex and RGBA in the colour picker - could be focused and
        // selected and pasted into, but never typed into. Pasting worked because Ctrl+V arrives as a
        // key event; only the character stream is gated by this registration, which is what made the
        // symptom look like "the field is half working" rather than "this screen cannot type".
        registerTextInput();
        settingsCard.resize(width, height);
        StatsBarHudElement.setEditorPreview(true);
        clampPanel();
        if (HudSpecRegistry.count() == 0) {
            LOGGER.warn("HUD position editor: no HUD specs registered; nothing can be edited");
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- per-target config access ---

    private int x(HudSpec spec, ModConfig cfg) {
        return spec.x(cfg);
    }

    private void setX(HudSpec spec, ModConfig cfg, int v) {
        int clamped = HudPositionSync.clampOrigin(v, width);
        spec.setX(cfg, clamped);
        verify(spec, x(spec, cfg) == clamped, "X");
    }

    private int y(HudSpec spec, ModConfig cfg) {
        return spec.y(cfg);
    }

    private void setY(HudSpec spec, ModConfig cfg, int v) {
        int clamped = HudPositionSync.clampOrigin(v, height);
        spec.setY(cfg, clamped);
        verify(spec, y(spec, cfg) == clamped, "Y");
    }

    private float scale(HudSpec spec, ModConfig cfg) {
        return (float) spec.scale(cfg);
    }

    private void setScale(HudSpec spec, ModConfig cfg, float v) {
        spec.setScale(cfg, v);
        verify(spec, Math.abs(scale(spec, cfg) - v) < 0.001f, "scale");
    }

    private void verify(HudSpec spec, boolean applied, String what) {
        if (!applied && ignored.add(spec)) {
            LOGGER.warn("HUD position editor: {} accepted no new {} - the target has no writer",
                    spec.targetName(), what);
        }
    }

    private static boolean visible(HudSpec spec, ModConfig cfg) {
        return spec.visible(cfg);
    }

    private static HudSpec firstVisible(ModConfig cfg) {
        for (HudSpec spec : HudSpecRegistry.all()) {
            if (visible(spec, cfg)) {
                return spec;
            }
        }
        return null;
    }

    private List<String> lines(HudSpec spec, Minecraft mc, ModConfig cfg) {
        if (renderPass) {
            List<String> cached = linesCache.get(spec);
            if (cached != null) {
                return cached;
            }
        }
        List<String> computed = spec.lines();
        if (renderPass) {
            linesCache.put(spec, computed);
        }
        return computed;
    }

    private int lineHeight(HudSpec spec, ModConfig cfg) {
        return spec.lineHeight(cfg, HudText.lineHeight(cfg));
    }

    /** Fills {@code out} with {x, y, width, height} of the spec's HUD bounds. */
    private void bounds(HudSpec spec, Minecraft mc, ModConfig cfg, int[] out) {
        if (renderPass) {
            int[] cached = boundsCache.get(spec);
            if (cached != null) {
                System.arraycopy(cached, 0, out, 0, 4);
                return;
            }
        }
        computeBounds(spec, mc, cfg, out);
        if (renderPass) {
            boundsCache.put(spec, out.clone());
        }
    }

    private void computeBounds(HudSpec spec, Minecraft mc, ModConfig cfg, int[] out) {
        if (spec.bounds() != null) {
            spec.bounds().measure(cfg, x(spec, cfg), y(spec, cfg), lines(spec, mc, cfg),
                    scale(spec, cfg), out);
            return;
        }
        List<String> ls = lines(spec, mc, cfg);
        float s = scale(spec, cfg);
        int w = 0;
        for (String line : ls) {
            w = Math.max(w, (int) Math.ceil(HudText.width(cfg, line, s) * s));
        }
        int pitch = lineHeight(spec, cfg);
        out[0] = x(spec, cfg);
        out[1] = y(spec, cfg);
        out[2] = w;
        out[3] = (int) Math.ceil(pitch * ls.size() * s);
    }

    private String label(HudSpec spec) {
        return Localization.tr(spec.label());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        this.hoverX = mouseX;
        this.hoverY = mouseY;
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    protected void paintHost(GuiGraphicsExtractor graphics, float partialTick) {
        // This screen draws at 1:1 (only the per-element previews scale), but ClickGuiFonts picks its
        // glyph raster from a *global* renderScale that the panel sets while it is open. Without this
        // the editor inherits whatever the panel last left there, so the raster is built for a
        // different size than the pose it is drawn at and every label is resampled - which is exactly
        // the soft text this screen showed. The panel re-sets it every frame, so nothing else changes.
        ClickGuiFonts.setRenderScale(1.0f);
        ModConfig cfg = ConfigManager.get();
        Minecraft mc = Minecraft.getInstance();
        int mouseX = hoverX;
        int mouseY = hoverY;

        // Measurement caches are per frame: each target's box and lines are computed once below and
        // reused by the drawing loop (see the fields).
        renderPass = true;
        linesCache.clear();
        boundsCache.clear();

        drawGrid(graphics);

        // A switched-off feature has no HUD element, so it must not appear here either - and the card
        // must not describe one. Keeping the selection on a visible target also keeps the wheel and the
        // arrow keys from editing something the player cannot see.
        if (pendingTarget != null) {
            HudSpec target = HudSpecRegistry.byTarget(pendingTarget);
            pendingTarget = null;
            if (target != null && visible(target, cfg)) {
                selected = target;
                openSettingsCard(target, sourceModule);
            }
        }
        if (selected != null && !visible(selected, cfg)) settingsCard.close();
        if (selected == null || !visible(selected, cfg)) {
            selected = firstVisible(cfg);
        }

        // Every enabled HUD element at its real position; the selected one framed green.
        int[] b = new int[4];
        for (HudSpec spec : HudSpecRegistry.all()) {
            if (!visible(spec, cfg)) {
                continue;
            }
            bounds(spec, mc, cfg, b);
            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(b[0], b[1]);
            float s = scale(spec, cfg);
            pose.scale(s, s);
            if (spec.preview() != null) {
                spec.preview().draw(graphics, cfg);
            } else {
                int lineH = lineHeight(spec, cfg);
                int ly = 0;
                int color = spec.previewColor(cfg);
                for (String line : lines(spec, mc, cfg)) {
                    HudText.draw(graphics, cfg, line, 0, ly, color, true, s);
                    ly += lineH;
                }
            }
            pose.popMatrix();
            graphics.outline(b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2,
                    spec == selected ? 0xFF3A9E5F : 0xFFFFFF00);
            if (spec == selected && b[2] > 0 && b[3] > 0) {
                int right = b[0] + b[2];
                int bottom = b[1] + b[3];
                if (spec.resizable() != null) {
                    handle(graphics, right, b[1] + b[3] / 2, HANDLE_DOT);
                    handle(graphics, b[0] + b[2] / 2, bottom, HANDLE_DOT);
                }
                handle(graphics, right, bottom, HANDLE_DOT);
            }
        }

        if (selected != null) {
            drawPanel(graphics, cfg);
        }
        settingsCard.draw(graphics, mouseX, mouseY);
        warning.draw(graphics);
        renderPass = false;
    }

    /** The floating card: selection, position, size and the hints. Drawn on top of everything. */
    private void drawPanel(GuiGraphicsExtractor graphics, ModConfig cfg) {
        // Everything this card measures or draws happens at the card's own text scale, so the size it
        // computes and the size it paints use one number. Push and pop around the whole body rather
        // than per call: updatePanelSize measures the same strings drawPanel paints, and letting the
        // two run at different scales is what made the card size itself from the wrong width.
        ClickGuiFonts.pushScreenTextScale(CARD_TEXT_SCALE);
        try {
            drawPanelContents(graphics, cfg);
        } finally {
            ClickGuiFonts.popScreenTextScale();
        }
    }

    private void drawPanelContents(GuiGraphicsExtractor graphics, ModConfig cfg) {
        List<String> rows = panelRows(cfg);
        panelRowsCount = rows.size();
        updatePanelSize(rows);
        ensurePanelPlaced();
        int x = panelX;
        int y = panelY;
        int h = panelHeight();
        // Rounded, no border: the card is meant to sit quietly over the game, not to frame itself in the
        // selection colour (which now belongs to the element being edited, not to the UI).
        GuiPixels.fillRoundedRect(graphics, x, y, panelW, h, 4,
                0xE6000000 | (ClickGuiStyle.cardFloat() & 0xFFFFFF));
        GuiPixels.fillRoundedTopRect(graphics, x, y, panelW, PANEL_TITLE_H, 4,
                0xE6000000 | (ClickGuiStyle.cardFloatTitle() & 0xFFFFFF));
        // Drawn through ClickGuiFonts, not the vanilla Font. The screen already pins the
        // rasterisation scale to 1 for the rest of its drawing, so this is the same size as the panel
        // sections and it shares their hinting and weight - one font for the whole GUI instead of two
        // that nearly match.
        String title = Localization.tr("HUD 位置调整");
        ClickGuiFonts.drawText(graphics, title, x + panelW / 2 - ClickGuiFonts.width(title) / 2f,
                y + (PANEL_TITLE_H - ClickGuiFonts.lineHeight()) / 2f, ClickGuiStyle.text(), false);

        int tx = x + PANEL_PAD;
        int ty = y + PANEL_TITLE_H + PANEL_PAD;
        for (int i = 0; i < rows.size(); i++) {
            // One colour for the whole card. It used to fade (EE -> BB -> 9A) to mark the hints as
            // secondary, but consecutive lines read as a vertical gradient rather than as emphasis.
            // Trimmed rather than allowed to run past the card: the width is measured from these very
            // rows, so the only case that can overflow is a label longer than the screen.
            row(graphics, fit(rows.get(i), panelW - PANEL_PAD * 2), tx, ty, ClickGuiStyle.cardText());
            ty += PANEL_LINE_H;
        }
    }

    /** The card's rows; also what its width is measured from. */
    private List<String> panelRows(ModConfig cfg) {
        List<String> rows = new ArrayList<>(6);
        rows.add(Localization.tr("当前: ") + label(selected));
        boolean locked = selected.positionLocked(cfg);
        rows.add(locked ? Localization.tr("位置已锁定（自动居中）")
                : String.format(Localization.tr("位置 X=%d Y=%d"), x(selected, cfg), y(selected, cfg)));
        // A resizable element reports its own size, so this no longer looks anything up by name.
        dev.skypocket.hud.HudSpec.Resizable resizable = selected.resizable();
        if (resizable != null) {
            rows.add(String.format(Localization.tr("尺寸 %d×%d  缩放 %.2f"),
                    resizable.width(cfg), resizable.height(cfg), scale(selected, cfg)));
        } else {
            rows.add(String.format(Localization.tr("缩放 %.2f"), scale(selected, cfg)));
        }
        if (locked) {
            rows.add(Localization.tr("滚轮或把手调整缩放"));
        } else {
            rows.add(Localization.tr("拖动移动 · 把手改尺寸"));
            rows.add(Localization.tr("方向键微调 · 滚轮缩放"));
        }
        rows.add(Localization.tr("右键打开设置 · ESC 退出"));
        return rows;
    }

    /** Sizes the card to its widest row, so nothing is ever clipped by a fixed width. */
    private void updatePanelSize(List<String> rows) {
        // The title counts too, otherwise a long one would stick out of the card.
        int widest = ClickGuiFonts.width(Localization.tr("HUD 位置调整"));
        for (String row : rows) {
            widest = Math.max(widest, ClickGuiFonts.width(row));
        }
        panelW = Math.max(PANEL_MIN_W,
                Math.min(Math.min(PANEL_MAX_W, width - 20), widest + PANEL_PAD * 2));
    }

    private void row(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        ClickGuiFonts.drawText(graphics, text, x, y, color, false);
    }

    /** Shortens {@code text} with an ellipsis when it does not fit in {@code maxWidth}. */
    private String fit(String text, int maxWidth) {
        // Measured with the same font that draws it. Mixing the two made the ellipsis land in the
        // wrong place and the card size itself from a width nothing was painted at.
        if (ClickGuiFonts.width(text) <= maxWidth) {
            return text;
        }
        int ellipsis = ClickGuiFonts.width("…");
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ClickGuiFonts.width(out.toString() + ch) + ellipsis > maxWidth) {
                break;
            }
            out.append(ch);
        }
        return out + "…";
    }

    private int panelHeight() {
        return PANEL_TITLE_H + PANEL_PAD * 2 + panelRowsCount * PANEL_LINE_H;
    }

    private void ensurePanelPlaced() {
        if (!panelPlaced) {
            panelPlaced = true;
            panelX = width / 2 - panelW / 2;
            panelY = height - panelHeight() - 12;
        }
        clampPanel();
    }

    /** Keeps the card on screen after a drag or a window resize. */
    private void clampPanel() {
        int h = panelHeight();
        panelX = Math.max(2, Math.min(Math.max(2, width - panelW - 2), panelX));
        panelY = Math.max(2, Math.min(Math.max(2, height - h - 2), panelY));
    }

    private boolean insidePanel(double mx, double my) {
        return mx >= panelX && mx <= panelX + panelW
                && my >= panelY && my <= panelY + panelHeight();
    }

    /**
     * A faint grid with a heavier cross through the exact centre of the screen.
     *
     * <p>Grid lines step outwards from the centre, so one of them always lands on the middle (otherwise
     * the cross and the grid would disagree by a few pixels). The cross is 2 px wide rather than 3: an odd
     * width cannot be centred on a pixel boundary, and "the crossing point is exactly the middle" was the
     * requirement, so the even width wins.
     */
    private void drawGrid(GuiGraphicsExtractor graphics) {
        int cx = width / 2;
        int cy = height / 2;
        for (int gx = cx % GRID; gx < width; gx += GRID) {
            graphics.fill(gx, 0, gx + 1, height, GRID_COLOR);
        }
        for (int gy = cy % GRID; gy < height; gy += GRID) {
            graphics.fill(0, gy, width, gy + 1, GRID_COLOR);
        }
        int axis = 0x3AFFFFFF;
        graphics.fill(cx - 1, 0, cx + 1, height, axis);
        graphics.fill(0, cy - 1, width, cy + 1, axis);
    }

    private boolean handlePointerDown(double mx, double my, int button, int modifiers) {
        ModConfig cfg = ConfigManager.get();
        Minecraft mc = Minecraft.getInstance();
        if (settingsCard.mouseClicked(mx, my, button, modifiers)) {
            return true;
        }
        if (button == PointerEvent.LEFT && settingsCard.isOpen()) {
            settingsCard.close();
        }
        ensurePanelPlaced();
        if (insidePanel(mx, my)) {
            if (my < panelY + PANEL_TITLE_H) {
                panelDragging = true;
                panelGrabX = mx - panelX;
                panelGrabY = my - panelY;
            }
            return true;
        }
        int[] b = new int[4];
        HudSpec best = null;
        int bestArea = Integer.MAX_VALUE;
        int bestDistance = Integer.MAX_VALUE;
        for (HudSpec t : HudSpecRegistry.all()) {
            if (!visible(t, cfg)) {
                continue;
            }
            bounds(t, mc, cfg, b);
            int dx = outside(mx, b[0], b[2]);
            int dy = outside(my, b[1], b[3]);
            if (dx == 0 && dy == 0) {
                int area = b[2] * b[3];
                if (area < bestArea) {
                    bestArea = area;
                    best = t;
                    bestDistance = 0;
                }
            } else if (bestArea == Integer.MAX_VALUE && dx + dy < bestDistance) {
                bestDistance = dx + dy;
                best = t;
            }
        }
        if (button == PointerEvent.RIGHT) {
            if (best != null && bestDistance <= GRAB_SLACK) {
                selected = best;
                openSettingsCard(best, best.moduleId());
            } else {
                settingsCard.close();
            }
            return true;
        }
        if (button != PointerEvent.LEFT) {
            return false;
        }
        if (best != null && bestDistance <= GRAB_SLACK) {
            boolean wasSelected = best == selected;
            selected = best;
            dragging = true;
            dragTarget = best;
            lockedDrag.begin(mx, my);
            bounds(best, mc, cfg, b);
            boolean barTarget = best.resizable() != null;
            dragOffsetX = mx - (barTarget ? x(best, cfg) : b[0]);
            dragOffsetY = my - (barTarget ? y(best, cfg) : b[1]);
            resizeMode = 0;
            HudSpec.Resizable resizable = best.resizable();
            int mode = wasSelected ? handleAt(b, mx, my, barTarget) : 0;
            if (mode != 0) {
                resizeMode = mode;
                resizeResizable = resizable;
                resizeTarget = best;
                resizeStartScale = scale(best, cfg);
                resizeStartW = b[2];
                resizeStartH = b[3];
                resizeOriginX = best.positionLocked(cfg) ? b[0] : x(best, cfg);
                resizeOriginY = best.positionLocked(cfg) ? b[1] : y(best, cfg);
            }
            return true;
        }
        return false;
    }

    private boolean handlePointerMove(double mx, double my) {
        if (!pointerCaptured && !panelDragging && !dragging) {
            return settingsCard.mouseMoved(mx, my);
        }
        if (settingsCard.mouseDragged(mx, my)) {
            return true;
        }
        if (panelDragging) {
            panelX = (int) Math.round(mx - panelGrabX);
            panelY = (int) Math.round(my - panelGrabY);
            clampPanel();
            return true;
        }
        if (dragging) {
            ModConfig cfg = ConfigManager.get();
            if (resizeMode == MODE_SCALE && resizeTarget != null) {
                double baseW = Math.max(1, resizeStartW);
                double baseH = Math.max(1, resizeStartH);
                double fx = (mx - resizeOriginX) / baseW;
                double fy = (my - resizeOriginY) / baseH;
                double factor = Math.max(fx, fy);
                float s = snapScale((float) (resizeStartScale * Math.max(0.05, factor)));
                setScale(resizeTarget, cfg, s);
                verify(resizeTarget, Math.abs(scale(resizeTarget, cfg) - s) < 0.001f, "scale");
                return true;
            }
            if (resizeMode != 0 && resizeResizable != null) {
                float s = Math.max(0.01f, scale(resizeTarget, cfg));
                HudSpec.Resizable r = resizeResizable;
                int w = (resizeMode & 1) != 0
                        ? Math.round((float) ((mx - resizeOriginX) / s))
                        : r.width(cfg);
                int h = (resizeMode & 2) != 0
                        ? Math.round((float) ((my - resizeOriginY) / s))
                        : r.height(cfg);
                int cw = Math.max(r.minWidth(), Math.min(r.maxWidth(), w));
                int ch = Math.max(r.minHeight(), Math.min(r.maxHeight(), h));
                r.setWidth(cfg, cw);
                r.setHeight(cfg, ch);
                verify(resizeTarget, r.width(cfg) == cw, "width");
                return true;
            }
            if (dragTarget.positionLocked(cfg)) {
                if (lockedDrag.shouldWarn(mx, my)) {
                    if (warning.show(Localization.tr("已开启自动居中，请先关闭自动居中再调整 HUD 位置。"))) {
                        SoundManager.play(SoundManager.DEFAULT_SOUND, .7f, 1f);
                    }
                }
                return true;
            }
            setX(dragTarget, cfg, (int) Math.round(mx - dragOffsetX));
            setY(dragTarget, cfg, (int) Math.round(my - dragOffsetY));
            return true;
        }
        return false;
    }

    private boolean handlePointerUp(double mx, double my, int button, int modifiers) {
        if (settingsCard.mouseReleased(mx, my, button, modifiers)) {
            return true;
        }
        if (panelDragging) {
            panelDragging = false;
            return true;
        }
        if (dragging) {
            dragging = false;
            resizeMode = 0;
            return true;
        }
        return false;
    }

    private boolean handleWheel(double mx, double my, double verticalAmount) {
        if (settingsCard.mouseScrolled(mx, my, verticalAmount)) {
            return true;
        }
        ModConfig cfg = ConfigManager.get();
        double dir = Math.signum(verticalAmount);
        if (dir == 0 || selected == null) {
            return true;
        }
        float s = scale(selected, cfg) + (float) dir * WHEEL_STEP;
        setScale(selected, cfg, snapScale(s));
        return true;
    }

    private boolean handleKeyDown(KeyEvent event) {
        boolean shift = Modifiers.shift(event.modifiers());
        boolean ctrl = Modifiers.control(event.modifiers());
        int key = event.key();
        if (settingsCard.keyPressed(key, shift, ctrl)) {
            return true;
        }
        if (key == Keys.ESCAPE && settingsCard.isOpen()) {
            settingsCard.close();
            return true;
        }
        if (key == Keys.ESCAPE) {
            onClose();
            return true;
        }
        if (key == Keys.LEFT || key == Keys.RIGHT || key == Keys.UP || key == Keys.DOWN) {
            ModConfig cfg = ConfigManager.get();
            if (selected == null || selected.positionLocked(cfg)) {
                return true;
            }
            switch (key) {
                case Keys.LEFT -> setX(selected, cfg, x(selected, cfg) - 1);
                case Keys.RIGHT -> setX(selected, cfg, x(selected, cfg) + 1);
                case Keys.UP -> setY(selected, cfg, y(selected, cfg) - 1);
                case Keys.DOWN -> setY(selected, cfg, y(selected, cfg) + 1);
                default -> { }
            }
            return true;
        }
        return false;
    }

    /** Opens the settings card for an element, anchored on its right edge. */
    private void openSettingsCard(HudSpec t, String moduleId) {
        Feature feature = ModuleRegistry.byId(moduleId);
        if (feature == null) {
            settingsCard.close();
            return;
        }
        int[] b = new int[4];
        bounds(t, Minecraft.getInstance(), ConfigManager.get(), b);
        settingsCard.open(label(t), feature, t.targetName(), b[0], b[0] + b[2], b[1], width, height);
    }

    /**
     * Which resize handle a point is on: 1 = width (right edge), 2 = height (bottom edge), 3 = both
     * (corner), 0 = none.
     *
     * <p>Small boxes rather than "within N px of an edge": a distance test along the whole edge made an
     * ordinary grab near the end of a bar resize it by accident, and shrinking the distance only made the
     * handles impossible to hit. The same boxes are drawn on the selected bar (see extractRenderState), so
     * the target is visible instead of guessed.
     */
    private static int handleAt(int[] b, double mx, double my, boolean bar) {
        int right = b[0] + b[2];
        int bottom = b[1] + b[3];
        if (!bar) {
            // Everything except a bar has a single handle: its corner, which scales the element. Bars get
            // their own three (free transform), so the two kinds do not compete for the same spot.
            return inHandle(right, bottom, mx, my, HANDLE_HIT) ? MODE_SCALE : 0;
        }
        if (inHandle(right, bottom, mx, my, HANDLE_HIT)) {
            return 3;
        }
        if (inHandle(right, b[1] + b[3] / 2, mx, my, HANDLE_HIT)) {
            return 1;
        }
        if (inHandle(b[0] + b[2] / 2, bottom, mx, my, HANDLE_HIT)) {
            return 2;
        }
        return 0;
    }

    private static boolean inHandle(int cx, int cy, double mx, double my, int size) {
        double half = size / 2.0;
        return Math.abs(mx - cx) <= half && Math.abs(my - cy) <= half;
    }

    /** A filled square centred on a handle position, in the selection colour. */
    private static void handle(GuiGraphicsExtractor graphics, int cx, int cy, int size) {
        int half = size / 2;
        graphics.fill(cx - half, cy - half, cx - half + size, cy - half + size, 0xFF3A9E5F);
    }

    /**
     * How far a point lies outside a box (GUI px), zero when it is inside. Used both to pick what was
     * clicked and to allow a near miss, which is what makes a 6 px tall bar reachable.
     */
    private static int outside(double value, int from, int size) {
        if (value < from) {
            return (int) Math.ceil(from - value);
        }
        if (value > from + size) {
            return (int) Math.ceil(value - from - size);
        }
        return 0;
    }

    /** Clamps a scale and lands it on the shared grid, so both entry points produce the same numbers. */
    private static float snapScale(float value) {
        float clamped = Math.max(ModConfig.SCALE_MIN, Math.min(ModConfig.SCALE_MAX, value));
        return Math.round(clamped / ModConfig.SCALE_GRID) * ModConfig.SCALE_GRID;
    }

    @Override
    protected List<Layer> layers() {
        return List.of(editorLayer);
    }

    @Override
    protected float toDesignX(double screenX) {
        return (float) screenX;
    }

    @Override
    protected float toDesignY(double screenY) {
        return (float) screenY;
    }

    @Override
    protected void ensureLaidOut() {
    }

    private final class EditorLayer implements Layer {
        @Override
        public Rect boundsOnScreen() {
            return new Rect(0, 0, width, height);
        }

        @Override
        public boolean isOpen() {
            return true;
        }

        @Override
        public void paint(UiPainter painter) {
        }

        @Override
        public boolean pointerDown(float x, float y, int button, int modifiers) {
            boolean used = handlePointerDown(x, y, button, modifiers);
            if (used) {
                pointerCaptured = true;
            }
            return used;
        }

        @Override
        public boolean pointerMove(float x, float y, int modifiers) {
            return handlePointerMove(x, y);
        }

        @Override
        public boolean pointerUp(float x, float y, int button, int modifiers) {
            boolean used = handlePointerUp(x, y, button, modifiers);
            pointerCaptured = false;
            return used;
        }

        @Override
        public boolean wheel(float x, float y, float delta, int modifiers) {
            return handleWheel(x, y, delta);
        }

        @Override
        public boolean keyDown(KeyEvent event) {
            return handleKeyDown(event);
        }

        @Override
        public boolean keyUp(KeyEvent event) {
            return false;
        }

        @Override
        public boolean textInput(String text) {
            return !text.isEmpty() && settingsCard.charTyped(text.charAt(0));
        }

        @Override
        public boolean preedit(PreeditEvent event) {
            return settingsCard.preedit(event == null ? "" : event.text());
        }

        @Override
        public boolean hasFocus() {
            return true;
        }

        @Override
        public void clearFocus() {
        }

        @Override
        public boolean hasPointerCapture() {
            return pointerCaptured;
        }
    }

    @Override
    public void removed() {
        settingsCard.close();
        StatsBarHudElement.setEditorPreview(false);
        super.removed();
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        minecraft.gui.setScreen(parent);
    }
}
