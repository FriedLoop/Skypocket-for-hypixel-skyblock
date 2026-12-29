package dev.skypocket.ui.widget;

import java.util.Locale;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.WheelEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * A compact dropdown. The option list is a separate, searchable, virtualized popup layer so it can
 * escape the parent's clipping and scroll viewport without building one widget per option.
 */
public final class Dropdown extends Control implements dev.skypocket.ui.PopupOwner {
    private static final int MAX_VISIBLE_ROWS = 8;
    private static final float ROW_H = 40f;
    private static final float SEARCH_H = 36f;
    private static final float GAP = 4f;
    private static final float PAD = 4f;

    private final String label;
    private String placeholder;
    private final List<String> options;
    private final IntSupplier selected;
    private final IntConsumer onChange;
    private final Card popup;
    private final WidgetPalette popupPalette;
    private final TextField search;
    private final OptionsList optionList;
    private final List<String> groups;
    private record Row(int index, String heading, int count) {}
    private final List<Row> matches = new ArrayList<>();
    private float maxOptionWidth = -1f;
    private int scrollRow;
    private boolean open;

    /**
     * @param label already localised by the caller, like every other label in this package - the
     *              widget does not translate, so the kernel stays free of the i18n layer
     * @param searchPlaceholder shown in the filter box when the option list is long enough to need
     *                          one, also already localised; {@code null} falls back to a neutral
     *                          glyph-only hint so a host that forgets it gets no mixed-language text
     */
    public Dropdown(String label, List<String> options, IntSupplier selected, IntConsumer onChange,
                    Style style, WidgetPalette palette) {
        this(label, options, selected, onChange, style, palette, null);
    }

    /**
     * Full form, with the filter box's placeholder.
     *
     * <p>The placeholder is a parameter rather than a literal because this is the kernel: it has no
     * business knowing what "search" is called in any language, and a Chinese literal here made the
     * English build show one Chinese word in an otherwise English control.
     */
    public Dropdown(String label, List<String> options, IntSupplier selected, IntConsumer onChange,
                    Style style, WidgetPalette palette, String searchPlaceholder) {
        this(label, options, selected, onChange, style, palette, searchPlaceholder,
                java.util.Collections.nCopies(options.size(), ""));
    }

    public Dropdown(String label, List<String> options, IntSupplier selected, IntConsumer onChange,
                    Style style, WidgetPalette palette, String searchPlaceholder, List<String> groups) {
        super(style, palette);
        if (groups.size() != options.size()) throw new IllegalArgumentException("Missing option group");
        this.groups = List.copyOf(groups);
        this.label = Objects.requireNonNull(label);
        this.options = List.copyOf(options);
        this.selected = Objects.requireNonNull(selected);
        this.onChange = Objects.requireNonNull(onChange);
        popupPalette = palette.menuRows();
        boolean hasSearch = this.options.size() > MAX_VISIBLE_ROWS || groups.stream().anyMatch(g -> !g.isEmpty());
        float initialRows = Math.min(MAX_VISIBLE_ROWS, Math.max(1, this.options.size()));
        float initialHeight = PAD * 2 + (hasSearch ? SEARCH_H + GAP : 0) + initialRows * ROW_H;
        popup = new Card(Style.builder()
                .direction(Style.Direction.COLUMN)
                .width(style.width())
                .height(initialHeight)
                .padding(PAD)
                .gap(GAP)
                .build(), popupPalette);
        popup.visible(false);

        search = hasSearch ? new TextField(searchPlaceholder == null ? "..." : searchPlaceholder,
                Style.builder()
                .width(Dimension.percent(100f)).height(SEARCH_H).build(), popupPalette) : null;
        if (search != null) {
            search.onChange(this::filter);
            popup.add(search);
        }
        optionList = new OptionsList();
        popup.add(optionList);
        filter("");
    }

    /** A menu that triggers an action can leave the selected index unset. */
    public Dropdown placeholder(String text) {
        placeholder = text;
        return this;
    }

    public Box popup() {
        return popup;
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
        if (search != null) {
            search.text("");
        }
        filter("");
        popup.visible(true);
    }

    public void close() {
        open = false;
        popup.visible(false);
    }

    /** Closes only when focus left both the field and its option popup. */
    public void closeIfFocusOutside(dev.skypocket.ui.UiElement focused) {
        if (!open) {
            return;
        }
        if (focused == null
                || (!focused.isDescendantOf(this) && !focused.isDescendantOf(popup))) {
            close();
        }
    }

    private void select(int index) {
        int before = selected.getAsInt();
        onChange.accept(index);
        close();
        if (selected.getAsInt() != before) emitClick();
    }

    private void filter(String value) {
        String query = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        matches.clear();
        for (int start = 0; start < options.size();) {
            String group = groups.get(start);
            int before = matches.size();
            int i = start;
            while (i < options.size() && group.equals(groups.get(i))) {
                if (query.isEmpty() || options.get(i).toLowerCase(Locale.ROOT).contains(query)
                        || group.toLowerCase(Locale.ROOT).contains(query)) {
                    matches.add(new Row(i, null, 0));
                }
                i++;
            }
            if (!group.isEmpty() && matches.size() > before) {
                matches.add(before, new Row(-1, group, matches.size() - before));
            }
            start = i;
        }
        scrollRow = 0;
        rebuildWindow();
    }

    private void rebuildWindow() {
        for (UiElement child : new ArrayList<>(optionList.children())) {
            optionList.remove(child);
        }
        int end = Math.min(matches.size(), scrollRow + MAX_VISIBLE_ROWS);
        for (int row = scrollRow; row < end; row++) {
            Row item = matches.get(row);
            if (item.heading() != null) {
                optionList.add(new GroupHeading(item));
                continue;
            }
            int index = item.index();
            Button.SurfaceMode mode = matches.size() == 1 ? Button.SurfaceMode.MENU_ONLY
                    : row == 0 ? Button.SurfaceMode.MENU_TOP
                    : row == matches.size() - 1 ? Button.SurfaceMode.MENU_BOTTOM
                    : Button.SurfaceMode.MENU_MIDDLE;
            Button button = new Button(options.get(index), () -> select(index),
                    Style.builder().width(Dimension.percent(100f)).height(ROW_H).build(),
                    popupPalette, mode);
            optionList.add(groups.get(index).isEmpty() ? button : button.literalLabel());
        }
    }

    /** A heading occupies one scroll row but cannot take focus or trigger a selection. */
    private final class GroupHeading extends Box implements Painted {
        private final Row row;

        GroupHeading(Row row) {
            super(Style.builder().width(Dimension.percent(100f)).height(ROW_H).build());
            this.row = row;
        }

        @Override public void paint(UiPainter painter) {
            float y = bounds().y() + (ROW_H - painter.lineHeight()) / 2;
            String count = Integer.toString(row.count());
            painter.text(row.heading(), bounds().x() + 10, y, palette.accent());
            painter.text(count, bounds().right() - 10 - painter.textWidth(count), y, palette.muted());
        }
    }

    private int visibleRows() {
        return Math.max(1, Math.min(MAX_VISIBLE_ROWS, matches.size()));
    }

    private float popupHeight() {
        return PAD * 2 + (search == null ? 0f : SEARCH_H + GAP) + visibleRows() * ROW_H;
    }

    /** Positions and lays out the popup under the current field. */
    public void layoutPopup(TextMeasurer measurer) {
        layoutPopup(measurer, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY);
    }

    /** Positions the popup in the page viewport, flipping above when there is no room below. */
    public void layoutPopup(TextMeasurer measurer, float viewWidth, float viewHeight) {
        if (!open) {
            return;
        }
        float width = bounds().width();
        float height = popupHeight();
        float listH = visibleRows() * ROW_H;
        popup.style(Style.builder().from(popup.style()).width(width).height(height).build());
        optionList.style(Style.builder().from(optionList.style()).height(listH).build());
        LayoutEngine.layout(popup, width, height, measurer);
        float x = visualX();
        if (Float.isFinite(viewWidth)) {
            x = Math.max(0f, Math.min(x, Math.max(0f, viewWidth - width)));
        }
        float below = visualY() + bounds().height() + 2f;
        float y = Float.isFinite(viewHeight) && below + height > viewHeight
                ? visualY() - height - 2f
                : below;
        if (Float.isFinite(viewHeight)) {
            y = Math.max(0f, Math.min(y, Math.max(0f, viewHeight - height)));
        }
        popup.offset(x, y);
    }

    @Override
    protected void activate() {
        if (open) {
            close();
        } else {
            open();
            if (isOpen()) emitClick();
        }
    }

    @Override
    public boolean onKeyDown(KeyEvent event) {
        if (event.key() == Keys.ENTER || event.key() == Keys.SPACE) {
            activate();
            return true;
        }
        if (event.key() == Keys.ESCAPE && open) {
            close();
            return true;
        }
        return false;
    }

    @Override
    public void paint(UiPainter painter) {
        int index = selected.getAsInt();
        String value = index >= 0 && index < options.size() ? options.get(index)
                : placeholder == null ? label : placeholder;
        boolean grouped = index >= 0 && index < groups.size() && !groups.get(index).isEmpty();
        if (grouped) {
            value = groups.get(index) + " · " + value;
        }
        String caption = label == null ? "" : label;
        String arrow = open ? "▲" : "▼";

        float labelW = painter.textWidth(caption);
        float arrowW = painter.textWidth(arrow);
        if (maxOptionWidth < 0f) {
            maxOptionWidth = 0f;
            for (String option : options) {
                maxOptionWidth = Math.max(maxOptionWidth, grouped ? painter.textWidthRaw(option) : painter.textWidth(option));
            }
        }
        float fieldH = Math.max(24f, bounds().height() - 8f);
        // The closed control is one fifth of the row; it grows only when the selected value
        // (or the widest option while open) does not fit.
        float minFieldW = bounds().width() / 5f;
        float available = Math.max(minFieldW, bounds().width() - labelW - 28f);
        if (grouped) value = painter.fitRaw(value, available - arrowW - 24f);
        float valueW = grouped ? painter.textWidthRaw(value) : painter.textWidth(value);
        float contentW = Math.max(maxOptionWidth, valueW) + arrowW + 24f;
        float fieldW = Math.min(available, Math.max(minFieldW, contentW));
        float fieldX = bounds().right() - 10f - fieldW;
        float fieldY = bounds().y() + (bounds().height() - fieldH) / 2f;
        float centreY = bounds().y() + (bounds().height() - painter.lineHeight()) / 2f;

        paintFieldRow(painter);
        painter.text(caption, bounds().x() + 11f, centreY, palette.text());
        int border = focused && !neutralPaint() ? palette.focus() : 0;
        painter.surface(new dev.skypocket.ui.Rect(fieldX, fieldY, fieldW, fieldH),
                palette.controlRadius(), liveHover() ? palette.hover() : palette.field(), border);
        // Centred in the space left of the arrow, not in the whole field: centring across the full
        // width pushed the text right and it read as off-centre against the symmetric padding.
        float valueLeft = fieldX + 8f;
        float valueRight = fieldX + fieldW - 8f - arrowW;
        float valueX = valueLeft + Math.max(0f, (valueRight - valueLeft - valueW) / 2f);
        float valueY = fieldY + (fieldH - painter.lineHeight()) / 2f;
        if (grouped) painter.textRaw(value, valueX, valueY, palette.text());
        else painter.text(value, valueX, valueY, palette.text());
        painter.text(arrow, fieldX + fieldW - 8f - arrowW,
                fieldY + (fieldH - painter.lineHeight()) / 2f, palette.muted());
    }

    /** The visible window; it owns at most MAX_VISIBLE_ROWS buttons and handles wheel paging. */
    private final class OptionsList extends Control {
        private OptionsList() {
            super(Style.builder()
                    .width(Dimension.percent(100f))
                    .height(MAX_VISIBLE_ROWS * ROW_H)
                    .direction(Style.Direction.COLUMN)
                    // Leave a narrow strip for the page indicator; option buttons stay inside it.
                    .padding(new dev.skypocket.ui.Insets(0f, 10f, 0f, 0f))
                    .build(), popupPalette);
        }

        @Override
        public boolean focusable() {
            return false;
        }

        @Override
        protected void activate() {
            // No activation of its own; option buttons handle clicks.
        }

        @Override
        public boolean onWheel(WheelEvent event) {
            if (matches.size() <= MAX_VISIBLE_ROWS) {
                return false;
            }
            int direction = event.delta() > 0f ? -1 : 1;
            int next = Math.max(0, Math.min(matches.size() - MAX_VISIBLE_ROWS, scrollRow + direction));
            if (next == scrollRow) {
                return false;
            }
            scrollRow = next;
            rebuildWindow();
            return true;
        }

        @Override
        public void paint(UiPainter painter) {
            // The popup Card supplies the surface; option buttons paint their own rows.
            if (matches.size() <= MAX_VISIBLE_ROWS) {
                return;
            }
            float x = bounds().right() - 3f;
            float top = bounds().y() + 2f;
            float height = bounds().height() - 4f;
            painter.fill(new dev.skypocket.ui.Rect(x, top, 2f, height), palette.scrollbarTrack());
            int maxStart = Math.max(1, matches.size() - MAX_VISIBLE_ROWS);
            float thumbH = Math.max(23f, height * MAX_VISIBLE_ROWS / matches.size());
            float thumbY = top + (height - thumbH) * Math.min(scrollRow, maxStart) / maxStart;
            painter.fill(new dev.skypocket.ui.Rect(x, thumbY, 2f, thumbH), palette.scrollbarThumb());
        }
    }
}
