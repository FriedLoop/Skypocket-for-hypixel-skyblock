package dev.skypocket.ui;

import dev.skypocket.ui.input.WheelEvent;
import dev.skypocket.ui.widget.Scrollbar;
import dev.skypocket.ui.widget.WidgetPalette;

/**
 * A vertical scroll viewport with one content box. Content must be laid out with its intrinsic height;
 * the viewport clips it and applies a visual offset, so layout bounds stay stable while scrolling.
 *
 * <p>Wheel scrolling is animated over a short ease-out curve instead of jumping: {@code scrollY} is
 * the position currently on screen and {@code targetY} the destination. The owning page advances the
 * animation before each paint (see {@link #advance(long)}). Programmatic scrolls and scrollbar drags
 * ({@link #scrollTo(float)}) stay immediate so resets and direct manipulation do not lag.
 */
public final class ScrollView extends Box {
    /** Wheel-scroll animation length in nanoseconds. */
    private static final long ANIM_NANOS = 90_000_000L;

    private final Box content;
    private final Scrollbar scrollbar;
    private final float scrollStep;
    private java.util.function.BooleanSupplier smooth = () -> true;

    /** Host preference, independent of other screens using the same widget. */
    public void smoothWhen(java.util.function.BooleanSupplier enabled) {
        smooth = enabled;
    }
    /** Position currently on screen (always a whole design unit). */
    private float scrollY;
    /** Destination the wheel scroll is heading for. */
    private float targetY;
    private float animFrom;
    private long animStartNanos;
    private boolean animating;

    public ScrollView(Style style, Box content, float scrollStep, boolean internalScrollbar,
                      WidgetPalette palette) {
        super(Style.builder().from(style).direction(Style.Direction.COLUMN).build());
        this.content = content;
        this.scrollStep = Math.max(1f, scrollStep);
        Style contentStyle = Style.builder().from(content.style())
                .flexShrink(0f)
                .width(content.style().width().isAuto() ? Dimension.percent(100f)
                        : content.style().width())
                .build();
        content.style(contentStyle);
        add(content);
        scrollbar = new Scrollbar(this, palette);
        if (internalScrollbar) {
            add(scrollbar);
        }
        clipsChildren(true);
    }

    public Scrollbar scrollbar() {
        return scrollbar;
    }

    public Box content() {
        return content;
    }

    /** Rounded positions can repeat across frames before the wheel animation settles. */
    public boolean inMotion() {
        return animating && scrollY != targetY;
    }

    public float scrollY() {
        return scrollY;
    }

    public float maxScroll() {
        float viewport = Math.max(0f, bounds().height() - style().padding().vertical());
        return Math.max(0f, content.bounds().height() - viewport);
    }

    public void scrollTo(float value) {
        float max = maxScroll();
        // Whole-pixel scroll positions keep the cached page bitmap and the live layout on the
        // same pixel grid; fractional offsets made text/controls shift by one pixel at some
        // wheel positions.
        float next = Math.round(Math.max(0f, Math.min(max, value)));
        scrollY = next;
        targetY = next;
        animating = false;
        content.offset(0f, -scrollY);
    }

    /** Re-clamps after a layout pass changed the content height. */
    public void refresh() {
        float max = maxScroll();
        float visual = Math.round(Math.max(0f, Math.min(max, scrollY)));
        float target = Math.round(Math.max(0f, Math.min(max, targetY)));
        boolean changed = visual != scrollY || target != targetY;
        scrollY = visual;
        targetY = target;
        if (animating) {
            if (scrollY == targetY) {
                animating = false;
            } else if (changed) {
                // A shrinking/growing content area changed the limit mid-animation; re-anchor from
                // the current position instead of jumping.
                animFrom = scrollY;
                animStartNanos = System.nanoTime();
            }
        }
        content.offset(0f, -scrollY);
    }

    /**
     * Advances the wheel-scroll animation to {@code nowNanos}. Call once per frame before the owning
     * page computes its cache key or paints, so cached and live frames use the same offset.
     */
    public void advance(long nowNanos) {
        if (animating && !smooth.getAsBoolean()) scrollTo(targetY);
        if (!animating) {
            return;
        }
        long elapsed = nowNanos - animStartNanos;
        if (elapsed >= ANIM_NANOS) {
            scrollY = targetY;
            animating = false;
        } else {
            float t = Math.max(0f, elapsed / (float) ANIM_NANOS);
            float inverse = 1f - t;
            // Cubic ease-out: same curve family as the card slide, kept local because the UI kernel
            // cannot import dev.skypocket.util (check-docs enforces the kernel's import allow-list).
            float eased = 1f - inverse * inverse * inverse;
            scrollY = Math.round(animFrom + (targetY - animFrom) * eased);
        }
        content.offset(0f, -scrollY);
    }

    @Override
    public boolean onWheel(WheelEvent event) {
        float max = maxScroll();
        if (max <= 0f) {
            return false;
        }
        // Positive wheel delta means "scroll up" in the host event model, which moves the content
        // toward its start.
        float next = Math.round(Math.max(0f, Math.min(max, targetY - event.delta() * scrollStep)));
        if (next == targetY) {
            return false;
        }
        if (!smooth.getAsBoolean()) {
            scrollTo(next);
            return true;
        }
        targetY = next;
        animFrom = scrollY;
        animStartNanos = System.nanoTime();
        animating = scrollY != targetY;
        return true;
    }

}
