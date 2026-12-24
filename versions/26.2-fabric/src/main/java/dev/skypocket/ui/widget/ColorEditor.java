package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Style;

import java.util.HexFormat;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import static dev.skypocket.ui.widget.ColorPickerPanel.CHANNEL_STEP;
import static dev.skypocket.ui.widget.ColorPickerPanel.FIELD_H;
import static dev.skypocket.ui.widget.ColorPickerPanel.FIELD_W;
import static dev.skypocket.ui.widget.ColorPickerPanel.FIELD_X;
import static dev.skypocket.ui.widget.ColorPickerPanel.PAD;

/** Shared popup and inline editor. The host calls syncFields before painting. */
public final class ColorEditor extends Box {
    public static final int CONTENT_W = ColorPickerPanel.CONTENT_W;
    public static final int CONTENT_H = ColorPickerPanel.CONTENT_H;
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final String[] LABELS = {"#", "R", "G", "B", "A"};
    private static final int[] SHIFTS = {0, 16, 8, 0, 24};

    private final IntSupplier value;
    private final IntConsumer setter;
    private final ColorPickerPanel panel;
    private final TextField[] fields = new TextField[LABELS.length];
    // -1 marks an uncommitted edit, including invalid text that must reset on blur.
    private final int[] displayed = new int[LABELS.length];

    public ColorEditor(IntSupplier value, IntConsumer setter, WidgetPalette palette, boolean cacheStaticLayer) {
        super(Style.builder().width(CONTENT_W).height(CONTENT_H).flexShrink(0f).build());
        this.value = value;
        this.setter = setter;
        panel = new ColorPickerPanel(value, this::commit, Style.builder()
                .position(Style.Position.ABSOLUTE).left(0f).top(0f)
                .width(CONTENT_W).height(CONTENT_H).build(), palette)
                .cacheStaticLayer(cacheStaticLayer);
        add(panel);
        for (int i = 0; i < fields.length; i++) {
            int index = i;
            fields[i] = new TextField("", LABELS[i], Style.builder()
                    .position(Style.Position.ABSOLUTE).left(FIELD_X).top(PAD + i * CHANNEL_STEP)
                    .width(FIELD_W).height(FIELD_H).build(), palette)
                    .innerValue()
                    .onChange(text -> edit(index, text.trim()));
            add(fields[i]);
            displayed[i] = -1;
        }
        seed();
    }

    void seed() {
        panel.seed(value.getAsInt());
        syncFields();
    }

    private void edit(int index, String text) {
        displayed[index] = -1;
        int argb = value.getAsInt();
        int next;
        if (index == 0) {
            if (text.startsWith("#")) text = text.substring(1);
            if (text.length() != 6 || !text.chars().allMatch(HexFormat::isHexDigit)) return;
            next = (argb & 0xFF000000) | HexFormat.fromHexDigits(text);
        } else {
            int channel;
            try {
                channel = Math.clamp(Integer.parseInt(text), 0, 255);
            } catch (NumberFormatException invalid) {
                return;
            }
            int shift = SHIFTS[index];
            next = (argb & ~(0xFF << shift)) | (channel << shift);
        }
        if (next != argb) {
            panel.adopt(next);
            commit(next);
        }
    }

    private void commit(int argb) {
        if (argb != value.getAsInt()) setter.accept(argb);
        // Read back the accepted value. A host may normalize the requested color.
        syncFields();
    }

    public void syncFields() {
        int argb = value.getAsInt();
        for (int i = 0; i < fields.length; i++) {
            if (fields[i].isFocused()) continue;
            int part = i == 0 ? argb & 0xFFFFFF : (argb >>> SHIFTS[i]) & 0xFF;
            if (displayed[i] == part) continue;
            // TextField.text updates the buffer without firing onChange.
            fields[i].text(i == 0 ? HEX.toHexDigits(part, 6) : Integer.toString(part));
            displayed[i] = part;
        }
    }
}
