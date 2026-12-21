package dev.skypocket.feature.modules;

import dev.skypocket.feature.FeatureRuntime;

import dev.skypocket.gui.setting.Header;
import dev.skypocket.gui.setting.SliderSetting;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.feature.FeatureModule;
import dev.skypocket.config.feature.HeldItemNameConfig;
import dev.skypocket.gui.Category;
import dev.skypocket.gui.setting.Setting;
import dev.skypocket.hud.HeldItemNameHudElement;
import dev.skypocket.hud.HudSpec;
import dev.skypocket.i18n.Localization;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Shows the held item's name above the hotbar, with adjustable scale and offset. */
public final class HeldItemNameFeature implements FeatureModule {

    @Override
    public String id() {
        return "held_item_name";
    }

    @Override
    public String name() {
        return "手持物品名";
    }

    @Override
    public Category category() {
        return Category.HUD;
    }

    @Override
    public boolean isEnabled() {
        return ConfigManager.get().heldItemNameBlock.heldItemNameEnabled;
    }

    @Override
    public void setEnabled(boolean value) {
        ConfigManager.get().heldItemNameBlock.heldItemNameEnabled = value;
    }

    @Override
    public List<Setting> buildSettings(ModConfig cfg) {
        return List.of(
                new Header("位置与大小", "调整手持物品名的缩放与屏幕偏移"),
                new SliderSetting("缩放", 0.25, 4.0,
                        () -> cfg.heldItemNameBlock.heldItemNameScale,
                        v -> cfg.heldItemNameBlock.heldItemNameScale = (float) v, "%.2f", ModConfig.SCALE_GRID),
                // Offsets rather than a position: this element is drawn by vanilla above the hotbar
                // and has to keep following it, so what is stored is a delta from that baseline.
                new SliderSetting("水平偏移", -400, 400,
                        () -> cfg.heldItemNameBlock.heldItemNameOffsetX,
                        v -> cfg.heldItemNameBlock.heldItemNameOffsetX = (int) Math.round(v), "%.0f", 1).preserveOnReset(),
                new SliderSetting("垂直偏移", -400, 400,
                        () -> cfg.heldItemNameBlock.heldItemNameOffsetY,
                        v -> cfg.heldItemNameBlock.heldItemNameOffsetY = (int) Math.round(v), "%.0f", 1).preserveOnReset());
    }

    /**
     * The vanilla held-item tooltip, which is the one element that stores an offset rather than a
     * position.
     *
     * <p>Vanilla anchors the name at the screen's horizontal centre, 59 px above the bottom, and it
     * has to keep following the hotbar when the window changes. An absolute position would have to be
     * rescaled on every resize (which {@code HudPositionSync} does for everything else); an offset
     * from that anchor survives a resize untouched, which is why this element is deliberately not in
     * the sync's list and why its writer is incremental.
     *
     * <p>The incremental writer is the interesting half: the box is recomputed from the live window
     * size, so a drag has to shift the offset by how far the requested position is from where the
     * element currently lands. Every reader and writer goes through {@link #box}, so the drag maths
     * and the drawn frame cannot disagree.
     */
    @Override
    public List<HudSpec> hud() {
        return List.of(HudSpec.builder()
                .label("手持物品名")
                .moduleId(id())
                .target("HELD_ITEM_NAME")
                .excludeFromPositionSync()
                .lines(() -> List.of(HeldItemNameHudElement.previewName(
                        Minecraft.getInstance(), Localization.tr("物品名"))))
                // The stored value is an offset, but the editor works in screen coordinates: report
                // where the box currently lands, and turn a requested position into a delta.
                .x(c -> box(c)[0],
                        (c, v) -> cfg(c).heldItemNameOffsetX += v - box(c)[0])
                .y(c -> box(c)[1],
                        (c, v) -> cfg(c).heldItemNameOffsetY += v - box(c)[1])
                .scale(c -> HeldItemNameHudElement.scale(ConfigManager.get()),
                        (c, v) -> cfg(c).heldItemNameScale = (float) v)
                // Unused: this element is not in HudPositionSync, so there is no off-screen repair
                // to fall back to. Kept to satisfy the builder.
                .defaults(0, 0)
                .visibleWhen(c -> cfg(c).heldItemNameEnabled)
                .bounds((c, ignoredX, ignoredY, lines, s, out) ->
                        System.arraycopy(box(c), 0, out, 0, 4))
                .build());
    }

    /** The element's current box in screen coordinates; see the note on {@link #hud()}. */
    private static int[] box(Object ignored) {
        Minecraft mc = Minecraft.getInstance();
        int[] out = new int[4];
        ModConfig cfg = ConfigManager.get();
        String name = HeldItemNameHudElement.previewName(mc, Localization.tr("物品名"));
        // The game's own font, not HudText's: this element is drawn by vanilla (we only wrap its
        // pose), so its frame has to be measured with the font vanilla draws it in.
        HeldItemNameHudElement.box(cfg, mc.getWindow().getGuiScaledWidth(),
                mc.getWindow().getGuiScaledHeight(), mc.font.width(name), mc.font.lineHeight, out);
        return out;
    }

    /** The config block the spec accessors receive. */
    private static HeldItemNameConfig cfg(Object ignored) {
        return ConfigManager.get().heldItemNameBlock;
    }

    @Override
    public void register(FeatureRuntime runtime) {
        runtime.onInit(HeldItemNameHudElement::register);
    }
}
