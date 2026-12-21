package dev.skypocket.ui.widget;

import dev.skypocket.ui.Rect;
import dev.skypocket.ui.UiPainter;

/** Track and knob only. The enclosing control owns input, hit areas and the value. */
public final class SwitchIndicator {
    private static final long DURATION = 140_000_000L;
    private float from;
    private boolean target;
    private boolean running;
    private long start;

    public void change(boolean before, boolean after, boolean motion) {
        change(before, after, motion, System.nanoTime());
    }

    void change(boolean before, boolean after, boolean motion, long now) {
        if (before == after) return;
        from = running ? progress(now) : before ? 1f : 0f;
        target = after;
        start = now;
        running = motion && from != (target ? 1f : 0f);
    }

    public boolean animating(boolean motion) {
        if (running && (!motion || System.nanoTime() - start >= DURATION)) running = false;
        return running;
    }

    private float progress(long now) {
        float t = Math.clamp((now - start) / (float) DURATION, 0f, 1f);
        float eased = 1f - (1f - t) * (1f - t);
        return from + ((target ? 1f : 0f) - from) * eased;
    }

    // A neutral recording always stores the final state, even midway through a live slide.
    float position(boolean on, boolean neutral, boolean motion, long now) {
        if (!motion || on != target || now - start >= DURATION) running = false;
        return !neutral && running ? progress(now) : on ? 1f : 0f;
    }

    public void paint(UiPainter painter, WidgetPalette palette, float x, float centerY, float width,
                      boolean on, boolean neutral, boolean motion) {
        float p = running ? position(on, neutral, motion, System.nanoTime()) : (on ? 1f : 0f);
        float y = Math.round(centerY - 12f);
        painter.pill(new Rect(x, y, width, 24f),
                blend(palette.switchOff(), palette.switchOn(), p), palette.switchOff());
        painter.fillRounded(new Rect(x + 4f + p * (width - 24f), y + 4f, 16f, 16f),
                8f, palette.onAccent());
    }

    private static int blend(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = (int) (((from >>> 24) & 0xFF) + (((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t);
        int r = (int) (((from >>> 16) & 0xFF) + (((to >>> 16) & 0xFF) - ((from >>> 16) & 0xFF)) * t);
        int g = (int) (((from >>> 8) & 0xFF) + (((to >>> 8) & 0xFF) - ((from >>> 8) & 0xFF)) * t);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
