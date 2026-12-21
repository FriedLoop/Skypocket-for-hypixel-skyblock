package dev.skypocket.gui;

import java.util.ArrayDeque;
import java.util.Deque;

/** Small session-only MRU list for ClickGUI quick access. */
final class RecentFeatures {
    private static final int LIMIT = 8;
    private static final Deque<String> IDS = new ArrayDeque<>();
    private RecentFeatures() { }
    private static long revision;

    static void clear() {
        IDS.clear();
        revision++;
    }

    static long revision() { return revision; }

    static void record(String id) {
        if (id == null || id.isBlank() || id.equals(IDS.peekFirst())) return;
        IDS.remove(id);
        IDS.addFirst(id);
        if (IDS.size() > LIMIT) IDS.removeLast();
        revision++;
    }

    static boolean contains(String id) { return IDS.contains(id); }
    static int rank(String id) { int i = 0; for (String value : IDS) { if (value.equals(id)) return i; i++; } return Integer.MAX_VALUE; }
}
