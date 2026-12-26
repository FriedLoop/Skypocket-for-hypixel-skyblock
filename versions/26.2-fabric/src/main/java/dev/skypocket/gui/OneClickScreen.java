package dev.skypocket.gui;

import dev.skypocket.util.Easing;
import dev.skypocket.ui.input.MouseButtons;
import dev.skypocket.SkyPocketMod;
import dev.skypocket.ClientUpdates;
import dev.skypocket.update.UpdateState;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.i18n.Localization;
import dev.skypocket.render.gui.ClickGuiBlur;
import dev.skypocket.util.GuiMetrics;
import dev.skypocket.gui.theme.GuiTheme;
import dev.skypocket.render.font.ClickGuiFonts;
import dev.skypocket.render.gui.ClickGuiMetrics;
import dev.skypocket.render.gui.GuiCardMasks;
import dev.skypocket.render.gui.GuiPanelCache;
import dev.skypocket.ui.input.Modifiers;
import dev.skypocket.ui.input.PreeditEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2fStack;

import java.util.List;

import static dev.skypocket.gui.PanelGeometry.*;

import static dev.skypocket.render.gui.GuiPixels.popDeviceSpace;
import static dev.skypocket.render.gui.GuiPixels.pushDeviceSpace;
import static dev.skypocket.render.gui.GuiPixels.scissorFloor;

/**
 * The Click GUI, styled after modern Lunar/Badlion. Everything is laid out in a fixed
 * "panel-local" coordinate space ({@link #PANEL_W} x {@link #PANEL_H}) and then scaled
 * by {@code clickGuiScale} at render time, so the panel's real size is independent of
 * the game's GUI Scale. The design canvas is calibrated directly in current units
 * (1348 x 810); there is no legacy scale multiplier in rendering.
 *
 * <p>The top bar is a dark main-tab strip: the title on the left, and two tabs
 * ("Modules" / "Settings") on the right. "Settings" hosts the panel settings as a
 * standalone entry (not a feature module). The Modules tab shows a two-level
 * navigation sidebar on the left and a centered card grid on the right.
 */
public final class OneClickScreen extends dev.skypocket.ui.mc.host.UiHost {

    // All panel geometry (sizes, positions, hit tests) lives in PanelGeometry; the constants below
    // are imported statically so the drawing code keeps reading as plain names.

    /** Scale factor from panel-local to screen (gui-scaled) coordinates, per axis. */
    private float scaleX = 1.0f;
    private float scaleY = 1.0f;
    /** Panel top-left in screen (gui-scaled) coordinates. */
    private float offX;
    private float offY;

    /** Open/close animation: the panel shrinks toward this factor from full size. */
    private static final float ANIM_MIN_SCALE = 0.8f;
    /** True while the close animation plays; the screen closes when it finishes. */
    private boolean closing;
    private long animStartMs;

    /** Id of the synthetic feature that carries the panel-wide settings page. */
    private static final String PANEL_SETTINGS_ID = "__settings";

    private String search = "";
    private Category selected = null;
    private Feature viewingFeature;
    private final List<Feature> features;
    private final List<Setting> panelSettings;
    private final UpdateDialog updateDialog = new UpdateDialog();
    private boolean pendingManualDetails;
    private UpdateState detailState;
    private long detailSecond;
    private UpdateDetails detailModel;
    private final Feature panelFeature;
    private ModulesPage modulesPage;
    private float modulesPageHeight = -1f;
    private ModulesPage moduleChrome;
    private float moduleChromeHeight = -1f;
    private SettingsPage statsPage;
    private Feature statsPageFeature;
    private SettingsPage transitionPage;
    private Feature transitionPageFeature;
    private float statsPageHeight = -1f;

    // The three panes own separate InputRouters, so each can hold a focused text field at the same
    // time and none of them knows about the others. Typing then went to whichever pane the dispatch
    // code happened to check first - the sidebar search box - rather than to the field the user had
    // just clicked.

    /** Last theme/metric generation the cached page objects were built for. */
    private int builtThemeGeneration = -1;

    /**
     * True while the one-per-launch first-open loading animation is on screen. The panel itself is
     * not painted during this time: the masks baked by the client tick are what the first real
     * frame needs, and painting before they exist is exactly the 440ms stall being avoided.
     */
    private boolean loading;
    private boolean loadingDecided;
    /** The one-time offscreen first paint has run during the loading screen. */
    private boolean loadingWarmDone;
    /** The spinner is fading out over the panel's opening animation. */
    private boolean spinnerFading;
    private long loadingStartMs;
    private static final long LOADING_MIN_MS = 200L;

    public OneClickScreen() {
        super(Component.literal("SkyPocket"));
        this.features = ModuleRegistry.features();
        this.panelSettings = PanelSettings.build(this::toggleDevDrawer, this::openDetails, this::checkFromPanel);
        this.panelFeature = new Feature() {
            @Override public String id() { return "__settings"; }
            @Override public String name() { return Localization.tr("设置"); }
            @Override public String rawName() { return "设置"; }
            @Override public Category category() { return Category.RENDER; }
            @Override public boolean isEnabled() { return true; }
            @Override public void setEnabled(boolean value) { }
            @Override public List<Setting> settings() { return panelSettings; }
        };
    }

    @Override
    protected void init() {
        ClickGuiBlur.apply();
        if (!loadingDecided) {
            ClickGuiPerfMetrics.reset();
            loadingDecided = true;
            loading = ClickGuiStartup.takeLoadingAnimation();
            if (loading) {
                loadingStartMs = System.currentTimeMillis();
            }
        }
        layout();
        topBar.invalidateLayout();
        rebuildSettingsWidgets();
        // The first animated open queues its masks and lets the tick handler bake them while the
        // spinner is on screen. Every later open/silent re-warm bakes immediately here, before the
        // panel's first frame, so new radii never hit the slow fallback.
        ClickGuiPrewarm.ensure(!loading);
        minecraft.onTextInputFocusChange(this, true);
        // Start the open animation once (init also runs on window resize). The loading animation
        // owns the opening moment; the panel's own scale-in starts when loading ends.
        if (!loading && animStartMs == 0) {
            animStartMs = System.currentTimeMillis();
        }
        closing = false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Recomputes the render scale and the panel's on-screen position. */
    private void layout() {
        ModConfig cfg = ConfigManager.get();
        float guiScale = minecraft.getWindow().getGuiScale();
        float target = ClickGuiMetrics.projectedScale(guiScale);
        // The panel is a fixed 1348x810 design surface. In a small window it must shrink to fit,
        // otherwise its right/bottom edge (and the content scissor derived from it) can leave the
        // drawable area. Keep the configured scale as the upper bound.
        float fitX = Math.max(0.05f, (width - 16f) / PANEL_W);
        float fitY = Math.max(0.05f, (height - 16f) / PANEL_H);
        target = Math.max(0.05f, Math.min(target, Math.min(fitX, fitY)));
        // Snap the panel's on-screen size to whole device pixels. GuiPanelCache bakes the
        // panel into an integer-sized texture and blits it 1:1, so a fractional device size
        // makes the texture's pixel grid drift from the screen's: the cached panel shifts by
        // up to a pixel towards its far edges and every component sits a fraction of a pixel
        // off, while a live frame does not. The snap moves the scale by well under 0.1%.
        scaleX = Math.round(PANEL_W * target * guiScale) / (float) (PANEL_W * guiScale);
        scaleY = Math.round(PANEL_H * target * guiScale) / (float) (PANEL_H * guiScale);
        ClickGuiMetrics.setEffectiveScale(scaleX);
        // Snap the panel's origin to whole *gui-scaled units*. It has to be a whole
        // gui-scaled unit - not merely a whole device pixel (1/guiScale), and certainly
        // not a 1/(scale * guiScale) grid - for two independent reasons:
        //  1. A whole gui-scaled unit makes `offX * guiScale` a whole number of device
        //     pixels as well, so elements that are not themselves device-snapped (plain
        //     fills: search box, icon placeholder, sidebar selection, settings buttons)
        //     round identically in a live frame and inside the cached texture. Otherwise
        //     they sit 1px right/down while the cache is warm.
        //  2. The scissor cannot be placed on the device grid at all: `ScreenRectangle`
        //     stores whole gui-scaled units and `enableScissor` rounds there
        //     (ScreenRectangle.transformAxisAligned(pose)). A live frame adds the origin
        //     *before* that rounding, the cached frame rounds the panel-local value and the
        //     blit adds the origin *after*: with a fractional origin the two orders differ
        //     by up to guiScale device pixels. That is the "content bottom mask jumps up
        //     1px as soon as the mouse moves" bug; a whole-unit origin makes both orders
        //     agree exactly.
        offX = Math.round((width - PANEL_W * scaleX) / 2f);
        offY = Math.round((height - PANEL_H * scaleY) / 2f);
    }

    /**
     * Whether the panel-wide settings page is the current content.
     *
     * <p>This used to be its own boolean field, set in parallel with {@code viewingFeature} and
     * checked from eighteen places. It is now derived from the same navigation state every other page
     * uses, so the settings page sits in the back/forward history like a module does and cannot drift
     * out of sync with what is on screen.
     */
    private boolean settingsTabActive() {
        return viewingFeature == panelFeature;
    }

    /**
     * Resolves a navigation id to its feature.
     *
     * <p>The panel settings page is not a registered module - it must not appear in the card grid -
     * so the registry cannot find it and this screen resolves that one id itself. Everything else
     * goes through {@link ModuleRegistry}.
     */
    private Feature resolve(String id) {
        if (PANEL_SETTINGS_ID.equals(id)) {
            return panelFeature;
        }
        return ModuleRegistry.byId(id);
    }

    private boolean statsPageActive() {
        // Every module with settings now uses the v2 page; empty modules cannot be opened.
        return settingsTabActive()
                || (viewingFeature != null && viewingFeature.hasSettings());
    }

    private boolean modulesPageActive() {
        return viewingFeature == null;
    }

    private boolean moduleChromeActive() {
        return viewingFeature != null && transitionProgress() >= 1f;
    }

    private final ClickGuiTooltip tooltip = new ClickGuiTooltip();
    private final SearchResult.Index searchIndex = new SearchResult.Index();
    private final ModulesPage.Host modulesHost = new ModulesPage.Host() {
        @Override public String search() { return search; }
        @Override public void setSearch(String value) {
            if (search.equals(value)) return;
            search = value;
            // Keep the outgoing grid at its original offset throughout the slide.
            // Returning to it rebuilds from the selected category or history entry.
            if (modulesPageActive() && modulesPage != null) modulesPage.refreshSearch();
            if (moduleChrome != null) moduleChrome.refreshSearch();
        }
        @Override public Category selected() { return selected; }
        @Override public void setSelected(Category category) {
            if (viewingFeature != null) {
                navigate(null);
            }
            selected = category;
            if (modulesPage != null) {
                modulesPage.rebuild();
            }
            if (moduleChrome != null) {
                moduleChrome.rebuild();
            }
        }
        @Override public boolean canGoBack() { return navigator.canGoBack(); }
        @Override public boolean canGoForward() { return navigator.canGoForward(); }
        @Override public void goBack() { OneClickScreen.this.goBack(); }
        @Override public void goForward() { OneClickScreen.this.goForward(); }
        @Override public void closePanel() { OneClickScreen.this.onClose(); }
        @Override public void toggleCardLayout() {
            var config = ConfigManager.get();
            config.clickGuiCompactCards = !config.clickGuiCompactCards;
            ConfigManager.touch(); // Saved with the rest of the panel on close.
            if (modulesPage != null) modulesPage.changeCardLayout();
            tooltip.clear();
        }
        @Override public void open(Feature feature) { navigate(feature.id()); }
        @Override public void toggle(Feature feature) {
            feature.setEnabled(!feature.isEnabled());
            syncDynamicCategories();
        }
        @Override public SearchResult.Index searchIndex() {
            return searchIndex.update(features, search, ConfigManager.revision());
        }
        @Override public boolean searchOverlayOpen() { return topBar.overlayOpen(); }
        @Override public void openUpdateDetails() {
            if (devDrawer.isOpen() || drawerLayer.hasPointerCapture() || transitionProgress() < 1f) return;
            if (statsPageActive() && statsPage != null) {
                if (statsPage.hasPointerCapture()) return;
                if (statsPage.hasOpenPopup()) {
                    statsPage.closePopups();
                    return;
                }
            }
            if (modulesPageActive() && modulesPage != null && modulesPage.hasPointerCapture()) return;
            openDetails();
        }
        @Override public void openSearchResult(SearchResult result) {
            Feature target = result.feature();
            navigate(target.id());
            setSearch("");
            // Same-page navigation is intentionally a no-op in PanelNavigator.
            if (viewingFeature == target) {
                ensureStatsPage();
                if (statsPage != null) statsPage.focusSetting(result.setting());
            }
        }
    };

    /**
     * The top bar's search box and navigation arrows.
     *
     * <p>They are not part of any page: they sit above the content area, outside its scissor, and stay
     * put across every page. Created once, because they own focus and caret state.
     */
    private TopBarControls topBar = new TopBarControls(modulesHost, Ui2Theme.palette());

    private void ensureModulesPage() {
        if (!modulesPageActive()) {
            return;
        }
        float pageHeight = Math.max(35f, contentBottom() - TAB_BAR_H);
        if (modulesPage == null || modulesPageHeight != pageHeight) {
            if (modulesPage != null) modulesPage.releaseCache();
            modulesPage = new ModulesPage(modulesHost, Ui2Theme.palette(), PANEL_W, pageHeight);
            modulesPageHeight = pageHeight;
        }
    }

    /**
     * The homepage's content, painted through the kernel painter.
     *
     * <p>The host has already translated the pose to this layer's origin, {@code (0, TAB_BAR_H)} -
     * which is why this must NOT translate again; doing so would draw the page a tab bar too low.
     * That offset used to live here, in the hand-written path this replaced.
     */
    private void drawModulesPageInLayer(dev.skypocket.ui.UiPainter painter) {
        ensureModulesPage();
        if (modulesPage == null) {
            return;
        }
        modulesPage.layout();
        modulesPage.draw(((dev.skypocket.ui.mc.McUiPainter) painter).graphics(), scaleX, scaleY, false);
    }

    private void ensureModuleChrome() {
        float pageHeight = Math.max(35f, contentBottom() - TAB_BAR_H);
        if (moduleChrome == null || moduleChromeHeight != pageHeight) {
            moduleChrome = new ModulesPage(modulesHost, Ui2Theme.palette(), PANEL_W, pageHeight, false);
            moduleChromeHeight = pageHeight;
        }
    }

    /** Module-page chrome through the kernel painter; see {@link #drawModulesPageInLayer}. */
    private void drawModuleChromeInLayer(dev.skypocket.ui.UiPainter painter) {
        ensureModuleChrome();
        if (moduleChrome == null) {
            return;
        }
        moduleChrome.layout();
        moduleChrome.draw(((dev.skypocket.ui.mc.McUiPainter) painter).graphics(), scaleX, scaleY, false);
    }

    /**
     * The settings column, painted through the kernel painter.
     *
     * <p>Translated by the host to {@code statsPageDrawLeft/Top} - the device-snapped origin the
     * page's cache is blitted at - so this draws at {@code (0, 0)} from the pose it is given, which is
     * what the old {@code pagePose.translate(...)} block did.
     */
    private void drawStatsPageInLayer(dev.skypocket.ui.UiPainter painter) {
        SettingsPage page = statsPageOrNull();
        if (page == null) {
            return;
        }
        // A page built this frame - every theme edit, since its palette was replaced - has no
        // laid-out tree yet, so its elements still report zero-sized boxes and the page piles up in
        // the top-left corner. Layout before drawing, as every other host does.
        page.layout();
        page.draw(((dev.skypocket.ui.mc.McUiPainter) painter).graphics(), scaleX, scaleY, false);
    }

    private int statsPageTop() {
        // Keep the original first-card position on pages without HUD controls.
        return PanelGeometry.CONTENT_TOP + 32 - SettingsPage.HEADER_HEIGHT;
    }

    private float statsPageWidth() {
        // Every content page, the panel-wide settings included, lives beside the sidebar now. The
        // settings page used to take the full panel width because it had no sidebar of its own.
        return contentWidth();
    }

    private float statsPageLeft() {
        return SIDEBAR_W;
    }

    /** Page-cache blit origin snapped to a whole GUI-scaled unit. */
    private float statsPageDrawLeft() {
        return (Math.round(offX + statsPageLeft() * scaleX) - offX) / scaleX;
    }

    private float statsPageDrawTop() {
        return (Math.round(offY + statsPageTop() * scaleY) - offY) / scaleY;
    }

    /**
     * The settings page, built if this frame needs it - or null when there is nothing to show.
     *
     * <p>Callers used to assume ensureStatsPage() always produced a page and dereferenced the field
     * directly. It does not: with no feature open there is no page to build, and the very first mouse
     * move after opening the GUI hit that null. Every forwarding site now asks this instead.
     */
    private SettingsPage statsPageOrNull() {
        if (!statsPageActive()) {
            return null;
        }
        ensureStatsPage();
        return statsPage;
    }

    private void ensureStatsPage() {
        if (!statsPageActive()) {
            return;
        }
        Feature target = viewingFeature;
        if (target == null) {
            return;
        }
        float height = Math.max(35f, contentBottom() - statsPageTop());
        if (statsPage == null || statsPageFeature != target || statsPageHeight != height) {
            float pageWidth = statsPageWidth();
            float columnWidth = settingsTabActive()
                    ? pageWidth - 30f
                    : Math.min(1002f, pageWidth - 58f);
            if (statsPage != null && statsPage != transitionPage) statsPage.releaseCache();
            statsPage = SettingsPage.module(target, Ui2Theme.palette(),
                    pageWidth, height, columnWidth, id -> openHud(target, id));
            statsPageFeature = target;
            statsPageHeight = height;
        }
    }

    private void openHud(Feature module, String target) {
        if (HudEditorLauncher.targets(module).stream()
                .noneMatch(item -> item.visible() && item.id().equals(target))) return;
        Screen editor = HudEditorLauncher.open(this, module.id(), target);
        if (editor != null) {
            statsPage.closePopups();
            statsPage.clearFocus();
            minecraft.gui.setScreen(editor);
        }
    }

    /** Extra scale factor from the open/close animation, eased (1 = fully open). */
    private float animScale() {
        int duration = ConfigManager.get().clickGuiAnimDuration;
        if (duration <= 0) {
            return 1f;
        }
        float t = (System.currentTimeMillis() - animStartMs) / (float) duration;
        t = Math.max(0f, Math.min(1f, t));
        float progress = closing ? 1f - t : t; // 0 = shrunk, 1 = full size
        float eased = Easing.byId(ConfigManager.get().clickGuiEasing).apply(progress);
        return ANIM_MIN_SCALE + (1f - ANIM_MIN_SCALE) * eased;
    }

    private boolean animFinished() {
        int duration = ConfigManager.get().clickGuiAnimDuration;
        return duration <= 0 || System.currentTimeMillis() - animStartMs >= duration;
    }

    /** Screen (gui-scaled) X -> panel-local X, inverting the animation + panel scale. */
    private double localX(double screenX) {
        float a = animScale();
        double cx = width / 2.0;
        return ((screenX - cx) / a + cx - offX) / scaleX;
    }

    /** Screen (gui-scaled) Y -> panel-local Y, inverting the animation + panel scale. */
    private double localY(double screenY) {
        float a = animScale();
        double cy = height / 2.0;
        return ((screenY - cy) / a + cy - offY) / scaleY;
    }

    private void rebuildSettingsWidgets() {
        clearWidgets();
        ensureStatsPage();
    }

    /**
     * v2 pages keep the WidgetPalette they were constructed with. A token edit changes
     * GuiTheme/GuiMetrics rather than those snapshots, so the page objects (and their page
     * caches) have to be rebuilt when either generation changes. This is what makes the
     * theme studio live instead of requiring a trip through a module settings page.
     */
    private void refreshThemePagesIfNeeded() {
        int generation = GuiTheme.generation() * 31 + GuiMetrics.generation();
        if (generation == builtThemeGeneration) {
            return;
        }
        builtThemeGeneration = generation;
        topBar = new TopBarControls(modulesHost, Ui2Theme.palette());
        topBarLayer = topBar.layer();
        modulesPage = null;
        modulesPageHeight = -1f;
        moduleChrome = null;
        moduleChromeHeight = -1f;
        statsPage = null;
        statsPageFeature = null;
        statsPageHeight = -1f;
        transitionPage = null;
        transitionPageFeature = null;
        GuiPanelCache.release();
        rebuildSettingsWidgets();
    }

    /**
     * Draws the one-per-launch loading animation: the mod name and a rotating loader icon.
     *
     * <p>Deliberately uses no rounded rectangles. A rounded rect here would request a corner mask
     * before the prewarm has finished and reintroduce the fallback this screen exists to avoid.
     * The clockwise rotation is JOML's positive angle in screen coordinates (y grows down).
     * {@code alpha} scales both colours so the same drawing can fade out with the panel's opening
     * animation.
     */
    /**
     * Offscreen first paint of the panel while the loading animation is on screen.
     *
     * <p>Building the page tree, rasterising the panel text into AtlasText, loading the icon
     * atlases and class-initialising the draw path are the remaining one-time costs of the first
     * real frame. Running the same draw code against a throwaway render state pays them here
     * instead, while the spinner is visible.
     */
    private void prewarmPanelFirstPaint() {
        refreshThemePagesIfNeeded();
        layout();
        net.minecraft.client.renderer.state.gui.GuiRenderState scratchState =
                new net.minecraft.client.renderer.state.gui.GuiRenderState();
        GuiGraphicsExtractor scratch = new GuiGraphicsExtractor(Minecraft.getInstance(),
                scratchState, 0, 0);
        Matrix3x2fStack pose = scratch.pose();
        pose.pushMatrix();
        pose.translate(offX, offY);
        pose.scale(scaleX, scaleY);
        drawPanel(scratch, -1, -1, 0f);
        pose.popMatrix();
    }

    /**
     * Paints the whole panel at the current animation and scale.
     *
     * <p>Takes the pointer because several parts of the shell resolve hover parametrically rather
     * than keeping it on an element - the footer buttons and the shell cache key both read it.
     */
    private void paintPanel(GuiGraphicsExtractor graphics, double mouseX, double mouseY, float delta) {
        dev.skypocket.render.gui.ScissorTracker.reset(graphics);
        if (loading) {
            long nowMs = System.currentTimeMillis();
            if (!dev.skypocket.render.gui.GuiCornerTextures.hasPending() && !loadingWarmDone) {
                // Masks are baked: rehearse the panel's first paint off screen while the spinner is
                // on screen, warming AtlasText glyphs, icon atlases and the draw path.
                prewarmPanelFirstPaint();
                loadingWarmDone = true;
            }
            nowMs = System.currentTimeMillis();
            if (loadingWarmDone && nowMs - loadingStartMs >= LOADING_MIN_MS) {
                // Masks are baked, the first paint is warm and the spinner has been visible long
                // enough: reveal the panel. The spinner then fades out with the panel's own opening
                // animation instead of vanishing at the hand-off.
                loading = false;
                animStartMs = nowMs;
                spinnerFading = true;
            } else {
                PanelRenderer.drawSpinner(graphics, offX, offY, scaleX, scaleY,
                        nowMs, loadingStartMs, 1f);
                return;
            }
        }
        // Finish the close animation (then actually leave the screen).
        if (closing && animFinished()) {
            closing = false;
            GuiPanelCache.release();
            Minecraft mc = minecraft;
            mc.schedule(() -> mc.gui.setScreen(null));
            return;
        }
        refreshThemePagesIfNeeded();
        layout();
        int lmx = (int) Math.round(localX(mouseX));
        int lmy = (int) Math.round(localY(mouseY));

        float anim = animScale();
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        // Scale the whole panel about the screen centre for the open/close animation.
        pose.translate(width / 2f, height / 2f);
        pose.scale(anim, anim);
        pose.translate(-width / 2f, -height / 2f);
        // offX/offY and scaleX/scaleY are already snapped to the device pixel grid (see
        // layout). The shell and page chrome draw live; each v2 page owns its own cache.
        pose.translate(offX, offY);
        pose.scale(scaleX, scaleY);
        pollManualCheck();
        boolean modal = updateDialog.isOpen();
        drawPanel(graphics, modal ? -1 : lmx, modal ? -1 : lmy, delta);
        if (modal) {
            updateDialog.update(details());
            updateDialog.paint(new dev.skypocket.ui.mc.McUiPainter(graphics), lmx, lmy);
            String hint = updateDialog.hint(lmx, lmy);
            if (hint == null) tooltip.clear();
            else tooltip.draw(graphics, updateDialog, hint, lmx, lmy, PANEL_W, PANEL_H);
        }
        pose.popMatrix();

        // The theme drawer is drawn last, in screen space: it floats above the panel and is never part
        // of the panel's cached image.
        devDrawer.draw(graphics, (int) mouseX, (int) mouseY, width, height);

        if (spinnerFading) {
            fadeOutSpinner(graphics);
        }
    }

    /** Fades the first-open spinner out over the panel's own opening animation. */
    private void fadeOutSpinner(GuiGraphicsExtractor graphics) {
        int duration = ConfigManager.get().clickGuiAnimDuration;
        long now = System.currentTimeMillis();
        float t = duration <= 0 ? 1f
                : Math.max(0f, Math.min(1f, (now - animStartMs) / (float) duration));
        float eased = Easing.byId(ConfigManager.get().clickGuiEasing).apply(t);
        float alpha = Math.max(0f, Math.min(1f, 1f - eased));
        if (closing || t >= 1f || alpha <= 0.001f) {
            spinnerFading = false;
            return;
        }
        PanelRenderer.drawSpinner(graphics, offX, offY, scaleX, scaleY,
                now, loadingStartMs, alpha);
    }

    /** Draws the shell, v2 chrome and page content in panel-local coordinates. */

    /** Duration of the card-pane slide, ms. */
    private static final int TRANSITION_MS = 120;

    /** The view that was showing before the last navigation, drawn sliding out. */
    private Feature transitionFrom;
    /** +1 when a module opens (slides in from the right), -1 when it closes (from the left). */
    private int transitionDir = 1;
    private long transitionStartMs;

    /** 0..1 eased: how far the card-pane slide has run. */
    private float transitionProgress() {
        if (transitionStartMs == 0L || ConfigManager.get().clickGuiAnimDuration <= 0) {
            return 1f;
        }
        float t = Math.min(1f, (System.currentTimeMillis() - transitionStartMs) / (float) TRANSITION_MS);
        // CUBIC_OUT, not the enum's EASE_OUT: the latter is only quadratic (1-(1-t)^2), which
        // reads as almost linear over a short slide. Cubic gives the deceleration a clear curve.
        return Easing.CUBIC_OUT.apply(t);
    }

    /**
     * Draws one side of the transition: the card grid when {@code feature} is null, otherwise that
     * module's settings.
     *
     * <p>Widgets are not drawn here: MC hands them absolute coordinates, so they cannot slide with the
     * pane and are simply left out for the ~120 ms the animation runs.
     */
    private void drawPane(GuiGraphicsExtractor graphics, Feature feature, int dx) {
        org.joml.Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        if (feature == null) {
            ensureModulesPage();
            if (modulesPage != null) {
                modulesPage.layout();
                modulesPage.drawTransition(graphics, dx);
            }
        } else {
            pose.translate(dx, 0);
            SettingsPage page = feature == transitionPageFeature && transitionPage != null
                    ? transitionPage
                    : statsPageFeature == feature ? statsPage : null;
            if (page != null) {
                page.layout();
                pose.translate(statsPageDrawLeft(), statsPageDrawTop());
                page.draw(graphics, scaleX, scaleY, true);
            }
        }
        pose.popMatrix();
    }

    /** History is scoped to this screen and retains no page objects. */
    private final PanelNavigator navigator = new PanelNavigator();

    /** Opens a module (or the grid when {@code id} is null), remembering where we came from. */
    private void rememberPage() {
        float offset = viewingFeature == null
                ? (modulesPage == null ? 0 : modulesPage.scrollRows())
                : (statsPage == null ? 0 : statsPage.scrollOffset());
        navigator.remember(selected, search, offset);
    }

    private void navigate(String id) {
        rememberPage();
        String target = id == null ? "" : id;
        if (!navigator.navigate(target, t -> {
            if (t.isEmpty()) {
                return true;
            }
            Feature feature = resolve(t);
            // A module without settings has no detail page; the card click is already swallowed,
            // but keyboard/history paths must not create one either.
            return feature != null && feature.hasSettings();
        })) {
            return;
        }
        applyNavigation(navigator.current());
    }

    private void goBack() {
        rememberPage();
        String target = navigator.back();
        if (target != null) {
            restoreHistory();
        }
    }

    private void goForward() {
        rememberPage();
        String target = navigator.forward();
        if (target != null) {
            restoreHistory();
        }
    }

    private void restoreHistory() {
        PanelNavigator.Entry entry = navigator.entry();
        topBar.clearFocus();
        selected = entry.category();
        search = entry.search();
        if (entry.id().isEmpty() && modulesPage != null) modulesPage.rebuild();
        if (moduleChrome != null) moduleChrome.rebuild();
        applyNavigation(entry.id());
        if (viewingFeature == null) {
            ensureModulesPage();
            modulesPage.restoreRows(entry.offset());
        } else if (statsPage != null) {
            statsPage.layout();
            statsPage.restoreScroll(entry.offset());
        }
    }

    private void syncDynamicCategories() {
        if (modulesPage != null) modulesPage.syncDynamicCategories();
        if (moduleChrome != null) moduleChrome.syncDynamicCategories();
    }

    private void applyNavigation(String id) {
        Feature next = id == null || id.isEmpty() ? null : resolve(id);
        if (next != null && !next.hasSettings()) return;
        if (next != null && next != panelFeature) {
            RecentFeatures.record(next.id());
            syncDynamicCategories();
        }
        if (modulesPage != null) {
            modulesPage.clearHover();
        }
        finishTransition();
        if (statsPage != null) {
            statsPage.closePopups();
            transitionPage = statsPage;
            transitionPageFeature = statsPageFeature;
            // A new visit must not inherit an old confirmation, focus or scroll position.
            statsPage = null;
            statsPageFeature = null;
        }
        transitionFrom = viewingFeature;
        transitionDir = next == null ? -1 : 1;
        transitionStartMs = ConfigManager.get().clickGuiAnimDuration > 0 ? System.currentTimeMillis() : 0L;
        viewingFeature = next;
        layout();
        rebuildSettingsWidgets();
    }

    /**
     * Paints one pane-backed layer.
     *
     * <p><b>Always at scale 1, and there is no parameter to pass instead.</b> A page applies
     * {@link dev.skypocket.ui.host.Layer#scale()} itself: {@code UiPage.draw} scales the dynamic
     * layer by {@code renderScaleX}, and the cached blit already carries the panel scale. Feeding
     * {@code layer.scale()} to {@code paintLayer} as well would apply it twice, and the symptom is
     * not a scale error - the whole panel just renders slightly too large, which reads as a layout
     * problem. {@code statsLayer} makes this concrete: its {@code scale()} is the page's own
     * {@code inputScaleX()} for hit-testing, and it is non-1 whenever the page was built smaller
     * than its column, so "pass the layer's scale" is the exact mistake waiting to be made.
     *
     * <p>That is why this wrapper exists rather than four direct {@code paintLayer} calls: the
     * wrong argument is not expressible.
     *
     * <p>Deliberately no check on {@code layer.scale()}. A non-1 scale is <em>correct</em> here -
     * {@code statsLayer} reports the page's own {@code inputScaleX()} so hit-testing matches the
     * pixels, and that is exactly the value that must not be forwarded to the pose. Warning about
     * it would fire on the normal case.
     */
    private void paintPaneLayer(GuiGraphicsExtractor graphics, PaneLayer layer) {
        paintLayer(graphics, layer, layer.boundsOnScreen(), 1f);
    }

    private void finishTransition() {
        if (transitionPage != null && transitionPage != statsPage) transitionPage.releaseCache();
        transitionPage = null;
        transitionPageFeature = null;
    }

    private void drawPanel(GuiGraphicsExtractor graphics, int lmx, int lmy, float delta) {
        if (transitionPage != null && transitionProgress() >= 1f) finishTransition();
        dev.skypocket.render.gui.ScissorTracker.reset(graphics);
        PanelRenderer.drawBackground(graphics);
        // The footer is drawn live, in sequence, with nothing cached above it.
        //
        // It used to be baked into a full-panel offscreen texture and blitted back, which bought
        // exactly this: two rounded rects, two labels and one drawn gear - against a 1348x810
        // render target, a twenty-line cache key whose hover hit test existed only because the
        // texture froze hover, and a nextStratum() call to stop that blit from being reordered
        // under the live background. That trade is the wrong way round, and it is why the shell
        // needed a stratum to begin with: the panel now paints back to front and needs none.
        PanelRenderer.drawFooter(graphics, lmx, lmy);

        if (transitionProgress() < 1f) {
            // The outgoing/incoming panes slide; the homepage page carries its own sidebar.
            //
            // This is the one path that does not go through the layers. A layer paints at its own
            // origin, and during the transition two pages are on screen at once, each offset by a
            // moving amount - which is a property of the panel's animation, not of either pane. So
            // the host drives it directly and resumes layer painting when the slide ends.
            // Only the home pane paints its own sidebar. Keep it fixed between two detail pages,
            // without activating the sidebar's input layer during the slide.
            boolean detailsOnly = transitionFrom != null && viewingFeature != null;
            if (detailsOnly) {
                var pose = graphics.pose();
                pose.pushMatrix();
                pose.translate(0f, TAB_BAR_H);
                drawModuleChromeInLayer(new dev.skypocket.ui.mc.McUiPainter(graphics));
                pose.popMatrix();
            }
            scissorContentArea(graphics, detailsOnly ? SIDEBAR_W : 0, TAB_BAR_H, PANEL_W);
            int paneW = PANEL_W - PanelGeometry.SIDEBAR_W;
            float p = transitionProgress();
            drawPane(graphics, transitionFrom,
                    -Math.round(paneW * p) * transitionDir);
            drawPane(graphics, viewingFeature,
                    Math.round(paneW * (1 - p)) * transitionDir);
            graphics.disableScissor();
        } else if (modulesPageActive()) {
            scissorContentArea(graphics, 0, TAB_BAR_H, PANEL_W);
            // Through the Layer contract: the same call the host would make. The origin comes from
            // the layer itself rather than being restated here - it is the same number the input
            // dispatcher uses, and duplicating it is how the two drift apart.
            paintPaneLayer(graphics, modulesLayer);
            graphics.disableScissor();
        } else {
            if (moduleChromeActive()) {
                // The module page's sidebar/search/navigation are the same v2 chrome as the homepage.
                paintPaneLayer(graphics, moduleChromeLayer);
            }
            scissorContentArea(graphics, SIDEBAR_W, statsPageTop(), PANEL_W);
            paintPaneLayer(graphics, statsLayer);
            graphics.disableScissor();
        }

        // The search box and arrows live in the top bar, above the content area and outside its
        // scissor - which is why they cannot be part of a page's tree. Drawn after the content so
        // nothing can overlap them. Through the layer, so the bar is painted the same way it is
        // hit-tested; its origin is (0, 0), so paintLayer adds no offset.
        topBar.sync();
        topBar.layout();
        paintPaneLayer(graphics, topBarLayer);

        // Title sits above the cached shell; the footer is part of the shell slot.
        var updates = dev.skypocket.ClientUpdates.service();
        topBar.versionBounds(PanelRenderer.drawTitle(graphics, lmx, lmy, updates != null && updates.state().available()));
        drawTooltip(graphics, lmx, lmy);
    }

    private void checkFromPanel() {
        var service = ClientUpdates.service();
        pendingManualDetails = service != null && service.checkNow();
    }

    private void pollManualCheck() {
        if (!pendingManualDetails) return;
        var service = ClientUpdates.service();
        if (service == null || !settingsTabActive() || closing || devDrawer.isOpen() || topBar.hasFocus()
                || statsPage == null || statsPage.hasOpenPopup() || statsPage.hasPointerCapture()) {
            pendingManualDetails = false;
        } else if (service.state().phase() != UpdateState.Phase.CHECKING) {
            pendingManualDetails = false;
            if (service.state().available()) openDetails();
        }
    }

    void openDetails() {
        pendingManualDetails = false;
        tooltip.clear();
        topBar.clearFocus();
        detailModel = null;
        updateDialog.open(details());
    }

    private UpdateDetails details() {
        var service = ClientUpdates.service();
        var state = service == null ? null : service.state();
        var now = java.time.Instant.now();
        if (detailModel == null || detailState != state || detailSecond != now.getEpochSecond()) {
            var cfg = ConfigManager.get().updateCheckBlock;
            String mc = service != null && service.environment() != null ? service.environment().minecraft()
                    : net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("minecraft")
                    .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
            detailModel = UpdateDetails.build(SkyPocketMod.version(), mc, cfg.channel, cfg.platform, state,
                    service == null ? null : service.manualDeadline(), service == null ? null : service.installedTag(),
                    now, ClientUpdates.ignoreSaveFailed());
            detailState = state;
            detailSecond = now.getEpochSecond();
        }
        return detailModel;
    }

    private void handleDialog(UpdateDetails.Action action) {
        if (action == null || !action.enabled()) return;
        tooltip.clear();
        switch (action.kind()) {
            case CLOSE -> updateDialog.close();
            case SETTINGS -> {
                updateDialog.close();
                showSettings();
                ensureStatsPage();
                if (statsPage != null && viewingFeature == panelFeature) {
                    PanelSettings.focusUpdates(statsPage, panelSettings);
                }
            }
            case CHECK -> {
                var service = ClientUpdates.service();
                if (service != null) service.checkNow();
            }
            case IGNORE, RESTORE -> {
                ClientUpdates.ignore(action.kind() == UpdateDetails.Kind.IGNORE ? action.target() : null);
                detailModel = null;
            }
            case LOG, DOWNLOAD -> {
                if (action.link() != null) ConfirmLinkScreen.confirmLinkNow(this, action.link());
            }
        }
    }

    private void drawTooltip(GuiGraphicsExtractor graphics, int x, int y) {
        if (updateDialog.isOpen()) return;
        if (loading || closing || transitionProgress() < 1f || devDrawer.isOpen()
                || topBar.overlayOpen() || topBar.hasPointerCapture()
                || (statsPageActive() && statsPage != null && (statsPage.hasOpenPopup() || statsPage.hasPointerCapture()))
                || (modulesPageActive() && modulesPage != null && modulesPage.hasPointerCapture())) {
            tooltip.clear();
            return;
        }
        Object owner = null;
        String message = null;
        if (y >= contentBottom()) {
            PanelInput.Hit hit = PanelInput.hit(x, y);
            owner = hit.link() != null ? hit.link() : hit.kind();
            message = hit.tooltip();
        } else if (topBar.overVersion(x, y)) {
            var updates = dev.skypocket.ClientUpdates.service();
            owner = panelSettings;
            message = UpdatePanel.summary(updates == null ? null : updates.state())
                    + " · " + Localization.tr("点击查看版本详情");
        } else if (topBar.overLayout(x, y)) {
            owner = CardLayout.current();
            message = topBar.layoutHint();
        } else if (topBar.overClose(x, y)) {
            owner = topBar;
            message = Localization.tr("关闭");
        } else if (topBar.overSearch(x, y) && !topBar.hasFocus()) {
            owner = topBar;
            message = Localization.tr("搜索模块和设置（Ctrl+F）");
        } else if (statsPageActive() && statsPage != null) {
            Setting setting = statsPage.hintAt((x - statsPageDrawLeft()) / statsPage.inputScaleX(),
                    (y - statsPageDrawTop()) / statsPage.inputScaleY());
            if (setting != null) {
                owner = setting;
                message = SettingsPage.hintText(setting);
            }
        } else if (modulesPage != null && y >= TAB_BAR_H) {
            ModuleCard card = modulesPage.warningAt(x, y - TAB_BAR_H);
            if (card != null) {
                owner = card;
                message = card.warningTooltip();
            } else {
                ModuleCard.Badge badge = modulesPage.badgeAt(x, y - TAB_BAR_H);
                if (badge != null) {
                    owner = badge;
                    message = badge.tag().tooltip();
                }
            }
        }
        tooltip.draw(graphics, owner, message, x, y, PANEL_W, PANEL_H);
    }

    /** The theme editor drawer (replaces the old studio screen; see {@link DevDrawer}). */
    private final DevDrawer devDrawer = new DevDrawer();
    private final DrawerLayer drawerLayer = new DrawerLayer();

    /** Opens the drawer, or closes it - closing restores the palette it was opened with. */
    private void toggleDevDrawer() {
        if (devDrawer.isOpen()) {
            devDrawer.close();
        } else {
            drawerLayer.clearFocus();
            devDrawer.open();
        }
    }

    // ---- UiHost: every pane is a layer ---------------------------------------------------------
    //
    // Input and painting both go through Layer now. The panes themselves are unchanged - they still
    // have their own draw/input methods - and PaneLayer adapts them, which is what keeps the
    // knowledge of "where is this pane, how do its coordinates work" in one place instead of in nine
    // hand-written handlers.

    /**
     * Layers the host dispatches over, lowest first.
     *
     * <p>The top bar is above both pages; the settings column sits to the right of the chrome, so
     * their hit areas do not overlap except on the boundary row.
     */
    private PaneLayer topBarLayer = topBar.layer();

    /**
     * The homepage, as a layer.
     *
     * <p>Its bounds start at the content top rather than at the panel origin: the pane is laid out
     * relative to the tab bar, which is why the hand-written path used to subtract TAB_BAR_H from
     * every coordinate it forwarded.
     */
    private final PaneLayer modulesLayer = new PaneLayer(
            () -> new dev.skypocket.ui.Rect(0f, TAB_BAR_H, PanelGeometry.PANEL_W,
                    contentBottom() - TAB_BAR_H),
            this::modulesPageActive,
            new PaneLayer.Pane() {
                @Override public void paint(dev.skypocket.ui.UiPainter painter) {
                    // The host has already translated to this layer's origin, which is
                    // (0, TAB_BAR_H) - exactly the offset the hand-written path used to apply - so
                    // the page paints at its own origin here.
                    drawModulesPageInLayer(painter);
                }
                @Override public float scale() { return 1f; }
                @Override public boolean pointerDown(float x, float y, int b, int m) {
                    ensureModulesPage();
                    return modulesPage != null && modulesPage.pointerDown(x, y, b, m);
                }
                @Override public boolean pointerMove(float x, float y, int m) {
                    return modulesPage != null && modulesPage.pointerMove(x, y, m);
                }
                @Override public boolean pointerUp(float x, float y, int b, int m) {
                    return modulesPage != null && modulesPage.pointerUp(x, y, b, m);
                }
                @Override public boolean wheel(float x, float y, float d, int m) {
                    return modulesPage != null && modulesPage.wheel(x, y, d, m);
                }
                @Override public boolean keyDown(dev.skypocket.ui.input.KeyEvent e) {
                    return modulesPage != null && modulesPage.keyDown(e);
                }
                @Override public boolean keyUp(dev.skypocket.ui.input.KeyEvent e) {
                    return modulesPage != null && modulesPage.keyUp(e);
                }
                @Override public boolean textInput(String t) {
                    return modulesPage != null && modulesPage.textInput(t);
                }
                @Override public boolean preedit(dev.skypocket.ui.input.PreeditEvent e) {
                    return modulesPage != null && modulesPage.preedit(e);
                }
                @Override public boolean hasFocus() {
                    return modulesPage != null && modulesPage.hasFocus();
                }
                @Override public void clearFocus() {
                    if (modulesPage != null) {
                        modulesPage.clearFocus();
                    }
                }
                @Override public boolean hasPointerCapture() {
                    return modulesPage != null && modulesPage.hasPointerCapture();
                }
            });

    /**
     * The module page's chrome: the sidebar and the strip above the settings column.
     *
     * <p>Its interactive area is an L, not a rectangle - everything in the content column belongs to
     * the settings page instead - which is why it overrides the hit test rather than relying on the
     * bounding box. {@code inModuleChrome} already expressed exactly this shape; the adapter reuses
     * it rather than restating the arithmetic.
     */
    private final PaneLayer moduleChromeLayer = new PaneLayer(
            () -> new dev.skypocket.ui.Rect(0f, TAB_BAR_H, PanelGeometry.PANEL_W,
                    contentBottom() - TAB_BAR_H),
            this::moduleChromeActive,
            new PaneLayer.Pane() {
                @Override public void paint(dev.skypocket.ui.UiPainter painter) {
                    // Translated to (0, TAB_BAR_H) by the host, same as the modules layer.
                    drawModuleChromeInLayer(painter);
                }
                @Override public float scale() { return 1f; }
                @Override public boolean pointerDown(float x, float y, int b, int m) {
                    ensureModuleChrome();
                    return moduleChrome != null && moduleChrome.pointerDown(x, y, b, m);
                }
                @Override public boolean pointerMove(float x, float y, int m) {
                    return moduleChrome != null && moduleChrome.pointerMove(x, y, m);
                }
                @Override public boolean pointerUp(float x, float y, int b, int m) {
                    return moduleChrome != null && moduleChrome.pointerUp(x, y, b, m);
                }
                @Override public boolean wheel(float x, float y, float d, int m) {
                    return moduleChrome != null && moduleChrome.wheel(x, y, d, m);
                }
                @Override public boolean keyDown(dev.skypocket.ui.input.KeyEvent e) {
                    return moduleChrome != null && moduleChrome.keyDown(e);
                }
                @Override public boolean keyUp(dev.skypocket.ui.input.KeyEvent e) {
                    return moduleChrome != null && moduleChrome.keyUp(e);
                }
                @Override public boolean textInput(String t) {
                    return moduleChrome != null && moduleChrome.textInput(t);
                }
                @Override public boolean preedit(dev.skypocket.ui.input.PreeditEvent e) {
                    return moduleChrome != null && moduleChrome.preedit(e);
                }
                @Override public boolean hasFocus() {
                    return moduleChrome != null && moduleChrome.hasFocus();
                }
                @Override public void clearFocus() {
                    if (moduleChrome != null) {
                        moduleChrome.clearFocus();
                    }
                }
                @Override public boolean hasPointerCapture() {
                    return moduleChrome != null && moduleChrome.hasPointerCapture();
                }
            },
            // The L: the sidebar column, plus the strip above the settings page. Same test the
            // hand-written dispatcher used, expressed against design-space coordinates.
            (x, y) -> moduleChromeActive()
                    && y >= TAB_BAR_H && y < contentBottom()
                    && (x < PanelGeometry.SIDEBAR_W || y < statsPageTop()));

    /**
     * The settings column, as a layer.
     *
     * <p>Two details make this one different from the panes above.
     *
     * <p>Its bounds are the <em>device-snapped</em> origin, not the design one. The page is blitted
     * from a cache whose texture size is snapped to whole GUI-scaled units, so it is drawn at
     * {@code statsPageDrawLeft/Top} rather than at {@code statsPageLeft/Top}; hit testing has to use
     * the same number or the pointer is off by up to one device pixel from the pixels it is aiming
     * at. This is exactly what {@code statsLocalX/Y} did by hand.
     *
     * <p>Its scale is the page's own, which is 1 unless the page was built smaller than its column.
     */
    private final PaneLayer statsLayer = new PaneLayer(
            () -> new dev.skypocket.ui.Rect(statsPageDrawLeft(), statsPageDrawTop(),
                    statsPageWidth(), Math.max(1f, contentBottom() - statsPageTop())),
            this::statsPageActive,
            new PaneLayer.Pane() {
                @Override public void paint(dev.skypocket.ui.UiPainter painter) {
                    // Translated to the device-snapped page origin, which is what the cached blit
                    // needs - see the layer's bounds comment.
                    drawStatsPageInLayer(painter);
                }
                @Override public float scale() {
                    return statsPage == null ? 1f : statsPage.inputScaleX();
                }
                @Override public boolean pointerDown(float x, float y, int b, int m) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.pointerDown(x, y, b, m);
                }
                @Override public boolean pointerMove(float x, float y, int m) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.pointerMove(x, y, m);
                }
                @Override public boolean pointerUp(float x, float y, int b, int m) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.pointerUp(x, y, b, m);
                }
                @Override public boolean wheel(float x, float y, float d, int m) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.wheel(x, y, d, m);
                }
                @Override public boolean keyDown(dev.skypocket.ui.input.KeyEvent e) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.keyDown(e);
                }
                @Override public boolean keyUp(dev.skypocket.ui.input.KeyEvent e) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.keyUp(e);
                }
                @Override public boolean textInput(String t) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.textInput(t);
                }
                @Override public boolean preedit(dev.skypocket.ui.input.PreeditEvent e) {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.preedit(e);
                }
                @Override public boolean hasFocus() {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.hasFocus();
                }
                @Override public void clearFocus() {
                    if (statsPage != null) {
                        statsPage.clearFocus();
                    }
                }
                @Override public boolean hasPointerCapture() {
                    SettingsPage p = statsPageOrNull();
                    return p != null && p.hasPointerCapture();
                }
            });

    /**
     * The drawer floats above the panel in screen space, so its layer converts host design
     * coordinates back into screen units; its bounds cover the full screen and
     * {@link #contains(float, float)} narrows hit testing to the open drawer's actual rectangle.
     */
    private final class DrawerLayer implements dev.skypocket.ui.host.Layer {
        private boolean pointerCaptured;
        private boolean keyboardFocus;

        @Override
        public dev.skypocket.ui.Rect boundsOnScreen() {
            return new dev.skypocket.ui.Rect((float) localX(0), (float) localY(0),
                    (float) (localX(width) - localX(0)), (float) (localY(height) - localY(0)));
        }

        @Override
        public float scale() {
            return (float) (1.0 / (animScale() * scaleX));
        }

        @Override
        public boolean isOpen() {
            return devDrawer.isOpen();
        }

        @Override
        public boolean contains(float hostX, float hostY) {
            if (!devDrawer.isOpen()) {
                return false;
            }
            dev.skypocket.ui.Rect b = boundsOnScreen();
            float s = scale();
            return devDrawer.containsScreen((hostX - b.x()) / s, (hostY - b.y()) / s, width, height);
        }

        @Override
        public void paint(dev.skypocket.ui.UiPainter painter) {
            // Painted in paintHost after the panel, in screen space.
        }

        @Override
        public boolean pointerDown(float x, float y, int button, int modifiers) {
            boolean used = devDrawer.mouseClicked(x, y, width, height,
                    dev.skypocket.ui.input.Modifiers.shift(modifiers),
                    dev.skypocket.ui.input.Modifiers.control(modifiers));
            pointerCaptured = used;
            if (used) keyboardFocus = true;
            return used;
        }

        @Override
        public boolean pointerMove(float x, float y, int modifiers) {
            if (!devDrawer.isOpen()) {
                return false;
            }
            if (pointerCaptured) {
                devDrawer.mouseDragged(x, y, width, height);
            } else {
                devDrawer.mouseMoved(x, y, width, height);
            }
            return true;
        }

        @Override
        public boolean pointerUp(float x, float y, int button, int modifiers) {
            if (!devDrawer.isOpen()) {
                return false;
            }
            devDrawer.mouseReleased();
            pointerCaptured = false;
            return true;
        }

        @Override
        public boolean wheel(float x, float y, float delta, int modifiers) {
            return devDrawer.mouseScrolled(x, y, delta, width, height);
        }

        @Override
        public boolean keyDown(dev.skypocket.ui.input.KeyEvent event) {
            return devDrawer.keyDown(event);
        }

        @Override
        public boolean keyUp(dev.skypocket.ui.input.KeyEvent event) {
            return devDrawer.keyUp(event);
        }

        @Override
        public boolean textInput(String text) {
            return !text.isEmpty() && devDrawer.charTyped(text.charAt(0));
        }

        @Override
        public boolean preedit(dev.skypocket.ui.input.PreeditEvent event) {
            return devDrawer.preedit(event == null ? "" : event.text());
        }

        @Override
        public boolean hasFocus() {
            return keyboardFocus && devDrawer.isOpen();
        }

        @Override
        public void clearFocus() {
            keyboardFocus = false;
            devDrawer.clearFocus();
        }

        @Override
        public boolean hasPointerCapture() {
            return pointerCaptured;
        }
    }

    @Override
    protected java.util.List<dev.skypocket.ui.host.Layer> layers() {
        // Lowest first. The top bar is above both pages; the settings column sits to the right of
        // the chrome, so their hit areas do not overlap except on the boundary row. The drawer is
        // last: it floats above everything in screen space.
        return java.util.List.of(modulesLayer, moduleChromeLayer, statsLayer, topBarLayer, drawerLayer);
    }

    /**
     * Screen to panel design space: inverts the open/close animation, the panel offset and the panel
     * scale, in that order. The animation is why this cannot live in a layer - it is a property of
     * the whole panel, not of anything inside it.
     */
    @Override
    protected float toDesignX(double screenX) {
        return (float) localX(screenX);
    }

    @Override
    protected float toDesignY(double screenY) {
        return (float) localY(screenY);
    }

    /** Sizes the panel and lays out its panes. Idempotent; called before every event and frame. */
    @Override
    protected void ensureLaidOut() {
        layout();
    }

    @Override
    protected void paintHost(GuiGraphicsExtractor graphics, float partialTick) {
        ClickGuiPerfMetrics.beginFrame();
        try {
            paintHostMeasured(graphics, partialTick);
        } finally {
            ClickGuiPerfMetrics.endFrame();
        }
    }

    private void paintHostMeasured(GuiGraphicsExtractor graphics, float partialTick) {
        // The pointer is read from the game rather than plumbed through the host contract: the
        // panel's hover state is resolved here, and UiHost has no reason to know about it.
        double mxs = minecraft == null ? 0 : minecraft.mouseHandler.xpos();
        double mys = minecraft == null ? 0 : minecraft.mouseHandler.ypos();
        double gs = minecraft == null ? 1 : minecraft.getWindow().getGuiScale();
        paintPanel(graphics, mxs / gs, mys / gs, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (updateDialog.isOpen()) {
            updateDialog.down(toDesignX(event.x()), toDesignY(event.y()), event);
            return true;
        }
        tooltip.clear();
        if (loading) {
            return false;
        }
        if (closing) {
            return false;
        }
        if (event.hasShiftDown() && MouseButtons.isRight(event.button())
                && (transitionProgress() < 1f || topBar.hasFocus() || topBar.hasPointerCapture()
                || drawerLayer.hasPointerCapture() || devDrawer.blocksSearchShortcut())) {
            return true;
        }
        if (super.mouseClicked(event, doubled)) {
            return true;
        }
        layout();
        double lx = localX(event.x());
        double ly = localY(event.y());

        if (!MouseButtons.isLeft(event.button())) {
            // The host already offered this press to every layer once, with its real mapped
            // button. A non-left click never reaches the footer buttons.
            return false;
        }

        PanelInput.Hit hit = PanelInput.hit(lx, ly);
        switch (hit.kind()) {
            case FOOTER_BUTTON -> {
                net.minecraft.client.gui.screens.Screen editor = HudEditorLauncher.open(this);
                if (editor != null) {
                    Minecraft.getInstance().gui.setScreen(editor);
                }
                return true;
            }
            case FOOTER_SETTINGS -> {
                showSettings();
                return true;
            }
            case FOOTER_LINK -> {
                ConfirmLinkScreen.confirmLinkNow(this, hit.link().destination);
                return true;
            }
            case NONE -> { }
        }
        return false;
    }

    private void showSettings() {
        if (settingsTabActive()) {
            return;
        }
        if (modulesPage != null) {
            modulesPage.clearHover();
        }
        navigate(PANEL_SETTINGS_ID);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (updateDialog.isOpen()) return true;
        if (loading) {
            return false;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (updateDialog.isOpen()) {
            updateDialog.update(details());
            handleDialog(updateDialog.up(toDesignX(event.x()), toDesignY(event.y()), event));
            return true;
        }
        if (loading) {
            return false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (updateDialog.isOpen()) {
            updateDialog.scroll((int) -Math.signum(verticalAmount));
            return true;
        }
        if (loading) {
            return false;
        }
        if (super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)) {
            return true;
        }
        // ScrollViews own their offsets. Do not shift the title when the pointer is over
        // non-scrollable space between a page and its fixed chrome.
        return inBody(localX(mouseX), localY(mouseY));
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        if (updateDialog.isOpen()) return;
        if (loading) {
            return;
        }
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (updateDialog.isOpen()) return true;
        if (loading) {
            return false;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (updateDialog.isOpen()) {
            updateDialog.update(details());
            handleDialog(updateDialog.key(event));
            return true;
        }
        if (loading) {
            return false;
        }
        boolean find = dev.skypocket.ui.input.InputKeys.isFind(event);
        if (!find && SkyPocketMod.getClickGuiKey() != null && SkyPocketMod.getClickGuiKey().matches(event)) {
            onClose();
            return true;
        }
        if (!closing && find
                && !drawerLayer.hasPointerCapture() && !devDrawer.blocksSearchShortcut() && topBar.canFocusSearch()
                && !(statsPageActive() && statsPage != null && statsPage.blocksSearchShortcut())
                && !(modulesPageActive() && modulesPage != null && modulesPage.hasPointerCapture())) {
            focusOnly(topBarLayer);
            topBar.focusSearch();
            tooltip.clear();
            return true;
        }
        if (event.isEscape() && devDrawer.isOpen() && focusedLayer() == null) {
            devDrawer.close();
            return true;
        }
        if (super.keyPressed(event)) {
            return true;
        }
        if (closing) {
            return true;
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (updateDialog.isOpen()) return true;
        if (loading || closing) {
            return false;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean preeditUpdated(net.minecraft.client.input.PreeditEvent event) {
        if (updateDialog.isOpen()) return true;
        if (loading) {
            return false;
        }
        return super.preeditUpdated(event);
    }

    @Override
    public void removed() {
        tooltip.clear();
        GuiPanelCache.release();
        GuiCardMasks.release();
        super.removed();
    }

    @Override
    public void onClose() {
        if (updateDialog.isOpen()) {
            updateDialog.close();
            return;
        }
        if (loading) {
            return;
        }
        if (closing) {
            return;
        }
        spinnerFading = false;
        ConfigManager.save();
        minecraft.onTextInputFocusChange(this, false);
        // Play the close animation, then actually leave the screen.
        if (ConfigManager.get().clickGuiAnimDuration <= 0) {
            minecraft.gui.setScreen(null);
            return;
        }
        closing = true;
        animStartMs = System.currentTimeMillis();
    }

    /** Rebuilds widgets after a config change (e.g. language switch) so labels update. */
    public void rebuildAfterLanguageChange() {
        builtThemeGeneration = Integer.MIN_VALUE;
        refreshThemePagesIfNeeded();
        layout();
    }

    /** Re-lays out and rebuilds widgets after an inline setting changed the layout (e.g. color editor expanded). */
    public void rebuildAfterSettingChange() {
        layout();
        rebuildSettingsWidgets();
    }

    /**
     * Clips to the content area: panel-local bounds snapped to the device grid, with the bottom
     * pinned to {@link PanelGeometry#contentBottomRow()} - the row the scissor can actually sit on.
     *
     * <p>A scissor bound has to be a whole device pixel for the same reason the drawing helpers
     * need it: a live frame transforms the rectangle with the real screen pose (where the panel's
     * origin adds a whole number of device pixels), while a cached frame transforms the recorded
     * one with the panel's own transform and the blit then shifts it by that same origin. If a
     * bound is fractionary the two transforms round differently and the clip edge lands a pixel
     * off in one of the two - observed as "the content area's bottom mask is correct while static
     * but jumps up 1px as soon as the mouse moves".
     *
     * <p>The bottom additionally has to be a row the scissor can address at all: it is rounded to
     * whole gui-scaled units, so only multiples of guiScale device pixels are reachable. Passing
     * {@link PanelGeometry#contentBottomRow()} directly (a whole device pixel and a whole unit)
     * makes the clip land exactly on the footer strip's top edge.
     */
    private void scissorContentArea(GuiGraphicsExtractor g, int x0, int y0, int x1) {
        pushDeviceSpace(g);
        // Top/left/right round outwards (never cut into the content); the bottom is pinned to the
        // row the footer strip is drawn on. All four are whole gui-scaled units, because
        // transformAxisAligned floors the rect's size as well as its position.
        int left = scissorFloor(x0);
        int top = scissorFloor(y0);
        int right = scissorFloor(x1);
        int bottom = contentBottomRow();
        if (right > left && bottom > top) {
            g.enableScissor(left, top, right, bottom);
        }
        popDeviceSpace(g);
    }

}
