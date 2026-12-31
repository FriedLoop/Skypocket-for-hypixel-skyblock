package dev.skypocket.gui.setting;

import net.minecraft.client.Minecraft;


/** Custom layout expressed with UI v2 elements instead of legacy Minecraft widgets. */
public final class V2CustomSetting extends Setting {
    /** Floating editor owned by a custom row, drawn in the same layer as standard popups. */
    public interface Dialog extends dev.skypocket.ui.PopupOwner {
        void close();
        boolean keyDown(dev.skypocket.ui.input.KeyEvent event);
    }

    public interface Host {
        default void feedback() {}
        float contentWidth();
        void dialog(Dialog dialog);
        default void invalidate() {}
        void focus(dev.skypocket.ui.UiElement field);
        void rebuild();
    }

    @FunctionalInterface
    public interface Layout {
        void layout(dev.skypocket.ui.Box parent,
                    dev.skypocket.ui.widget.WidgetPalette palette);
    }

    /** A layout that also receives the page context; used by rows with popups. */
    @FunctionalInterface
    public interface HostedLayout {
        void layout(dev.skypocket.ui.Box parent,
                    dev.skypocket.ui.widget.WidgetPalette palette,
                    Host host);
    }

    private final int height;
    private final Layout layout;
    private final HostedLayout hostedLayout;

    public V2CustomSetting(int height, Layout layout) {
        super(null);
        this.height = height;
        this.layout = layout;
        this.hostedLayout = null;
    }

    /**
     * A custom row that needs the page context.
     *
     * <p>Separate from the two-argument constructor rather than replacing it: most rows do not
     * need a host, and making every caller pass one would be noise.
     */
    public V2CustomSetting(int height, HostedLayout layout) {
        super(null);
        this.height = height;
        this.layout = null;
        this.hostedLayout = layout;
    }

    /** Custom content must opt in explicitly. Never execute its UI actions during reset. */
    public V2CustomSetting onReset(java.util.function.BooleanSupplier changed, Runnable reset) {
        modified = changed;
        restore = () -> {
            reset.run();
            dev.skypocket.config.ConfigManager.touch();
        };
        return this;
    }

    /** The host-aware layout, or {@code null} for a plain row. */
    public HostedLayout hostedLayout() {
        return hostedLayout;
    }

    public Layout layout() {
        return layout;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public boolean searchable() {
        return false;
    }
}
