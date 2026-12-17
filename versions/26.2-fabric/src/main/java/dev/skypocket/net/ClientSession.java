package dev.skypocket.net;

import dev.skypocket.SkyPocketLog;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * The one place that knows a client session ended.
 *
 * <h2>Why this exists</h2>
 *
 * <p>Every SkyBlock tracker keeps static state - learned mining speeds, ability cooldowns, tab text,
 * the last confirmed block - because the data arrives from a server that never says "that was the
 * last one". Without a session boundary those values survive into the next server, and the clean-up
 * that does exist is scattered: a {@code getConnection() == null} check in one tracker, a
 * {@code lastLevel != mc.level} comparison in two others, a TTL in a fourth. Three mechanisms for
 * one concept, each covering only the tracker its author was working on. A new tracker is as likely
 * to copy the wrong one as the right one.
 *
 * <p>So: one hook, one contract. Anything holding state derived from the current server implements
 * {@link SessionScoped} and registers itself.
 *
 * <h2>Both events matter</h2>
 *
 * <p>{@code DISCONNECT} covers quitting to the menu and being kicked. It does not cover moving
 * between servers without leaving the client - a proxy's {@code /server} command, Hypixel's own
 * lobby transfer - because the client network handler is swapped rather than closed. {@code JOIN}
 * does fire in that case, so both reset.
 *
 * <p>Resetting on {@code JOIN} as well is harmless: at that point no state from the new server has
 * been read yet.
 */
public final class ClientSession {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("session");

    /**
     * Implemented by anything holding state that must not survive a server change.
     *
     * <p><b>Reset everything.</b> Not "the fields this feature needs right now" - all of them,
     * including learned tables, debug counters and one-shot log latches. A partial reset is worse
     * than none: it hides the fields that were forgotten.
     */
    public interface SessionScoped {
        /** Forgets everything derived from the current server. Must not throw. */
        void resetSession();
    }

    private static final List<SessionScoped> SCOPED = new ArrayList<>();
    private static final List<SessionScoped> LEVEL_SCOPED = new ArrayList<>();

    private ClientSession() {
    }

    /** Registers a holder of session state. Called from client init, before any join can happen. */
    public static void register(SessionScoped scoped) {
        if (scoped != null && !SCOPED.contains(scoped)) {
            SCOPED.add(scoped);
        }
    }

    /** Also clears observations on a level replacement within the same connection. */
    public static void registerLevelScoped(SessionScoped scoped) {
        register(scoped);
        if (scoped != null && !LEVEL_SCOPED.contains(scoped)) {
            LEVEL_SCOPED.add(scoped);
        }
    }

    /** Installs the hook. Called once from the client initialiser. */
    public static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetAll("disconnect"));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetAll("join"));
        ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) ->
                resetLevel("level changed"));
        LOGGER.debug("session hook installed ({} scoped holder(s))", SCOPED.size());
    }

    /**
     * Resets every registered holder.
     *
     * <p>Public so a reset can be forced (a debug command, a test), and so the initialiser can be
     * called before the hook is installed without ordering surprises.
     *
     * <p>A failure in one holder must not stop the others: the remaining resets are exactly what a
     * player needs after a server change, and a broken tracker is a smaller problem than a session
     * that keeps stale state everywhere.
     */
    public static void resetAll(String why) {
        reset(SCOPED, why);
    }

    /** Clears world observations after a level change or an in-place player transfer. */
    public static void resetLevel(String why) {
        reset(LEVEL_SCOPED, why);
    }

    private static void reset(List<SessionScoped> holders, String why) {
        LOGGER.debug("session reset ({}): {} holder(s)", why, holders.size());
        for (SessionScoped scoped : holders) {
            try {
                scoped.resetSession();
            } catch (Throwable t) {
                LOGGER.warn("session reset failed for {}: {}", scoped.getClass().getName(), t.toString());
            }
        }
    }

    /** How many holders are registered; used by a test to prove the wiring ran. */
    public static int registeredCount() {
        return SCOPED.size();
    }
}
