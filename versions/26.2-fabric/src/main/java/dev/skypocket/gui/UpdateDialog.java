package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.TextWrap;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.mc.InputBridge;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;

import static dev.skypocket.gui.PanelGeometry.*;
import static dev.skypocket.gui.UpdateDetails.*;
import static dev.skypocket.i18n.Localization.tr;

/** Panel-local modal. Geometry is shared by drawing, keyboard navigation and pointer hit testing. */
final class UpdateDialog {
    private static final float WIDTH = 720, HEIGHT = 448;
    static final Rect BOX = new Rect((PANEL_W - WIDTH) / 2f, (PANEL_H - HEIGHT) / 2f, WIDTH, HEIGHT);
    private static final float X = BOX.x(), Y = BOX.y(), PAD = 24, LINE = 26;
    private static final float BODY = Y + 64, ROW = 50, GAP = 12;
    private static final float CONTENT = WIDTH - 2 * PAD, COLUMN = (CONTENT - GAP) / 2;
    private static final Action CLOSE = new Action(Kind.CLOSE, "", true, null, null);
    private static final Action SETTINGS = new Action(Kind.SETTINGS, "", true, null, null);
    record Target(Rect box, Action action) {}
    private record Line(String text, boolean accent) {}
    private List<Target> targets = List.of();
    private final List<Line> lines = new ArrayList<>();
    private UpdateDetails details;
    private Action pressed;
    private int focus = -1;
    private int scroll, visible;
    private boolean open;

    boolean isOpen() { return open; }
    List<Target> targets() { return targets; }

    void open(UpdateDetails model) {
        open = true;
        pressed = null;
        focus = -1;
        scroll = 0;
        details = null;
        update(model);
    }

    void close() {
        open = false;
        pressed = null;
    }

    void update(UpdateDetails model) {
        if (model.equals(details)) return;
        var next = new ArrayList<Target>();
        next.add(new Target(new Rect(BOX.right() - PAD - 80, Y + 12, 36, 36), SETTINGS));
        next.add(new Target(new Rect(BOX.right() - PAD - 36, Y + 12, 36, 36), CLOSE));
        var actions = model.actions();
        int rows = (actions.size() + 1) / 2;
        float top = BOX.bottom() - PAD + GAP - rows * ROW;
        visible = (int) ((top - GAP - BODY) / LINE);
        for (int i = 0; i < actions.size(); i++) {
            boolean single = i == actions.size() - 1 && i % 2 == 0;
            float x = X + PAD + (i % 2) * (COLUMN + GAP);
            float y = top + (i / 2) * ROW;
            next.add(new Target(new Rect(x, y, single ? CONTENT : COLUMN, ROW - GAP), actions.get(i)));
        }
        if (focus >= 0 && (focus >= next.size() || !next.get(focus).action().equals(targets.get(focus).action()))) focus = -1;
        if (details == null || !details.heading().equals(model.heading())) scroll = 0;
        details = model;
        targets = List.copyOf(next);
        lines.clear();
    }

    private static boolean contains(Rect rect, float x, float y) {
        return x >= rect.x() && x < rect.right() && y >= rect.y() && y < rect.bottom();
    }

    private Action hit(float x, float y) {
        for (var target : targets) {
            if (target.action.enabled() && contains(target.box, x, y)) return target.action;
        }
        return null;
    }

    String hint(float x, float y) {
        Action action = hit(x, y);
        if (action == SETTINGS) return tr("更新设置");
        if (action == CLOSE) return tr("关闭");
        return null;
    }

    void down(float x, float y, MouseButtonEvent event) {
        if (InputBridge.buttonOf(event) != PointerEvent.LEFT) return;
        focus = -1;
        pressed = contains(BOX, x, y) ? hit(x, y) : CLOSE;
    }

    Action up(float x, float y, MouseButtonEvent event) {
        if (InputBridge.buttonOf(event) != PointerEvent.LEFT) return null;
        var was = pressed;
        pressed = null;
        var current = contains(BOX, x, y) ? hit(x, y) : CLOSE;
        return was != null && was.equals(current) ? was : null;
    }

    void scroll(int delta) {
        scroll = Math.clamp(scroll + delta, 0, Math.max(0, lines.size() - visible));
    }

    // This modal receives Screen events before UiHost dispatch. Raw GLFW and SDL codes differ.
    Action key(KeyEvent event) {
        if (event.isEscape()) return CLOSE;
        if (event.isUp()) scroll(-1);
        if (event.isDown()) scroll(1);
        if (event.isCycleFocus()) {
            int direction = event.hasShiftDown() ? -1 : 1;
            if (focus < 0 && direction < 0) focus = 0;
            do {
                focus = Math.floorMod(focus + direction, targets.size());
            } while (!targets.get(focus).action.enabled());
        }
        if (focus >= 0 && event.isSelection()) return targets.get(focus).action;
        return null;
    }

    private void wrap(UiPainter p, String value, boolean accent) {
        for (String part : TextWrap.wrap(value, CONTENT, s -> (int) Math.ceil(p.textWidth(s) * 0.82f))) {
            lines.add(new Line(part, accent));
        }
    }

    void paint(UiPainter p, int mx, int my) {
        if (lines.isEmpty()) {
            wrap(p, details.heading(), true);
            for (String text : details.lines()) wrap(p, text, false);
            scroll(0);
        }
        p.nextLayer();
        p.fillRounded(new Rect(0, 0, PANEL_W, PANEL_H), ClickGuiStyle.cardRadius(), 0x66000000);
        p.nextLayer();
        p.shadow(BOX, ClickGuiStyle.cardRadius());
        p.surface(BOX, ClickGuiStyle.cardRadius(), ClickGuiStyle.cardFloat(), 0);
        p.textWeighted(tr("版本详情"), X + PAD, Y + 20, ClickGuiStyle.text(), 1f, TextWeight.SEMIBOLD);
        for (int i = 0; i < visible && scroll + i < lines.size(); i++) {
            var line = lines.get(scroll + i);
            int color = line.accent ? ClickGuiStyle.accent() : ClickGuiStyle.description();
            p.textScaled(line.text, X + PAD, BODY + i * LINE, color, 0.82f);
        }
        if (lines.size() > visible) {
            float h = visible * LINE, thumb = h * visible / lines.size();
            p.fillRounded(new Rect(BOX.right() - 14, BODY, 4, h), 2, ClickGuiStyle.scrollbarTrack());
            p.fillRounded(new Rect(BOX.right() - 14, BODY + scroll * LINE * visible / lines.size(), 4, thumb),
                    2, ClickGuiStyle.scrollbarThumb());
        }
        for (int i = 0; i < targets.size(); i++) {
            var t = targets.get(i);
            Rect b = t.box;
            Action a = t.action;
            boolean hover = a.enabled() && contains(b, mx, my);
            boolean icon = a == CLOSE || a == SETTINGS;
            boolean primary = a.enabled() && (a.kind() == Kind.LOG || a.kind() == Kind.CHECK && targets.size() == 3);
            int color = !a.enabled() ? ClickGuiStyle.disabledText() : primary ? ClickGuiStyle.onAccent() : ClickGuiStyle.text();
            if (!icon || hover || focus == i) {
                int bg = !a.enabled() ? ClickGuiStyle.disabled() : primary ? ClickGuiStyle.accent() : ClickGuiStyle.button();
                if (hover) bg = primary ? ClickGuiStyle.hover(bg) : ClickGuiStyle.buttonHover();
                p.surface(b, ClickGuiStyle.controlRadius(), bg, focus == i ? ClickGuiStyle.text() : 0);
            }
            if (icon) {
                IconAtlas.paint(p, a == CLOSE ? IconAtlas.Icon.X : IconAtlas.Icon.GEAR,
                        new Rect(b.x() + 8, b.y() + 8, 20, 20), color);
            } else {
                float scale = Math.min(0.88f, (b.width() - 16) / Math.max(1f, p.textWidth(a.caption())));
                float x = b.x() + (b.width() - p.textWidth(a.caption()) * scale) / 2;
                p.textWeighted(a.caption(), x, b.y() + (b.height() - p.lineHeight() * scale) / 2,
                        color, scale, TextWeight.MEDIUM);
            }
        }
    }
}
