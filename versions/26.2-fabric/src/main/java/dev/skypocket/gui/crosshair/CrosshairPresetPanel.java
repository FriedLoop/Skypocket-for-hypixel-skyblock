package dev.skypocket.gui.crosshair;

import dev.skypocket.config.ModConfig;
import dev.skypocket.crosshair.CrosshairEditor;
import dev.skypocket.crosshair.CrosshairStore;
import dev.skypocket.crosshair.CrosshairStore.Entry;
import dev.skypocket.gui.setting.V2CustomSetting.Host;
import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.Painted;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.UiPainter;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.ui.widget.Segmented;
import dev.skypocket.ui.widget.WidgetPalette;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.function.Supplier;

import static dev.skypocket.i18n.Localization.tr;

/** Keep history across page rebuilds, without retaining the widget tree or its palette. */
public final class CrosshairPresetPanel {
    private final Supplier<CrosshairStore> store;
    public CrosshairPresetPanel() { this(CrosshairStore::new); }
    CrosshairPresetPanel(Supplier<CrosshairStore> store) { this.store = store; }

    private ModConfig config;
    private CrosshairEditor editor;
    private WeakReference<Host> previous = new WeakReference<>(null);
    private int filter, page, backdrop;
    private String notice = "";
    private long noticeRevision;

    public void beforeEdit(ModConfig cfg, String control) {
        if (cfg == config && editor != null) editor.beforeEdit(control);
    }

    public void build(ModConfig cfg, Box root, WidgetPalette palette, Host host) {
        if (cfg != config) {
            config = cfg;
            editor = new CrosshairEditor(cfg, store.get());
        } else if (previous.get() != host) editor.refresh();
        if (previous.get() != host) {
            previous = new WeakReference<>(host);
            filter = 0;
            page = -1;
            notice = "";
        }
        new View(host, palette).build(root);
    }

    static Style full(float height) {
        return Style.builder().width(Dimension.percent(100)).height(height).build();
    }

    static Style share(float height) {
        return Style.builder().flexBasis(Dimension.points(0)).flexGrow(1).height(height).build();
    }

    static Box row(float height) {
        return new Box(Style.builder().from(full(height)).direction(Style.Direction.ROW).gap(6).build());
    }

    static Button button(String label, Runnable run, Style style, WidgetPalette p) {
        return new Button(tr(label), run, style, p).literalLabel().requireReleaseInside();
    }

    static final class Caption extends Box implements Painted {
        private final Supplier<String> value;
        private final int color;
        Caption(Supplier<String> value, int color, Style style) {
            super(style);
            this.value = value;
            this.color = color;
        }
        @Override public void paint(UiPainter p) {
            String text = p.fitRaw(value.get(), Math.max(0, bounds().width() - 4));
            p.textRaw(text, bounds().x() + 2, bounds().y() + (bounds().height() - p.lineHeight()) / 2, color);
        }
    }

    static String title(Entry e) { return e.builtin() ? tr(e.name()) : e.name(); }

    private final class View {
        final Host host;
        final WidgetPalette palette;
        final PresetDialog dialog;

        View(Host host, WidgetPalette palette) {
            this.host = host;
            this.palette = palette;
            dialog = new PresetDialog(host, palette.forPopup(), editor, this::saved);
            host.dialog(dialog);
        }

        private void saved(String message, String reveal) {
            notice = "已保存".equals(message) ? "" : tr(message);
            noticeRevision = dev.skypocket.config.ConfigManager.revision();
            if (reveal != null) {
                filter = 2;
                var mine = filtered();
                for (int i = 0; i < mine.size(); i++)
                    if (mine.get(i).name().equals(reveal)) page = i / capacity;
            }
            host.rebuild();
        }

        private void change(Runnable action) {
            notice = "";
            action.run();
            host.rebuild();
        }

        private String status() {
            Entry e = editor.current();
            String state = e == null ? tr("自定义") + " · " + tr("未保存")
                    : tr(editor.modified() ? "已修改" : e.builtin() ? "内置" : "已保存") + " · " + title(e);
            return !notice.isEmpty() && noticeRevision == dev.skypocket.config.ConfigManager.revision()
                    ? notice + "   " + state : state;
        }

        private List<Entry> filtered() {
            return editor.entries().stream().filter(e -> filter == 0 || e.builtin() == (filter == 1)).toList();
        }

        private int capacity;
        private CrosshairPreview canvas;

        void build(Box root) {
            float width = host.contentWidth();
            boolean stacked = width < 730;
            int cell = Math.clamp((int) ((width - (stacked ? 14 : 336)) / 32) - 1, 8, 18);
            int side = CrosshairGrid.size(cell);
            int libraryHeight = stacked ? 266 : side + 40;
            int height = side + 40 + (stacked ? libraryHeight + 12 : 0) + (width < 560 ? 80 : 44);
            root.style(Style.builder().from(full(height)).direction(Style.Direction.COLUMN).gap(12).build());
            Box top = row(side + 40);
            root.add(top);
            Style square = Style.builder().width(side).height(side).flexShrink(0).build();
            Style column = Style.builder().width(side).height(side + 40).flexShrink(0)
                    .direction(Style.Direction.COLUMN).gap(8).build();
            Box drawing = new Box(column);
            drawing.add(new CrosshairGrid(config.crosshairBlock.crosshairGrid, config::getCrosshairColorARGB,
                    cell, () -> editor.beforeEdit(null), square, palette));
            Box tools = row(32);
            tools.add(button("撤销", () -> { if (editor.canUndo()) change(editor::undo); }, share(32), palette));
            tools.add(button("重做", () -> { if (editor.canRedo()) change(editor::redo); }, share(32), palette));
            tools.add(button("清空", () -> change(editor::clear), share(32), palette));
            drawing.add(tools);
            top.add(drawing);

            Box preview = new Box(column);
            canvas = new CrosshairPreview(config, backdrop, square, palette);
            preview.add(canvas);
            preview.add(new Segmented(List.of(tr("棋盘"), tr("深色"), tr("浅色")), () -> backdrop,
                    i -> change(() -> backdrop = i), full(32), palette));
            top.add(preview);
            Box library = new Box(Style.builder().from(stacked ? full(libraryHeight) : share(libraryHeight))
                    .direction(Style.Direction.COLUMN).gap(6).build());
            (stacked ? root : top).add(library);
            gallery(library, libraryHeight, stacked ? width : width - side * 2 - 12);

            Box footer = row(32);
            if (width < 560) root.add(new Caption(this::status, palette.text(), full(24)));
            else footer.add(new Caption(this::status, palette.text(), share(32)));
            var current = editor.current();
            Style action = width < 560 ? share(32) : Style.builder().width(150).height(32).build();
            if (current != null && !current.builtin() && current.preset() != null)
                footer.add(button("保存更改", () -> dialog.update(current), action, palette));
            footer.add(button("另存为", dialog::create, action, palette));
            root.add(footer);
        }

        private void gallery(Box panel, int height, float width) {
            int cols = Math.clamp((int) (width / 108), 2, 4);
            int rows = height >= 310 ? 3 : 2;
            capacity = cols * rows;
            var entries = filtered();
            int pages = Math.max(1, (entries.size() + capacity - 1) / capacity);
            if (page < 0 && editor.current() != null) page = entries.indexOf(editor.current()) / capacity;
            page = Math.clamp(page, 0, pages - 1);
            Box tabs = row(32);
            tabs.add(new Segmented(List.of(tr("全部"), tr("内置"), tr("我的")), () -> filter,
                    i -> change(() -> { filter = i; page = 0; }), share(32), palette));
            tabs.add(button("+", dialog::create, Style.builder().width(32).height(32).build(), palette));
            panel.add(tabs);
            float h = (height - 62 - (rows + 1) * 6f) / rows;
            for (int y = 0; y < rows; y++) {
                Box line = row(h);
                panel.add(line);
                if (entries.isEmpty() && y == 0) {
                    line.add(new Caption(() -> tr("另存为即可创建预设"), palette.muted(), share(h)));
                    continue;
                }
                for (int x = 0; x < cols; x++) {
                    int index = page * capacity + y * cols + x;
                    if (index >= entries.size()) line.add(new Box(share(h)));
                    else {
                        Entry e = entries.get(index);
                        line.add(new PresetTile(e, editor, () -> change(() -> editor.apply(e)),
                                () -> dialog.menu(e), candidate -> {
                                    canvas.preview(candidate);
                                    host.invalidate();
                                }, share(h), palette));
                    }
                }
            }
            Box nav = row(30);
            Style arrow = Style.builder().width(38).height(30).build();
            if (pages > 1) nav.add(button("<", () -> change(() -> page = (page + pages - 1) % pages), arrow, palette));
            nav.add(new Caption(() -> (pages > 1 ? (page + 1) + "/" + pages + "   " : "") +
                    tr("右键管理预设"), palette.muted(), share(30)));
            if (pages > 1) nav.add(button(">", () -> change(() -> page = (page + 1) % pages), arrow, palette));
            panel.add(nav);
        }
    }
}
