package dev.skypocket.gui;

import dev.skypocket.i18n.Localization;

import static dev.skypocket.gui.PanelGeometry.*;

/** Resolve a panel-local click after the page layers have declined it. */
final class PanelInput {
    enum Kind { NONE, FOOTER_BUTTON, FOOTER_SETTINGS, FOOTER_LINK }

    record Hit(Kind kind, FooterLink link) {
        String tooltip() {
            return switch (kind) {
                case NONE -> null;
                case FOOTER_BUTTON -> Localization.tr("HUD 位置调整");
                case FOOTER_SETTINGS -> Localization.tr("面板设置");
                case FOOTER_LINK -> switch (link) {
                    case CURSEFORGE -> Localization.tr("在 CurseForge 上查看 SkyPocket");
                    case MODRINTH -> Localization.tr("在 Modrinth 上查看 SkyPocket");
                    case GITHUB -> Localization.tr("在 GitHub 上查看 SkyPocket");
                };
            };
        }

        private static final Hit NONE = new Hit(Kind.NONE, null);
        private static final Hit HUD = new Hit(Kind.FOOTER_BUTTON, null);
        private static final Hit SETTINGS = new Hit(Kind.FOOTER_SETTINGS, null);
    }

    private PanelInput() {}

    static Hit hit(double x, double y) {
        if (!inPanel(x, y) || y < footerBtnY() || y > footerBtnY() + FOOTER_BTN_H) return Hit.NONE;
        if (x >= FOOTER_BTN_X && x <= FOOTER_BTN_X + FOOTER_BTN_W) return Hit.HUD;
        if (x >= FOOTER_GEAR_X && x <= FOOTER_GEAR_X + FOOTER_GEAR_SIZE) return Hit.SETTINGS;
        for (FooterLink link : FooterLink.LINKS) {
            if (link.contains(x, y)) return new Hit(Kind.FOOTER_LINK, link);
        }
        return Hit.NONE;
    }
}
