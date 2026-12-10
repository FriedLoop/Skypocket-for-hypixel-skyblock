package dev.skypocket.skyblock;

import dev.skypocket.chat.ChatText;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracks the Packmaster T5 boss and works out which of its four summons it is riding.
 *
 * <h2>The fight</h2>
 *
 * <p>The boss summons four wolves - Warrior, Ranger, Howling, Explosive - and hides by taking one of
 * them over: its entity and hitbox stay where they are, overlapping the wolf, and only the drawing
 * stops. Killing that wolf frees it until its health falls to the next threshold, when the summons are
 * restored and it takes another. In the last third it stops riding and fights beside them.
 *
 * <h2>The boss is identified by its coat, once</h2>
 *
 * <p>Each of the four summons wears a different coat, and the boss wears a fifth:
 *
 * <pre>
 * Warrior   minecraft:striped
 * Ranger    minecraft:rusty
 * Howling   minecraft:spotted
 * Explosive minecraft:black
 * Boss      minecraft:snowy
 * </pre>
 *
 * <p>Every other way of finding the boss is positional and therefore flickers. Matching a label to the
 * nearest qualifying mob picked up whichever of them happened to be closest that tick, which marked
 * the wrong entities - including the label stand itself, which is a {@code LivingEntity} too. The coat
 * does not move, so the boss is found once and then only followed.
 *
 * <h2>Everything is measured from the boss, not the player</h2>
 *
 * <p>An earlier version scanned around the player, so every query stopped working the moment the player
 * walked away from the fight - the summons stayed visible at range and hid again on approach. Once the
 * boss is known, all the boxes are taken from it; the player's position only ever matters for the
 * initial discovery.
 */
public final class WolfSlayerHelper {

    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("wolfHelper");

    /** The four summons and the coat each wears. The boss's own coat is deliberately absent. */
    private static final Map<String, String> SUMMON_VARIANTS = Map.of(
            "Warrior Wolf", "minecraft:striped",
            "Ranger Wolf", "minecraft:rusty",
            "Howling Wolf", "minecraft:spotted",
            "Explosive Wolf", "minecraft:black");

    /** The boss's coat. Never hidden - it is the thing this module is trying to keep track of. */
    private static final String BOSS_VARIANT = "minecraft:snowy";

    /** The owner line every summon and boss carries a copy of: {@code "Notch's SLAYER BOSS"}. */
    private static final java.util.regex.Pattern OWNER_LINE =
            java.util.regex.Pattern.compile("^.+?'s SLAYER BOSS$");

    /** The name on the boss's label, used only to find it the first time. */
    private static final String BOSS_NAME = "Packmaster Soul";

    /**
     * Overlap needed to conclude the boss is riding a summon, as a fraction of the smaller box.
     *
     * <p>The boss walks onto the wolf it takes over, so the boxes end up almost coincident: for two
     * 0.6-wide boxes, half a block of offset still overlaps 69%, a quarter only 44%. Half was chosen
     * after the fight showed the boss does not come to a stop exactly on top.
     */
    private static final double RIDING_ENTER = 0.50;

    /**
     * Overlap below which riding is considered over.
     *
     * <p>Deliberately lower than {@link #RIDING_ENTER}: with a single threshold, a boss hovering at
     * exactly the boundary would start and stop riding between ticks, and the hidden set would flicker
     * between three summons and four.
     */
    private static final double RIDING_EXIT = 0.35;

    /**
     * How long a riding lock survives after the overlap disappears, in milliseconds.
     *
     * <p>The ridden wolf keeps moving, and at speed it can leave the boss's box for a tick or two
     * before coming back - so releasing on the first frame without overlap hid the very wolf the player
     * is chasing. The lock is held through those gaps and only dropped if the overlap stays gone.
     */
    private static final long RIDING_GRACE_MS = 1_500L;

    /** When the ridden wolf last still overlapped the boss, in milliseconds. */
    private static long riddenSeenAt;

    /** How far to look for a summon's body from its label. */
    private static final double BIND_REACH = 2.0;

    /** How far around the boss to look for its summons. Measured from the boss, not the player. */
    private static final double SUMMON_REACH = 16.0;

    /** How far around the player to look when there is no boss yet. */
    private static final double DISCOVERY_REACH = 32.0;

    /** How long to keep a boss after its label was last seen, in milliseconds. */
    private static final long BOSS_TIMEOUT_MS = 10_000L;

    /** The boss being followed, or null. Persists across scans - it is not rebuilt each tick. */
    private static Entity boss;
    private static long bossSeenAt;

    /** The summon the boss is riding, or null in the final phase and between phases. */
    private static Entity ridden;

    /** The four summons around the boss, refreshed each scan. */
    private static final List<Entity> summons = new ArrayList<>(4);

    /** Each summon's label stand, so the label can be hidden with the body. */
    private static final Map<Entity, Entity> summonLabels = new HashMap<>(4);

    /**
     * The {@code "<name>'s SLAYER BOSS"} stands belonging to summons.
     *
     * <p>Each summon carries two stands: its name line, and an owner line shared by the whole fight.
     * The owner line is drawn per summon too, so leaving it up would put four owner labels over three
     * hidden wolves. Only the boss's own owner line is kept.
     */
    private static final java.util.Set<Entity> summonOwnerStands = new java.util.HashSet<>(8);

    private WolfSlayerHelper() {
    }

    /** Scans once per client tick. */
    public static void scan() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            reset();
            return;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !dev.skypocket.net.SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        if (boss != null && isGone(boss)) {
            releaseBoss();
        }

        // The keepalive is refreshed only when the label is actually there this tick. Refreshing it
        // whenever a boss is locked made the timeout unreachable: the boss entity outlives the fight,
        // so the lock survived the death and the next boss - a cocoon respawn, say - was never picked
        // up because there was nothing to discover it with.
        boolean labelPresent = boss != null && hasBossLabel(level);
        if (labelPresent) {
            bossSeenAt = System.currentTimeMillis();
        } else if (boss != null && System.currentTimeMillis() - bossSeenAt > BOSS_TIMEOUT_MS) {
            releaseBoss();
        }

        if (boss == null && mc.player != null) {
            tryDiscoverBoss(level, mc.player);
        }
        if (boss == null) {
            clearSummons();
            return;
        }

        refreshSummons(level);
        updateRiding();
    }

    /**
     * Whether a locked boss is no longer part of the fight.
     *
     * <p>Not {@code isAlive()}: that method is only {@code !isRemoved()}, so it says whether the entity
     * still exists on this client and nothing about whether it is alive. A boss that has just been
     * killed keeps its entity for a while - and a cocooned one stays for six seconds before respawning -
     * so testing liveness that way left the lock pointing at the corpse and the replacement was never
     * discovered.
     */
    private static boolean isGone(Entity entity) {
        if (entity.isRemoved()) {
            return true;
        }
        return entity instanceof LivingEntity living && living.getHealth() <= 0f;
    }

    /** Whether the locked boss's label is still being sent. */
    private static boolean hasBossLabel(ClientLevel level) {
        if (boss == null) {
            return false;
        }
        AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
        for (Entity entity : level.getEntities(boss, area, WolfSlayerHelper::isBossLabel)) {
            return true;
        }
        return false;
    }

    /** Finds the boss once, by its label and then its coat. */
    private static void tryDiscoverBoss(ClientLevel level, Entity player) {
        AABB area = player.getBoundingBox().inflate(DISCOVERY_REACH);
        for (Entity entity : level.getEntities(player, area, WolfSlayerHelper::isBossLabel)) {
            Wolf found = bossNear(level, entity);
            if (found != null) {
                boss = found;
                bossSeenAt = System.currentTimeMillis();
                LOGGER.info("boss locked: id={} variant={}", found.getId(), BOSS_VARIANT);
                return;
            }
        }
    }

    /** The snowy-coated wolf nearest a boss label, or null. */
    private static Wolf bossNear(ClientLevel level, Entity label) {
        AABB box = label.getBoundingBox().inflate(BIND_REACH * 2, BIND_REACH * 2, BIND_REACH * 2);
        Wolf best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Entity candidate : level.getEntities(label, box)) {
            if (!(candidate instanceof Wolf wolf)) {
                continue;
            }
            if (!BOSS_VARIANT.equals(variantOf(wolf))) {
                continue;
            }
            double distance = candidate.distanceToSqr(label);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = wolf;
            }
        }
        return best;
    }

    /** Rebuilds the summon list around the locked boss. */
    private static void refreshSummons(ClientLevel level) {
        summons.clear();
        summonLabels.clear();
        summonOwnerStands.clear();
        AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
        for (Entity entity : level.getEntities(boss, area, WolfSlayerHelper::isSummonLabel)) {
            Entity body = bind(entity);
            if (body instanceof Wolf && !summons.contains(body)) {
                summons.add(body);
                summonLabels.put(body, entity);
                // The owner stand sits directly above the name stand; collect it now so it can be
                // hidden alongside without a second lookup in the render hook.
                Entity owner = ownerStandAbove(level, entity);
                if (owner != null) {
                    summonOwnerStands.add(owner);
                }
            }
        }
    }

    /** The {@code "<name>'s SLAYER BOSS"} stand directly above a summon's name stand, or null. */
    private static Entity ownerStandAbove(ClientLevel level, Entity label) {
        AABB box = label.getBoundingBox().inflate(1.0, 2.0, 1.0);
        for (Entity near : level.getEntities(label, box)) {
            if (near == label || !(near instanceof ArmorStand stand) || !stand.hasCustomName()) {
                continue;
            }
            String text = ChatText.formatted(stand.getCustomName()).replaceAll("\u00A7.", "").trim();
            if (OWNER_LINE.matcher(text).matches()) {
                return stand;
            }
        }
        return null;
    }

    /**
     * Decides whether the boss is riding a summon.
     *
     * <p>Hysteresis, not a single threshold: entering uses {@link #RIDING_ENTER} and leaving
     * {@link #RIDING_EXIT}, so a boss sitting near the boundary does not start and stop riding between
     * ticks. A lock is also released when the ridden wolf's health reaches zero - that is how the fight
     * ends each phase, and the wolf stays in the world afterwards.
     */
    private static void updateRiding() {
        if (ridden != null) {
            // Out of the list or dead: the fight has moved on, release at once.
            if (!summons.contains(ridden) || healthOf(ridden) <= 0f) {
                ridden = null;
                return;
            }
            if (overlaps(boss, ridden) >= RIDING_EXIT) {
                riddenSeenAt = System.currentTimeMillis();
                return;
            }
            // No longer overlapping, but the wolf may just be moving fast: give it a moment before
            // concluding the boss stepped out.
            if (System.currentTimeMillis() - riddenSeenAt < RIDING_GRACE_MS) {
                return;
            }
            ridden = null;
        }
        Entity best = null;
        double bestOverlap = 0.0;
        for (Entity summon : summons) {
            double share = overlaps(boss, summon);
            if (share >= RIDING_ENTER && share > bestOverlap) {
                bestOverlap = share;
                best = summon;
            }
        }
        ridden = best;
        if (best != null) {
            riddenSeenAt = System.currentTimeMillis();
        }
    }

    /**
     * The body a summon's label belongs to.
     *
     * <p>Three tries, most trustworthy first: the body spawned immediately before its label, which held
     * for every correct binding seen in the fight; the body wearing the coat that name implies; the
     * nearest wolf.
     */
    private static Entity bind(Entity label) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        Entity adjacent = level.getEntity(label.getId() - 1);
        if (adjacent instanceof Wolf wolf && variantOf(wolf) != null) {
            return wolf;
        }
        String expected = expectedVariantOf(label);
        Entity byVariant = null;
        Entity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        AABB box = label.getBoundingBox().inflate(BIND_REACH, BIND_REACH, BIND_REACH);
        for (Entity candidate : level.getEntities(label, box)) {
            if (!(candidate instanceof Wolf wolf)) {
                continue;
            }
            double distance = candidate.distanceToSqr(label);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = wolf;
            }
            if (byVariant == null && expected != null && expected.equals(variantOf(wolf))) {
                byVariant = wolf;
            }
        }
        return byVariant != null ? byVariant : nearest;
    }

    /** Whether an entity is the boss's own label. */
    private static boolean isBossLabel(Entity entity) {
        return labelText(entity) != null && labelText(entity).contains(BOSS_NAME);
    }

    /** Whether an entity is one of the four summon labels. */
    private static boolean isSummonLabel(Entity entity) {
        String text = labelText(entity);
        if (text == null) {
            return false;
        }
        for (String name : SUMMON_VARIANTS.keySet()) {
            if (text.contains(name)) {
                return true;
            }
        }
        return false;
    }

    /** A label stand's colour-stripped text, or null when the entity is not a named stand. */
    private static String labelText(Entity entity) {
        if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()) {
            return null;
        }
        return ChatText.formatted(stand.getCustomName()).replaceAll("\u00A7.", "");
    }

    /** The coat a summon label implies, or null. */
    private static String expectedVariantOf(Entity label) {
        String text = labelText(label);
        if (text == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : SUMMON_VARIANTS.entrySet()) {
            if (text.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    /** A wolf's coat as a registry key, or null when it cannot be read. */
    private static String variantOf(Wolf wolf) {
        try {
            Holder<WolfVariant> holder =
                    ((dev.skypocket.mixin.WolfVariantAccessor) wolf).sky$getVariant();
            ClientLevel level = Minecraft.getInstance().level;
            if (holder == null || level == null) {
                return null;
            }
            net.minecraft.resources.Identifier key = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.WOLF_VARIANT)
                    .getKey(holder.value());
            return key == null ? null : key.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Health of a living entity, or 0 for anything else. */
    private static float healthOf(Entity entity) {
        return entity instanceof LivingEntity living ? living.getHealth() : 0f;
    }

    /** Overlap volume as a fraction of the smaller box; 0 when they do not touch. */
    static double overlaps(Entity a, Entity b) {
        AABB boxA = a.getBoundingBox();
        AABB boxB = b.getBoundingBox();
        double x = Math.min(boxA.maxX, boxB.maxX) - Math.max(boxA.minX, boxB.minX);
        double y = Math.min(boxA.maxY, boxB.maxY) - Math.max(boxA.minY, boxB.minY);
        double z = Math.min(boxA.maxZ, boxB.maxZ) - Math.max(boxA.minZ, boxB.minZ);
        if (x <= 0 || y <= 0 || z <= 0) {
            return 0.0;
        }
        double smaller = Math.min(volume(boxA), volume(boxB));
        return smaller <= 0 ? 0.0 : (x * y * z) / smaller;
    }

    private static double volume(AABB box) {
        return (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
    }

    /**
     * Whether an entity's rendering should be skipped.
     *
     * <p>Hides every summon except the ridden one, and all four once the boss stops riding. A summon at
     * zero health goes too - it stays in the world with its label reading {@code 0/8M}, which is noise
     * once it stops fighting.
     *
     * <p>The boss is never hidden: it is the thing being marked.
     */
    public static boolean shouldHide(Entity entity) {
        if (entity == null || boss == null) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperHideSummons) {
            return false;
        }
        if (entity == boss) {
            return false;
        }
        if (!summons.contains(entity)) {
            return false;
        }
        return ridden == null || entity != ridden;
    }

    /**
     * Whether an entity's floating label should be blanked.
     *
     * <p>The label is a separate armour stand, so hiding the wolf body alone left its name floating in
     * mid-air. Both are hidden together, and only for summons whose body is being hidden - the ridden
     * one keeps its name so the fight stays readable.
     */
    public static boolean shouldHideLabel(Entity entity) {
        if (entity == null || (summonLabels.isEmpty() && summonOwnerStands.isEmpty())) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperHideSummons) {
            return false;
        }
        // An owner line is shared by every summon of the fight, so it cannot say which wolf it belongs
        // to - it is hidden while any summon is, and shown only when all four are, which is the phase
        // where the boss fights alone.
        if (summonOwnerStands.contains(entity)) {
            return ridden != null || summons.size() > 1;
        }
        for (Map.Entry<Entity, Entity> entry : summonLabels.entrySet()) {
            if (entry.getValue() != entity) {
                continue;
            }
            return ridden == null || entry.getKey() != ridden;
        }
        return false;
    }

    /** The bosses this module is tracking, for the marker renderer. */
    public static List<Entity> bosses() {
        return boss == null ? List.of() : List.of(boss);
    }

    /** Clears the locked boss and everything derived from it. */
    private static void releaseBoss() {
        boss = null;
        ridden = null;
        clearSummons();
    }

    private static void clearSummons() {
        summons.clear();
        summonLabels.clear();
        summonOwnerStands.clear();
        ridden = null;
    }

    /** Clears all state. */
    public static void reset() {
        releaseBoss();
    }
}
