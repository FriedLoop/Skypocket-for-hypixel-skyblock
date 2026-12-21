package dev.skypocket.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

/**
 * Browser-style history for the ClickGUI card pane. {@code ""} is the card grid; every other id is
 * a feature page. Kept free of screen state so history transitions can be unit-tested.
 */
final class PanelNavigator {
    private final Deque<Entry> backStack = new ArrayDeque<>();
    private final Deque<Entry> forwardStack = new ArrayDeque<>();
    /** Grid offsets are fractional rows, detail offsets are design units. */
    record Entry(String id, Category category, String search, float offset) {}

    private Entry current = new Entry("", null, "", 0);

    void remember(Category category, String search, float offset) {
        current = new Entry(current.id(), category, search, offset);
    }

    Entry entry() {
        return current;
    }

    String current() {
        return current.id();
    }

    boolean canGoBack() {
        return !backStack.isEmpty();
    }

    boolean canGoForward() {
        return !forwardStack.isEmpty();
    }

    /**
     * Navigates to {@code target} when {@code allowed} accepts it. A same-page click and a rejected
     * target leave both stacks untouched; any accepted navigation clears forward history.
     */
    boolean navigate(String target, Predicate<String> allowed) {
        String next = target == null ? "" : target;
        if (next.equals(current.id()) || !allowed.test(next)) {
            return false;
        }
        backStack.push(current);
        forwardStack.clear();
        current = new Entry(next, current.category(), current.search(), 0);
        return true;
    }

    /** Returns the previous page, or {@code null} when there is no history. */
    String back() {
        if (backStack.isEmpty()) {
            return null;
        }
        forwardStack.push(current);
        current = backStack.pop();
        return current.id();
    }

    /** Returns the next page, or {@code null} when there is no forward history. */
    String forward() {
        if (forwardStack.isEmpty()) {
            return null;
        }
        backStack.push(current);
        current = forwardStack.pop();
        return current.id();
    }
}
