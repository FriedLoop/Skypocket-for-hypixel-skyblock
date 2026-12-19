package dev.skypocket.gui;

import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.gui.theme.GuiTheme;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.gui.GuiPixels;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.TextWrap;
import dev.skypocket.ui.mc.McUiPainter;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.List;

/** Screen-local, non-interactive notification drawn above the host's other cards. */
public final class WarningToast {
    private static final int DURATION = 3000;
    private static final int SLIDE = 250;
    private static final int MARGIN = 10, PAD = 9, ICON = 14;
    private String message;
    private long start;
    private float initialOffset;

    /** Returns true when the host should play the notification sound. */
    public boolean show(String text) {
        return begin(text, System.nanoTime() / 1_000_000L);
    }

    /** A second attempt refreshes the timer without stacking cards or replaying the sound. */
    boolean begin(String text, long now) {
        boolean fresh = message == null || !message.equals(text) || now - start >= DURATION;
        initialOffset = fresh ? 1 : offset(now);
        message = text;
        start = now;
        return fresh;
    }

    float remaining(long now) {
        return Math.clamp(1f - (now - start) / (float) DURATION, 0f, 1f);
    }

    /** Distance from the resting position as a fraction of the slide width. */
    float offset(long now) {
        long age = now - start;
        if (age < SLIDE) {
            float t = 1f - age / (float) SLIDE;
            return initialOffset * t * t * t;
        }
        float t = Math.clamp((age - DURATION + SLIDE) / (float) SLIDE, 0f, 1f);
        return t * t * t;
    }

    public void draw(GuiGraphicsExtractor graphics) {
        if (message == null) return;
        long now = System.nanoTime() / 1_000_000L;
        if (now - start >= DURATION) {
            message = null;
            return;
        }
        ClickGuiFonts.pushScreenTextScale(.5f);
        try {
            int width = Math.min(228, graphics.guiWidth() - 2 * MARGIN);
            if (width <= 2 * PAD) return;
            int content = width - 2 * PAD;
            List<String> lines = TextWrap.wrap(message, content, ClickGuiFonts::width);
            int line = ClickGuiFonts.lineHeight() + 2;
            int heading = Math.max(ICON, line);
            int height = PAD + heading + 5 + lines.size() * line + 12;
            int x = graphics.guiWidth() - MARGIN - width + Math.round(offset(now) * (width + MARGIN));
            int y = graphics.guiHeight() - MARGIN - height;
            GuiTheme theme = GuiTheme.current();
            int orange = ClickGuiStyle.tagWip();
            GuiPixels.fillRoundedRect(graphics, x, y, width, height, ClickGuiStyle.cardRadius() / 2,
                    ClickGuiStyle.alpha(theme.surface(), 180));
            IconAtlas.paint(new McUiPainter(graphics), IconAtlas.Icon.BADGE_EXCLAMATION,
                    new Rect(x + PAD, y + PAD + (heading - ICON) / 2f, ICON, ICON), orange);
            ClickGuiFonts.drawText(graphics, "Warning", x + PAD + ICON + 4,
                    y + PAD + (heading - ClickGuiFonts.lineHeight()) / 2f, orange, false);
            int row = y + PAD + heading + 5;
            for (String text : lines) {
                ClickGuiFonts.drawText(graphics, text, x + PAD, row, theme.textPrimary(), false);
                row += line;
            }
            int barY = y + height - 6;
            GuiPixels.fillRoundedRect(graphics, x + PAD, barY, content, 2, 1, ClickGuiStyle.alpha(orange, 45));
            int filled = Math.round(content * remaining(now));
            if (filled > 0) GuiPixels.fillRoundedRect(graphics, x + PAD, barY, filled, 2, 1, orange);
        } finally {
            ClickGuiFonts.popScreenTextScale();
        }
    }
}
