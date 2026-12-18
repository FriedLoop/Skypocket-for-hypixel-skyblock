package dev.skypocket.skyblock.slayer;

import dev.skypocket.net.ClientSession;
import dev.skypocket.chat.ChatText;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tracks Hypixel slayer bosses and the floating text that names them.
 *
 * <h2>What the server actually sends</h2>
 *
 * <p>A slayer boss carries no name of its own. Its health bar is a separate invisible armour stand
 * spawned beside it, holding a multi-line custom name:
 *
 * <pre>
 * §cTarantula Broodfather §7Lv§4III
 * 1,234❤
 * 123 Hits                      (voidgloom only)
 * ASHEN                         (inferno only, the attunement)
 * </pre>
 *
 * <p>The two entities are bound together only by <em>where they are</em> - they are spawned on the same
 * tick, at the same spot.
 *
 * <h2>Why this does not use entity ids</h2>
 *
 * <p>The obvious approach is to assume the armour stand is {@code boss.id + 1}, which is true when the
 * server spawns them back to back. It stops being true the moment anything else is spawned between
 * them - a damage number, another player's nametag - and the offset silently lands on the wrong
 * entity. Worse, a lookup that fails once tends to fail permanently if it is only attempted on the
 * frame the boss appears.
 *
 * <p>So the association is rebuilt from geometry and spawn time instead: the nearest living,
 * non-armour-stand entity within a box one block tall around the stand, preferring one whose
 * {@code tickCount} matches (same spawn tick). Two candidates are remembered rather than one, so a
 * second entity drifting into range does not flip the association back and forth every frame.
 *
 * <p>The counterpart to that robustness is that this has to keep retrying: a stand's custom name is
 * not always present on the tick the entity arrives, so a one-shot check at spawn time is how a boss
 * ends up permanently unrecognised. {@link #scan} therefore looks at every armour stand each pass
 * rather than only those that were new.
 */
public final class SlayerNametagTracker implements ClientSession.SessionScoped {

    private static final dev.skypocket.SkyPocketLog LOGGER =
            dev.skypocket.SkyPocketLog.of("slayerNametag");


    /**
     * Boss names as they appear in the floating text.
     *
     * <p>Checked with {@code contains} on the colour-stripped line. These are the five slayer bosses;
     * minibosses and demons are deliberately absent, because this feature does not redraw them.
     */
    private static final List<String> BOSS_NAMES = List.of(
            "Revenant Horror",
            // Revenant T5 is renamed, the same way Packmaster Soul and Conjoined Brood are. The card
            // never appeared for it because the name was not in this list at all.
            "Atoned Horror",
            "Tarantula Broodfather",
            // The tarantula's second phase renames itself. Without this the phase-2 card was never
            // recognised, so the fight lost its redraw halfway through and the vanilla text stayed.
            "Conjoined Brood",
            "Sven Packmaster",
            // Packmaster T5 is a different name, not a renamed Sven: "Sven Packmaster" is not a
            // substring of it, so without this entry the tier was never recognised at all.
            "Packmaster Soul",
            "Voidgloom Seraph",
            "Inferno Demonlord");

    /**
     * The names tier five uses instead of its own.
     *
     * <p>Each rework so far renamed the boss rather than numbering it, so these lines carry no roman
     * numeral at all - see {@link #tierOf}.
     */
    private static final java.util.Set<String> TIER_FIVE_NAMES = java.util.Set.of(
            "Packmaster Soul", "Atoned Horror", "Conjoined Brood");

    /** The tier suffix on the name line: {@code Lv} followed by a roman numeral. */
    /**
     * The tier, as the roman numeral after the boss name.
     *
     * <p>Live text reads {@code "[Lv655] \uE078 Voidgloom Seraph IV 100 Hits"}: {@code [Lv655]} is the
     * mob's level, and a separate roman numeral after the name is the slayer tier. An earlier pattern
     * looked for {@code Lv} followed by roman characters, which only ever matched the level - a broken
     * input that quietly produced tier 0 for every boss.
     */
    private static final Pattern TIER =
            Pattern.compile("(?:Horror|Broodfather|Packmaster|Seraph|Demonlord)\\s+(?<tier>[IVX]+)");

    /**
     * The boss's own countdown, published on a separate stand as {@code "03:59"}.
     *
     * <p>Kept as a pattern rather than a timer of our own: the server is the only thing that knows the
     * real remaining time, and a client-side countdown drifts the moment the server lags. This is also
     * why the value is re-read from the text rather than decremented locally.
     */
    private static final Pattern COUNTDOWN = Pattern.compile("(?<m>[0-9]{1,2}):(?<s>[0-9]{2})");

    /**
     * The Sven countdown line, which carries state text in front of the clock.
     *
     * <p>The Sven rework put three optional prefixes on the line the countdown lives on, and every
     * combination occurs - the server rewrites the whole line each tick, so a segment can be present on
     * one tick and gone on the next:
     *
     * <pre>
     * 03:46
     * \uE02F2 03:46
     * Vulnerable (5s) 03:46
     * Vulnerable (5s) Protected (80%) 03:46
     * Vulnerable (5s) Protected (80%) \uE02F2 03:46
     * </pre>
     *
     * <p>All three are optional, so each is its own group rather than a positional capture: the layout
     * cannot be assumed, only the shape of each piece. The clock is anchored to the end because a
     * {@code mm:ss} can also appear inside the parentheses of a state segment.
     *
     * <p>The glyph is matched as a private-use code point rather than a literal: it changes as the
     * fight progresses ({@code \uE02F1}, {@code \uE02F2}, {@code \uE02F5} were all observed), so naming
     * one would break on the next phase.
     */
    private static final Pattern CLOCK_LINE = Pattern.compile(
            "^\\s*"
                    + "(?:Vulnerable\\s*\\((?<vuln>[0-9.]+)s\\)\\s*)?"
                    + "(?:Protected\\s*\\((?<prot>[0-9.]+)%\\)\\s*)?"
                    // The marker is one private-use glyph followed by a plain digit - the logged
                    // "\uE02F1" is U+E02F then '1', not a single code point. Both are consumed as a
                    // unit, and the digit is optional so a bare glyph still matches.
                    + "(?:[\\uE000-\\uF8FF][0-9]?\\s*)?"
                    + "(?<m>[0-9]{1,2}):(?<s>[0-9]{2})\\s*$");

    /**
     * What a countdown line carries.
     *
     * @param seconds      seconds left on the fight, or NaN when the line is not a countdown at all
     * @param vulnerable   seconds of vulnerability left, or NaN when that segment is absent
     * @param protectedPct damage reduction percentage, or NaN when that segment is absent
     * @param glyph        the phase marker code point, or 0 when absent
     */
    public record ClockLine(float seconds, float vulnerable, float protectedPct, char glyph) {

        /** Whether this result came from a line that really was a countdown. */
        public boolean present() {
            return !Float.isNaN(seconds);
        }
    }

    /**
     * The Malevolent Hitshield counter, as it appears in the nametag: {@code "... Seraph IV 100 Hits"}.
     *
     * <p>Only voidgloom publishes this, and only while its shield is up - which is why the boss's
     * health line is missing in that state. The count is the number right before the word.
     */
    private static final Pattern HITS = Pattern.compile("(?<hits>[0-9,]+)\\s+Hits");

    /** The owner line, e.g. {@code "Notch's SLAYER BOSS"}. */
    private static final Pattern OWNER = Pattern.compile("^(?<owner>.+?)'s SLAYER BOSS$");

    /**
     * How far around the stand to look for the boss, in blocks.
     *
     * <p>Deliberately tight. Bosses are spawned where the stand is, so one block is enough to find the
     * right one, and a wider window starts pulling in a second player's boss standing next to it - with
     * two candidates in range, nothing but their health tells them apart.
     *
     * <p>The tarantula's stacked parts would need more room, but that case is handled by picking the
     * right part explicitly ({@link #pickTarantulaPart}) rather than by widening the search for
     * everybody.
     */
    private static final double BOX_REACH = 1.0;

    /**
     * How long a dead boss's kill time stays on screen, in ticks.
     *
     * <p>Three seconds: long enough to read the number without having to be looking straight at the
     * boss when it dies, short enough that it is gone before the server takes the body away - once the
     * entity is removed there is no position left to draw at.
     */
    private static final int DEATH_LINGER_TICKS = 60;

    /** The tracked bosses, keyed weakly so an unloaded entity does not pin the level. */
    /**
     * The tracked bosses, keyed weakly so an unloaded entity does not pin the level.
     *
     * <p>Keyed by the boss entity. An earlier version could accumulate several records for one fight:
     * the geometric match runs every tick and may land on a different part of a composite boss from one
     * tick to the next, and each new key created a separate card - which is why a single tarantula used
     * to draw two or three cards at once, at different healths.
     *
     * <p>That is prevented at the source now: a card is only created when the health match succeeds, and
     * a composite boss has exactly one entity whose health matches the printed number. A record that
     * does exist is also re-pointed rather than duplicated - see {@link #scan}.
     */
    private static final Map<Entity, Tracked> TRACKED = new java.util.IdentityHashMap<>();

    /** One record per stand, so a re-match cannot leave a stale card behind. */
    private static final Map<Entity, Tracked> BY_STAND = new java.util.IdentityHashMap<>();

    /**
     * A health pair in a nametag line: {@code "101.4M/210M"} or {@code "4,500/4,500"}.
     *
     * <p>Scaling suffixes are part of the number, and the server mixes them freely - a boss can drop
     * from {@code 101.4M} to {@code 634.3k} without ever printing an unscaled value.
     */
    private static final Pattern HEALTH_PAIR = Pattern.compile(
            "(?<cur>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbB]?)\\s*/\\s*(?<max>[0-9][0-9,]*(?:\\.[0-9]+)?[kKmMbB]?)");

    /**
     * Total length of the voidgloom laser phase, in seconds.
     *
     * <p>Not published by the server. This is the value the reference implementation uses, and it
     * matches the observed fights.
     */
    private static final float LASER_SECONDS = 8.2f;

    /** How far around the player to look for floating labels, in blocks. */
    private static final double SCAN_RANGE = 32.0;

    /** Owner lookups for the render hook, which is far too hot to walk nearby entities every time. */
    private static final Map<Entity, CachedOwner> OWNER_CACHE = new WeakHashMap<>();
    private static final SlayerNametagTracker INSTANCE = new SlayerNametagTracker();

    /** How long a cached owner stays good. The line changes only when a boss spawns. */
    private static final long OWNER_TTL_MS = 5_000L;

    private SlayerNametagTracker() {
    }

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    @Override
    public void resetSession() {
        reset();
    }

    /**
     * One boss and the stand that names it.
     *
     * <p>Mutable and long-lived: the association is corrected in place as better candidates appear,
     * rather than being torn down and rebuilt.
     */
    private static final class Tracked {
        /** The boss this card follows. Rebindable: a composite boss can be re-matched to a different part. */
        private Entity boss;
        private final String name;
        private final int tier;
        private Entity stand;
        private String owner;

        /**
         * Whether the boss has ever printed a health pool.
         *
         * <p>A voidgloom is summoned straight into its shield phase, so the first thing its card sees is
         * a hit counter and no health. The entity's health field at that moment belongs to whatever part
         * the geometric fallback happened to pick - which is where the 1024 came from. Until a real pair
         * has been printed there is nothing trustworthy to show, so the card shows no health instead of
         * a wrong number, and starts showing it from the moment the line first carries one.
         */
        private boolean healthSeen;

        /**
         * The Malevolent Hitshield counter, or -1 when the boss is not showing one.
         *
         * <p>Voidgloom replaces its health line with a shield counter while the shield is up; the
         * number is published in the nametag only, so it has to be parsed out of the text.
         */
        private int hits = -1;

        /** Ticks since the boss died, or -1 while it is alive. */
        private int deathTicks = -1;

        /**
         * Where the boss was when it died.
         *
         * <p>The card keeps drawing for a few seconds after the kill, but the server removes the body
         * almost immediately. Without a remembered position the card would end the moment the entity
         * vanished, which is what made the linger window unreachable in practice.
         */
        private net.minecraft.world.phys.Vec3 deathPosition;

        /**
         * Seconds left as last published by the server, or NaN when no countdown is showing.
         *
         * <p>The server only prints whole seconds, so this value jumps once a second. {@link #countdownAt}
         * records when it was read so the card can interpolate between jumps instead of sitting still
         * for a tick-count of the same number.
         */
        private float countdown = Float.NaN;

        /** When {@link #countdown} was last updated, in milliseconds. */
        private long countdownAt;

        /** Seconds of vulnerability left, or NaN when the boss is not vulnerable. */
        private float vulnerable = Float.NaN;

        /** Damage reduction percentage, or NaN when the boss is not protected. */
        private float protectedPct = Float.NaN;

        /** The phase marker glyph, or 0 when the line carries none. */
        private char phaseGlyph;

        /** Identifies the countdown line, so a stale value is not carried onto a new boss. */
        private int countdownSourceId = -1;
        /**
         * How long the fight took, in ticks, captured at the moment of death.
         *
         * <p>{@code tickCount} is how many ticks the entity has existed, which is exactly the fight
         * duration - the boss is spawned when the fight starts. Reading it at death and freezing it
         * matters: the entity keeps ageing while its card lingers, so reading it later would show a
         * number that grows after the kill instead of the time it took.
         */
        private int fightTicks = -1;

        private Tracked(Entity boss, String name, int tier) {
            this.boss = boss;
            this.name = name;
            this.tier = tier;
        }

        /** Whether the kill time is currently being shown. */
        private boolean dying() {
            return deathTicks >= 0;
        }

        /**
         * The countdown as it should read right now.
         *
         * <p>The published value only changes once a second, and is re-read on every scan, so between
         * two updates the card would otherwise show the same number for a second at a time. Extrapolating
         * from the last reading gives a smooth clock that still re-syncs every second - the server
         * remains the authority, and a correction never accumulates.
         */
        private float liveCountdown() {
            if (Float.isNaN(countdown)) {
                return Float.NaN;
            }
            long elapsed = System.currentTimeMillis() - countdownAt;
            return Math.max(0f, countdown - elapsed / 1000f);
        }

        /**
         * The laser phase's remaining time, or NaN when the boss is not in it.
         *
         * <p>The server shows nothing for this phase: it puts the boss on a mount and expects the client
         * to read the mount's age. The duration and the tick rate are the values the reference
         * implementation uses, and they line up with the fight - 8.2 seconds, counting down one second
         * per twenty ticks.
         */
        private float laserCountdown() {
            Entity vehicle = boss.getVehicle();
            if (vehicle == null) {
                return Float.NaN;
            }
            return Math.max(0f, LASER_SECONDS - vehicle.tickCount / 20f);
        }

        /** Points this record at a different entity of the same fight. */
        private void rebind(Entity next) {
            this.boss = next;
        }

        /** Marks the boss dead, freezing the fight duration. */
        private void die() {
            if (deathTicks >= 0) {
                return;
            }
            deathTicks = 0;
            fightTicks = Math.max(0, boss.tickCount);
            deathPosition = boss.position();
        }
    }

    /**
     * One pass over the level's armour stands, run once per client tick.
     *
     * <p>Called from the client tick hook rather than from a packet handler: the association depends
     * on entities that may arrive on a later packet than the one that announced them.
     */
    public static void scan() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            reset();
            return;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.slayerNametagBlock.slayerNametagEnabled
                || !dev.skypocket.net.SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        // Advance the death timers first, so a boss that dies this tick still gets its text.
        //
        // Anything whose boss is no longer alive and was not seen dying is dropped outright: the
        // entity that carried it has been unloaded, and a record kept past that point has no position
        // to draw at, which is how cards ended up stranded in the world after their boss was gone.
        for (Iterator<Map.Entry<Entity, Tracked>> it = TRACKED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Entity, Tracked> entry = it.next();
            Tracked tracked = entry.getValue();
            Entity boss = entry.getKey();

            if (!tracked.dying()) {
                if (!boss.isAlive()) {
                    tracked.die();      // just died: freeze the fight duration and start the linger
                }
                continue;
            }
            // A lingering card is only kept while the entity is still loaded. Once the server removes
            // it there is nothing to anchor to, so the countdown ends there rather than running to the
            // limit and leaving text behind at a stale position.
            if (!boss.isAlive() && boss.isRemoved()) {
                it.remove();
                continue;
            }
            if (++tracked.deathTicks > DEATH_LINGER_TICKS) {
                it.remove();
            }
        }
        BY_STAND.entrySet().removeIf(entry -> entry.getKey().isRemoved()
                || TRACKED.get(entry.getValue().boss) != entry.getValue());

        // Candidates come from a bounding-box query rather than entitiesForRendering(): the renderer
        // culls anything it judges off-screen or too far, so a nametag that happens to be culled on a
        // given frame would silently drop out of the tracker.
        //
        // Both carriers are scanned. Hypixel's floating text is not always an armour stand - this
        // mod's fishing marker is a TextDisplay, and the hotspot tracker looks at both for the same
        // reason. Which one a slayer boss uses is not something to assume.
        List<Entity> candidates = new ArrayList<>();
        if (mc.player != null) {
            AABB area = mc.player.getBoundingBox().inflate(SCAN_RANGE);
            candidates = level.getEntities(mc.player, area,
                    e -> e instanceof ArmorStand || e instanceof Display.TextDisplay);
        }

        for (Entity entity : candidates) {
            String stripped = nameTextOf(entity);
            if (stripped == null) {
                continue;
            }
            // The countdown is checked FIRST, before the boss-name test. Its line is just "03:59" -
            // no boss name, no health glyph - so the name test rejects it and the value never
            // arrives; that is why the card had no countdown and only ever showed the laser phase,
            // which does not come from a line at all.
            ClockLine clock = parseClockLine(stripped);
            if (clock.present()) {
                Tracked owner = trackForClock(entity);
                if (owner != null) {
                    owner.countdown = clock.seconds();
                    owner.countdownAt = System.currentTimeMillis();
                    owner.countdownSourceId = entity.getId();
                    owner.vulnerable = clock.vulnerable();
                    owner.protectedPct = clock.protectedPct();
                    owner.phaseGlyph = clock.glyph();
                }
                continue;
            }
            if (!isSlayerText(stripped)) {
                continue;
            }
            String bossName = bossNameIn(stripped);
            if (bossName == null) {
                continue;
            }

            // A stand that already has a record is only refreshed, never re-matched. Re-matching was
            // what let the card hop between the parts of a composite boss: the pool printed on the line
            // changes as damage lands, and a fresh comparison could favour a different part each time.
            Tracked byStand = BY_STAND.get(entity);
            if (byStand != null) {
                byStand.hits = parseHits(stripped);
                if (!Float.isNaN(parseHealthText(stripped))) {
                    byStand.healthSeen = true;
                }
                if (byStand.owner == null) {
                    byStand.owner = ownerOf(entity);
                }
                // The bound entity can still be replaced if it disappears - but only by another match
                // that succeeds, never by clearing the binding and starting over.
                if (byStand.boss.isRemoved() || !byStand.boss.isAlive()) {
                    Entity replacement = attach(entity, stripped, bossName);
                    if (replacement != null && !TRACKED.containsKey(replacement)) {
                        TRACKED.remove(byStand.boss);
                        byStand.rebind(replacement);
                        TRACKED.put(replacement, byStand);
                    }
                }
                continue;
            }

            Entity boss = attach(entity, stripped, bossName);
            if (boss == null) {
                continue;
            }

            Tracked existing = TRACKED.get(boss);
            if (existing != null) {
                if (existing.owner == null) {
                    existing.owner = ownerOf(entity);
                }
                existing.hits = parseHits(stripped);
                if (!Float.isNaN(parseHealthText(stripped))) {
                    existing.healthSeen = true;   // the line caught up; start showing health
                }
                existing.stand = entity;
                BY_STAND.put(entity, existing);
                continue;
            }
            Tracked tracked = recognise(boss, entity, stripped, cfg);
            if (tracked != null) {
                TRACKED.put(boss, tracked);
                BY_STAND.put(entity, tracked);
            }
        }
    }

    /**
     * The colour-stripped floating text an entity carries, or null when it has none.
     *
     * <p>Armour stands keep theirs in the custom name; a {@code TextDisplay} keeps it in a private
     * field, reached through the same accessor the hotspot tracker uses.
     */
    private static String nameTextOf(Entity entity) {
        Component name;
        if (entity instanceof ArmorStand stand) {
            if (!stand.hasCustomName()) {
                return null;
            }
            name = stand.getCustomName();
        } else if (entity instanceof Display.TextDisplay display) {
            name = ((dev.skypocket.mixin.TextDisplayAccessor) display).sky$getText();
        } else {
            return null;
        }
        if (name == null) {
            return null;
        }
        return ChatText.formatted(name).replaceAll("\u00A7.", "");
    }


    /**
     * Whether a stand's text looks like a slayer boss name.
     *
     * <p>Two conditions, both cheap: the line ends the way a health line does, and it names a boss.
     * Requiring both keeps damage numbers and other floating text out.
     */
    static boolean isSlayerText(String stripped) {
        boolean endsLikeHealth = stripped.endsWith("\u2764")
                || stripped.endsWith("\u2764 \uE01A")
                || stripped.endsWith(" Hits");
        if (!endsLikeHealth) {
            return false;
        }
        for (String name : BOSS_NAMES) {
            if (stripped.contains(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Finds the entity a stand belongs to.
     *
     * <p>Two signals, in this order:
     *
     * <ol>
     *   <li><b>Health.</b> A multi-part boss - the tarantula is several entities - only has the real
     *       health pool on one of them, and the nametag prints that pool. So the candidate whose own
     *       health matches the printed number is the boss, and the rest are its parts. This is compared
     *       by value rather than by name or id because the parts look identical otherwise.</li>
     *   <li><b>Position and spawn tick.</b> When the card carries no health (a voidgloom showing only
     *       its shield counter), the nearest living mob inside a box one block tall wins, with a
     *       matching {@code tickCount} taken as decisive - both were spawned by the same packet.</li>
     * </ol>
     *
     * <p>The health comparison is "closest match", never equality: a hit can be applied a tick before
     * the new number reaches the client, so the two disagree by a little almost every time. Picking the
     * nearest is what still lands on the right entity while they are briefly out of step.
     */
    private static Entity attach(Entity stand) {
        return attach(stand, nameTextOf(stand), nameOn(stand));
    }



    /**
     * The boss a line names, or null when it names none.
     *
     * <p>One lookup rather than three: the same text decided three separate things (whether a line is a
     * boss at all, which entity type to accept, and what to print) and letting those drift apart is how
     * a new boss ends up recognised in one place and not another.
     *
     * <p>Longest name wins, so a future name that contains an existing one cannot be mistaken for it.
     */
    private static String bossNameIn(String stripped) {
        if (stripped == null) {
            return null;
        }
        String best = null;
        for (String candidate : BOSS_NAMES) {
            if (stripped.contains(candidate) && (best == null || candidate.length() > best.length())) {
                best = candidate;
            }
        }
        return best;
    }

    /** The boss name printed on a stand, or null when the text names no boss. */
    private static String nameOn(Entity stand) {
        return bossNameIn(nameTextOf(stand));
    }

    /**
     * Whether a candidate is already the boss of a different name stand.
     *
     * <p>Two fights at the same spot - the same boss summoned twice, or two players' bosses overlapping
     * - put two name stands over the same pair of entities. Without this, both stands ran the same
     * nearest-match and both picked the same entity, so one boss had two cards and the other had none:
     * the count of cards did not match the count of stands.
     *
     * <p>Only boss stands count as an occupation. A countdown line or an owner line binds to a stand
     * that is not a name line, and excluding on those would let them block a name stand's only
     * candidate.
     */
    private static boolean isBoundToAnother(Entity candidate, Entity stand) {
        Tracked held = TRACKED.get(candidate);
        if (held == null || held.stand == null || held.stand == stand) {
            return false;
        }
        // A stand still bound to a different entity is the case to avoid; one whose binding has since
        // gone is stale and should not block anything.
        return !held.stand.isRemoved();
    }

    /**
     * Finds the entity a stand belongs to, given the text on that stand.
     *
     * @param stripped the stand's colour-stripped text, used to read the health to match against
     */
    private static Entity attach(Entity stand, String stripped, String bossName) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        AABB box = stand.getBoundingBox().inflate(0.0, BOX_REACH, 0.0);
        Entity first = null;
        double firstDistance = Double.MAX_VALUE;
        int firstTicks = Integer.MAX_VALUE;
        Entity second = null;
        double secondDistance = Double.MAX_VALUE;

        for (Entity candidate : level.getEntities(stand, box)) {
            if (!isBossCandidate(candidate) || !matchesBossType(candidate, bossName)) {
                continue;
            }
            if (isBoundToAnother(candidate, stand)) {
                continue;
            }
            double distance = candidate.distanceToSqr(stand);
            int ticks = Math.abs(candidate.tickCount - stand.tickCount);
            if (distance == 0.0 && ticks == 0) {
                return candidate;      // spawned together, at the same spot
            }
            if (distance < firstDistance || (distance == firstDistance && ticks < firstTicks)) {
                second = first;
                secondDistance = firstDistance;
                first = candidate;
                firstDistance = distance;
                firstTicks = ticks;
            } else if (distance < secondDistance) {
                second = candidate;
                secondDistance = distance;
            }
        }

        // When the line prints a health pool, that number decides - and nothing else does. The parts of
        // a composite boss sit at the same place with the same spawn tick, so geometry cannot tell them
        // apart, and falling back to it is what produced a card reading 1024: that is the health of the
        // tarantula's cave-spider shell, not the boss. No match means no card, which is better than a
        // confident wrong one.
        float printed = stripped == null ? Float.NaN : parseHealthText(stripped);
        if (!Float.isNaN(printed)) {
            Entity best = null;
            float bestDelta = Float.MAX_VALUE;
            for (Entity candidate : level.getEntities(stand, box)) {
                if (!isBossCandidate(candidate) || !matchesBossType(candidate, bossName)) {
                    continue;
                }
                if (isBoundToAnother(candidate, stand)) {
                    continue;
                }
                float health = ((LivingEntity) candidate).getHealth();
                float delta = Math.abs(health - printed);
                // For Sven the closest candidate is not automatically the right one: boss and summons
                // are all wolves, and the boss may sit further from the label than a wolf does. A
                // candidate whose pool is far off is rejected outright rather than merely losing the
                // comparison - with the boss at 42M and a summon at 8M, "closest" would still have been
                // the summon if it happened to be the only one in range.
                if (isSven(bossName) && printed > 0f && delta / printed > SVEN_HEALTH_TOLERANCE) {
                    continue;
                }
                if (delta < bestDelta) {
                    bestDelta = delta;
                    best = candidate;
                }
            }
            if (best != null) {
                return best;
            }
            // The pool did not match any part - the tarantula's layout decides instead.
            Entity part = pickTarantulaPart(stripped, typeCandidates(level, stand, box, bossName));
            if (part != null) {
                return part;
            }
        }

        // No health on the line - a voidgloom during its shield, for instance - so geometry is all that
        // is left. Kept as the fallback for exactly that case.
        if (first == null) {
            return null;
        }
        // Prefer whichever candidate is already associated with this stand, rather than switching to
        // a marginally closer one: two mobs fighting side by side would otherwise trade the stand
        // every frame, and the card would flicker between two names.
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.stand != stand) {
                continue;
            }
            if (tracked.boss == first || tracked.boss == second) {
                return tracked.boss;
            }
        }
        return first;
    }

    /**
     * The tracked boss closest to an entity, within the scan range.
     *
     * <p>Used for the countdown stand, which has no other link to its boss - it is a separate entity
     * with nothing but a time on it. Distance is enough here because a countdown only has to be near
     * one boss to be that boss's.
     */
    /**
     * The boss a countdown line belongs to, avoiding one that already has a countdown of its own.
     *
     * <p>Two bosses can appear at the same spot - two summons of the same slayer, or two players'
     * fights overlapping - and then two countdown lines sit over the same pair of entities. Picking the
     * nearest for both made the second overwrite the first, so one card showed a countdown that jumped
     * between two fights and the other showed none. The count is what has to match, not which line went
     * where: both are the same length, having started together.
     *
     * <p>A stand keeps the boss it was already assigned to, so a line does not migrate between cards as
     * the two drift apart.
     */
    private static Tracked trackForClock(Entity stand) {
        Tracked claimed = null;
        Tracked best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss.isRemoved()) {
                continue;
            }
            if (tracked.countdownSourceId == stand.getId()) {
                claimed = tracked;      // this line already feeds this boss
                break;
            }
            double distance = tracked.boss.distanceToSqr(stand);
            if (distance <= SCAN_RANGE * SCAN_RANGE && distance < bestDistance) {
                // Skip a boss whose countdown came from a stand that is still present.
                if (tracked.countdownSourceId != -1 && stillPresent(tracked.countdownSourceId)) {
                    continue;
                }
                bestDistance = distance;
                best = tracked;
            }
        }
        return claimed != null ? claimed : best;
    }

    /** Whether an entity with this id is still in the level. */
    private static boolean stillPresent(int entityId) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.getEntity(entityId) != null;
    }

    private static Tracked nearestTracked(Entity near) {
        Tracked best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss.isRemoved()) {
                continue;
            }
            double distance = tracked.boss.distanceToSqr(near);
            if (distance < bestDistance && distance <= SCAN_RANGE * SCAN_RANGE) {
                bestDistance = distance;
                best = tracked;
            }
        }
        return best;
    }

    /**
     * The entity type each slayer boss is built from.
     *
     * <p>Hypixel re-skins vanilla mobs rather than sending custom entities, so the type is a reliable
     * way to tell a boss from whatever else happens to be nearby. Without this, a nearby mob of another
     * kind could win the health comparison on a lucky number.
     *
     * <p>Matched by class rather than by {@code EntityType}: the tarantula's parts are a spider and a
     * cave spider, both of which are {@code Spider} subclasses, and the check has to see through that.
     */
    /**
     * The smallest {@code scale} a slayer entity carries.
     *
     * <p>Hypixel scales every slayer boss up through the vanilla {@code scale} attribute, and leaves
     * ordinary mobs at 1.0. Measured across all five slayers and two tiers each:
     *
     * <pre>
     * Sven, Horror                1.25
     * Voidgloom, Tarantula, Inferno   1.50
     * ordinary mobs               1.00
     * </pre>
     *
     * <p>Two values, not five, and constant across tiers - so one threshold fits every fight. 1.1 sits
     * between them with room on both sides, which matters because this test is what tells a boss from
     * an identically-typed mob of the same coat: the tier-one-to-four Sven and the area's wolves are
     * both {@code pale}, and neither has a name or health reading that separates them at spawn.
     */
    private static final double SLAYER_SCALE = 1.1;

    /**
     * Whether an entity is scaled up the way a slayer boss is.
     *
     * <p>The one test that works for every slayer. Coats separate Sven's summons from its boss and
     * nothing else; this separates a boss from the ordinary mobs standing around it, for all five.
     *
     * <p>It cannot separate a boss from its own summons, which are scaled identically - a fact measured
     * rather than assumed. Those are told apart by coat (T5) or by being babies (T1-T4).
     */
    private static boolean isSlayerScaled(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        return living.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.SCALE) >= SLAYER_SCALE;
    }

    private static boolean matchesBossType(Entity entity, String bossName) {
        // Applies to every slayer, not just Sven: without it a plain mob of the boss's entity type is a
        // candidate, and for Sven T1-T4 - where boss and the area's wolves share the `pale` coat and no
        // health has synced yet - it would win on distance about half the time.
        if (!isSlayerScaled(entity)) {
            return false;
        }
        return switch (bossName) {
            case "Revenant Horror", "Atoned Horror" ->
                    entity instanceof net.minecraft.world.entity.monster.zombie.Zombie;
            case "Tarantula Broodfather", "Conjoined Brood" ->
                    entity instanceof net.minecraft.world.entity.monster.spider.Spider;
            // T1-T4 have their own summons, and they are babies of the same coat as the boss. The
            // tier has no ridden wolf to work out, it just needs the boss's card, so the size test above
            // handles the ordinary mobs and being adult handles the summons.
            case "Sven Packmaster" -> entity instanceof net.minecraft.world.entity.animal.wolf.Wolf wolf
                    && !wolf.isBaby();
            case "Packmaster Soul" -> isT5Boss(entity);
            case "Voidgloom Seraph" -> entity instanceof net.minecraft.world.entity.monster.EnderMan;
            case "Inferno Demonlord" -> entity instanceof net.minecraft.world.entity.monster.Blaze;
            default -> false;
        };
    }

    /** Whether a boss name belongs to the Sven fight, where boss and summons share an entity type. */
    private static boolean isSven(String bossName) {
        return "Sven Packmaster".equals(bossName) || "Packmaster Soul".equals(bossName);
    }

    /**
     * The coat Packmaster T5's boss wears.
     *
     * <p>Only T5 tests a coat at all. It is the one tier with summons: the boss and four wolves all
     * share an entity type and stand within a block of each other, and every summon carries 8M, so
     * without the coat the health comparison picks a wolf and the card shows its health instead of the
     * boss's.
     *
     * <p>T1-T4 wear {@code pale} and have no summons, so they are matched on type alone. Applying this
     * test there was what silently stopped every lower tier from being redrawn - and their coat could
     * not be used even in principle, since the area's ordinary wolves wear it too.
     */
    private static final String SVEN_BOSS_VARIANT = "minecraft:snowy";

    /** The four coats a Packmaster T5's summons wear. None of them is ever the boss. */
    private static final java.util.Set<String> SVEN_SUMMON_VARIANTS = java.util.Set.of(
            "minecraft:striped", "minecraft:rusty", "minecraft:spotted", "minecraft:black");

    /**
     * How far a candidate's health may sit from the printed pool before it is rejected, as a fraction.
     *
     * <p>Only applied to Sven, where the boss and its summons share an entity type and a wrong pick is
     * otherwise indistinguishable. A boss at 42M and a summon at 8M are far apart, so this rejects the
     * mistaken candidate outright rather than merely preferring the better one.
     */
    private static final float SVEN_HEALTH_TOLERANCE = 0.30f;

    /**
     * Whether an entity is Packmaster T5's boss rather than one of its summons.
     *
     * <p>The boss wears {@link #SVEN_BOSS_VARIANT} and the summons wear the other four. Checked by
     * equality with the boss coat rather than by exclusion of the summons' - exclusion would let a
     * {@code pale} area wolf stand in as the boss, which is the one mistake this is here to prevent.
     */
    private static boolean isT5Boss(Entity entity) {
        if (!(entity instanceof net.minecraft.world.entity.animal.wolf.Wolf wolf)) {
            return false;
        }
        return SVEN_BOSS_VARIANT.equals(wolfVariantOf(wolf));
    }

    /** A wolf's variant as a registry key, or null when it cannot be read. */
    private static String wolfVariantOf(net.minecraft.world.entity.animal.wolf.Wolf wolf) {
        try {
            net.minecraft.core.Holder<net.minecraft.world.entity.animal.wolf.WolfVariant> holder =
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

    /** Every candidate in range that is both a boss-shaped mob and of this boss's entity type. */
    private static List<Entity> typeCandidates(ClientLevel level, Entity stand, AABB box,
                                               String bossName) {
        List<Entity> out = new ArrayList<>();
        for (Entity candidate : level.getEntities(stand, box)) {
            if (isBossCandidate(candidate) && matchesBossType(candidate, bossName)) {
                out.add(candidate);
            }
        }
        return out;
    }

    /**
     * Which of a tarantula's spiders is the boss.
     *
     * <p>The fight is built from spiders stacked in a column, and in both phases the pool sits on a
     * <em>lower</em> spider - the second phase's rename does not move it. The cave spider in the middle
     * is a shell with a fixed placeholder health and is excluded upstream.
     *
     * <p>Applied only after the health comparison has failed to settle it: a health match is trusted
     * first, since it does not depend on the layout at all.
     *
     * @return the chosen part, or null when there is nothing to choose from
     */
    private static Entity pickTarantulaPart(String stripped, List<Entity> parts) {
        List<Entity> spiders = new ArrayList<>(parts.size());
        for (Entity part : parts) {
            if (part instanceof net.minecraft.world.entity.monster.spider.Spider) {
                spiders.add(part);
            }
        }
        if (spiders.isEmpty()) {
            return null;
        }
        // Both phases keep the pool on a lower spider - the second phase's rename does not move it. An
        // earlier version assumed the highest spider for phase two and produced a card reading the
        // shell's placeholder instead.
        spiders.sort((a, b) -> Double.compare(a.getY(), b.getY()));
        return spiders.get(0);
    }

    /**
     * Whether an entity could be the boss behind a nametag.
     *
     * <p>A mob, alive, and not a player: a player is alive, is usually not invisible, and is often the
     * closest thing to a nametag that dropped near them - which put a boss card on top of the local
     * player and read the player's own hearts as the boss's health.
     *
     * <p>Invisible entities are skipped unless they wear armour: an invisible mob wearing gear is how
     * the server renders something it wants hidden, and composite bosses are built that way.
     */
    private static boolean isBossCandidate(Entity candidate) {
        if (!(candidate instanceof LivingEntity)) {
            return false;
        }
        if (candidate instanceof ArmorStand || candidate instanceof net.minecraft.world.entity.player.Player) {
            return false;
        }
        // A cave spider is the tarantula's shell, never the boss: its health field carries a fixed
        // placeholder (1024) rather than the fight's pool. Excluded here so it cannot be picked as a
        // candidate at all, whichever way the search goes.
        if (candidate instanceof net.minecraft.world.entity.monster.spider.CaveSpider) {
            return false;
        }
        if (!candidate.isAlive()) {
            return false;
        }
        return !candidate.isInvisible() || wearsArmour(candidate);
    }

    /** Whether an entity has anything in an equipment slot. */
    private static boolean wearsArmour(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        return !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isEmpty();
    }

    /** Builds a track record, or null when the line cannot be read as a boss. */
    private static Tracked recognise(Entity boss, Entity stand, String stripped, ModConfig cfg) {
        // Final gate: a boss is a living mob. Nothing else may end up carrying a boss card, however
        // it got here.
        if (!(boss instanceof LivingEntity) || boss instanceof net.minecraft.world.entity.player.Player) {
            return null;
        }
        String name = bossNameIn(stripped);
        if (name == null) {
            return null;
        }
        int tier = tierOf(name, stripped);

        String owner = ownerOf(stand);
        if (!cfg.slayerNametagBlock.slayerNametagOthersEnabled && owner != null && !isLocalPlayer(owner)) {
            // Someone else's boss, and the player asked not to see those redrawn.
            return null;
        }
        Tracked tracked = new Tracked(boss, name, tier);
        tracked.stand = stand;
        tracked.owner = owner;
        tracked.hits = parseHits(stripped);
        tracked.healthSeen = !Float.isNaN(parseHealthText(stripped));
        LOGGER.info("tracking slayer {} tier={} owner={} bossId={} standId={}",
                name, tier, owner, boss.getId(), stand.getId());
        return tracked;
    }

    /**
     * The owner line near a stand, cached for long enough to keep the render hook cheap.
     *
     * <p>{@link #ownerOf} walks nearby entities, which is too much work to repeat for every entity on
     * every frame - and the name-render hook runs for the whole level. The owner line only changes when
     * a boss spawns, so it is cached per stand and refreshed rarely.
     */
    private static String ownerInSameArea(Entity stand) {
        long now = System.currentTimeMillis();
        CachedOwner cached = OWNER_CACHE.get(stand);
        if (cached != null && now - cached.at < OWNER_TTL_MS) {
            return cached.owner;
        }
        String owner = ownerOf(stand);
        OWNER_CACHE.put(stand, new CachedOwner(owner, now));
        return owner;
    }

    /** One cached owner lookup. */
    private record CachedOwner(String owner, long at) {
    }
    private static String ownerOf(Entity stand) {
        String line = ownerLine(stand);
        if (line == null) {
            return null;
        }
        Matcher m = OWNER.matcher(line);
        return m.matches() ? m.group("owner") : null;
    }

    /**
     * The owner line of a stand, or null.
     *
     * <p>The owner text is a separate armour stand of its own in most setups, so this looks at the
     * stand's own name and then at whatever stands sit right above it.
     */
    private static String ownerLine(Entity stand) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        List<Entity> candidates = new ArrayList<>(2);
        candidates.add(stand);
        for (Entity near : level.getEntities(stand, stand.getBoundingBox().inflate(1.0, 1.5, 1.0))) {
            if (near instanceof ArmorStand || near instanceof Display.TextDisplay) {
                candidates.add(near);
            }
        }
        for (Entity candidate : candidates) {
            String text = nameTextOf(candidate);
            if (text == null) {
                continue;
            }
            text = text.trim();
            if (OWNER.matcher(text).matches()) {
                return text;
            }
        }
        return null;
    }

    /** Whether {@code owner} is the local player, compared case-insensitively. */
    private static boolean isLocalPlayer(String owner) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        // getName().getString() rather than the game profile: the profile's name is the one the
        // server authenticated us with, which can differ from what the tab list and nametags show
        // for a player who joined with a different casing.
        return player.getName().getString().equalsIgnoreCase(owner);
    }

    /**
     * Parses a countdown line, including the optional state segments a Sven carries on it.
     *
     * <p>Returns a result with {@link ClockLine#present()} false when the line is not a countdown at
     * all, so callers can use it as the test as well as the parse - there is no separate predicate that
     * could disagree with it.
     *
     * <p>Only the Sven writes prefixes. Every other boss sends a bare {@code "03:46"}, which this
     * matches with all three groups empty.
     */
    static ClockLine parseClockLine(String stripped) {
        if (stripped == null) {
            return new ClockLine(Float.NaN, Float.NaN, Float.NaN, (char) 0);
        }
        Matcher m = CLOCK_LINE.matcher(stripped.trim());
        if (!m.matches()) {
            return new ClockLine(Float.NaN, Float.NaN, Float.NaN, (char) 0);
        }
        float seconds = Integer.parseInt(m.group("m")) * 60 + Integer.parseInt(m.group("s"));
        float vulnerable = numberOrNaN(m.group("vuln"));
        float reduction = numberOrNaN(m.group("prot"));
        return new ClockLine(seconds, vulnerable, reduction, glyphOf(stripped));
    }

    /** The private-use code point on a line, or 0 when it carries none. */
    private static char glyphOf(String stripped) {
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            if (c >= '\uE000' && c <= '\uF8FF') {
                return c;
            }
        }
        return 0;
    }

    /** A captured number as a float, or NaN when the group did not participate. */
    private static float numberOrNaN(String captured) {
        if (captured == null) {
            return Float.NaN;
        }
        try {
            return Float.parseFloat(captured);
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    /**
     * Seconds from a countdown line, or NaN when the line is not one.
     *
     * <p>Kept as the simple accessor the tracker uses when only the clock matters.
     */
    static float parseCountdown(String stripped) {
        return parseClockLine(stripped).seconds();
    }

    /**
     * The current health printed on a nametag line, or NaN when the line has no health pair.
     *
     * <p>Read for two reasons: it is the number to show, and comparing it against the candidates'
     * own health is how the real boss is picked out of a multi-part entity.
     */
    static float parseHealthText(String stripped) {
        Matcher m = HEALTH_PAIR.matcher(stripped);
        if (!m.find()) {
            return Float.NaN;
        }
        return scaledValue(m.group("cur"));
    }

    /**
     * A number with an optional k/m/b suffix as a plain float, or NaN when it cannot be read.
     *
     * <p>The suffixes are what the server uses to abbreviate large health pools, so they have to be
     * applied rather than dropped: {@code "101.4M"} is 101,400,000, not 101.4.
     */
    static float scaledValue(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return Float.NaN;
        }
        float multiplier = 1f;
        char last = trimmed.charAt(trimmed.length() - 1);
        switch (Character.toLowerCase(last)) {
            case 'k' -> {
                multiplier = 1_000f;
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            case 'm' -> {
                multiplier = 1_000_000f;
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            case 'b' -> {
                multiplier = 1_000_000_000f;
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            default -> {
                // no suffix
            }
        }
        try {
            return Float.parseFloat(trimmed.replace(",", "")) * multiplier;
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    /** The slayer tier from a nametag line, or 0 when it could not be read. */
    /**
     * The tier of a fight, from the line's roman numeral or from the name when there is none.
     *
     * <p>Every tier-five rework so far has replaced the boss's name with one that carries no numeral -
     * {@code Packmaster Soul}, {@code Atoned Horror}, {@code Conjoined Brood} - so those lines parse as
     * tier zero. The card then had no tier to print, and anything keyed on the tier saw "unknown" for
     * exactly the fights that matter most.
     *
     * <p>Keyed on the name rather than a default, so a lower tier that happens to be missing its
     * numeral is not silently promoted to five.
     */
    static int tierOf(String bossName, String stripped) {
        int parsed = parseTier(stripped);
        if (parsed > 0) {
            return parsed;
        }
        return TIER_FIVE_NAMES.contains(bossName) ? 5 : 0;
    }

    static int parseTier(String stripped) {
        Matcher m = TIER.matcher(stripped);
        return m.find() ? romanToInt(m.group("tier")) : 0;
    }

    /**
     * The shield hit count from a nametag line, or -1 when the line is not showing one.
     */
    static int parseHits(String stripped) {
        Matcher m = HITS.matcher(stripped);
        if (!m.find()) {
            return -1;
        }
        try {
            return Integer.parseInt(m.group("hits").replace(",", ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Roman numeral to int, for the tier suffix. Returns 0 for anything unexpected. */
    static int romanToInt(String roman) {
        return switch (roman.toUpperCase(Locale.ROOT)) {
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            default -> 0;
        };
    }

    /**
     * Whether a display's text is one this mod redraws.
     *
     * <p>Same decision as {@link #shouldHide}, made from the render state instead of the entity:
     * {@code DisplayRenderer.submit} only receives the state, and the state carries its own copy of the
     * text. There is no owner check here - an owner line only ever appears on an armour stand, so a
     * display is always the boss's own label.
     */
    public static boolean shouldHideDisplay(Object state) {
        if (!(state instanceof net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState display)) {
            return false;
        }
        if (display.textRenderState == null) {
            return false;
        }
        Component text = display.textRenderState.text();
        if (text == null) {
            return false;
        }
        String stripped = ChatText.formatted(text).replaceAll("\u00A7.", "");
        return isSlayerText(stripped);
    }

    /**
     * Whether a stand's text is one this mod replaces, ignoring the enable switches.
     *
     * <p>Separate from {@link #shouldHide} so the same text test can be used by the tracker and by the
     * diagnostic log without dragging the config into it.
     */
    static boolean isSlayerStandText(ArmorStand stand) {
        if (!stand.hasCustomName()) {
            return false;
        }
        String stripped = ChatText.formatted(stand.getCustomName()).replaceAll("\u00A7.", "");
        return isSlayerText(stripped);
    }

    /**
     * Whether an entity's floating text is one this mod replaces, and so should not be drawn.
     *
     * <h2>Decided by content, not by identity</h2>
     *
     * <p>An earlier version compared the armour stand against the one recorded for each tracked boss.
     * That put the whole feature at the mercy of the association step: if the geometric match picked a
     * different stand on a later frame, or a stand was re-created when the server refreshed the name,
     * the identity check failed and the original text stayed on screen next to the redrawn card.
     *
     * <p>Text is what actually decides whether this is the nametag we replace - the same test the
     * tracker uses to recognise a boss in the first place - so it is what the hiding decision uses
     * too. It cannot go stale, and it covers a stand that has not been associated yet.
     */
    public static boolean shouldHide(Entity entity) {
        if (!(entity instanceof ArmorStand stand)) {
            return false;
        }
        String stripped = nameTextOf(stand);
        if (stripped == null) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.slayerNametagBlock.slayerNametagEnabled
                || !cfg.slayerNametagBlock.slayerNametagHideOriginal) {
            return false;
        }
        // A countdown line belongs to whichever boss it sits above. It has to be hidden too, or the
        // vanilla clock keeps drawing behind the redrawn card - the server's number and ours side by
        // side, disagreeing by a fraction of a second.
        if (!Float.isNaN(parseCountdown(stripped))) {
            return nearestTracked(stand) != null;
        }
        if (!isSlayerText(stripped)) {
            return false;
        }
        // Only hide what is actually being redrawn. A boss whose health could not be matched draws no
        // card, so its vanilla text must stay - hiding it would remove the only health readout on
        // screen.
        if (nearestTracked(stand) == null && !isTrackedStand(stand)) {
            return false;
        }
        // ...and the same when "other players' bosses" is off.
        if (cfg.slayerNametagBlock.slayerNametagOthersEnabled) {
            return true;
        }
        String owner = ownerInSameArea(stand);
        return owner == null || isLocalPlayer(owner);
    }

    /**
     * Whether a stand already belongs to a tracked boss record.
     *
     * <p>Checked as well as a fresh proximity lookup: a boss that is dying has no live entity to be
     * near, but its stand still has to stay hidden while the kill-time card is on screen.
     */
    private static boolean isTrackedStand(Entity stand) {
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.stand == stand) {
                return true;
            }
        }
        return false;
    }

    /** Marks a boss as dead so its kill time can be shown for a moment. */
    public static void onDeath(Entity entity) {
        Tracked tracked = TRACKED.get(entity);
        if (tracked != null) {
            tracked.die();
        }
    }

    /** The tracked bosses, for the renderer. Empty when the feature is off. */
    public static List<Entry> entries() {
        if (TRACKED.isEmpty()) {
            return List.of();
        }
        List<Entry> out = new ArrayList<>(TRACKED.size());
        for (Map.Entry<Entity, Tracked> entry : TRACKED.entrySet()) {
            Entity boss = entry.getKey();
            Tracked tracked = entry.getValue();
            // A card is only drawn for an entity that still exists in the level. Without this the last
            // known position is used indefinitely, which is what left ghost nametags floating over
            // ground the boss had already left.
            if (boss.isRemoved()) {
                continue;
            }
            if (tracked.dying() && tracked.deathTicks > DEATH_LINGER_TICKS) {
                continue;
            }
            out.add(new Entry(tracked));
        }
        return out;
    }

    /** Read-only view of one tracked boss, so the renderer does not reach into the tracker's state. */
    public record Entry(Entity boss, String name, int tier, String owner, boolean dying,
                        int deathTicks, int fightTicks, int hits, float health,
                        float countdown, float laser, float vulnerable, float protectedPct,
                        char phaseGlyph, net.minecraft.world.phys.Vec3 deathPosition) {

        private Entry(Tracked tracked) {
            this(tracked.boss, tracked.name, tracked.tier, tracked.owner, tracked.dying(),
                    Math.max(0, tracked.deathTicks),
                    Math.max(0, tracked.fightTicks),
                    tracked.hits,
                    tracked.healthSeen && tracked.boss instanceof LivingEntity living
                            ? living.getHealth() : Float.NaN,
                    tracked.liveCountdown(),
                    tracked.laserCountdown(),
                    tracked.vulnerable,
                    tracked.protectedPct,
                    tracked.phaseGlyph,
                    tracked.deathPosition);
        }

        /**
         * Where to draw the card.
         *
         * <p>The death position when the boss is dying, because the server takes the body away long
         * before the linger window ends and a removed entity has no usable position left.
         */
        public net.minecraft.world.phys.Vec3 anchor() {
            return deathPosition != null ? deathPosition : boss.position();
        }
    }

    /** Clears all state, on world change or when the feature is switched off. */
    public static void reset() {
        TRACKED.clear();
        BY_STAND.clear();
        OWNER_CACHE.clear();
    }
}
