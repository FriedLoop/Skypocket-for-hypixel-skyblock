package dev.skypocket.gui;

import dev.skypocket.gui.setting.ActionSetting;
import dev.skypocket.gui.setting.SettingDefaults;
import dev.skypocket.gui.setting.HudSettingsFilter;
import java.util.function.Consumer;
import dev.skypocket.gui.setting.BooleanSetting;
import dev.skypocket.gui.setting.ChoiceSetting;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.DropdownSetting;
import dev.skypocket.gui.setting.SoundSetting;
import dev.skypocket.gui.setting.SoundLibrarySetting;
import dev.skypocket.ui.widget.SoundPopup;
import dev.skypocket.ui.widget.SoundLibraryDialog;
import dev.skypocket.ui.widget.SoundBrowser;
import dev.skypocket.ui.widget.SoundPicker;
import dev.skypocket.gui.setting.GroupSetting;
import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;
import dev.skypocket.gui.setting.TextFieldSetting;
import dev.skypocket.gui.setting.V2CustomSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.i18n.Localization;
import dev.skypocket.gui.theme.ClickGuiStyle;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.Insets;
import dev.skypocket.ui.TextWrap;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.Text;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.TextWeight;
import dev.skypocket.ui.UiElement;
import dev.skypocket.ui.UiPlatform;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.mc.McUiPainter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.widget.ActionRow;
import dev.skypocket.ui.widget.Button;
import dev.skypocket.ui.widget.Card;
import dev.skypocket.ui.widget.ColorField;
import dev.skypocket.ui.widget.Dropdown;
import dev.skypocket.ui.widget.Scrollbar;
import dev.skypocket.ui.widget.Segmented;
import dev.skypocket.ui.widget.Slider;
import dev.skypocket.ui.widget.Switch;
import dev.skypocket.ui.widget.TextField;
import dev.skypocket.ui.widget.WidgetPalette;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Content-only settings page for a feature. It owns an element tree, its input router and its popup
 * layers, but no Screen; the unified ClickGUI hosts it inside the content pane.
 */
public final class SettingsPage extends dev.skypocket.ui.mc.host.UiPage {
    private final PageReset reset;
    private final List<Setting> rows;
    private final Consumer<String> openHud;
    private List<HudEditorLauncher.Target> targets = List.of();
    private long targetRevision;
    private static final float PAGE_SCALE = 1.36f;
    private static final float SECTION_SCALE = 1.20f;
    private static final float DESCRIPTION_SCALE = 0.84f;
    private static final float CARD_PAD = 16f;
    private static final float SCROLL_PAD = 4f;
    static final int HEADER_HEIGHT = 40;
    private final float toolbarHeight;
    private String resetLabel;
    private long feedbackRevision;
    private final Feature feature;
    private final WidgetPalette palette;
    private float columnWidth;
    private final List<ColorField> colorFields = new ArrayList<>();
    private Runnable feedback = () -> {};

    private java.util.function.BooleanSupplier sliderFeedback = () -> false;

    void sliderFeedback(java.util.function.BooleanSupplier action) { sliderFeedback = action; }

    void clickFeedback(Runnable action) { feedback = action; }

    private void clicked() { feedback.run(); }

    // Neither detached popup tools nor the HUD host receive automatic click feedback.
    private void bindClicks(UiElement node) {
        if (node instanceof Switch || node instanceof Segmented || node instanceof Dropdown
                || node instanceof ColorField || node instanceof SoundPopup) {
            ((dev.skypocket.ui.widget.Control) node).clickFeedback(this::clicked);
            return;
        }
        for (UiElement child : node.children()) bindClicks(child);
    }

    private final List<SoundPopup> soundPickers = new ArrayList<>();
    private final List<Dropdown> dropdowns = new ArrayList<>();
    /**
     * Dropdowns owned by custom rows.
     *
     * <p>Kept apart from {@link #dropdowns} because they are registered while a row is being built
     * rather than by {@code addSetting}, and because the list is rebuilt with the page: a row that is
     * no longer shown must not keep its popup on the layer stack.
     */
    private final List<Dropdown> customDropdowns = new ArrayList<>();

    /**
     * The context handed to custom rows that own a popup.
     *
     * <p>Bound to this page's router so a row's floating layer is drawn and hit-tested with the same
     * stack as the page's own dropdowns and colour pickers.
     */
    private final V2CustomSetting.Host customHost = new V2CustomSetting.Host() {
        @Override
        public void feedback() { clicked(); }

        @Override
        public void registerDropdown(Dropdown dropdown) {
            if (dropdown != null && !customDropdowns.contains(dropdown)) {
                customDropdowns.add(dropdown);
            }
        }

        @Override
        public void rebuild() {
            SettingsPage.this.rebuild();
        }
    };
    /** The scrolling column; kept because the page still styles its scrollbar after building. */
    private ScrollView scroll;
    /**
     * Scroll offset carried across a rebuild.
     *
     * <p>Set at the end of {@link #build()} and applied by the next layout, because the tree - and
     * with it the ScrollView - does not exist until then. Zero means "nothing to restore".
     */
    private float rebuildScrollOffset;
    private final TextMeasurer measurer;

    public SettingsPage(Feature feature, WidgetPalette palette, float width, float height) {
        this(feature, palette, width, height, Math.min(1002f, Math.max(386f, width - 58f)));
    }

    public SettingsPage(Feature feature, WidgetPalette palette, float width, float height,
                        float columnWidth) {
        this(feature, palette, width, height, columnWidth, MEASURER);
    }

    SettingsPage(Feature feature, WidgetPalette palette, float width, float height,
                 float columnWidth, TextMeasurer measurer) {
        this(feature, palette, width, height, columnWidth, measurer, null, null);
    }

    static SettingsPage module(Feature feature, WidgetPalette palette, float width, float height,
                               float columnWidth, Consumer<String> openHud) {
        return new SettingsPage(feature, palette, width, height, columnWidth, MEASURER, null, openHud);
    }

    public static SettingsPage hud(Feature feature, String target, float width, float height) {
        return new SettingsPage(feature, Ui2Theme.palette(), width, height, width - 30f,
                MEASURER, target, null);
    }

    SettingsPage(Feature feature, WidgetPalette palette, float width, float height, float columnWidth,
                 TextMeasurer measurer, String hudTarget, Consumer<String> openHud) {
        this.measurer = measurer;
        this.feature = feature;
        this.openHud = openHud;
        toolbarHeight = openHud == null ? 0 : HEADER_HEIGHT;
        rows = HudSettingsFilter.forTarget(feature == null ? List.of() : feature.settings(), hudTarget);
        SettingDefaults defaults = new SettingDefaults(rows);
        reset = defaults.available() ? new PageReset(defaults) : null;
        this.palette = palette;
        // The column is centred in the page, so it can never be wider than the page itself - a
        // negative left offset would push it out through both edges. 386 is the width the column
        // wants so its rows stay readable, but it is a preference, not a floor: hosts that open this
        // page in a small popup (the HUD settings card) hand it a narrower page, and the column has
        // to give way or it overflows. Clamping the floor to the available width keeps the main panel
        // on its preferred width while letting a popup shrink.
        float available = Math.max(0f, width - 58f);
        float floor = Math.min(386f, available);
        this.columnWidth = Math.max(floor, Math.min(columnWidth, available));
        bounds(width, height);
        rebuild();
    }

    /** Keep the same target and scroll state across a change of GUI scale. */
    public void resizeHud(float width, float height) {
        if (width == width() && height == height()) return;
        closePopups();
        bounds(width, height);
        columnWidth = Math.max(0f, width - 58f);
        rebuild();
    }

    /** Keep the toolbar outside the scroll viewport, including during search navigation. */
    private void toolbar(Box page, float left) {
        if (openHud == null) return; // The HUD pop-up supplies its own title.
        targets = HudEditorLauncher.targets(feature);
        targetRevision = ConfigManager.revision();
        var visible = targets.stream().filter(HudEditorLauncher.Target::visible).toList();
        float actionW = targets.isEmpty() ? 0 : visible.size() > 1 ? 350 : 200;
        float x = left + columnWidth - actionW - 4;
        page.add(headerText(feature.name(), 35f, x - 35f - 12f, palette.text(), TextWeight.SEMIBOLD, PAGE_SCALE));
        if (targets.isEmpty()) return;
        Style style = Style.builder().position(Style.Position.ABSOLUTE).left(x).top(0)
                .width(actionW).height(HEADER_HEIGHT).build();
        String label = Localization.tr("HUD 调整");
        if (visible.isEmpty()) {
            page.add(headerText(Localization.tr("HUD 未显示"), x + 14, actionW - 14,
                    palette.muted(), TextWeight.REGULAR, 1f));
        } else if (visible.size() == 1) {
            page.add(new Button(label, () -> openHud.accept(visible.getFirst().id()), style, palette));
        } else {
            Dropdown picker = new Dropdown(label, visible.stream().map(HudEditorLauncher.Target::label).toList(),
                    () -> -1, i -> openHud.accept(visible.get(i).id()), style, palette, Localization.tr("搜索..."))
                    .placeholder(Localization.tr("选择 HUD 元素"));
            dropdowns.add(picker);
            page.add(picker);
        }
    }

    private Text headerText(String label, float x, float width, int color, TextWeight weight, float scale) {
        float measured = measurer.measure(label, Float.MAX_VALUE).width();
        if (measured > 0) scale = Math.min(scale, width / (measured * 1.05f));
        float line = Math.round(ClickGuiFonts.lineHeight() * scale);
        return new Text(label, Style.builder().position(Style.Position.ABSOLUTE).left(x)
                .top((HEADER_HEIGHT - line) / 2f).width(width).height(line).build(), scale, weight).color(color);
    }

    public boolean isFocused() {
        return input().focused() != null;
    }

    /**
     * Everything that changes this page's appearance.
     *
     * <p>In addition to setting writes, the confirmation and result text expire independently.
     */
    @Override
    protected long revision() {
        return ConfigManager.revision() + feedbackRevision;
    }

    @Override
    protected dev.skypocket.ui.UiElement build() {
        // The rebuild replaces the tree, and with it the ScrollView that holds the scroll offset.
        // Without this the page jumps to the top whenever something rebuilds it - most visibly when a
        // dropdown collapses after a selection, because its height is ~276px shorter folded than
        // open. Reapplied in layout() once the new tree exists.
        float previousScroll = scrollOffset();
        anchors.clear();
        hints.clear();
        highlighted = null;
        colorFields.clear();
        dropdowns.clear();
        for (var picker : soundPickers) picker.dispose();
        soundPickers.clear();
        // Custom-row dropdowns are re-registered by the rows that are built again below, so the old
        // list has to go: keeping it would keep closed popups on the layer stack.
        customDropdowns.clear();
        Box page = new Box(Style.builder()
                .width(width())
                .height(height())
                .direction(Style.Direction.COLUMN)
                .build());
        if (feature == null) {
            page.add(new Text(Localization.tr("找不到设置模块"),
                    Style.builder().height(36f).build()));
        } else {
            Box content = new Box(Style.builder()
                    .direction(Style.Direction.COLUMN)
                    .gap(8f)
                    .build());
            float columnLeft = (width() - columnWidth) / 2f;
            toolbar(page, columnLeft);
            buildSettings(content, rows);
            scroll = new ScrollView(Style.builder()
                    .position(Style.Position.ABSOLUTE)
                    .left(columnLeft)
                    .top(toolbarHeight)
                    .width(columnWidth)
                    .height(Math.max(1, height() - toolbarHeight))
                    .padding(SCROLL_PAD)
                    .build(), content, 53f, false, palette);
            scroll.smoothWhen(() -> ConfigManager.get().clickGuiAnimDuration > 0);
            page.add(scroll);
            Scrollbar bar = scroll.scrollbar();
            bar.style(Style.builder()
                    .position(Style.Position.ABSOLUTE)
                    .left(columnLeft + columnWidth + 10f)
                    .top(toolbarHeight + 8f)
                    .bottom(8f)
                    .width(12f)
                    .build());
            page.add(bar);
        }
        // Restore after the new ScrollView exists. ScrollView scrollTo clamps to the new content
        // height, which is the right behaviour for a genuine scroll and the reason the offset has to
        // be re-applied here rather than carried inside the tree.
        lastMeasurer = null;
        bindClicks(page);
        registerPopups();
        rebuildScrollOffset = previousScroll;
        return page;
    }

    private static final TextMeasurer MEASURER = (text, maxWidth) ->
            new Size(UiPlatform.textWidth(text), ClickGuiFonts.lineHeight());
    private TextMeasurer lastMeasurer;
    private long layoutRevision;
    private float layoutWidth, layoutHeight;

    public void layout() {
        layout(measurer);
        // A rebuild captured the offset before the tree was replaced; put it back now that the new
        // ScrollView has been laid out and knows its content height.
        if (rebuildScrollOffset > 0f) {
            restoreScroll(rebuildScrollOffset);
            rebuildScrollOffset = 0f;
        }
    }

    /** Keep popup placement live even when the underlying layout is unchanged. */
    @Override
    public void layout(TextMeasurer measurer) {
        if (!targets.isEmpty() && targetRevision != ConfigManager.revision()) {
            targetRevision = ConfigManager.revision();
            if (!targets.equals(HudEditorLauncher.targets(feature))) rebuild();
        }
        // Expire the message without replacing the input router or disturbing scroll/focus.
        if (resetLabel != null) {
            String label = reset.label();
            if (!resetLabel.equals(label)) {
                resetLabel = label;
                feedbackRevision++;
            }
        }
        for (var picker : soundPickers) if (picker.syncCatalog()) feedbackRevision++;
        long current = revision();
        if (lastMeasurer == measurer && layoutRevision == current
                && width() == layoutWidth && height() == layoutHeight) {
            layoutPopups(measurer);
            return;
        }
        super.layout(measurer);
        lastMeasurer = measurer;
        layoutRevision = current;
        layoutWidth = width();
        layoutHeight = height();
    }

    /** Registers this page's popup owners once; {@code trackPopup} is idempotent. */
    private void registerPopups() {
        for (var picker : soundPickers) trackPopup(picker);
        for (ColorField field : colorFields) {
            trackPopup(field);
        }
        for (Dropdown dropdown : dropdowns) {
            trackPopup(dropdown);
        }
        // Custom rows own their popups, so the page only learns about them through the host.
        for (Dropdown dropdown : customDropdowns) {
            trackPopup(dropdown);
        }
    }

    private final java.util.Map<Setting, UiElement> anchors = new java.util.IdentityHashMap<>();

    private final List<Setting> hints = new ArrayList<>();
    private UiElement highlighted;
    private long highlightStart;
    private boolean resetHighlight;

    private void anchor(Setting setting, UiElement element) {
        anchors.put(setting, element);
        if (setting instanceof SoundSetting || setting.hint() != null || SettingDefaults.independent(setting)) hints.add(setting);
    }

    Setting hintAt(float x, float y) {
        if (hints.isEmpty() || hasPointerCapture() || hasOpenPopup()
                || x < 0 || x >= width() || y < toolbarHeight || y >= height()) return null;
        for (Setting setting : hints) {
            UiElement row = anchors.get(setting);
            float dx = x - row.visualX(), dy = y - row.visualY();
            if (dx >= 0 && dy >= 0 && dx < row.bounds().width() && dy < row.bounds().height()
                    && setting.isVisible() && (setting instanceof SoundSetting || setting.hint() != null || SettingDefaults.canRestore(setting))) return setting;
        }
        return null;
    }

    public void drawHint(GuiGraphicsExtractor graphics, ClickGuiTooltip tooltip, float x, float y) {
        String id = soundHintAt(x / renderScaleX(), y / renderScaleY());
        if (id != null) {
            tooltip.draw(graphics, id, id, x, y, width(), height());
            return;
        }
        Setting hint = hintAt(x / renderScaleX(), y / renderScaleY());
        if (hint == null) tooltip.clear();
        else tooltip.draw(graphics, hint, hintText(hint), x, y, width(), height());
    }

    static String hintText(Setting row) {
        if (row instanceof SoundSetting sound) return java.util.Objects.toString(sound.value(), "");
        return row.hint() == null ? "" : Localization.tr(row.hint());
    }

    static int highlightAlpha(long elapsed) {
        if (elapsed >= 1_200_000_000L) return 0;
        return Math.round(26f * Math.min(1f, (1_200_000_000L - elapsed) / 300_000_000f));
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, float sx, float sy, boolean animating) {
        super.draw(graphics, sx, sy, animating);
        if (highlighted == null) return;
        long elapsed = System.nanoTime() - highlightStart;
        int alpha = highlightAlpha(elapsed + (resetHighlight ? 400_000_000L : 0));
        if (alpha > 0 && ConfigManager.get().clickGuiAnimDuration <= 0) alpha = 26;
        if (alpha == 0) {
            highlighted = null;
            return;
        }
        if (animating || hasOpenPopup()) return;
        float x = highlighted.visualX(), y = highlighted.visualY();
        Rect bounds = highlighted.bounds();
        if (y >= height() || y + bounds.height() <= toolbarHeight) return;
        graphics.nextStratum();
        var painter = new McUiPainter(graphics);
        graphics.pose().pushMatrix();
        graphics.pose().scale(renderScaleX(), renderScaleY());
        painter.pushClip(new Rect(0, toolbarHeight, width(), height() - toolbarHeight));
        try {
            painter.surface(new Rect(x, y, bounds.width(), bounds.height()), ClickGuiStyle.controlRadius(),
                    ClickGuiStyle.alpha(ClickGuiStyle.accent(), alpha), 0);
        } finally {
            painter.popClip();
            graphics.pose().popMatrix();
        }
    }

    void focusSetting(Setting setting) {
        closePopups();
        layout();
        if (scroll == null) return;
        UiElement target = anchors.get(setting);
        resetHighlight = false;
        highlighted = target;
        highlightStart = System.nanoTime();
        if (target != null) {
            reveal(scroll, target);
        } else if (setting == null) {
            scroll.scrollTo(0f);
        }
    }

    static void reveal(ScrollView view, UiElement target) {
        // Layout coordinates exclude scroll transforms. Keep some context above the target.
        view.scrollTo(target.bounds().y() - view.content().bounds().y() - 16f);
    }

    /**
     * Scale the last frame was drawn at.
     *
     * <p>Kept as a named alias because the host converts screen coordinates with it: the page may be
     * drawn 1:1 or through a cached texture whose exact scale differs slightly from the requested
     * one, and input has to use what was actually used.
     */
    public float inputScaleX() {
        return renderScaleX();
    }

    public float inputScaleY() {
        return renderScaleY();
    }

    // The base forwards these to the router; this page adds popup dismissal on top. Overriding
    // rather than keeping a parallel set of methods is what removed the second input convention -
    // the page used to have both a screen-coordinate pair and a page-coordinate pair, and callers
    // had to remember which to use.

    @Override
    public boolean pointerDown(float x, float y, int button, int modifiers) {
        SoundPopup picker = openSoundPicker();
        if (dismissSoundOutside(x, y)) return true;
        if (button == dev.skypocket.ui.input.PointerEvent.RIGHT
                && dev.skypocket.ui.input.Modifiers.shift(modifiers)) {
            if (blocksSearchShortcut()) return true;
            Setting target = hintAt(x, y);
            if (target != null && SettingDefaults.restoreOne(target)) {
                clicked();
                // Rebind text fields and mode-dependent controls before highlighting the new row.
                rebuild();
                layout();
                highlighted = anchors.get(target);
                resetHighlight = true;
                highlightStart = System.nanoTime();
            }
            return true;
        }
        boolean handled = super.pointerDown(x, y, button, modifiers);
        if (picker != null && input().focused() == null) picker.focusSearch();
        closePopupsOutside();
        return handled;
    }

    @Override
    public boolean pointerUp(float x, float y, int button, int modifiers) {
        boolean handled = super.pointerUp(x, y, button, modifiers);
        closePopupsOutside();
        return handled;
    }

    boolean dismissSoundOutside(float x, float y) {
        var picker = openSoundPicker();
        if (picker == null || picker.inside(x, y)) return false;
        picker.dismissOutside();
        return true;
    }

    private SoundPopup openSoundPicker() {
        for (var picker : soundPickers) if (picker.isOpen()) return picker;
        return null;
    }

    String soundHintAt(float x, float y) {
        var picker = openSoundPicker();
        if (hasPointerCapture()) return null;
        if (picker != null) return picker.hint(x, y);
        if (hintAt(x, y) instanceof SoundSetting row && anchors.get(row) instanceof SoundPicker sound)
            return sound.hint(x, y);
        return null;
    }

    @Override
    public boolean wheel(float x, float y, float amount, int modifiers) {
        var picker = openSoundPicker();
        if (picker != null && !picker.inside(x, y)) return true;
        return super.wheel(x, y, amount, modifiers);
    }

    @Override
    public boolean keyDown(KeyEvent event) {
        var picker = openSoundPicker();
        if (picker != null && picker.popupKey(event)) return true;
        // A popup takes ESC before the host sees it. The host closes the screen on ESC when no layer
        // claims it, so without this the first ESC over an open colour picker would discard the whole
        // GUI - and the edit in progress with it. The key code is already canonical here, so it is
        // compared against Keys rather than through InputKeys.
        if (event.key() == dev.skypocket.ui.input.Keys.ESCAPE && hasOpenPopup()) {
            closePopups();
            return true;
        }
        boolean handled = super.keyDown(event);
        closePopupsOutside();
        return handled;
    }

    @Override
    public void clearFocus() {
        for (var picker : soundPickers) picker.close();
        input().focus(null);
    }

    boolean blocksSearchShortcut() {
        return hasPointerCapture() || hasOpenPopup() || input().focused() instanceof TextField;
    }

    public boolean hasOpenPopup() {
        if (openSoundPicker() != null) return true;
        for (ColorField field : colorFields) {
            if (field.isOpen()) {
                return true;
            }
        }
        for (Dropdown dropdown : dropdowns) {
            if (dropdown.isOpen()) {
                return true;
            }
        }
        for (Dropdown dropdown : customDropdowns) {
            if (dropdown.isOpen()) {
                return true;
            }
        }
        return false;
    }

    public void closePopups() {
        for (var picker : soundPickers) picker.close();
        for (ColorField field : colorFields) {
            field.close();
        }
        for (Dropdown dropdown : dropdowns) {
            dropdown.close();
        }
        for (Dropdown dropdown : customDropdowns) {
            dropdown.close();
        }
        input().focus(null);
    }

    private void closePopupsOutside() {
        for (ColorField field : colorFields) {
            field.closeIfFocusOutside(input().focused());
        }
        for (Dropdown dropdown : dropdowns) {
            dropdown.closeIfFocusOutside(input().focused());
        }
        for (Dropdown dropdown : customDropdowns) {
            dropdown.closeIfFocusOutside(input().focused());
        }
    }

    private void buildSettings(Box content, List<Setting> settings) {
        Box body = null;
        for (Setting setting : settings) {
            if (!setting.isVisible()) {
                continue;
            }
            if (setting instanceof Header header) {
                body = section(content, headerBlock(Localization.tr(header.label()),
                        header.subtitle() == null || header.subtitle().isEmpty()
                                ? Localization.tr("调整此卡片的选项")
                                : Localization.tr(header.subtitle()), null));
                continue;
            }
            if (setting instanceof GroupSetting group) {
                // A group is a functional card, not a subsection of the previous card. The group
                // switch becomes the card's title row; groups without switches get a text title.
                body = null;
                String description = group.subtitle() == null || group.subtitle().isEmpty()
                        ? Localization.tr("调整此卡片的选项") : Localization.tr(group.subtitle());
                Switch groupSwitch = null;
                if (group.hasSwitch()) {
                    groupSwitch = new Switch("", group::switchValue, value -> {
                        if (value != group.switchValue()) {
                            group.toggleSwitch();
                        }
                    }, Style.builder().width(82f).height(40f).build(), palette);
                    groupSwitch.animateWhen(SettingsPage::motionEnabled).flat(true);
                }
                Box header = headerBlock(Localization.tr(group.label()), description, groupSwitch);
                anchor(group.source(), header);
                Box groupBody = section(content, header);
                for (Setting child : group.children()) {
                    if (child.isVisible()) {
                        addSetting(groupBody, child);
                    }
                }
                continue;
            }
            if (body == null) {
                String title = feature == null ? Localization.tr("设置") : feature.name();
                body = section(content, headerBlock(title, Localization.tr("调整本模块的主要选项"), null));
            }
            addSetting(body, setting);
        }
        if (reset != null) {
            Box resetCard = section(content, headerBlock(Localization.tr("恢复默认值"),
                    Localization.tr("保留模块开关和 HUD 位置"), null));
            resetLabel = reset.label();
            resetCard.add(actionRow(new ActionSetting(() -> resetLabel, "恢复", () -> {
                if (reset.click(System.nanoTime())) clicked();
            }), false));
        }
    }

    /** Keeps the accent hue, raises saturation and slightly lifts value for header text. */
    private static int headerColor(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        float[] hsb = java.awt.Color.RGBtoHSB(r, g, b, null);
        hsb[1] = Math.min(1f, hsb[1] * 1.45f + 0.03f);
        hsb[2] = Math.min(1f, hsb[2] * 1.10f + 0.06f);
        int rgb = java.awt.Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xFFFFFF;
        return (a << 24) | rgb;
    }

    /** Only the body moves inward. Keep the right edge shared with the section switch. */
    private Box section(Box content, Box header) {
        Card card = new Card(Style.builder().width(Dimension.percent(100f))
                .padding(CARD_PAD).gap(10f).direction(Style.Direction.COLUMN).build(), palette);
        card.add(header);
        // Most controls already inset their label by 11. Keep narrow HUD cards at full row width.
        float indent = columnWidth >= 600f ? 10f : 0f;
        Box body = new Box(Style.builder().width(Dimension.percent(100f))
                .padding(new Insets(0, 0, 0, indent)).gap(4f).direction(Style.Direction.COLUMN).build());
        card.add(body);
        content.add(card);
        return body;
    }

    private List<String> lines(String label, float width, float scale) {
        // Leave room for the weight difference between the page measurer and the heading.
        return TextWrap.wrap(label, width, text ->
                (int) Math.ceil(measurer.measure(text, Float.MAX_VALUE).width() * scale * 1.05f));
    }

    private Box headerBlock(String title, String description, Switch toggle) {
        float line = Math.round(ClickGuiFonts.lineHeight() * SECTION_SCALE);
        float descHeight = Math.max(18f, Math.round(ClickGuiFonts.lineHeight() * DESCRIPTION_SCALE));
        float right = toggle == null ? 0f : 98f;
        float width = Math.max(1f, columnWidth - 2 * (CARD_PAD + SCROLL_PAD) - right);
        List<String> titles = lines(title, width, SECTION_SCALE);
        List<String> descriptions = lines(description, width, DESCRIPTION_SCALE);
        float y = 0;
        float height = titles.size() * line + 4f + descriptions.size() * descHeight;
        Box header = new Box(Style.builder().width(Dimension.percent(100f))
                .height(toggle == null ? height : Math.max(40f, height)).build());
        for (String text : titles) {
            header.add(new Text(text, Style.builder().position(Style.Position.ABSOLUTE)
                    .left(0f).right(right).top(y).height(line).build(),
                    SECTION_SCALE, TextWeight.SEMIBOLD).color(headerColor(ClickGuiStyle.sectionTitle())));
            y += line;
        }
        y += 4f;
        for (String text : descriptions) {
            header.add(new Text(text, Style.builder().position(Style.Position.ABSOLUTE)
                    .left(0f).right(right).top(y).height(descHeight).build(),
                    DESCRIPTION_SCALE, TextWeight.REGULAR).color(palette.description()));
            y += descHeight;
        }
        if (toggle != null) {
            toggle.style(Style.builder()
                    .position(Style.Position.ABSOLUTE)
                    .right(0f).top(0f)
                    .width(82f).height(40f).build());
            header.add(toggle);
        }
        return header;
    }

    private void addSetting(Box parent, Setting setting) {
        int start = parent.children().size();
        appendWidget(parent, setting);
        if (parent.children().size() > start) anchor(setting, parent.children().get(start));
    }

    private static boolean motionEnabled() {
        return ConfigManager.get().clickGuiAnimDuration > 0;
    }

    private void appendWidget(Box parent, Setting setting) {
        if (setting instanceof BooleanSetting bool) {
            parent.add(new Switch(Localization.tr(bool.label()), bool::value, value -> {
                if (value != bool.value()) {
                    bool.toggle();
                }
            }, Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette)
                    .animateWhen(SettingsPage::motionEnabled).flat(true));
        } else if (setting instanceof SliderSetting slider) {
            parent.add(new Slider(Localization.tr(slider.label()), slider.min(), slider.max(),
                    slider::value, slider::setValue, slider.format(), slider.step(),
                    Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette)
                    .onStep(() -> sliderFeedback.getAsBoolean())
                    .flat(true));
        } else if (setting instanceof SoundSetting || setting instanceof SoundLibrarySetting) {
            var labels = new SoundBrowser.Labels(Localization.tr(setting.label()), Localization.tr("搜索音效…"),
                    Localization.tr("自定义音效"), Localization.tr("SkyPocket 内置音效"),
                    Localization.tr("Minecraft 原生音效"), Localization.tr("模组音效"),
                    Localization.tr("未找到匹配的音效"), Localization.tr("音效缺失"), Localization.tr("读取中…"),
                    Localization.tr("无法读取音效目录"));
            SoundBrowser.Icons icons = (p, icon, box, color) -> IconAtlas.paint(p, switch (icon) {
                        case PLAY -> IconAtlas.Icon.PLAY;
                        case STOP -> IconAtlas.Icon.SQUARE;
                        case LOADING -> IconAtlas.Icon.LOADER;
                        case ERROR -> IconAtlas.Icon.CIRCLE_EXCLAMATION;
                        case ADD -> IconAtlas.Icon.PLUS;
                        case REFRESH -> IconAtlas.Icon.REFRESH;
                        case CLEAR -> IconAtlas.Icon.X;
                        case OK -> IconAtlas.Icon.CIRCLE_CHECK;
                        case TRASH -> IconAtlas.Icon.TRASH;
                        case FOLDER -> IconAtlas.Icon.FOLDER_OPEN;
                        case CLOSE -> IconAtlas.Icon.X;
                    }, box, color);
            SoundPopup picker;
            SoundBrowser.Imports imports;
            if (setting instanceof SoundSetting sound) {
                picker = new SoundPicker(labels, sound::value, sound::select, sound::catalog, sound::refresh,
                        this::input, palette, Ui2Theme.floatingPalette(), sound.newPreview(), icons);
                imports = sound.newImports();
            } else {
                var library = (SoundLibrarySetting) setting;
                picker = new SoundLibraryDialog(labels, library.catalog, library.refresh, this::input,
                        palette, Ui2Theme.floatingPalette(), library.preview.get(), icons,
                        new SoundLibraryDialog.Words(Localization.tr("管理"), Localization.tr("关闭"),
                                Localization.tr("1 个音效"), Localization.tr("个音效"), Localization.tr("读取失败"),
                                Localization.tr("暂无自定义音效"), Localization.tr("点击导入或打开目录添加 MP3"),
                                Localization.tr("仅支持 MP3 · 最大 16 MiB · 最长 30 秒")));
                imports = library.imports.get();
            }
            picker.tools(imports, new SoundBrowser.ToolLabels(
                    Localization.tr("清空音效搜索"), Localization.tr("导入 MP3 音效"), Localization.tr("刷新自定义音效"),
                    Localization.tr("正在导入音效…"), Localization.tr("正在刷新音效…"), Localization.tr("已刷新，自定义音效数量"),
                    Localization.tr("已存在同名音效"), Localization.tr("替换会影响所有使用此音效的模块。"),
                    Localization.tr("取消"), Localization.tr("保留两份"), Localization.tr("替换"),
                    Localization.tr("打开音效目录"), Localization.tr("无法打开音效目录"), Localization.tr("导入完成，但无法定位音效，请刷新"),
                    Localization.tr("删除自定义音效"), Localization.tr("永久删除此音效？"),
                    Localization.tr("所有引用此文件的模块将显示音效缺失。"), Localization.tr("删除"),
                    Localization.tr("正在处理删除…")));
            picker.syncCatalog();
            parent.add(picker);
            soundPickers.add(picker);
        } else if (setting instanceof DropdownSetting dropdownSetting) {
            List<String> raw = dropdownSetting.options();
            List<String> shown = new ArrayList<>();
            for (String option : raw) {
                shown.add(dropdownSetting.optionLabel(option));
            }
            int initial = Math.max(0, raw.indexOf(dropdownSetting.value()));
            Dropdown dropdown = new Dropdown(Localization.tr(setting.label()), shown,
                    () -> {
                        int selected = raw.indexOf(dropdownSetting.value());
                        return selected >= 0 ? selected : initial;
                    },
                    index -> {
                        if (index >= 0 && index < raw.size()) {
                            dropdownSetting.select(raw.get(index));
                            rebuild();
                        }
                    },
                    Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette,
                    Localization.tr("搜索..."), raw.stream().map(dropdownSetting::groupLabel).toList());
            parent.add(dropdown);
            dropdowns.add(dropdown);
        } else if (setting instanceof ColorSetting color) {
            ColorField field = new ColorField(Localization.tr(color.label()), color::value,
                    color::setValue, Localization.tr("关闭"),
                    Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette);
            field.flat(true);
            parent.add(field);
            colorFields.add(field);
        } else if (setting instanceof ActionSetting action) {
            parent.add(actionRow(action, true));
        } else if (setting instanceof V2CustomSetting custom) {
            Box row = new Box(Style.builder()
                    .width(Dimension.percent(100f))
                    .height(custom.height())
                    .direction(Style.Direction.ROW)
                    .gap(15f)
                    .build());
            // A row with a popup is given the page's own router and rebuild hook, so its floating
            // layer joins the layer stack that draws and hit-tests above everything else.
            if (custom.hostedLayout() != null) {
                custom.hostedLayout().layout(row, palette, customHost);
            } else {
                custom.layout().layout(row, palette);
            }
            parent.add(row);
        } else if (setting instanceof ChoiceSetting choice) {
            List<String> options = new ArrayList<>();
            for (String option : choice.options()) {
                options.add(Localization.tr(option));
            }
            parent.add(new Segmented(options, choice::selected, index -> {
                choice.select(index);
                if (choice.rebuildsPage()) {
                    rebuild();
                }
            }, Style.builder().width(Dimension.percent(100f)).height(46f).build(), palette));
        } else if (setting instanceof GroupSetting group) {
            if (group.hasSwitch()) {
                parent.add(new Switch(Localization.tr(group.label()), group::switchValue, value -> {
                    if (value != group.switchValue()) {
                        group.toggleSwitch();
                    }
                }, Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette)
                        .animateWhen(SettingsPage::motionEnabled).flat(true));
            } else {
                parent.add(new Text(Localization.tr(group.label()),
                        Style.builder().height(28f).build()));
            }
            for (Setting child : group.children()) {
                if (child.isVisible()) {
                    addSetting(parent, child);
                }
            }
        } else if (setting instanceof TextFieldSetting textSetting) {
            TextField field = new TextField(Localization.tr(textSetting.placeholder()),
                    Localization.tr(setting.label()),
                    Style.builder().width(Dimension.percent(100f)).height(40f).build(), palette)
                    .labelOutside(true);
            field.text(textSetting.value());
            field.onChange(textSetting::setValue);
            parent.add(field);
        }
    }

    /**
     * One action row: the description at the left, a compact button at the right. Matching the
     * other rows keeps labels and controls on the same columns instead of every action taking a
     * full-width bar of its own.
     */
    private ActionRow actionRow(ActionSetting action, boolean notify) {
        String caption = action.text();
        float rowH = action.height();
        float buttonH = 32f;
        float buttonW = Math.max(64f, Math.min(200f,
                measurer.measure(caption, columnWidth).width() + 24f));
        Button button = new Button(caption, () -> {
            action.run();
            rebuild();
        }, Style.builder()
                .position(Style.Position.ABSOLUTE)
                .right(0f).top((rowH - buttonH) / 2f)
                .width(buttonW).height(buttonH).build(), palette);
        if (notify) button.clickFeedback(this::clicked);
        return new ActionRow(action::labelText, button, Style.builder()
                .width(Dimension.percent(100f)).height(rowH).build(), palette);
    }
}
