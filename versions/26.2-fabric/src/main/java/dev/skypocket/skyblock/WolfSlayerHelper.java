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
 * Tracks every Packmaster T5 boss in the area and works out which summon each is riding.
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
 * <p>Every other way of finding a boss is positional and therefore flickers. Matching a label to the
 * nearest qualifying mob picked up whichever of them happened to be closest that tick, which marked
 * the wrong entities - including the label stand itself, which is a {@code LivingEntity} too. The coat
 * does not move, so a boss is found once and then only followed.
 *
 * <h2>Several fights at once, without grouping them</h2>
 *
 * <p>Two players commonly fight a T5 at the same time, and an earlier version held a single boss
 * pointer - whichever was found first took the module and the other player's summons were never hidden.
 * So bosses are a list now.
 *
 * <p>What is <em>not</em> done is grouping: pairing each boss with its four wolves. That pairing is
 * the unreliable part - the wolves move, and with several fights overlapping, a wolf can be assigned to
 * the wrong one and then whole groups are handled incorrectly. Instead each summon is judged against
 * the boss nearest to <em>it</em> when deciding whether it is ridden. A nearest-neighbour comparison
 * cannot put a wolf in a fight it is not part of, and nothing has to be stored or kept in sync.
 *
 * <p>That does mean one boss can be marked against another player's wolf if they overlap almost
 * exactly. The entry threshold is therefore strict ({@link #RIDING_ENTER}) - a near-exact stack, which
 * only happens when the boss really did take that wolf over.
 *
 * <h2>Everything is measured from the bosses, not the player</h2>
 *
 * <p>An earlier version scanned around the player, so every query stopped working the moment the player
 * walked away from the fight - the summons stayed visible at range and hid again on approach. Once a
 * boss is known, its boxes are taken from it; the player's position only ever matters for the initial
 * discovery.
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
     * <p>The boss walks onto the wolf it takes over, so the boxes end up nearly coincident: for two
     * 0.6-wide boxes, a tenth of offset is 69%, 0.13 is 61%, a fifth 44%.
     *
     * <p>Above 0.50 because several fights happen at once: two entities merely standing near each
     * other overlap by half, and accepting that let one player's boss be read as riding another
     * player's wolf.
     *
     * <p>Below 0.70 because the pair is never quite still. The boss settles onto the wolf over a moment
     * rather than arriving exactly on it, and a stopped-by-measurement threshold rejected real riding
     * in play; 0.60 is what the two pressures leave room for. The release path tolerates the remainder
     * with {@link #RIDING_GRACE_MS}, so only entry has to be this picky.
     */
    private static final double RIDING_ENTER = 0.60;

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

    /** How far to look for a summon's body from its label. */
    private static final double BIND_REACH = 2.0;

    /** How far around the boss to look for its summons. Measured from the boss, not the player. */
    private static final double SUMMON_REACH = 16.0;

    /** How far around the player to look when there is no boss yet. */
    private static final double DISCOVERY_REACH = 32.0;

    /** How long to keep a boss after its label was last seen, in milliseconds. */
    private static final long BOSS_TIMEOUT_MS = 10_000L;

    /**
     * Every boss currently in the area.
     *
     * <p>A list, not a single pointer: two players commonly fight a T5 at the same time, and one
     * pointer meant whichever boss was found first took the whole module - the other player's summons
     * were never hidden. Nothing is grouped, because grouping needs a pairing between a boss and its
     * wolves and that pairing is exactly what goes wrong when they stand close; each summon is instead
     * judged against its nearest boss, which is a comparison that cannot assign it to the wrong fight.
     */
    private static final List<Wolf> bosses = new ArrayList<>(2);

    /** When each boss's label was last seen, for the keepalive. Keyed by the wolf. */
    private static final Map<Entity, Long> bossSeenAt = new HashMap<>(4);

    /**
     * The summon each boss is riding, keyed by that boss.
     *
     * <p>Per boss rather than global: the ridden wolf belongs to one fight, and asking globally which
     * single wolf is ridden would hide every other fight's wolf as soon as one boss took one over.
     */
    private static final Map<Entity, Entity> riddenBy = new HashMap<>(4);

    /** When each ridden wolf last still overlapped, for the grace period. */
    private static final Map<Entity, Long> riddenSeenAt = new HashMap<>(4);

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

        dropDeadBosses();
        if (mc.player != null) {
            discoverBosses(level, mc.player);
        }
        keepalive(level);

        if (bosses.isEmpty()) {
            clearSummons();
            return;
        }
        refreshSummons(level);
        updateRiding();
    }

    /** Forgets any boss that has left the fight. */
    private static void dropDeadBosses() {
        bosses.removeIf(boss -> {
            boolean gone = isGone(boss);
            if (gone) {
                bossSeenAt.remove(boss);
                riddenBy.remove(boss);
                riddenSeenAt.remove(boss);
            }
            return gone;
        });
    }

    /**
     * Re-locks every boss whose label is around.
     *
     * <p>Re-run every tick rather than once: a boss that was killed comes back - a cocooned one six
     * seconds later, in the same place - and the replacement is a different entity. Refreshing the list
     * from what is actually present means such a boss returns without any special handling.
     */
    private static void discoverBosses(ClientLevel level, Entity player) {
        AABB area = player.getBoundingBox().inflate(DISCOVERY_REACH);
        List<Wolf> found = new ArrayList<>(2);
        for (Entity label : level.getEntities(player, area, WolfSlayerHelper::isBossLabel)) {
            Wolf boss = bossNear(level, label);
            if (boss != null && !found.contains(boss)) {
                found.add(boss);
            }
        }
        for (Wolf boss : found) {
            if (!bosses.contains(boss)) {
                LOGGER.info("boss locked: id={} variant={}", boss.getId(), BOSS_VARIANT);
            }
            if (!bossSeenAt.containsKey(boss)) {
                bossSeenAt.put(boss, System.currentTimeMillis());
            }
        }
        bosses.clear();
        bosses.addAll(found);
    }

    /** Refreshes the keepalive for bosses whose label is still being sent, and drops the rest. */
    private static void keepalive(ClientLevel level) {
        long now = System.currentTimeMillis();
        for (Wolf boss : new ArrayList<>(bosses)) {
            if (hasBossLabelNear(level, boss)) {
                bossSeenAt.put(boss, now);
                continue;
            }
            Long seen = bossSeenAt.get(boss);
            if (seen == null || now - seen > BOSS_TIMEOUT_MS) {
                bosses.remove(boss);
                bossSeenAt.remove(boss);
                riddenBy.remove(boss);
                riddenSeenAt.remove(boss);
            }
        }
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

    /** Whether a boss's own label is still within reach of it. */
    private static boolean hasBossLabelNear(ClientLevel level, Entity boss) {
        AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
        for (Entity entity : level.getEntities(boss, area, WolfSlayerHelper::isBossLabel)) {
            return true;
        }
        return false;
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

    /**
     * Rebuilds the summon list around every boss.
     *
     * <p>One flat list rather than a list per boss: a summon is judged against its nearest boss when
     * deciding whether it is ridden, so nothing here has to decide which fight it belongs to - that
     * decision is made per comparison instead, where it cannot be wrong for longer than a tick.
     */
    private static void refreshSummons(ClientLevel level) {
        summons.clear();
        summonLabels.clear();
        summonOwnerStands.clear();
        for (Wolf boss : bosses) {
            AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
            for (Entity entity : level.getEntities(boss, area, WolfSlayerHelper::isSummonLabel)) {
                Entity body = bind(entity);
                if (!(body instanceof Wolf) || summons.contains(body)) {
                    continue;
                }
                summons.add(body);
                summonLabels.put(body, entity);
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
     * Decides, per boss, which summon it is riding.
     *
     * <p>Each summon is only ever compared against the boss nearest to it. That is the whole reason
     * nothing is grouped: with several fights at once, "is any boss overlapping this wolf" lets one
     * player's boss vouch for another player's wolf, while asking only its nearest boss does not - and
     * a nearest-neighbour comparison cannot assign a wolf to a fight it is not part of.
     *
     * <p>Hysteresis and the grace period work as before, but per boss: entering uses
     * {@link #RIDING_ENTER}, leaving {@link #RIDING_EXIT}, and a lock survives
     * {@link #RIDING_GRACE_MS} of lost overlap so a wolf running past the boss is not dropped.
     */
    private static void updateRiding() {
        long now = System.currentTimeMillis();
        for (Wolf boss : bosses) {
            Entity current = riddenBy.get(boss);
            if (current != null) {
                if (!summons.contains(current) || healthOf(current) <= 0f) {
                    riddenBy.remove(boss);
                } else if (overlaps(boss, current) >= RIDING_EXIT) {
                    riddenSeenAt.put(boss, now);
                } else {
                    Long seen = riddenSeenAt.get(boss);
                    if (seen == null || now - seen > RIDING_GRACE_MS) {
                        riddenBy.remove(boss);
                    }
                }
                continue;
            }
            Entity best = null;
            double bestShare = 0.0;
            for (Entity summon : summons) {
                if (nearestBoss(summon) != boss) {
                    continue;      // belongs to another fight
                }
                double share = overlaps(boss, summon);
                if (share >= RIDING_ENTER && share > bestShare) {
                    bestShare = share;
                    best = summon;
                }
            }
            if (best != null) {
                riddenBy.put(boss, best);
                riddenSeenAt.put(boss, now);
            }
        }
    }

    /** The boss nearest a summon, or null when there are none. */
    private static Wolf nearestBoss(Entity summon) {
        Wolf best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Wolf boss : bosses) {
            double distance = boss.distanceToSqr(summon);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = boss;
            }
        }
        return best;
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
        if (entity == null || bosses.isEmpty() || !summons.contains(entity)) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperHideSummons) {
            return false;
        }
        // The boss is never hidden - it is the thing being followed, and a marker is drawn on it.
        if (bosses.contains(entity)) {
            return false;
        }
        // Hidden unless some boss is riding it. Checked against the ridden map rather than a single
        // value: with several fights each boss rides its own wolf, and those all have to stay visible.
        return !riddenBy.containsValue(entity);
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
        // to - it is hidden while any summon is, and shown only when all are visible.
        if (summonOwnerStands.contains(entity)) {
            return !riddenBy.isEmpty() || summons.size() > 1;
        }
        for (Map.Entry<Entity, Entity> entry : summonLabels.entrySet()) {
            if (entry.getValue() != entity) {
                continue;
            }
            return !riddenBy.containsValue(entry.getKey());
        }
        return false;
    }

    /** The bosses this module is tracking, for the marker renderer. */
    public static List<Entity> markedBosses() {
        return bosses.isEmpty() ? List.of() : new ArrayList<>(bosses);
    }

    /** Clears the locked boss and everything derived from it. */
    private static void releaseBoss() {
        bosses.clear();
        bossSeenAt.clear();
        riddenBy.clear();
        riddenSeenAt.clear();
        clearSummons();
    }

    private static void clearSummons() {
        summons.clear();
        summonLabels.clear();
        summonOwnerStands.clear();
        riddenBy.clear();
        riddenSeenAt.clear();
    }

    /** Clears all state. */
    public static void reset() {
        releaseBoss();
    }
}
