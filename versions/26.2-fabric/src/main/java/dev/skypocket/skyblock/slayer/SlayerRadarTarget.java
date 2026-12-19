package dev.skypocket.skyblock.slayer;

import net.minecraft.world.item.ItemStack;

/**
 * Read-only per-tick snapshot of a locally owned slayer target for the boss radar HUD.
 *
 * @param entityId  client entity id, used as a deterministic tie-breaker when merging markers
 * @param x         target world X
 * @param z         target world Z
 * @param iconKey   entity or item id, e.g. {@code minecraft:enderman}
 * @param priority  tracked-content priority for merged markers; higher wins (glyph 2, head 1, boss 0)
 * @param itemIcon  optional equipment copy retaining custom skin data, never mutated by the HUD
 */
public record SlayerRadarTarget(int entityId, double x, double z, String iconKey, int priority,
                                ItemStack itemIcon) {
    public SlayerRadarTarget(int entityId, double x, double z, String iconKey, int priority) {
        this(entityId, x, z, iconKey, priority, null);
    }
}
