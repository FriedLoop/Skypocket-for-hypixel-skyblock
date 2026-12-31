package dev.skypocket.crosshair;

import dev.skypocket.config.ModConfig;
import dev.skypocket.util.FileName;

/**
 * One saved crosshair: the drawn grid plus every parameter that shapes it.
 *
 * <p>A value object, deliberately separate from {@link ModConfig}: the config holds the crosshair
 * currently in use, while a preset is a snapshot that can be applied to it later. Keeping them apart
 * means an edit to the live crosshair never silently changes a saved preset, which is the behaviour
 * a "load preset" button has to be able to offer.
 *
 * <p>The grid is stored as {@code boolean[]} of {@code GRID * GRID} entries, row-major, matching how
 * {@code ModConfig.crosshairBlock.crosshairGrid} already works so applying a preset is a plain copy.
 *
 * @param name        file name without extension; also what the picker shows
 * @param grid        row-major cells, {@code GRID * GRID} entries
 * @param pixelSize   cell edge in design units
 * @param scale       overall scale multiplier
 * @param stroke      whether cells are outlined
 * @param strokeWidth outline thickness in design units
 * @param color       packed ARGB tint
 */
public record CrosshairPreset(String name, boolean[] grid, float pixelSize, float scale,
                              boolean stroke, float strokeWidth, int color) {

    /**
     * Copies the live crosshair settings into a preset.
     *
     * <p>The grid is cloned: the config array is mutated in place by the editor, so keeping a
     * reference would make every saved preset follow later edits.
     */
    public static CrosshairPreset fromConfig(String name, ModConfig cfg) {
        return new CrosshairPreset(name, cfg.crosshairBlock.crosshairGrid.clone(), cfg.crosshairBlock.crosshairPixelSize,
                cfg.crosshairBlock.crosshairScale, cfg.crosshairBlock.crosshairStroke, cfg.crosshairBlock.crosshairStrokeWidth,
                cfg.getCrosshairColorARGB());
    }

    public boolean matches(ModConfig cfg) {
        var block = cfg.crosshairBlock;
        return java.util.Arrays.equals(grid, block.crosshairGrid) && pixelSize == block.crosshairPixelSize
                && scale == block.crosshairScale && stroke == block.crosshairStroke
                && strokeWidth == block.crosshairStrokeWidth && color == cfg.getCrosshairColorARGB();
    }

    /**
     * Writes this preset into the live config.
     *
     * <p>The grid length is checked <b>before</b> anything is written: a preset file written for a
     * different grid size (or hand-edited) must not leave the config half-updated - the shape would
     * be the old one while the colour and scale silently came from the rejected preset.
     *
     * @return {@code false} when the grid does not match {@code ModConfig.GRID}; nothing was applied
     */
    public boolean applyTo(ModConfig cfg) {
        if (grid == null || grid.length != ModConfig.GRID * ModConfig.GRID) {
            return false;
        }
        cfg.crosshairBlock.crosshairPixelSize = pixelSize;
        cfg.crosshairBlock.crosshairScale = scale;
        cfg.crosshairBlock.crosshairStroke = stroke;
        cfg.crosshairBlock.crosshairStrokeWidth = strokeWidth;
        cfg.crosshairBlock.crosshairRed = (color >> 16) & 0xFF;
        cfg.crosshairBlock.crosshairGreen = (color >> 8) & 0xFF;
        cfg.crosshairBlock.crosshairBlue = color & 0xFF;
        cfg.crosshairBlock.crosshairAlpha = (color >>> 24) & 0xFF;
        System.arraycopy(grid, 0, cfg.crosshairBlock.crosshairGrid, 0, grid.length);
        return true;
    }

    /** Validate the file name independently from the built-in namespace. */
    public boolean hasUsableName() {
        return FileName.usable(name);
    }
}
