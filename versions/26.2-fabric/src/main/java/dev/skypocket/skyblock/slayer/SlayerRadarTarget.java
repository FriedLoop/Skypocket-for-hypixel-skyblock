package dev.skypocket.skyblock.slayer;

/**
 * Immutable per-tick snapshot of a locally owned slayer boss for the boss radar HUD.
 *
 * @param entityId  client entity id, used as a deterministic tie-breaker when merging markers
 * @param x         boss world X
 * @param z         boss world Z
 * @param iconKey   Entity-Icons entity id, e.g. {@code minecraft:enderman}
 * @param priority  tracked-content priority for merged markers; higher wins (currently 0)
 */
public record SlayerRadarTarget(int entityId, double x, double z, String iconKey, int priority) {
}
