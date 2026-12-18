package dev.skypocket.skyblock.slayer;

import dev.skypocket.net.ClientSession;
import dev.skypocket.chat.ChatText;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Tracks every Packmaster T5 fight in the area and hides the summons the boss is not riding.
 *
 * <h2>The fight</h2>
 *
 * <p>The boss summons four wolves - Warrior, Ranger, Howling, Explosive - and hides by taking one of
 * them over: its entity and hitbox stay where they are, overlapping the wolf, and only the drawing
 * stops. Killing that wolf frees it until its health falls to the next threshold, when the summons are
 * restored and it takes another. In the last third it stops riding and fights beside them.
 *
 * <h2>The coat is the identity</h2>
 *
 * <p>Every combatant wears a distinct vanilla wolf variant, which is what this module keys on:
 *
 * <pre>
 * Boss       minecraft:snowy
 * Warrior    minecraft:striped
 * Ranger     minecraft:rusty
 * Howling    minecraft:spotted
 * Explosive  minecraft:black
 * </pre>
 *
 * <p>The spawn-area wolves wear {@code ashen} and {@code pale}; those two are the reason the table is
 * a whitelist. Anything not in it is not part of a fight and is ignored, which is safer than listing
 * what to exclude.
 *
 * <p>The coat is also positional-proof. Matching a label to the nearest qualifying mob picked up
 * whichever of them happened to be closest that tick, which marked the wrong entities - including the
 * label stand itself, which is a {@code LivingEntity} too.
 *
 * <h2>Every label is bound to a body, once</h2>
 *
 * <p>A stand is bound to its wolf when the pairing is unambiguous, and the pairing is then kept. It was
 * re-derived every tick at first, which broke whenever a fast wolf outran its label: the stands trail
 * behind a moving mob, and on a laggy server by more than the search window. Since the binding had to
 * be right to hide anything, losing it meant the label reappeared for as long as the offset lasted.
 * Bound once, an offset no longer matters.
 *
 * <p>Binding is refused rather than guessed when two candidates are in reach, and a refused binding is
 * simply retried next tick. That asymmetry is deliberate: a missing binding leaves the label visible
 * for a moment, while a wrong one is cached and stays wrong.
 *
 * <h2>Several fights at once, without grouping them</h2>
 *
 * <p>Two players commonly fight a T5 at the same time, and an earlier version held a single boss
 * pointer - whichever was found first took the module and the other player's summons were never hidden.
 * So bosses are a list now.
 *
 * <p>What is <em>not</em> done is grouping: pairing each boss with its four wolves. That pairing is the
 * unreliable part, and a wolf assigned to the wrong fight takes its whole group's handling with it.
 * Each summon is instead judged against the boss nearest to it, held for
 * {@link #OWNERSHIP_HOLD_MS} so the two do not trade it back and forth. A nearest-neighbour comparison
 * cannot put a wolf in a fight it is not part of.
 *
 * <h2>Everything is measured from the bosses, not the player</h2>
 *
 * <p>An earlier version scanned around the player, so every query stopped working the moment the player
 * walked away - the summons stayed visible at range and hid again on approach. Once a boss is known, its
 * boxes are taken from it; the player's position only ever matters for the initial discovery.
 */
public final class WolfSlayerHelper implements ClientSession.SessionScoped {

    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("wolfHelper");

    /** What each combatant's coat means. The spawn-area coats are absent on purpose - see the class doc. */
    private enum Role {
        BOSS("Packmaster Soul"),
        WARRIOR("Warrior Wolf"),
        RANGER("Ranger Wolf"),
        HOWLING("Howling Wolf"),
        EXPLOSIVE("Explosive Wolf");

        private final String label;

        Role(String label) {
            this.label = label;
        }
    }

    /** Coat to role. One table, read in both directions so the two can never disagree. */
    private static final Map<String, Role> BY_VARIANT = Map.of(
            "minecraft:snowy", Role.BOSS,
            "minecraft:striped", Role.WARRIOR,
            "minecraft:rusty", Role.RANGER,
            "minecraft:spotted", Role.HOWLING,
            "minecraft:black", Role.EXPLOSIVE);

    /** The {@code "<name>'s SLAYER BOSS"} line every combatant carries a copy of. */
    private static final Pattern OWNER_LINE = Pattern.compile("^.+?'s SLAYER BOSS$");

    /**
     * Overlap needed to conclude the boss is riding a summon, as a fraction of the smaller box.
     *
     * <p>The boss walks onto the wolf it takes over, so the boxes end up nearly coincident: for two
     * 0.6-wide boxes, a tenth of offset is 69%, 0.13 is 61%, a fifth 44%.
     *
     * <p>Above 0.50 because several fights happen at once: two entities merely standing near each other
     * overlap by half. Below 0.70 because the boss settles onto its wolf over a moment rather than
     * arriving exactly on it, and a stopped-by-measurement threshold rejected real riding in play.
     */
    private static final double RIDING_ENTER = 0.60;

    /**
     * Overlap below which riding is considered over.
     *
     * <p>Deliberately lower than {@link #RIDING_ENTER}: with a single threshold, a boss hovering at
     * exactly the boundary would start and stop riding between ticks, and the hidden set would flicker.
     */
    private static final double RIDING_EXIT = 0.35;

    /**
     * How long a riding lock survives after the overlap disappears, in milliseconds.
     *
     * <p>The ridden wolf keeps moving, and at speed it can leave the boss's box for a tick or two before
     * coming back - releasing on the first frame without overlap hid the very wolf the player is
     * chasing.
     */
    private static final long RIDING_GRACE_MS = 1_500L;

    /**
     * How long a summon keeps the boss it was assigned to, in milliseconds.
     *
     * <p>Ownership is a nearest-neighbour query, and two bosses close together would otherwise trade the
     * same wolf every few ticks - each swap re-evaluating which owner hides it. Holding for a moment
     * costs nothing: the assignment only has to be right, not current.
     */
    private static final long OWNERSHIP_HOLD_MS = 2_000L;

    /**
     * How far around a snowy wolf to look for its name line.
     *
     * <p>Wider horizontally than the binding window on purpose: this runs before anything is bound, so
     * there is no known stand to measure from, and a false negative here drops the whole fight. A false
     * positive cannot happen from range alone - the text still has to say {@code Packmaster Soul}.
     */
    private static final double BOSS_LABEL_REACH = 2.0;

    /** Upward reach for the boss's name line. The label sits above the body, so only upward is searched. */
    private static final double BOSS_LABEL_REACH_UP = 3.0;

    /** How far around a label to look for its body, in blocks. */
    private static final double BIND_REACH = 2.0;

    /**
     * How far above a name stand to look for its owner line, in blocks.
     *
     * <p>Measured from the top of the name stand and only upward: the owner line sits directly above it,
     * so searching downward would reach into the wolf and, in a crowded area, into a neighbouring
     * fight's stands.
     */
    private static final double OWNER_REACH_UP = 1.5;

    /** Horizontal reach when hunting for an owner line. */
    private static final double OWNER_REACH_SIDE = 1.0;

    /** How far around a boss to look for its summons. */
    private static final double SUMMON_REACH = 16.0;

    /** How far around the player to look when there is no boss yet. */
    private static final double DISCOVERY_REACH = 32.0;

    /** How long to keep a boss after its label was last seen, in milliseconds. */
    private static final long BOSS_TIMEOUT_MS = 10_000L;

    /**
     * Wolves confirmed as a boss by their name line.
     *
     * <p>Kept apart from {@link #bosses} on purpose. That list is rebuilt from what is in reach every
     * scan, so a boss whose name line drifts out of the window - a moving wolf, a lagging server - drops
     * out and comes back a tick later. Re-running the name-line check each time made the boss flicker
     * out of tracking, and announced it as newly locked on every return.
     *
     * <p>Confirmation is therefore sticky: once a snowy wolf has been shown to carry a
     * {@code Packmaster Soul} line, it stays the boss until the entity goes away.
     */
    private static final Set<Wolf> verifiedBosses = new HashSet<>(4);

    /** Every boss currently in the area. */
    private static final List<Wolf> bosses = new ArrayList<>(2);

    /** When each boss's label was last seen, for the keepalive. */
    private static final Map<Entity, Long> bossSeenAt = new HashMap<>(4);

    /** The summon each boss is riding. */
    private static final Map<Entity, Entity> riddenBy = new HashMap<>(4);

    /** When each ridden wolf last still overlapped, for the grace period. */
    private static final Map<Entity, Long> riddenSeenAt = new HashMap<>(4);

    /** The boss each summon was assigned to, and when that was decided. */
    private static final Map<Entity, Entity> ownership = new HashMap<>(8);
    private static final Map<Entity, Long> ownershipAt = new HashMap<>(8);

    /**
     * A summon's two labels: the line carrying its name and health, and the owner line above it.
     *
     * <p>The owner line is nullable and filled in later: it is found from the name stand rather than
     * the wolf, because the two stands are adjacent and the wolf may be moving.
     */
    private record Labels(Entity name, Entity owner) {
        Labels withOwner(Entity found) {
            return new Labels(name, found);
        }
    }

    /** Body to its labels. The stand side of the same pairing is {@link #standToWolf}. */
    private static final Map<Entity, Labels> wolfToStands = new HashMap<>(8);

    /** Stand to the body it labels, covering both the name line and the owner line. */
    private static final Map<Entity, Entity> standToWolf = new HashMap<>(16);

    /** The summons found this scan, rebuilt by {@link #rebuildSummons()}. */
    private static final List<Entity> summons = new ArrayList<>(8);
    private static final WolfSlayerHelper INSTANCE = new WolfSlayerHelper();

    private WolfSlayerHelper() {
    }

    public static void init() {
        ClientSession.register(INSTANCE);
    }

    @Override
    public void resetSession() {
        reset();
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

        dropRemoved();
        discoverBosses(level, mc.player);
        keepalive(level);

        if (bosses.isEmpty()) {
            return;
        }
        bindLabels(level);
        attachOwnerLines(level);
        rebuildSummons();
        updateOwnership();
        updateRiding();
    }

    /** Forgets binds and bosses whose entity is gone. */
    private static void dropRemoved() {
        bosses.removeIf(WolfSlayerHelper::isGone);
        verifiedBosses.removeIf(WolfSlayerHelper::isGone);
        bossSeenAt.keySet().removeIf(WolfSlayerHelper::isGone);
        riddenBy.keySet().removeIf(WolfSlayerHelper::isGone);
        riddenSeenAt.keySet().removeIf(WolfSlayerHelper::isGone);
        // A wolf that left takes its labels with it: they are keyed by it and would otherwise be
        // retried forever against a body that no longer exists.
        wolfToStands.keySet().removeIf(WolfSlayerHelper::isGone);
        standToWolf.keySet().removeIf(WolfSlayerHelper::isGone);
        ownership.keySet().removeIf(WolfSlayerHelper::isGone);
        ownershipAt.keySet().removeIf(WolfSlayerHelper::isGone);
    }

    /**
     * Finds the bosses around the player.
     *
     * <p>Driven by the wolves rather than by their labels: the coat identifies a combatant on its own,
     * and walking the wolves means a fight that walks into view is picked up without waiting for its
     * labels to be in a particular place.
     */
    private static void discoverBosses(ClientLevel level, Entity player) {
        if (player == null) {
            return;
        }
        AABB area = player.getBoundingBox().inflate(DISCOVERY_REACH);
        List<Wolf> found = new ArrayList<>(2);
        for (Entity entity : level.getEntities(player, area, WolfSlayerHelper::isWolf)) {
            Wolf wolf = (Wolf) entity;
            if (roleOf(wolf) != Role.BOSS || found.contains(wolf)) {
                continue;
            }
            if (!verifiedBosses.contains(wolf) && !isRealBoss(level, wolf)) {
                continue;
            }
            // `add` returns true only the first time, which is exactly when this boss was confirmed.
            // Keying the announcement off `bosses` instead made it fire again every time that list was
            // rebuilt - and it is rebuilt from what is in reach, so a name line drifting out of the
            // window emptied it and the next scan announced the same boss over again.
            if (verifiedBosses.add(wolf)) {
                LOGGER.info("boss locked: id={} variant={}", wolf.getId(), variantOf(wolf));
            }
            bossSeenAt.putIfAbsent(wolf, System.currentTimeMillis());
            found.add(wolf);
        }
        bosses.clear();
        bosses.addAll(found);
    }

    /**
     * Whether a snowy wolf is the fight's boss rather than a miniboss.
     *
     * <p>The coat alone cannot say: the Sven minibosses wear {@code snowy} too, and so does everything
     * else the fight spawns. Three of them have been seen - {@code Follower Soul} at 3M,
     * {@code Primal Soul} at 10M, and the boss itself - so accepting every snowy wolf marked a miniboss
     * as the boss, which is what put a marker over one.
     *
     * <p>Health cannot separate them either, which was the first thing tried: {@code getMaxHealth} is a
     * constant 1024 for every one of them (the server does not sync it), and {@code getHealth} reads the
     * same placeholder until the entity is first hit - so at the moment a boss appears, boss and
     * miniboss are indistinguishable by numbers, and later a boss worn down to 10M would look exactly
     * like a Primal Soul.
     *
     * <p>What does separate them is the name line: only the boss's says {@code Packmaster Soul}. It is
     * also the one line that has to be there - the boss is unreadable without it, since the module
     * follows it - so requiring it cannot lock out a real fight.
     */
    private static boolean isRealBoss(ClientLevel level, Wolf wolf) {
        AABB box = wolf.getBoundingBox().inflate(BOSS_LABEL_REACH, BOSS_LABEL_REACH_UP, BOSS_LABEL_REACH);
        for (Entity stand : level.getEntities(wolf, box, e -> e instanceof ArmorStand)) {
            if (roleOfText(labelText(stand)) == Role.BOSS) {
                return true;
            }
        }
        return false;
    }

    /** Refreshes the keepalive for bosses still labelled, and drops the rest. */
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
     * Whether a boss is no longer part of the fight.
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

    /**
     * Binds every unbound label to its body.
     *
     * <p>Only unbound ones are visited. A binding that exists is never reconsidered - re-deciding is
     * what made the pairing flicker before - and the only way out is the entity going away, handled by
     * {@link #dropRemoved()}.
     */
    private static void bindLabels(ClientLevel level) {
        for (Wolf boss : bosses) {
            AABB area = boss.getBoundingBox().inflate(SUMMON_REACH);
            for (Entity stand : level.getEntities(boss, area, WolfSlayerHelper::isCombatLabel)) {
                if (standToWolf.containsKey(stand)) {
                    continue;
                }
                Role expected = roleOfText(labelText(stand));
                if (expected == null) {
                    continue;
                }
                Wolf body = resolveBody(level, stand, expected);
                if (body == null) {
                    continue;      // ambiguous or not here yet; retried next tick
                }
                bind(stand, body);
            }
        }
    }

    /**
     * The body a label belongs to, or null when that cannot be decided.
     *
     * <p>Two ways, most reliable first:
     *
     * <ol>
     *   <li><b>Adjacent id.</b> A summon and its label are spawned together, so the body is almost
     *       always {@code standId - 1} - forty out of forty correct bindings in testing followed that.
     *       It does not depend on either being still.
     *   <li><b>Coat.</b> The label names a role, the role names a coat, and only one unbound wolf
     *       wears it. This is what catches a label whose body was loaded separately.
     * </ol>
     *
     * <p>No geometric fallback: picking the nearest wolf is how a label ends up attached to the wrong
     * fight's wolf in a crowded area, and a wrong binding is cached. Returning null costs one tick.
     */
    private static Wolf resolveBody(ClientLevel level, Entity stand, Role expected) {
        Entity adjacent = level.getEntity(stand.getId() - 1);
        if (adjacent instanceof Wolf wolf
                && roleOf(wolf) == expected
                && !wolfToStands.containsKey(wolf)) {
            return wolf;
        }
        String coat = coatOf(expected);
        Wolf best = null;
        double bestDistance = Double.MAX_VALUE;
        AABB box = stand.getBoundingBox().inflate(BIND_REACH, BIND_REACH, BIND_REACH);
        for (Entity candidate : level.getEntities(stand, box, WolfSlayerHelper::isWolf)) {
            Wolf wolf = (Wolf) candidate;
            if (roleOf(wolf) != expected || wolfToStands.containsKey(wolf)) {
                continue;
            }
            double distance = candidate.distanceToSqr(stand);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = wolf;
            }
        }
        // One candidate or none. Several of the same coat in reach means the label could belong to
        // either, and guessing is what this avoids.
        return best;
    }

    /** Records a stand-body pairing in both directions, and looks for the owner line. */
    private static void bind(Entity stand, Wolf body) {
        standToWolf.put(stand, body);
        Labels existing = wolfToStands.get(body);
        if (existing == null) {
            wolfToStands.put(body, new Labels(stand, null));
        } else if (existing.owner == null) {
            // The body already had a name line; this stand is the owner line for it.
            wolfToStands.put(body, existing.withOwner(stand));
        }
    }

    /**
     * Attaches owner lines to their summon.
     *
     * <p>Found from the name stand, not the wolf: the two stands are adjacent and the wolf below them
     * may be moving. The window only reaches upward, because the owner line sits above the name line and
     * a downward search would reach the wolf - or, in a crowded area, another fight's stands.
     *
     * <p>Exactly one candidate is required. Several owner lines in reach means the pairing cannot be
     * decided, and they are left visible rather than guessed at - hiding is what a binding is for, and
     * the wrong one would hide the boss's own owner line.
     */
    private static void attachOwnerLines(ClientLevel level) {
        for (Map.Entry<Entity, Labels> entry : new ArrayList<>(wolfToStands.entrySet())) {
            Labels labels = entry.getValue();
            if (labels.owner != null && !labels.owner.isRemoved()) {
                continue;
            }
            AABB name = labels.name.getBoundingBox();
            AABB window = new AABB(
                    name.minX - OWNER_REACH_SIDE, name.minY, name.minZ - OWNER_REACH_SIDE,
                    name.maxX + OWNER_REACH_SIDE, name.maxY + OWNER_REACH_UP, name.maxZ + OWNER_REACH_SIDE);
            List<Entity> candidates = new ArrayList<>(1);
            for (Entity near : level.getEntities(labels.name, window, WolfSlayerHelper::isOwnerLine)) {
                if (!standToWolf.containsKey(near)) {
                    candidates.add(near);
                }
            }
            if (candidates.size() == 1) {
                Entity owner = candidates.get(0);
                standToWolf.put(owner, entry.getKey());
                wolfToStands.put(entry.getKey(), labels.withOwner(owner));
            }
        }
    }

    /** Assigns each summon to the boss nearest it, holding the decision for a moment. */
    private static void updateOwnership() {
        long now = System.currentTimeMillis();
        for (Entity summon : summons) {
            Entity held = ownership.get(summon);
            Long decidedAt = ownershipAt.get(summon);
            if (held != null && !isGone(held) && decidedAt != null
                    && now - decidedAt < OWNERSHIP_HOLD_MS) {
                continue;
            }
            Wolf best = nearestBoss(summon);
            if (best == null) {
                ownership.remove(summon);
                ownershipAt.remove(summon);
                continue;
            }
            if (held != best) {
                ownership.put(summon, best);
                ownershipAt.put(summon, now);
            }
        }
    }

    /**
     * Decides, per boss, which summon it is riding.
     *
     * <p>Each summon is only compared against the boss it was assigned to. That is the whole reason
     * nothing is grouped: with several fights at once, "is any boss overlapping this wolf" lets one
     * player's boss vouch for another player's wolf.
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
                if (isGone(current)) {
                    riddenBy.remove(boss);
                    riddenSeenAt.remove(boss);
                } else if (overlaps(boss, current) >= RIDING_EXIT) {
                    riddenSeenAt.put(boss, now);
                } else {
                    Long seen = riddenSeenAt.get(boss);
                    if (seen == null || now - seen > RIDING_GRACE_MS) {
                        riddenBy.remove(boss);
                        riddenSeenAt.remove(boss);
                    }
                }
                continue;
            }
            Entity best = null;
            double bestShare = 0.0;
            for (Entity summon : summons) {
                if (ownership.get(summon) != boss) {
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
     * The bound summons - the wolves whose coat names one of the four.
     *
     * <p>Rebuilt once per scan into {@link #summons}, because ownership and riding both walk it and
     * each lookup hits the registry for a coat otherwise.
     */
    private static void rebuildSummons() {
        summons.clear();
        for (Entity wolf : wolfToStands.keySet()) {
            Role role = roleOf(wolf);
            if (role != null && role != Role.BOSS) {
                summons.add(wolf);
            }
        }
    }

    /**
     * Whether an entity's rendering should be skipped.
     *
     * <p>Hides every summon except the one its boss is riding, and all four once the boss stops riding.
     * A summon at zero health goes too - it stays in the world with its label reading {@code 0/8M},
     * which is noise once it stops fighting.
     *
     * <p>The boss is never hidden: it is the thing being marked.
     */
    public static boolean shouldHide(Entity entity) {
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperHideSummons) {
            return false;
        }
        Role role = roleOf(entity);
        if (role == null || role == Role.BOSS) {
            return false;
        }
        if (!ownership.containsKey(entity)) {
            return false;          // not known to be part of a fight yet
        }
        return !riddenBy.containsValue(entity);
    }

    /**
     * Whether a label should be blanked.
     *
     * <p>Decided by the body it is bound to, so the name line and the owner line disappear together and
     * exactly when their wolf does.
     *
     * <p>An unbound owner line falls back to the line beneath it: a summon's owner line sits directly
     * above that summon's name line, while the boss's sits above the boss's. Looking up what is below
     * therefore says whose it is without needing the binding - and when even that fails it stays
     * visible, because hiding the boss's own owner line is worse than leaving a summon's on screen.
     */
    public static boolean shouldHideLabel(Entity entity) {
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperHideSummons) {
            return false;
        }
        Entity bound = standToWolf.get(entity);
        if (bound != null) {
            return shouldHide(bound);
        }
        if (!isOwnerLine(entity)) {
            return false;
        }
        Role below = roleOfText(nameLineBelow(entity));
        return below != null && below != Role.BOSS;
    }

    /**
     * The text of the name line directly below an owner line, or null.
     *
     * <p>The layout is fixed: owner line, then name line, then the wolf. Only downward is searched, and
     * only far enough to reach the adjacent stand.
     */
    private static String nameLineBelow(Entity owner) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        AABB box = owner.getBoundingBox();
        AABB window = new AABB(
                box.minX - OWNER_REACH_SIDE, box.minY - OWNER_REACH_UP, box.minZ - OWNER_REACH_SIDE,
                box.maxX + OWNER_REACH_SIDE, box.maxY, box.maxZ + OWNER_REACH_SIDE);
        for (Entity near : level.getEntities(owner, window, WolfSlayerHelper::isCombatLabel)) {
            if (near != owner && roleOfText(labelText(near)) != null) {
                return labelText(near);
            }
        }
        return null;
    }

    /** The bosses this module is tracking, for the marker renderer. */
    public static List<Entity> markedBosses() {
        return bosses.isEmpty() ? List.of() : new ArrayList<>(bosses);
    }

    /** Whether an entity is a wolf this module can classify. */
    private static boolean isWolf(Entity entity) {
        return entity instanceof Wolf;
    }

    /** Whether an entity carries a label naming a combatant or an owner. */
    private static boolean isCombatLabel(Entity entity) {
        return roleOfText(labelText(entity)) != null || isOwnerLine(entity);
    }

    /** Whether an entity is a {@code "<name>'s SLAYER BOSS"} stand. */
    private static boolean isOwnerLine(Entity entity) {
        String text = labelText(entity);
        return text != null && OWNER_LINE.matcher(text.trim()).matches();
    }

    /** Whether an entity is the boss's own name line. */
    private static boolean isBossLabel(Entity entity) {
        return roleOfText(labelText(entity)) == Role.BOSS;
    }

    /** A label stand's colour-stripped text, or null when the entity is not a named stand. */
    private static String labelText(Entity entity) {
        if (!(entity instanceof ArmorStand stand) || !stand.hasCustomName()) {
            return null;
        }
        Component name = stand.getCustomName();
        if (name == null) {
            return null;
        }
        return ChatText.formatted(name).replaceAll("\u00A7.", "");
    }

    /** The role a label's text names, or null when it names none of them. */
    private static Role roleOfText(String text) {
        if (text == null) {
            return null;
        }
        for (Role role : Role.values()) {
            if (text.contains(role.label)) {
                return role;
            }
        }
        return null;
    }

    /** The role a wolf's coat implies, or null when the coat is not one of the five. */
    private static Role roleOf(Entity entity) {
        if (!(entity instanceof Wolf wolf)) {
            return null;
        }
        String coat = variantOf(wolf);
        return coat == null ? null : BY_VARIANT.get(coat);
    }

    /** The coat a role wears. */
    private static String coatOf(Role role) {
        for (Map.Entry<String, Role> entry : BY_VARIANT.entrySet()) {
            if (entry.getValue() == role) {
                return entry.getKey();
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
            Identifier key = level.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.WOLF_VARIANT)
                    .getKey(holder.value());
            return key == null ? null : key.toString();
        } catch (Exception e) {
            return null;
        }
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

    /** Clears all state. */
    public static void reset() {
        bosses.clear();
        verifiedBosses.clear();
        bossSeenAt.clear();
        riddenBy.clear();
        riddenSeenAt.clear();
        ownership.clear();
        ownershipAt.clear();
        wolfToStands.clear();
        standToWolf.clear();
        summons.clear();
    }
}
