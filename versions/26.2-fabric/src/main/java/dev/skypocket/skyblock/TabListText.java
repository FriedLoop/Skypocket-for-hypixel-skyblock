package dev.skypocket.skyblock;

import dev.skypocket.net.ClientSession;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Reads Hypixel's tab list, which carries server info either as fake players (often
 * one line per entry) or as the tab header/footer block (the {@code "Stats:"} panel).
 * Shared by every tracker that parses server state out of the tab.
 */
public final class TabListText implements ClientSession.SessionScoped {
    /** Tab header/footer with original line breaks, kept from the customisation packet. */
    private static String header = "";
    private static String footer = "";
    private static final TabListText INSTANCE = new TabListText();
    private static ClientPacketListener cachedConnection;
    private static ClientLevel cachedLevel;
    private static Snapshot cached;
    private static final Set<UUID> UPDATED_PLAYERS = new HashSet<>();
    private static boolean headerUpdated;

    /**
     * Immutable views of the same Tab data. Fresh lines come from rows updated after the last
     * connection or level reset. The connection can retain older rows during a transfer.
     */
    public record Snapshot(List<String> entries, List<String> flat, List<String> lines, List<String> freshLines) {
        public Snapshot {
            entries = List.copyOf(entries);
            flat = List.copyOf(flat);
            lines = List.copyOf(lines);
            freshLines = List.copyOf(freshLines);
        }

        static Snapshot from(List<String> entries, List<String> freshEntries) {
            List<String> flat = new ArrayList<>(entries.size());
            List<String> lines = new ArrayList<>(entries.size());
            for (String entry : entries) {
                flat.add(entry.replace('\n', ' '));
                entry.lines().filter(line -> !line.isEmpty()).forEach(lines::add);
            }
            List<String> freshLines = freshEntries.stream().flatMap(String::lines)
                    .filter(line -> !line.isEmpty()).toList();
            return new Snapshot(entries, flat, lines, freshLines);
        }
    }

    private TabListText() {
    }

    public static void init() {
        ClientSession.register(INSTANCE);
        ClientSession.registerLevelScoped(TabListText::invalidateFreshness);
        ClientTickEvents.START_CLIENT_TICK.register(client -> cached = null);
    }

    @Override
    public void resetSession() {
        clear();
    }

    /** Tab customisation packet: the block shown above / below the player list. */
    public static void onTabList(Component headerText, Component footerText) {
        header = headerText == null ? "" : headerText.getString();
        footer = footerText == null ? "" : footerText.getString();
        headerUpdated = true;
        cached = null;
    }

    public static void clear() {
        header = "";
        footer = "";
        invalidateFreshness();
    }

    private static void invalidateFreshness() {
        UPDATED_PLAYERS.clear();
        headerUpdated = false;
        cached = null;
        cachedLevel = null;
        cachedConnection = null;
    }

    public static void onPlayerTextUpdated(UUID id) {
        UPDATED_PLAYERS.add(id);
        cached = null;
    }

    public static void onPlayersRemoved(List<UUID> ids) {
        UPDATED_PLAYERS.removeAll(ids);
        cached = null;
    }

    /** Flat text of every tab source: header, footer, then each fake-player entry. */
    public static List<String> all(Minecraft mc) {
        return snapshot(mc).flat();
    }

    /**
     * Every tab line on its own: the header, the footer, then each fake-player entry, with the
     * newlines Hypixel uses to stack several values inside one entry split into separate lines.
     *
     * <p>{@link #all} deliberately flattens those newlines into spaces (its consumers each want a
     * single value), which makes a stacked <em>block</em> - the {@code "Commissions:"} list, say -
     * impossible to take apart again. Anything parsing such a list wants this method instead.
     */
    public static List<String> allLines(Minecraft mc) {
        return snapshot(mc).lines();
    }

    /** Lazily captures once per client tick, with immediate invalidation on header updates. */
    public static Snapshot snapshot(Minecraft mc) {
        ClientPacketListener connection = mc.getConnection();
        if (cached == null || connection != cachedConnection || mc.level != cachedLevel) {
            List<String> entries = new ArrayList<>();
            List<String> fresh = new ArrayList<>();
            if (connection != null) {
                if (!header.isEmpty()) entries.add(header);
                if (!footer.isEmpty()) entries.add(footer);
                if (headerUpdated) fresh.addAll(entries);
                for (PlayerInfo info : orderedPlayers(connection)) {
                    String entry = rawEntry(mc, info);
                    if (entry != null && !entry.isEmpty()) {
                        entries.add(entry);
                        if (UPDATED_PLAYERS.contains(info.getProfile().id())) fresh.add(entry);
                    }
                }
            }
            cached = Snapshot.from(entries, fresh);
            cachedConnection = connection;
            cachedLevel = mc.level;
        }
        return cached;
    }

    /**
     * The tab entries in the order they are displayed in.
     *
     * <p>{@code getOnlinePlayers()} hands back a {@code HashMap}'s values - an order with nothing to
     * do with the tab list - so a block that spans several entries (the {@code "Commissions:"}
     * list) comes out shuffled without this. Vanilla sorts the same way for its own tab overlay
     * ({@link PlayerInfo#getTabListOrder()}, see {@code PlayerTabOverlay}), which is also what makes
     * "keep the tab order" meaningful for anything stacking several tab lines.
     */
    private static List<PlayerInfo> orderedPlayers(ClientPacketListener conn) {
        List<PlayerInfo> players = new ArrayList<>(conn.getOnlinePlayers());
        players.sort(Comparator.comparingInt(PlayerInfo::getTabListOrder));
        return players;
    }

    /** Tab text for one entry with its newlines intact (see {@link #allLines}). */
    static String rawEntry(Minecraft mc, PlayerInfo info) {
        Component name = info.getTabListDisplayName();
        if (name != null) {
            return name.getString();
        }
        // Some servers render tab info as team prefix/suffix around the profile name.
        PlayerTeam team = mc.level == null
                ? null
                : mc.level.getScoreboard().getPlayersTeam(info.getProfile().name());
        if (team == null) {
            return null;
        }
        Component prefix = team.getPlayerPrefix();
        Component suffix = team.getPlayerSuffix();
        return (prefix == null ? "" : prefix.getString())
                + info.getProfile().name()
                + (suffix == null ? "" : suffix.getString());
    }

}
