package dev.skypocket.gui.crosshair;

import dev.skypocket.crosshair.CrosshairEditor;
import dev.skypocket.crosshair.CrosshairStore.Entry;
import dev.skypocket.crosshair.CrosshairStore.Result;
import dev.skypocket.gui.setting.V2CustomSetting;
import dev.skypocket.ui.Box;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import dev.skypocket.ui.widget.Card;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;

import java.util.function.BiConsumer;
import java.util.function.Function;

import static dev.skypocket.gui.crosshair.CrosshairPresetPanel.*;
import static dev.skypocket.i18n.Localization.tr;

/** A single page overlay for the card menu, naming and explicit destructive actions. */
final class PresetDialog implements V2CustomSetting.Dialog {
    private final V2CustomSetting.Host host;
    private final WidgetPalette palette;
    private final CrosshairEditor editor;
    private final BiConsumer<String, String> saved;
    private final Card card;
    private int height;
    private TextField field;
    private Runnable submit;
    private String error;

    PresetDialog(V2CustomSetting.Host host, WidgetPalette palette, CrosshairEditor editor,
                 BiConsumer<String, String> saved) {
        this.host = host;
        this.palette = palette;
        this.editor = editor;
        this.saved = saved;
        card = new Card(Style.builder().direction(Style.Direction.COLUMN).gap(8).padding(14).build(), palette);
        card.visible(false);
    }

    @Override public Box popup() { return card; }
    @Override public boolean isOpen() { return card.visible(); }
    @Override public void close() {
        card.visible(false);
        field = null;
        submit = null;
        host.focus(null);
    }

    @Override public boolean keyDown(KeyEvent event) {
        if (event.key() == Keys.TAB) {
            var controls = new java.util.ArrayList<dev.skypocket.ui.widget.Control>();
            for (var node : card.children()) {
                if (node instanceof dev.skypocket.ui.widget.Control c) controls.add(c);
                for (var child : node.children())
                    if (child instanceof dev.skypocket.ui.widget.Control c) controls.add(c);
            }
            int current = -1;
            for (int i = 0; i < controls.size(); i++) if (controls.get(i).isFocused()) current = i;
            boolean back = dev.skypocket.ui.input.Modifiers.shift(event.modifiers());
            host.focus(controls.get(Math.floorMod(current + (back ? -1 : 1), controls.size())));
            return true;
        }
        if (field != null && field.isFocused() && !field.composing() && event.key() == Keys.ENTER) {
            submit.run();
            return true;
        }
        return false;
    }

    @Override public void layoutPopup(TextMeasurer measurer, float width, float viewHeight) {
        float w = Math.min(368, width - 16);
        card.style(Style.builder().from(card.style()).width(w).height(height).build());
        LayoutEngine.layout(card, w, height, measurer);
        card.offset(Math.round((width - w) / 2), Math.max(0, Math.round((viewHeight - height) / 2)));
    }

    private void start(String caption) {
        host.focus(null);
        field = null;
        submit = null;
        error = "";
        card.clearChildren();
        card.visible(true);
        card.add(new Caption(() -> caption, palette.text(), full(24)));
        height = 52;
    }

    private void action(String label, Runnable run) {
        card.add(button(label, run, full(32), palette));
        height += 40;
    }

    void menu(Entry e) {
        start(title(e) + " · " + tr(e.builtin() ? "内置" : "我的"));
        if (e.preset() != null) {
            action("应用预设", () -> { close(); editor.apply(e); host.rebuild(); });
            action("另存为副本", () -> form("另存为副本", "", "创建副本",
                    name -> editor.create(name, e), "已复制", true));
        } else {
            card.add(new Caption(() -> tr("预设无法读取"), palette.muted(), full(32)));
            height += 40;
        }
        if (!e.builtin()) {
            action("重命名", () -> form("重命名", e.name(), "确认", name -> editor.rename(e, name), "已重命名", true));
            action("删除预设", () -> form("删除预设", null, "确认删除",
                    ignored -> editor.delete(e) ? Result.OK : Result.FAILED, "已删除", false, e.name()));
        }
    }

    void create() {
        form("另存为", "", "保存预设", name -> editor.create(name, null), "已保存", true);
    }

    void update(Entry e) {
        form("保存更改", null, "确认覆盖", ignored -> editor.saveChanges(), "已保存", false, e.name());
    }

    private void form(String label, String initial, String confirm, Function<String, Result> operation,
                      String message, boolean reveal) {
        form(label, initial, confirm, operation, message, reveal, "");
    }

    private void form(String label, String initial, String confirm, Function<String, Result> operation,
                      String message, boolean reveal, String target) {
        start(tr(label));
        if (initial != null) {
            field = new TextField(tr("预设名"), full(32), palette).text(initial);
            field.onChange(text -> error = "");
            card.add(field);
        } else {
            card.add(new Caption(() -> target, palette.text(), full(32)));
        }
        card.add(new Caption(() -> error, palette.muted(), full(24)));
        submit = () -> {
            String name = field == null ? "" : field.text().strip();
            if (field != null && name.isEmpty()) { error = tr("请输入预设名"); return; }
            switch (operation.apply(name)) {
                case INVALID -> error = tr("名称无效，请检查字符和长度");
                case EXISTS -> error = tr("已有同名预设，请换一个名称");
                case FAILED -> error = tr("操作失败，请检查文件和权限");
                case OK -> { close(); host.feedback(); saved.accept(message, reveal ? name : null); }
            }
        };
        var actions = row(32);
        actions.add(button("取消", this::close, share(32), palette));
        actions.add(button(confirm, submit, share(32), palette));
        card.add(actions);
        height += 112;
        if (field != null) {
            host.focus(field);
            field.selectAll();
        }
    }
}
