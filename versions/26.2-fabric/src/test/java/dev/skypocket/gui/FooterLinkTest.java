package dev.skypocket.gui;

import org.junit.jupiter.api.Test;

import static dev.skypocket.gui.PanelGeometry.*;
import static org.junit.jupiter.api.Assertions.*;

class FooterLinkTest {
    @Test void brandColorsStayFixedWhileGithubFollowsTheme() {
        for (int theme : new int[]{0xFFFFFFFF, 0xFF000000}) {
            assertEquals(0xFFF16436, FooterLink.CURSEFORGE.iconColor(theme));
            assertEquals(0xFF00AF5C, FooterLink.MODRINTH.iconColor(theme));
            assertEquals(theme, FooterLink.GITHUB.iconColor(theme));
        }
    }

    @Test void quickAccessIconsHaveDedicatedCells() {
        assertSame(IconAtlas.Icon.CIRCLE_CHECK, Category.ENABLED.icon());
        assertSame(IconAtlas.Icon.LIST_CLOCK, Category.RECENT.icon());
        assertSame(IconAtlas.Icon.MONITOR, Category.HUD.icon());
        assertTrue(IconAtlas.Icon.values().length <= AtlasSize.SMALL_COLUMNS * AtlasSize.SMALL_ROWS);
    }

    @Test void brandButtonsShareBoundsWithClickTargetsAndKeepGapsInert() {
        double y = footerBtnY() + FOOTER_BTN_H / 2.0;
        int right = PANEL_W - FOOTER_ROW_LEFT;
        for (FooterLink link : new FooterLink[]{FooterLink.GITHUB, FooterLink.MODRINTH, FooterLink.CURSEFORGE}) {
            assertEquals(right - FOOTER_BTN_H, link.x);
            var hit = PanelInput.hit(link.x + FOOTER_BTN_H / 2.0, y);
            assertEquals(PanelInput.Kind.FOOTER_LINK, hit.kind());
            assertSame(link, hit.link());
            assertEquals(PanelInput.Kind.NONE, PanelInput.hit(link.x - FOOTER_BTN_GAP / 2.0, y).kind());
            assertEquals(PanelInput.Kind.NONE, PanelInput.hit(link.x, footerBtnY() - 1).kind());
            right = link.x - FOOTER_BTN_GAP;
        }
        assertEquals(PanelInput.Kind.FOOTER_BUTTON, PanelInput.hit(FOOTER_BTN_X + 1, y).kind());
        assertEquals(PanelInput.Kind.FOOTER_SETTINGS, PanelInput.hit(FOOTER_GEAR_X + 1, y).kind());
    }

    @Test void brandLinksKeepTheirOwnIconsAndDestinations() {
        assertEquals(IconAtlas.Icon.CURSEFORGE, FooterLink.CURSEFORGE.icon);
        assertEquals("https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock",
                FooterLink.CURSEFORGE.destination.toString());
        assertEquals(IconAtlas.Icon.MODRINTH, FooterLink.MODRINTH.icon);
        assertEquals("modrinth.com", FooterLink.MODRINTH.destination.getHost());
        assertEquals(IconAtlas.Icon.GITHUB, FooterLink.GITHUB.icon);
        assertEquals("github.com", FooterLink.GITHUB.destination.getHost());
    }
}
