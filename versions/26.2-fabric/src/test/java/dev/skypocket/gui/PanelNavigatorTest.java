package dev.skypocket.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PanelNavigatorTest {

    @Test
    void navigationRemembersHistoryAndClearsForward() {
        PanelNavigator nav = new PanelNavigator();
        assertTrue(nav.navigate("a", id -> true));
        assertTrue(nav.navigate("b", id -> true));
        assertEquals("b", nav.current());

        assertEquals("a", nav.back());
        assertTrue(nav.canGoForward());
        assertEquals("b", nav.forward());
        assertEquals("a", nav.back());

        assertTrue(nav.navigate("c", id -> true));
        assertFalse(nav.canGoForward(), "a new navigation clears forward history");
        assertEquals("a", nav.back());
        assertEquals("", nav.back());
        assertNull(nav.back());
    }

    @Test
    void rejectedOrDuplicateNavigationDoesNotTouchHistory() {
        PanelNavigator nav = new PanelNavigator();
        assertTrue(nav.navigate("a", id -> true));
        assertFalse(nav.navigate("a", id -> true));
        assertFalse(nav.navigate("blocked", id -> !id.equals("blocked")));
        assertEquals("a", nav.current());
        assertTrue(nav.canGoBack());
        assertFalse(nav.canGoForward());
    }
}
