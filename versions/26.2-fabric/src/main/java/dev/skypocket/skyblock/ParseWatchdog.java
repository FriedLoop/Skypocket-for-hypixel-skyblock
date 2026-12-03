package dev.skypocket.skyblock;

import dev.skypocket.SkyPocketLog;

/**
 * Turns a silent parse failure into one WARN, once per session, per parser.
 *
 * <h2>The problem this solves</h2>
 *
 * <p>Every parser in this package reads text the server writes for humans: a tab line like
 * {@code "Mining Speed: 8015"}, an action-bar line carrying a resource-pack glyph, a chat sentence
 * ending in {@code "is now available!"}. They all fail the same way - the pattern stops matching, the
 * feature goes quiet, and nothing is logged - so a player cannot tell "the mod is broken" from "there
 * is no data yet", and a bug report contains no evidence either way.
 *
 * <h2>Why the obvious fix is wrong</h2>
 *
 * <p>Logging on every miss would be useless: most lines the client sees are not ours. A chat line
 * about a party invite failing to match {@code "You used your ..."} is the normal case, not a fault.
 * Nor is "never matched at all" interesting - that is a feature the player has not used yet.
 *
 * <p>What <em>is</em> worth a warning is the transition: <b>a parser that used to match has stopped</b>.
 * That is the signature of the server changing its format, and it is exactly the case where the
 * current code says nothing. So {@link #succeeded()} records that the parser works, and
 * {@link #failed(String)} only reports once that has happened and the silence has lasted
 * {@link #SILENCE_MS}.
 *
 * <h2>Session scope</h2>
 *
 * <p>A parser is per-server: switching servers legitimises starting over, so {@link #resetSession()}
 * clears the "already reported" latch. That is the same lifecycle boundary the trackers use - see
 * {@code net.ClientSession}.
 */
public final class ParseWatchdog {

    /** How long a previously-working parser may keep failing before we say so. */
    private static final long SILENCE_MS = 60_000L;

    /** Longest sample line quoted in the warning; a tab line is short, a malformed one may not be. */
    private static final int SAMPLE_LIMIT = 160;

    private final String what;
    private final SkyPocketLog log;

    /** 0 until the parser first matches; the proof that the pattern is right for this server. */
    private long lastSuccessMs;
    /** When the current run of misses started, 0 while the parser is succeeding. */
    private long failingSinceMs;
    /** One warning per session per parser. */
    private boolean reported;

    private ParseWatchdog(String what, SkyPocketLog log) {
        this.what = what;
        this.log = log;
    }

    /**
     * A watchdog for one parser.
     *
     * @param what what stopped matching, phrased to complete "X stopped matching"; used as the
     *             warning's subject
     * @param area the {@link SkyPocketLog} area, so the line lands next to that tracker's other logs
     */
    public static ParseWatchdog of(String what, String area) {
        return new ParseWatchdog(what, SkyPocketLog.of(area));
    }

    /** Records that the parser matched. Call on every successful parse. */
    public void succeeded() {
        lastSuccessMs = System.currentTimeMillis();
        failingSinceMs = 0;
        reported = false;
    }

    /**
     * Records that the parser did not match this input.
     *
     * <p>Silent unless this parser has matched at least once before (so it is known to work against
     * this server's format) and has been failing for {@link #SILENCE_MS}. Reports at most once per
     * session, so a format change produces one line rather than one per frame.
     *
     * @param sample the input that failed, quoted in the warning; pass {@code null} when the parser
     *               is looking at a whole source rather than one line
     */
    public void failed(String sample) {
        if (lastSuccessMs == 0 || reported) {
            // Never matched: either the player has not reached this feature, or the pattern was
            // wrong from the start - which is a different bug, and one a startup warning would
            // not have caught either.
            return;
        }
        long now = System.currentTimeMillis();
        if (failingSinceMs == 0) {
            failingSinceMs = now;
            return;
        }
        if (now - failingSinceMs < SILENCE_MS) {
            return;
        }
        reported = true;
        log.warn("{} stopped matching. It last parsed something {}s ago. This usually means the "
                        + "server changed its format; the feature is silently off until the pattern "
                        + "is updated. Sample input: '{}'",
                what, (now - lastSuccessMs) / 1000, sample == null ? "-" : truncate(sample));
    }

    /**
     * Clears the session latch so the next failure is reported again.
     *
     * <p>Called when the client leaves a server: a format that worked there says nothing about the
     * next one.
     */
    public void resetSession() {
        lastSuccessMs = 0;
        failingSinceMs = 0;
        reported = false;
    }

    private static String truncate(String text) {
        return text.length() <= SAMPLE_LIMIT ? text : text.substring(0, SAMPLE_LIMIT) + "...";
    }
}
