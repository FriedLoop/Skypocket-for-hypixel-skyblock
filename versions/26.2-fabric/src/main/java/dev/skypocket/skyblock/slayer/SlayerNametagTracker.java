package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation state for the shared boss bindings: health, countdown and short-lived death cards. */
public final class SlayerNametagTracker implements ClientSession.SessionScoped {
    private static final Map<Entity, Tracked> TRACKED = new IdentityHashMap<>();
    private static final Map<Entity, Tracked> BY_STAND = new IdentityHashMap<>();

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
    public record ClockLine(float seconds, float vulnerable, float protectedPct, char glyph,
                            BlazeSlayerHelper.Shield shield) {
        private ClockLine(float seconds, float vulnerable, float protectedPct, char glyph) {
            this(seconds, vulnerable, protectedPct, glyph, null);
        }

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

    /**
     * How long a dead boss's kill time stays on screen, in ticks.
     *
     * <p>Three seconds: long enough to read the number without having to be looking straight at the
     * boss when it dies, short enough that it is gone before the server takes the body away - once the
     * entity is removed there is no position left to draw at.
     */
    private static final int DEATH_LINGER_TICKS = 60;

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

    private static final SlayerNametagTracker INSTANCE = new SlayerNametagTracker();

    private SlayerNametagTracker() {
    }

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    @Override
    public void resetSession() {
        reset();
    }

    private static final class Tracked {
        private final Entity boss;
        private final String name;
        private final int tier;
        private Entity stand;
        private Entity clockStand;
        private String owner;

        /**
         * The last health value printed on the nametag, or NaN when none has been seen.
         *
         * <p>The entity's own health is a placeholder until the server syncs it after a hit. Printed
         * text is the reliable baseline; entity health is only displayed once it agrees with it.
         */
        private float printedHealth = Float.NaN;

        /** Whether the entity health has been observed consistent with a printed health value. */
        private boolean entityHealthTrusted;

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
        private BlazeSlayerHelper.Shield shield;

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

        /** Refreshes the printed health and marks entity health as usable once it agrees with it. */
        private void refreshPrintedHealth(String stripped) {
            float parsed = parseHealthText(stripped);
            if (Float.isNaN(parsed)) {
                return;
            }
            printedHealth = parsed;
            if (boss instanceof LivingEntity living
                    && healthMatches(living.getHealth(), parsed)) {
                entityHealthTrusted = true;
            }
        }

        /** The health the card should draw: entity health only after it proves trustworthy. */
        private float displayHealth() {
            if (!(boss instanceof LivingEntity living)) {
                return Float.NaN;
            }
            float entity = living.getHealth();
            if (entityHealthTrusted) {
                return entity;
            }
            if (Float.isNaN(printedHealth)) {
                return Float.NaN;
            }
            return healthMatches(entity, printedHealth) ? entity : printedHealth;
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
            if (!"Voidgloom Seraph".equals(name)) return Float.NaN;
            Entity vehicle = boss.getVehicle();
            if (vehicle == null) {
                return Float.NaN;
            }
            return Math.max(0f, LASER_SECONDS - vehicle.tickCount / 20f);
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

    public static void scan() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !ConfigManager.get().slayerNametagBlock.slayerNametagEnabled
                || !SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        BY_STAND.clear();
        for (var binding : SlayerBossTracker.bosses()) {
            Entity boss = binding.boss();
            Tracked card = TRACKED.get(boss);
            if (card == null || card.dying() || !card.name.equals(binding.name())) {
                card = new Tracked(boss, binding.name(), SlayerBossTracker.tierOf(binding.name(), binding.text()));
                TRACKED.put(boss, card);
            }
            card.stand = binding.stand();
            card.owner = binding.owner();
            card.hits = parseHits(binding.text());
            card.refreshPrintedHealth(binding.text());
            card.clockStand = null;
            refreshCountdown(level, card.stand, card);
            index(card);
        }

        // Only the card lingers. A new body using the same label supersedes a dead card.
        var cards = TRACKED.values().iterator();
        while (cards.hasNext()) {
            Tracked card = cards.next();
            if (BY_STAND.get(card.stand) == card) continue;
            if (card.boss.isRemoved() || BY_STAND.containsKey(card.stand)
                    || !SlayerBossTracker.gone(card.boss)) {
                cards.remove();
                continue;
            }
            if (!card.dying()) card.die();
            else if (++card.deathTicks > DEATH_LINGER_TICKS) {
                cards.remove();
                continue;
            }
            index(card);
        }
    }

    private static void index(Tracked card) {
        BY_STAND.put(card.stand, card);
        if (card.clockStand != null) BY_STAND.put(card.clockStand, card);
    }

    // Only the countdown uses nameStand.id + 1. Player ownership never depends on this ID.
    private static void refreshCountdown(ClientLevel level, Entity nameStand, Tracked tracked) {
        // A Danger! label can replace the clock. Never keep drawing the last attunement over it.
        if (tracked.shield != null) {
            tracked.shield = null;
            tracked.countdown = Float.NaN;
        }
        Entity countdownStand = level.getEntity(nameStand.getId() + 1);
        if (countdownStand == null) {
            return;
        }
        String text = SlayerLabelBinding.textOf(countdownStand);
        if (text == null) {
            return;
        }
        ClockLine clock = parseClockLine(text);
        if (clock.shield() != null && !"Inferno Demonlord".equals(tracked.name)
                && !BlazeSlayerHelper.isSplit(tracked.name)) return;
        if (!clock.present()) {
            return;
        }
        tracked.clockStand = countdownStand;
        tracked.countdown = clock.seconds();
        tracked.countdownAt = System.currentTimeMillis();
        tracked.vulnerable = clock.vulnerable();
        tracked.protectedPct = clock.protectedPct();
        tracked.phaseGlyph = clock.glyph();
        tracked.shield = clock.shield();
    }

    /**
     * Parses a countdown line, including the optional state segments a Sven carries on it.
     *
     * <p>Returns a result with {@link ClockLine#present()} false when the line is not a countdown at
     * all, so callers can use it as the test as well as the parse - there is no separate predicate that
     * could disagree with it.
     *
     * <p>Inferno and its split forms use the same attunement grammar as the dagger helper.
     * A bare {@code "03:46"} still matches with all state groups empty.
     */
    static ClockLine parseClockLine(String stripped) {
        if (stripped == null) {
            return new ClockLine(Float.NaN, Float.NaN, Float.NaN, (char) 0);
        }
        Matcher m = CLOCK_LINE.matcher(stripped.trim());
        if (!m.matches()) {
            var blaze = BlazeSlayerHelper.parseClock(stripped);
            if (blaze != null) {
                return new ClockLine(blaze.seconds(), Float.NaN, Float.NaN, (char) 0, blaze.shield());
            }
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
     * <p>Used for display: the printed value is the reliable baseline until the client entity health
     * has been observed consistent with it.
     */
    static float parseHealthText(String stripped) {
        Matcher m = HEALTH_PAIR.matcher(stripped);
        if (!m.find()) {
            return Float.NaN;
        }
        return scaledValue(m.group("cur"));
    }

    /**
     * Whether an entity's client health agrees closely enough with the printed nametag health to be
     * displayed. At spawn the entity can still carry a placeholder (1024), which is far from the real
     * printed pool and therefore fails this check.
     */
    static boolean healthMatches(float entity, float printed) {
        if (Float.isNaN(entity) || Float.isNaN(printed)) {
            return false;
        }
        return Math.abs(entity - printed)
                <= Math.max(100.0f, Math.abs(printed) * 0.10f);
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

    static boolean shouldRedraw(boolean includeOthers, String owner, String localName) {
        return includeOthers || SlayerLabelBinding.isOwnedBy(owner, localName);
    }

    private static boolean visible(Tracked card) {
        var player = Minecraft.getInstance().player;
        return shouldRedraw(ConfigManager.get().slayerNametagBlock.slayerNametagOthersEnabled,
                card.owner, player == null ? null : player.getName().getString());
    }

    /** Hide only the exact health and clock labels of a card allowed by the current settings. */
    public static boolean shouldHide(Entity entity) {
        Tracked card = BY_STAND.get(entity);
        if (card == null || card.boss.isRemoved()) return false;
        var cfg = ConfigManager.get().slayerNametagBlock;
        return cfg.slayerNametagEnabled && cfg.slayerNametagHideOriginal && visible(card);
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
        var cfg = ConfigManager.get().slayerNametagBlock;
        if (!cfg.slayerNametagEnabled || TRACKED.isEmpty()) {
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
            if (visible(tracked)) out.add(new Entry(tracked));
        }
        return out;
    }

    /** Read-only view of one tracked boss, so the renderer does not reach into the tracker's state. */
    public record Entry(Entity boss, String name, int tier, String owner, boolean dying,
                        int deathTicks, int fightTicks, int hits, float health,
                        float countdown, float laser, float vulnerable, float protectedPct,
                        char phaseGlyph, BlazeSlayerHelper.Shield shield, net.minecraft.world.phys.Vec3 deathPosition) {

        private Entry(Tracked tracked) {
            this(tracked.boss, tracked.name, tracked.tier, tracked.owner, tracked.dying(),
                    Math.max(0, tracked.deathTicks),
                    Math.max(0, tracked.fightTicks),
                    tracked.hits,
                    tracked.displayHealth(),
                    tracked.liveCountdown(),
                    tracked.laserCountdown(),
                    tracked.vulnerable,
                    tracked.protectedPct,
                    tracked.phaseGlyph,
                    tracked.shield,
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
    }
}
