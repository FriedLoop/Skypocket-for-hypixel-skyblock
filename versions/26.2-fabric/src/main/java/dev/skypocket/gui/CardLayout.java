package dev.skypocket.gui;

import dev.skypocket.config.ConfigManager;

import static dev.skypocket.gui.PanelGeometry.*;

/** Shared vertical geometry for grid layout, hit tests and navigation history. */
enum CardLayout {
    STANDARD(CARD_H, CARD_GAP, CARD_STATUS_X, CARD_STATUS_Y, CARD_STATUS_W, CARD_STATUS_H,
            CARD_WARN_X, CARD_WARN_Y),
    COMPACT(92, 16, 246, 25, 46, 42, 260, 5);

    final int height, step;
    final int toggleX, toggleY, toggleWidth, toggleHeight;
    final int warningX, warningY;

    CardLayout(int height, int gap, int x, int y, int width, int hitHeight, int warningX, int warningY) {
        this.height = height;
        this.step = height + gap;
        this.toggleX = x;
        this.toggleY = y;
        this.toggleWidth = width;
        this.toggleHeight = hitHeight;
        this.warningX = warningX;
        this.warningY = warningY;
    }

    static CardLayout current() {
        return ConfigManager.get().clickGuiCompactCards ? COMPACT : STANDARD;
    }

    int gridHeight(int count) {
        int rows = (count + columns() - 1) / columns();
        // Six compact rows fit exactly, without a scrollbar for trailing whitespace.
        if (this == COMPACT && rows > 0) return (rows - 1) * step + height + 14;
        return rows * step;
    }
}
