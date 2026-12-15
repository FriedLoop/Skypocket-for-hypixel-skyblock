package dev.skypocket.ui.widget;

import dev.skypocket.ui.Rect;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.PointerEvent;

/** Vertical scrollbar that drags the owning ScrollView. */
public final class Scrollbar extends Control {
    /** End indicator icon size in design units. */
    private static final float ICON_SIZE = 10f;
    /** Gap between an end indicator and the track. */
    private static final float ICON_GAP = 2f;
    /** Space reserved at each end for an indicator. */
    private static final float END_INSET = ICON_SIZE + ICON_GAP;
    /** Smallest track height that still leaves room for the indicators above and below it. */
    private static final float MIN_TRACK = 8f;

    /**
     * Paints one end indicator glyph. The kernel has no icon set of its own, so the GUI layer
     * installs this at client setup; without it the indicators are simply omitted.
     */
    public interface EndIconPainter {
        void paint(UiPainter painter, Rect box, boolean up, int color);
    }

    private static volatile EndIconPainter endIconPainter;

    /** Installs the painter used for the top/bottom chevrons; see {@link EndIconPainter}. */
    public static void endIconPainter(EndIconPainter painter) {
        endIconPainter = painter;
    }

    private final ScrollView owner;
    private boolean dragging;
    private float dragOffset;

    public Scrollbar(ScrollView owner) {
        this(owner, WidgetPalette.DARK);
    }

    public Scrollbar(ScrollView owner, WidgetPalette palette) {
        super(Style.builder()
                        .position(Style.Position.ABSOLUTE)
                        .right(4f)
                        .top(4f)
                        .bottom(4f)
                        .width(12f)
                        .build(),
                palette);
        this.owner = owner;
    }

    private boolean showsIcons() {
        return endIconPainter != null && bounds().height() >= 2f * END_INSET + MIN_TRACK;
    }

    /** The track between the end indicators; the thumb travels inside this rectangle. */
    private Rect trackRect() {
        float inset = showsIcons() ? END_INSET : 0f;
        return new Rect(bounds().x(), bounds().y() + inset, bounds().width(),
                Math.max(0f, bounds().height() - 2f * inset));
    }

    private Rect iconRect(boolean up) {
        float x = bounds().x() + (bounds().width() - ICON_SIZE) / 2f;
        float y = up ? bounds().y() + (END_INSET - ICON_SIZE) / 2f
                : bounds().bottom() - END_INSET + (END_INSET - ICON_SIZE) / 2f;
        return new Rect(x, y, ICON_SIZE, ICON_SIZE);
    }

    @Override
    public boolean focusable() {
        return false;
    }

    @Override
    protected void activate() {
        // No keyboard activation.
    }

    @Override
    public boolean onPointerDown(PointerEvent event) {
        if (owner.maxScroll() <= 0f) {
            return false;
        }
        Rect track = trackRect();
        float localY = event.y() - ancestorOffsetY();
        if (localY < track.y() || localY >= track.bottom()) {
            // The chevrons at the ends are indicators, not buttons.
            return false;
        }
        float thumbY = thumbY();
        float thumbHeight = thumbHeight();
        dragging = true;
        pressed = true;
        if (localY >= thumbY && localY < thumbY + thumbHeight) {
            dragOffset = localY - thumbY;
        } else {
            dragOffset = thumbHeight / 2f;
            updateFromLocalPointer(localY);
        }
        return true;
    }

    @Override
    public boolean onPointerMove(PointerEvent event) {
        if (!dragging) {
            return false;
        }
        updateFromLocalPointer(event.y() - ancestorOffsetY());
        return true;
    }

    @Override
    public boolean onPointerUp(PointerEvent event) {
        dragging = false;
        pressed = false;
        return true;
    }

    private void updateFromLocalPointer(float localY) {
        float max = owner.maxScroll();
        Rect track = trackRect();
        float travel = track.height() - thumbHeight();
        if (max <= 0f || travel <= 0f) {
            return;
        }
        float y = localY - track.y() - dragOffset;
        float t = Math.max(0f, Math.min(1f, y / travel));
        owner.scrollTo(t * max);
    }

    private float thumbHeight() {
        float max = owner.maxScroll();
        float viewport = Math.max(1f, owner.bounds().height());
        float trackHeight = trackRect().height();
        return Math.min(trackHeight, Math.max(16f,
                trackHeight * viewport / (viewport + max)));
    }

    private float thumbY() {
        float max = owner.maxScroll();
        Rect track = trackRect();
        float travel = track.height() - thumbHeight();
        return track.y() + (max <= 0f ? 0f : travel * owner.scrollY() / max);
    }

    @Override
    public void paint(UiPainter painter) {
        if (owner.maxScroll() <= 0f) {
            return;
        }
        Rect track = trackRect();
        // The cached page records this once; the dynamic overlay pass repaints only the live
        // hover/press state. Redrawing the semi-transparent track there too would blend it a second
        // time over the cached copy - which read as the track being highlighted on hover while the
        // opaque thumb stayed unchanged.
        if (!overlayPaint()) {
            painter.fillRounded(track, 2f, palette.scrollbarTrack());
            EndIconPainter icons = endIconPainter;
            if (icons != null && showsIcons()) {
                int color = palette.scrollbarThumb();
                icons.paint(painter, iconRect(true), true, color);
                icons.paint(painter, iconRect(false), false, color);
            }
        }
        boolean active = (hovered || pressed) && !neutralPaint();
        int thumbColor = active ? palette.description() : palette.scrollbarThumb();
        painter.fillRounded(new Rect(track.x() - 1f, thumbY(), track.width() + 2f, thumbHeight()),
                2f, thumbColor);
    }
}
