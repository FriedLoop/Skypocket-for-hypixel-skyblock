package dev.skypocket.gui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Predicate;

/**
 * Browser-style history for the ClickGUI card pane. {@code ""} is the card grid; every other id is
 * a feature page. Kept free of screen state so history transitions can be unit-tested.
 */
final class PanelNavigator {
    private final Deque<String> backStack = new ArrayDeque<>();
    private final Deque<String> forwardStack = new ArrayDeque<>();
    private String current = "";

    String current() {
        return current;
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
        if (next.equals(current) || !allowed.test(next)) {
            return false;
        }
        backStack.push(current);
        forwardStack.clear();
        current = next;
        return true;
    }

    /** Returns the previous page, or {@code null} when there is no history. */
    String back() {
        if (backStack.isEmpty()) {
            return null;
        }
        forwardStack.push(current);
        current = backStack.pop();
        return current;
    }

    /** Returns the next page, or {@code null} when there is no forward history. */
    String forward() {
        if (forwardStack.isEmpty()) {
            return null;
        }
        backStack.push(current);
        current = forwardStack.pop();
        return current;
    }
}
