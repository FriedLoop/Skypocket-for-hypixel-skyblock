package dev.skypocket.gui;

import java.net.URI;
import java.util.List;

import static dev.skypocket.gui.PanelGeometry.*;

/** Project links in order from the footer's right edge. Drawing and input share these bounds. */
enum FooterLink {
    GITHUB(IconAtlas.Icon.GITHUB, "https://github.com/FriedLoop/Skypocket-for-hypixel-skyblock"),
    MODRINTH(IconAtlas.Icon.MODRINTH, "https://modrinth.com/mod/skypocket-for-hypixel-skyblock-friedloop"),
    CURSEFORGE(IconAtlas.Icon.CURSEFORGE, "https://www.curseforge.com/minecraft/mc-mods/skypocket-for-hypixel-skyblock");

    static final List<FooterLink> LINKS = List.of(values());

    final IconAtlas.Icon icon;
    final URI destination;
    final int x;

    FooterLink(IconAtlas.Icon icon, String destination) {
        this.icon = icon;
        this.destination = URI.create(destination);
        x = PANEL_W - FOOTER_ROW_LEFT - FOOTER_BTN_H - ordinal() * (FOOTER_BTN_H + FOOTER_BTN_GAP);
    }

    int iconColor(int themeText) {
        return switch (this) {
            case CURSEFORGE -> 0xFFF16436;
            case MODRINTH -> 0xFF00AF5C;
            case GITHUB -> themeText;
        };
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX <= x + FOOTER_BTN_H
                && mouseY >= footerBtnY() && mouseY <= footerBtnY() + FOOTER_BTN_H;
    }
}
