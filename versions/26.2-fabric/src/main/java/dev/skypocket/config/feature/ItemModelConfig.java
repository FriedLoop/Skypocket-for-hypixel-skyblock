package dev.skypocket.config.feature;

import dev.skypocket.config.ConfigSection;


import dev.skypocket.util.ColorUtil;

/**
 * Persisted state for the <code>item_model</code> feature.
 *
 * <p>Fields carry the {@code itemModel} prefix rather than the {@code handItem} one the
 * feature was first written with, so the names match the module's id and its display name.
 * Renaming a persisted field is not something the runtime migrations can do - they run after
 * Gson has already deserialised, by which point a field under its old name is simply gone -
 * so {@code tools/migrate-config.ps1} rewrites the old keys before the file is read.
 *
 * <p>{@link #swingIgnoreHaste} and {@link #swingSpeed} keep their unprefixed names: the block
 * name already says whose they are, the same way {@code HideGrassConfig} holds
 * {@code hideGrass} without a module prefix. They never carried the stale one.
 */
public final class ItemModelConfig implements ConfigSection {
    public boolean itemModelDisableReequip = false;
    public boolean itemModelDisableSwing = false;
    public boolean itemModelEnabled = false;
    public float itemModelOffsetX = 0.0f;
    public float itemModelOffsetY = 0.0f;
    public float itemModelOffsetZ = 0.0f;
    public float itemModelRotateX = 0.0f;
    public float itemModelRotateY = 0.0f;
    public float itemModelRotateZ = 0.0f;
    public float itemModelScale = 1.0f;
    public boolean swingIgnoreHaste = false;
    public int swingSpeed = 100;
    /**

     * Clamps and repairs this block's fields after load.
     *
     * <p>Moved out of ModConfig.sanitize() when the fields moved here: a range belongs with the
     * field it constrains, and this class is the only one that knows it. Called from
     * ModConfig.sanitize(), which stays the single entry point.
     */
    public void sanitize() {
        itemModelScale = ColorUtil.clamp(itemModelScale, 0.1f, 4.0f);
        itemModelOffsetX = ColorUtil.clamp(itemModelOffsetX, -1f, 1f);
        itemModelOffsetY = ColorUtil.clamp(itemModelOffsetY, -1f, 1f);
        itemModelOffsetZ = ColorUtil.clamp(itemModelOffsetZ, -1f, 1f);
        itemModelRotateX = ColorUtil.clamp(itemModelRotateX, -180f, 180f);
        itemModelRotateY = ColorUtil.clamp(itemModelRotateY, -180f, 180f);
        itemModelRotateZ = ColorUtil.clamp(itemModelRotateZ, -180f, 180f);
        swingSpeed = ColorUtil.clamp(swingSpeed, 0, 200);
    }
}
