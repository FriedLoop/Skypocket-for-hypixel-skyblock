package dev.skypocket.gui;

import dev.skypocket.render.gui.GuiPanelCache;

import java.util.Locale;

/** Last 120 ClickGUI extraction frames, including settings and popup cache requests. */
final class ClickGuiPerfMetrics {
    private static final int WINDOW = 120;
    private static final long[] TIMES = new long[WINDOW];
    private static final long[] HITS = new long[WINDOW];
    private static final long[] REQUESTS = new long[WINDOW];
    private static int count, cursor;
    private static long nanos, hits, requests, start, initialHits, initialRequests, nextUpdate;
    private static String label;

    private ClickGuiPerfMetrics() {}

    static void reset() {
        count = cursor = 0;
        nanos = hits = requests = 0;
        label = null;
    }

    static void beginFrame() {
        initialHits = GuiPanelCache.hits();
        initialRequests = GuiPanelCache.requests();
        start = System.nanoTime();
    }

    static void endFrame() {
        sample(System.nanoTime() - start, GuiPanelCache.hits() - initialHits,
                GuiPanelCache.requests() - initialRequests);
    }

    static void sample(long duration, long reused, long attempts) {
        if (count == WINDOW) {
            nanos -= TIMES[cursor];
            hits -= HITS[cursor];
            requests -= REQUESTS[cursor];
        } else {
            count++;
        }
        TIMES[cursor] = duration;
        HITS[cursor] = reused;
        REQUESTS[cursor] = attempts;
        nanos += duration;
        hits += reused;
        requests += attempts;
        cursor = (cursor + 1) % WINDOW;
    }

    static String summary() {
        long now = System.nanoTime();
        if (label == null || now - nextUpdate >= 0) {
            label = format();
            nextUpdate = now + 250_000_000L;
        }
        return label;
    }

    static String format() {
        String rate = requests == 0 ? "—" : String.format(Locale.ROOT, "%.1f%%", hits * 100.0 / requests);
        return String.format(Locale.ROOT, "GUI %.2f ms · cache %s", nanos / 1_000_000.0 / Math.max(1, count), rate);
    }
}
