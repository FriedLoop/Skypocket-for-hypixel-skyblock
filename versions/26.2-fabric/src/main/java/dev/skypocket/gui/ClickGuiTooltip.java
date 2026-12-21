package dev.skypocket.gui;

import dev.skypocket.gui.setting.Setting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.i18n.Localization;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.render.font.AtlasText.Ink;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.TextWrap;
import dev.skypocket.ui.mc.McUiPainter;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** A passive overlay. Coordinates and limits are in the host's design space. */
public final class ClickGuiTooltip {
    private static final float SCALE = 0.82f;
    private static final float PAD_X = 16f;
    private static final float PAD_Y = 10f;
    private Object owner;
    private String text;
    private long since;
    private float wrapWidth;
    private List<String> lines;
    private int defaultStart, shortcutStart;
    private float factor;
    private Rect layout;

    // Offset the whole block so wrapped lines keep their common left edge and baseline spacing.
    static Rect layout(List<Ink> lines, float step) {
        if (lines.isEmpty()) return new Rect(0, 0, 0, 0);
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (int i = 0; i < lines.size(); i++) {
            Ink ink = lines.get(i);
            left = Math.min(left, ink.left());
            top = Math.min(top, ink.top() + i * step);
            right = Math.max(right, ink.right());
            bottom = Math.max(bottom, ink.bottom() + i * step);
        }
        return new Rect(PAD_X - left, PAD_Y - top, right - left + 2 * PAD_X, bottom - top + 2 * PAD_Y);
    }

    public void clear() {
        owner = null;
        text = null;
        lines = null;
    }

    boolean ready(Object target, String message, long now) {
        if (target == null || message == null || message.isBlank()) {
            clear();
            return false;
        }
        if (target != owner || !message.equals(text)) {
            owner = target;
            text = message;
            since = now;
            lines = null;
        }
        return now - since >= 400_000_000L;
    }

    static Rect place(float x, float y, float w, float h, float width, float height) {
        float left = x + 14f;
        float top = y + 18f;
        if (left + w > width - 6f) left = x - w - 14f;
        if (top + h > height - 6f) top = y - h - 12f;
        return new Rect(Math.max(6f, Math.min(left, width - w - 6f)),
                Math.max(6f, Math.min(top, height - h - 6f)), w, h);
    }

    private void append(String part) {
        lines.addAll(TextWrap.wrap(part, wrapWidth, line -> ClickGuiFonts.widthScaled(line, SCALE)));
    }

    void draw(GuiGraphicsExtractor graphics, Object target, String message,
              float x, float y, float width, float height) {
        String value = target instanceof Setting row ? SettingDefaults.defaultText(row) : null;
        String detail = value == null ? null : Localization.tr("默认值") + "  " + value;
        String shortcut = value == null ? null : Localization.tr("Shift + 右键恢复默认值");
        String content = value == null ? message : message + "\n" + detail + "\n" + shortcut;
        if (!ready(target, content, System.nanoTime())) return;
        float maxWidth = Math.min(360f, width - 2 * PAD_X - 12f);
        float step = ClickGuiFonts.lineHeight() * SCALE + 3f;
        if (lines == null || wrapWidth != maxWidth || factor != ClickGuiFonts.deviceFactor()) {
            factor = ClickGuiFonts.deviceFactor();
            wrapWidth = maxWidth;
            lines = new ArrayList<>();
            if (!message.isBlank()) append(message);
            defaultStart = lines.size();
            if (detail != null) append(detail);
            shortcutStart = lines.size();
            if (shortcut != null) append(shortcut);
            layout = layout(lines.stream().map(line -> ClickGuiFonts.inkScaled(line, SCALE)).toList(), step);
        }
        if (lines.isEmpty()) return;
        Rect box = place(x, y, layout.width(), layout.height(), width, height);
        graphics.nextStratum();
        var painter = new McUiPainter(graphics);
        painter.shadow(box, ClickGuiStyle.controlRadius());
        painter.surface(box, ClickGuiStyle.controlRadius(), ClickGuiStyle.field(), ClickGuiStyle.button());
        float lineY = box.y() + layout.y();
        for (int i = 0; i < lines.size(); i++) {
            int color = i >= shortcutStart ? ClickGuiStyle.accent()
                    : i >= defaultStart ? ClickGuiStyle.textDim() : ClickGuiStyle.text();
            painter.textScaled(lines.get(i), box.x() + layout.x(), lineY, color, SCALE);
            lineY += step;
        }
    }
}
