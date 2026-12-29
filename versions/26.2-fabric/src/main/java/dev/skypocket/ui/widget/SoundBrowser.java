package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.input.PointerEvent;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.WheelEvent;
import dev.skypocket.ui.widget.SoundPickerModel.Entry;
import dev.skypocket.ui.widget.SoundPickerModel.Row;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Search, virtual results, preview and file operations. The host owns placement and selection. */
public final class SoundBrowser {
    public enum Indicator { PLAY, STOP, LOADING, ERROR, ADD, REFRESH, CLEAR, OK, TRASH, FOLDER, CLOSE }

    public record ToolLabels(String clear, String add, String refresh, String importing, String refreshing,
                             String refreshed, String conflict, String warning, String cancel, String keep,
                             String replace, String folder, String folderError, String notFound,
                             String trash, String deleteTitle, String deleteWarning, String delete,
                             String deleting) {}

    public record Report(String name, String message, boolean conflict, boolean folder) {}

    public interface Imports {
        void start(Consumer<Report> callback);
        void requestDelete(String id, Consumer<Report> callback);
        void confirmDelete();
        void resolve(boolean replace);
        void cancel();
        void openFolder();
    }

    private final SoundLibraryDialog.Words library;
    private ToolButton directory, closeButton;
    private Box title;
    private Control footer;
    private boolean showFooter;
    private final Box bar;
    private final WidgetPalette menu;
    private ToolLabels words;
    private Imports imports;
    private ToolButton addFile, reload;
    private Notice notice;
    private final List<Button> choices = new java.util.ArrayList<>();
    private String conflict, message, locate, highlighted, success;
    private long generation, started, expires, flashEnd;
    private boolean busy, scanning, folder, dirty, failure;
    private int restoreFirst;
    private boolean deleting;
    private List<Button> deleteChoices;

    private List<Button> actions() { return deleting ? deleteChoices : choices; }

    public void tools(Imports imports, ToolLabels words) {
        if (imports == null) return;
        this.imports = imports;
        this.words = words;
        addFile = new ToolButton(Indicator.ADD, this::begin);
        reload = new ToolButton(Indicator.REFRESH, this::rescan);
        bar.add(addFile);
        bar.add(reload);
        notice = new Notice();
        if (library != null) {
            directory = new ToolButton(Indicator.FOLDER, this::openFolder);
            bar.add(directory);
            closeButton = new ToolButton(Indicator.CLOSE, dismiss);
            title = new Box(Style.builder().width(Dimension.percent(100)).height(40)
                    .direction(Style.Direction.ROW).build());
            title.add(new LibraryText(true));
            title.add(closeButton);
            footer = new LibraryText(false);
            rebuildPopup();
        }
        choices.add(choice(words.cancel, this::cancelConflict));
        choices.add(choice(words.keep, () -> resolve(false)));
        choices.add(choice(words.replace, () -> resolve(true)));
        deleteChoices = List.of(choice(words.cancel, this::cancelConflict), choice(words.delete, () -> resolve(true)));
    }

    private Button choice(String label, Runnable action) {
        return new Button(label, action, Style.builder().width(0).flexGrow(1).height(40).build(), menu)
                .requireReleaseInside();
    }

    private final class ToolButton extends Control {
        private final Indicator symbol;
        private final Runnable action;

        ToolButton(Indicator symbol, Runnable action) {
            super(symbol == Indicator.CLEAR
                    ? Style.builder().position(Style.Position.ABSOLUTE).right(4).top(4).width(32).height(32).build()
                    : Style.builder().width(40).height(40).build(), menu);
            this.symbol = symbol;
            this.action = action;
        }

        @Override protected void activate() {
            if (enabled() && conflict == null) action.run();
        }
        @Override public boolean onPointerUp(PointerEvent e) {
            if (!contains(e.x() - ancestorOffsetX(), e.y() - ancestorOffsetY())) pressed = false;
            return super.onPointerUp(e);
        }
        @Override public void paint(UiPainter p) {
            if (symbol == Indicator.CLEAR) {
                if (hovered || focused || pressed)
                    p.surface(bounds(), palette.controlRadius(), palette.hover(), focused ? palette.focus() : 0);
                icons.paint(p, symbol, new Rect(bounds().x() + 7, bounds().y() + 7, 18, 18),
                        hovered || focused ? palette.text() : palette.muted());
                return;
            }
            boolean loading = (this == addFile && busy && !deleting || this == reload && scanning)
                    && System.nanoTime() - started >= 150_000_000L;
            p.surface(bounds(), palette.controlRadius(), pressed ? palette.pressed()
                    : enabled() && hovered ? palette.hover() : palette.field(), focused ? palette.focus() : 0);
            icons.paint(p, loading ? Indicator.LOADING : symbol,
                    new Rect(bounds().x() + 10, bounds().y() + 10, 20, 20),
                    loading ? palette.accent() : !enabled() ? palette.muted() : pressed ? palette.onAccent() : palette.text());
        }
    }

    String countText() {
        if (model == null || model.loading() && model.fileCount() == 0) return labels.loading;
        if (model.failed()) return library.failed();
        String count = model.fileCount() == 1 ? library.one() : model.fileCount() + " " + library.units();
        return model.loading() ? count + " …" : count;
    }

    private final class LibraryText extends Control {
        private final boolean heading;

        LibraryText(boolean heading) {
            super(heading ? Style.builder().width(0).flexGrow(1).height(40).build()
                    : Style.builder().width(Dimension.percent(100)).height(28).build(), menu);
            this.heading = heading;
        }

        @Override public boolean focusable() { return false; }
        @Override protected void activate() {}
        @Override public void paint(UiPainter p) {
            String text = heading ? labels.label + "  ·  " + countText() : library.limits();
            p.textRaw(fit(p, text, bounds().width() - 20), bounds().x() + 10,
                    bounds().y() + (bounds().height() - p.lineHeight()) / 2, heading ? palette.text() : palette.muted());
        }
    }

    private void openFolder() {
        try { imports.openFolder(); }
        catch (RuntimeException | LinkageError e) { show(words.folderError, true, false, 4000); }
    }

    private void begin() { begin(null); }

    private void begin(String deleteId) {
        if (busy || scanning) return;
        stopPreview();
        deleting = deleteId != null;
        started = System.nanoTime();
        busy = true;
        show(null, false, false, 0);
        long request = ++generation;
        Consumer<Report> receive = report -> {
            if (!open || request != generation) return;
            busy = false;
            conflict = null;
            show(null, false, false, 0);
            if (report.conflict) {
                conflict = report.name;
                results.down = null;
                results.dragging = false;
                dirty = true;
                rebuildPopup();
                router.get().focus(actions().getFirst());
                return;
            }
            focusSearch();
            if (!report.name.isEmpty()) {
                locate = deleting ? null : report.name;
                restoreFirst = first;
                success = report.message;
                scanning = true;
                started = System.nanoTime();
            } else {
                deleting = false;
                if (!report.message.isEmpty()) show(report.message, true, report.folder && library == null, 4000);
            }
        };
        if (deleting) imports.requestDelete(deleteId, receive);
        else imports.start(receive);
    }

    private void rescan() {
        if (busy || scanning) return;
        if (library != null) stopPreview();
        restoreFirst = first;
        started = System.nanoTime();
        scanning = true;
        show(null, false, false, 0);
        refresh.run();
        focusSearch();
    }

    private void resolve(boolean replace) {
        if (conflict == null) return;
        conflict = null;
        busy = true;
        started = System.nanoTime();
        rebuildPopup();
        focusSearch();
        if (deleting) imports.confirmDelete();
        else imports.resolve(replace);
    }

    public void dismissOutside() {
        if (conflict != null) cancelConflict();
        else dismiss.run();
    }

    private void cancelConflict() {
        generation++;
        imports.cancel();
        deleting = false;
        conflict = null;
        rebuildPopup();
        focusSearch();
    }

    private void show(String text, boolean error, boolean link, int millis) {
        message = text;
        folder = link;
        failure = error;
        expires = millis == 0 ? 0 : System.nanoTime() + millis * 1_000_000L;
        dirty = true;
    }

    private void updateTools() {
        if (imports == null) return;
        long now = System.nanoTime();
        if (scanning && !model.loading()) {
            scanning = false;
            if (locate != null) {
                if (model.find(locate) != null) {
                    search.text("");
                    filter(locate);
                    highlighted = locate;
                    flashEnd = now + 1_200_000_000L;
                    show(success, false, false, 2500);
                } else show(words.notFound, true, false, 4000);
                locate = null;
            } else {
                first = Math.min(restoreFirst, results.maxFirst());
                if (model.failed()) show(labels.failed, true, false, 4000);
                else if (deleting) show(success, false, false, 2500);
                else show(words.refreshed + "  " + model.fileCount(), false, false, 2000);
            }
            deleting = false;
        } else if ((busy || scanning) && now - started >= 150_000_000L && expires == 0 && message == null) {
            show(deleting ? words.deleting : busy ? words.importing : words.refreshing, false, false, 0);
        } else if (expires != 0 && now >= expires) {
            if (notice.isFocused()) focusSearch();
            show(null, false, false, 0);
        }
        addFile.enabled(!busy && !scanning);
        reload.enabled(!busy && !scanning);
        if (dirty) rebuildPopup();
    }

    private boolean hasNotice() { return message != null; }

    private void rebuildPopup() {
        popup.clearChildren();
        if (conflict != null) {
            popup.add(new Warning());
            var actions = new Box(Style.builder().width(Dimension.percent(100)).height(40)
                    .direction(Style.Direction.ROW).gap(4).build());
            for (var button : actions()) actions.add(button);
            popup.add(actions);
        } else {
            if (title != null) popup.add(title);
            popup.add(bar);
            if (hasNotice()) popup.add(notice);
            popup.add(results);
            if (showFooter) popup.add(footer);
        }
        dirty = true;
    }

    private final class Warning extends Control {
        Warning() { super(Style.builder().width(Dimension.percent(100)).height(0).flexGrow(1).build(), menu); }
        @Override public boolean focusable() { return false; }
        @Override protected void activate() {}
        @Override public void paint(UiPainter p) {
            float x = bounds().x() + 10, y = bounds().y() + (bounds().height() - p.lineHeight()) / 2;
            float width = bounds().width() - 20;
            p.text(deleting ? words.deleteTitle : words.conflict, x, y - 30, palette.accent());
            p.textRaw(fit(p, conflict, width), x, y, palette.text());
            String warning = deleting ? words.deleteWarning : words.warning;
            float scale = Math.min(1, width / Math.max(1, p.textWidth(warning)));
            p.textScaled(warning, x, y + 30, palette.muted(), scale);
        }
    }

    private final class Notice extends Control {
        Notice() { super(Style.builder().width(Dimension.percent(100)).height(32).build(), menu); }
        @Override public boolean focusable() { return folder; }
        @Override protected void activate() {
            if (!folder) return;
            openFolder();
        }
        @Override public void paint(UiPainter p) {
            if (message == null) return;
            float x = bounds().x(), y = bounds().y();
            float link = folder ? p.textWidth(words.folder) + 20 : 0;
            icons.paint(p, failure ? Indicator.ERROR : expires == 0 ? Indicator.LOADING : Indicator.OK,
                    new Rect(x + 6, y + 6, 20, 20), palette.accent());
            p.textRaw(fit(p, message, bounds().width() - 42 - link), x + 32,
                    y + (32 - p.lineHeight()) / 2, palette.text());
            if (folder) p.text(words.folder, bounds().right() - link + 8,
                    y + (32 - p.lineHeight()) / 2, hovered || focused ? palette.text() : palette.accent());
        }
    }


    public interface Preview {
        void toggle(String id);
        void stop();
        Indicator indicator(String id);
        String message(String id);
    }

    @FunctionalInterface
    public interface Icons {
        void paint(UiPainter painter, Indicator indicator, Rect box, int color);
    }

    private final Preview preview;
    private final Icons icons;

    public record Labels(String label, String search, String custom, String builtin, String vanilla, String mods,
                         String empty, String missing, String loading, String failed) {}

    private final Labels labels;
    private final Supplier<String> selected;
    private final Consumer<String> select;
    private final Supplier<SoundPickerModel> catalog;
    private final Runnable refresh;
    private final Supplier<InputRouter> router;
    private final Card popup;
    private final TextField search;
    private final ToolButton clear;
    private final Results results;
    private SoundPickerModel model;
    private List<Row> rows = List.of();
    private int cursor, first;
    private float listHeight = 316;
    private boolean open;

    private final Runnable dismiss;

    SoundBrowser(Labels labels, Supplier<String> selected, Consumer<String> select,
                 Supplier<SoundPickerModel> catalog, Runnable refresh, Supplier<InputRouter> router,
                 WidgetPalette floating, Preview preview, Icons icons, Runnable dismiss, SoundLibraryDialog.Words library) {
        this.library = library;
        this.dismiss = dismiss;
        this.labels = labels;
        this.preview = preview;
        this.icons = icons;
        this.selected = selected;
        this.select = select;
        this.catalog = catalog;
        this.refresh = refresh;
        this.router = router;
        menu = floating.menuRows();
        popup = new Card(Style.builder().direction(Style.Direction.COLUMN).padding(4).gap(4).build(), menu);
        popup.visible(false);
        bar = new Box(Style.builder().width(Dimension.percent(100)).height(40)
                .direction(Style.Direction.ROW).gap(4).build());
        search = new TextField(labels.search, Style.builder().width(0).flexGrow(1).height(40).build(), menu);
        search.onChange(q -> filter(null));
        clear = new ToolButton(Indicator.CLEAR, this::resetSearch);
        bar.add(search);
        search.trailingInset(32).add(clear);
        popup.add(bar);
        results = new Results(menu);
        popup.add(results);
    }

    Box popup() { return popup; }
    boolean isOpen() { return open; }
    SoundPickerModel model() { return model; }

    public boolean syncCatalog() {
        var next = catalog.get();
        if (next == model) return false;
        boolean unchanged = model != null && next.sharesEntries(model);
        model = next;
        if (unchanged) return true;
        if (open) {
            String previous = cursor < 0 ? null : rows.get(cursor).entry().id();
            filter(previous == null ? selected.get() : previous);
            // Never let a vanished row turn a pending Enter into a different selection.
            if (previous != null && next.find(previous) == null) cursor = -1;
        }
        return true;
    }

    void open() {
        stopPreview();
        refresh.run();
        syncCatalog();
        open = true;
        popup.visible(true);
        resetSearch();
    }

    public void focusSearch() {
        router.get().focus(conflict == null ? search : actions().getFirst());
    }

    public void dispose() {
        stopPreview();
        generation++;
        if (imports != null) imports.cancel();
    }

    private void resetSearch() {
        search.text("");
        filter(selected.get());
        router.get().focus(search);
    }

    public void stopPreview() {
        if (preview != null) preview.stop();
    }

    public void close() {
        dispose();
        if (!open) return;
        deleting = busy = scanning = folder = false;
        conflict = message = locate = highlighted = null;
        expires = 0;
        if (imports != null) {
            rebuildPopup();
            addFile.enabled(true);
            reload.enabled(true);
        }
        open = false;
        popup.visible(false);
        results.down = null;
        results.dragging = false;
    }

    private void choose(Entry entry) {
        if (entry == null || model.find(entry.id()) == null) return;
        if (library == null) select.accept(entry.id());
        else {
            cursor = rows.indexOf(new Row(entry.group(), 0, entry));
            router.get().focus(results);
        }
    }

    private void filter(String prefer) {
        rows = library == null ? model.filter(search.text()) : model.filterCustom(search.text());
        first = 0;
        cursor = -1;
        for (int i = 0; i < rows.size(); i++) {
            Entry entry = rows.get(i).entry();
            if (entry == null) continue;
            if (cursor == -1) cursor = i;
            if (entry.id().equals(prefer)) {
                cursor = i;
                break;
            }
        }
        reveal();
    }

    private void reveal() {
        if (cursor < 0) return;
        if (cursor < first) first = cursor;
        int top = cursor;
        float h = rows.get(cursor).height();
        while (top > first && h + rows.get(top - 1).height() <= listHeight)
            h += rows.get(--top).height();
        first = top;
        if (first > 0 && rows.get(first - 1).entry() == null && h + 28 <= listHeight) first--;
    }

    /** Called before the page handles Tab and Escape. Leave editing keys to TextField. */
    public boolean popupKey(KeyEvent event) {
        int key = event.key();
        if (conflict != null) {
            if (key == Keys.ESCAPE) cancelConflict();
            else if (key == Keys.TAB) cycle(actions(), event);
            else if (key == Keys.ENTER || key == Keys.SPACE) return false;
            return true;
        }
        if (search.composing()) return key == Keys.ENTER || key == Keys.UP || key == Keys.DOWN
                || key == Keys.ESCAPE || key == Keys.TAB;
        if (key == Keys.ESCAPE) dismiss.run();
        else if (key == Keys.TAB) {
            var order = new java.util.ArrayList<Control>();
            order.add(search);
            order.add(clear);
            if (imports != null && !busy && !scanning) {
                order.add(addFile);
                order.add(reload);
                if (folder) order.add(notice);
            }
            if (directory != null) order.add(directory);
            if (preview != null && cursor >= 0) order.add(results);
            if (closeButton != null) order.add(closeButton);
            cycle(order, event);
        } else if (results.isFocused() && key == Keys.SPACE) {
            if (cursor >= 0) preview.toggle(rows.get(cursor).entry().id());
        } else if (key == Keys.UP || key == Keys.DOWN) {
            int step = key == Keys.UP ? -1 : 1;
            for (int i = cursor + step; i >= 0 && i < rows.size(); i += step) {
                if (rows.get(i).entry() == null) continue;
                cursor = i;
                reveal();
                break;
            }
            if (!results.isFocused()) router.get().focus(search);
        } else if (key == Keys.ENTER && (search.isFocused() || results.isFocused())) {
            if (cursor >= 0) {
                if (library == null) choose(rows.get(cursor).entry());
                else router.get().focus(results);
            }
        } else return false;
        return true;
    }

    private void cycle(List<? extends Control> order, KeyEvent event) {
        int pos = order.indexOf(router.get().focused());
        int delta = Modifiers.shift(event.modifiers()) ? -1 : 1;
        router.get().focus(order.get(Math.floorMod(pos + delta, order.size())));
    }

    private static boolean over(UiElement item, float x, float y) {
        return item.contains(x - item.ancestorOffsetX(), y - item.ancestorOffsetY());
    }

    public boolean inside(float x, float y) {
        return popup.contains(x - popup.offsetX(), y - popup.offsetY());
    }

    public String hint(float x, float y) {
        if (conflict != null) return over(popup.children().getFirst(), x, y) ? conflict : null;
        if (imports != null) {
            if (title != null && over(title.children().getFirst(), x, y)) return library.limits();
            if (directory != null && over(directory, x, y)) return words.folder;
            if (closeButton != null && over(closeButton, x, y)) return library.close();
            if (over(clear, x, y)) return words.clear;
            if (over(addFile, x, y)) return words.add;
            if (over(reload, x, y)) return words.refresh;
            if (hasNotice() && over(notice, x, y)) return message;
        }
        Entry entry = results.at(x, y);
        if (entry == null) return null;
        return switch (results.zone(entry, x)) {
            case TRASH -> words.trash;
            case PLAY -> preview.message(entry.id());
            case NAME -> entry.id();
        };
    }

    void layout(TextMeasurer measurer, float w, float height) {
        if (library != null && showFooter != (height >= 246)) {
            showFooter = height >= 246;
            dirty = true;
        }
        updateTools();
        if (dirty || height != popup.bounds().height() || w != popup.bounds().width()) {
            boolean resized = height != popup.bounds().height() || w != popup.bounds().width();
            dirty = false;
            listHeight = Math.max(0, height - 52 - (library == null ? 0 : 44) - (showFooter ? 32 : 0) - (hasNotice() ? 36 : 0));
            popup.style(Style.builder().from(popup.style()).width(w).height(height).build());
            results.style(Style.builder().from(results.style()).height(listHeight).build());
            LayoutEngine.layout(popup, w, height, measurer);
            if (resized || highlighted != null && System.nanoTime() < flashEnd) reveal();
            first = Math.min(first, results.maxFirst());
        }
    }

    static String fit(UiPainter p, String text, float width) {
        if (p.textWidthRaw(text) <= width) return text;
        int lo = 0, hi = text.codePointCount(0, text.length());
        while (hi - lo > 1) {
            int mid = (lo + hi) / 2;
            if (p.textWidthRaw(text.substring(0, text.offsetByCodePoints(0, mid)) + "…") <= width) lo = mid;
            else hi = mid;
        }
        return text.substring(0, text.offsetByCodePoints(0, lo)) + "…";
    }

    void paintPreview(UiPainter p, Entry entry, float x, float y, boolean hover, boolean focus,
                              WidgetPalette colors) {
        Indicator icon = entry == null ? Indicator.PLAY : preview.indicator(entry.id());
        int color = entry == null ? colors.muted() : icon == Indicator.PLAY ? colors.text() : colors.accent();
        p.surface(new Rect(x, y, 32, 32), colors.controlRadius(),
                hover && entry != null ? colors.hover() : colors.field(), focus ? colors.focus() : 0);
        // Optical centering for the right-facing triangle only. Hit bounds stay fixed.
        float inset = icon == Indicator.PLAY ? 7 : 6;
        icons.paint(p, icon, new Rect(x + inset, y + 6, 20, 20), color);
    }

    String caption(Entry entry) {
        if (preview != null && preview.indicator(entry.id()) == Indicator.ERROR) return preview.message(entry.id());
        return entry.name();
    }

    private final class Results extends Control {
        private Entry down;
        private enum Zone { NAME, PLAY, TRASH }
        private Zone downZone;

        private boolean custom(Entry entry) {
            return imports != null && entry != null && entry.group() == SoundPickerModel.Group.CUSTOM;
        }

        private Zone zone(Entry entry, float x) {
            float right = visualX() + bounds().width() - 8;
            if (custom(entry)) {
                if (x >= right - 36) return Zone.TRASH;
                right -= 36;
            }
            return preview != null && x >= right - 36 ? Zone.PLAY : Zone.NAME;
        }
        private float mouseX, mouseY;
        private boolean dragging;

        private int maxFirst() {
            int start = rows.size();
            float h = 0;
            while (start > 0 && h + rows.get(start - 1).height() <= listHeight)
                h += rows.get(--start).height();
            return Math.min(start, Math.max(0, rows.size() - 1));
        }

        private void syncCursor() {
            int end = first;
            float h = 0;
            while (end < rows.size() && h + rows.get(end).height() <= listHeight)
                h += rows.get(end++).height();
            if (cursor >= first && cursor < end) return;
            cursor = -1;
            for (int i = first; i < end; i++) {
                if (rows.get(i).entry() != null) {
                    cursor = i;
                    break;
                }
            }
        }

        private void dragTo(float y) {
            float travel = Math.max(1, listHeight - thumbHeight());
            first = Math.round(maxFirst() * Math.clamp((y - visualY() - thumbHeight() / 2) / travel, 0, 1));
            syncCursor();
        }

        private float thumbHeight() {
            return Math.max(20, listHeight * (rows.size() - maxFirst()) / Math.max(1, rows.size()));
        }

        Results(WidgetPalette menu) {
            super(Style.builder().width(Dimension.percent(100)).height(316).build(), menu);
        }
        @Override protected void activate() {}
        @Override public boolean focusable() { return preview != null; }

        Entry at(float x, float y) {
            float dy = y - visualY();
            if (x < visualX() || x >= visualX() + bounds().width() - 8 || dy < 0) return null;
            float bottom = 0;
            for (int i = first; i < rows.size(); i++) {
                bottom += rows.get(i).height();
                if (bottom > listHeight) break;
                if (dy < bottom) return rows.get(i).entry();
            }
            return null;
        }

        @Override public boolean onPointerMove(PointerEvent e) {
            mouseX = e.x();
            mouseY = e.y();
            if (dragging) dragTo(mouseY);
            return true;
        }
        @Override public boolean onPointerDown(PointerEvent e) {
            dragging = e.isLeft() && e.x() >= visualX() + bounds().width() - 8 && maxFirst() > 0;
            if (dragging) dragTo(e.y());
            down = e.isLeft() ? at(e.x(), e.y()) : null;
            downZone = zone(down, e.x());
            router.get().focus(search);
            return true;
        }
        @Override public boolean onPointerUp(PointerEvent e) {
            dragging = false;
            Entry up = at(e.x(), e.y());
            if (e.isLeft() && down != null && down.equals(up) && downZone == zone(up, e.x())) {
                switch (downZone) {
                    case PLAY -> preview.toggle(up.id());
                    case TRASH -> begin(up.id());
                    case NAME -> choose(up);
                }
            }
            down = null;
            return true;
        }
        @Override public boolean onWheel(WheelEvent e) {
            if (e.delta() > 0) first = Math.max(0, first - 1);
            else if (e.delta() < 0) first = Math.min(maxFirst(), first + 1);
            syncCursor();
            return true;
        }

        @Override public void paint(UiPainter p) {
            float x = bounds().x(), y = bounds().y(), w = bounds().width();
            if (rows.isEmpty()) {
                boolean empty = library != null && model.fileCount() == 0 && !model.loading() && !model.failed();
                String text = model.loading() ? labels.loading : model.failed() ? labels.failed
                        : empty ? library.empty() : labels.empty;
                p.textRaw(fit(p, text, w - 24), x + 12, y + 8, palette.muted());
                if (empty && listHeight >= 66)
                    p.textRaw(fit(p, library.help(), w - 24), x + 12, y + 36, palette.muted());
                return;
            }
            Entry hover = hovered ? at(mouseX, mouseY) : null;
            int i = first;
            for (; i < rows.size(); i++) {
                Row row = rows.get(i);
                if (y + row.height() > bounds().y() + listHeight) break;
                float baseline = y + (row.height() - p.lineHeight()) / 2;
                Entry entry = row.entry();
                if (entry == null) {
                    String group = switch (row.group()) {
                        case CUSTOM -> labels.custom;
                        case BUILTIN -> labels.builtin;
                        case MINECRAFT -> labels.vanilla;
                        case MOD -> labels.mods;
                    };
                    String count = String.valueOf(row.count());
                    if (row.group() == SoundPickerModel.Group.CUSTOM) {
                        if (model.loading()) count = labels.loading;
                        else if (model.failed()) count = labels.failed;
                    }
                    p.text(group, x + 10, baseline, palette.accent());
                    p.text(count, x + w - 18 - p.textWidth(count), baseline, palette.muted());
                } else {
                    if (hover == entry || cursor == i)
                        p.surface(new Rect(x, y, w - 8, 40), palette.controlRadius(),
                                hover == entry ? palette.hover() : palette.selection(), 0);
                    if (entry.id().equals(highlighted) && System.nanoTime() < flashEnd)
                        p.fill(new Rect(x + 1, y + 4, 3, 32), palette.accent());
                    if (library == null && entry.id().equals(selected.get())) p.text("✓", x + 8, baseline, palette.accent());
                    float extra = custom(entry) ? 36 : 0;
                    Zone hot = hover == entry ? zone(entry, mouseX) : null;
                    float indent = library == null ? 32 : 12;
                    p.textRaw(fit(p, caption(entry), w - indent - (preview == null ? 20 : 54) - extra),
                            x + indent, baseline, palette.text());
                    if (preview != null) paintPreview(p, entry, x + w - 42 - extra, y + 4,
                            hot == Zone.PLAY, focused && i == cursor, palette);
                    if (custom(entry)) {
                        boolean active = hot == Zone.TRASH && !busy && !scanning;
                        p.surface(new Rect(x + w - 42, y + 4, 32, 32), palette.controlRadius(),
                                active ? palette.hover() : palette.field(), 0);
                        icons.paint(p, Indicator.TRASH, new Rect(x + w - 36, y + 10, 20, 20),
                                active ? palette.text() : palette.muted());
                    }
                }
                y += row.height();
            }
            if (maxFirst() > 0) {
                float bar = thumbHeight();
                float offset = (listHeight - bar) * first / maxFirst();
                p.fill(new Rect(x + w - 4, bounds().y(), 2, listHeight), palette.scrollbarTrack());
                p.fill(new Rect(x + w - 4, bounds().y() + offset, 2, bar), palette.scrollbarThumb());
            }
        }
    }
}
