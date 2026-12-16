package dev.skypocket.skyblock;

import dev.skypocket.net.ClientSession;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.DisplaySlot;

import java.util.Locale;
import java.util.Set;

/**
 * Answers "is the player currently in one of the mining islands?" from the server text.
 *
 * <p>The sidebar is authoritative but only carries the specific area (for example
 * {@code Dwarven Village}), never the island name. Known mining sub-areas are therefore kept in
 * {@link #MINING_SUB_AREAS}. When the sidebar gives no mining match - including a missing or
 * unreadable sidebar - the tab list's {@code Info} widget ({@code Area: Dwarven Mines}) is used as
 * a fallback. If neither source names a mining area, the player is treated as not mining.
 *
 * <p>Sidebar lines are located by the area glyph Hypixel sends ({@code \uE067}; the Rift uses
 * {@code \uE020}), and the text after it is the specific area. Reading is throttled because the
 * answer is only consumed by the Click GUI's warning icon.
 */
public final class MiningAreaTracker implements ClientSession.SessionScoped {
    private static final long POLL_INTERVAL_MS = 500;
    private static final char AREA_GLYPH = '\uE067';
    private static final char RIFT_AREA_GLYPH = '\uE020';
    private static final char AREA_GLYPH_ALT = '\u23E3';

    /** Specific sidebar areas belonging to Dwarven Mines (including Glacite Tunnels). */
    private static final Set<String> DWARVEN_MINES = lowerSet(
            "Dwarven Base Camp", "Fossil Research Center", "Glacite Tunnels",
            "Great Glacite Lake", "The Lift", "Dwarven Village", "Dwarven Mines",
            "Lava Springs", "Palace Bridge", "Royal Palace", "Grand Library",
            "Royal Quarters", "Barracks of Heroes", "Hanging Court", "Great Ice Wall",
            "Aristocrat Passage", "Royal Mines", "The Mist", "Divan's Gateway",
            "Cliffside Veins", "Forge Basin", "The Forge", "Rampart's Quarry",
            "Far Reserve", "Upper Mines", "Abandoned Quarry");

    /** Specific sidebar areas belonging to Crystal Hollows. */
    private static final Set<String> CRYSTAL_HOLLOWS = lowerSet(
            "Crystal Hollows", "Crystal Nucleus", "Goblin Holdout", "Goblin Queen's Den",
            "Jungle", "Jungle Temple", "Precursor Remnants", "Lost Precursor City",
            "Mithril Deposits", "Dragon's Lair", "Mines of Divan", "Magma Fields",
            "Khazad-d\u00fbm", "Fairy Grotto");

    /** Specific sidebar areas belonging to a Mineshaft. */
    private static final Set<String> MINESHAFT = lowerSet(
            "Mineshaft", "Glacite Mineshafts", "Glacite Mineshaft");

    /** Specific sidebar areas belonging to Golemforge. */
    private static final Set<String> GOLEMFORGE = lowerSet(
            "Golemforge", "Copper Mine", "Gold Mine", "Iron Mine");

    /** Main-area names that can appear on the tab list Info widget's {@code Area:} line. */
    private static final Set<String> MINING_MAIN_AREAS = lowerSet(
            "Dwarven Mines", "Crystal Hollows", "Mineshaft", "Glacite Mineshafts",
            "Golemforge");

    private static long lastCheckMs;
    private static boolean inMiningArea;
    private static final MiningAreaTracker INSTANCE = new MiningAreaTracker();

    private MiningAreaTracker() {
    }

    public static void init() {
        ClientSession.register(INSTANCE);
    }

    @Override
    public void resetSession() {
        lastCheckMs = 0;
        inMiningArea = false;
    }

    /** Whether the player is currently in one of the mining islands. */
    public static boolean isInMiningArea() {
        long now = System.currentTimeMillis();
        if (lastCheckMs == 0 || now - lastCheckMs >= POLL_INTERVAL_MS) {
            lastCheckMs = now;
            inMiningArea = detect(Minecraft.getInstance());
        }
        return inMiningArea;
    }

    private static boolean detect(Minecraft mc) {
        if (mc == null || mc.level == null) {
            return false;
        }
        String sidebarArea = sidebarArea(mc);
        if (sidebarArea != null && isMiningSubArea(sidebarArea)) {
            return true;
        }
        String tabArea = tabArea(mc);
        return tabArea != null && MINING_MAIN_AREAS.contains(normalize(tabArea));
    }

    private static boolean isMiningSubArea(String area) {
        String normalized = normalize(area);
        return DWARVEN_MINES.contains(normalized)
                || CRYSTAL_HOLLOWS.contains(normalized)
                || MINESHAFT.contains(normalized)
                || GOLEMFORGE.contains(normalized);
    }

    private static String sidebarArea(Minecraft mc) {
        Scoreboard board = mc.level.getScoreboard();
        Objective sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) {
            return null;
        }
        for (PlayerScoreEntry entry : board.listPlayerScores(sidebar)) {
            String display = entry.display() != null ? entry.display().getString()
                    : entry.ownerName() != null ? entry.ownerName().getString() : null;
            String area = areaFromLine(display);
            if (area != null) {
                return area;
            }
            // Some servers keep the visible line in the team prefix/suffix around the score
            // holder's name; check that form as a fallback too.
            String owner = entry.owner();
            if (owner != null) {
                PlayerTeam team = board.getPlayersTeam(owner);
                if (team != null) {
                    String joined = (team.getPlayerPrefix() == null ? ""
                                    : team.getPlayerPrefix().getString())
                            + owner
                            + (team.getPlayerSuffix() == null ? ""
                                    : team.getPlayerSuffix().getString());
                    area = areaFromLine(joined);
                    if (area != null) {
                        return area;
                    }
                }
            }
        }
        return null;
    }

    private static String areaFromLine(String line) {
        if (line == null) {
            return null;
        }
        int at = line.indexOf(AREA_GLYPH);
        if (at < 0) {
            at = line.indexOf(RIFT_AREA_GLYPH);
        }
        if (at < 0) {
            at = line.indexOf(AREA_GLYPH_ALT);
        }
        if (at < 0) {
            return null;
        }
        String area = line.substring(at + 1).trim();
        return area.isEmpty() ? null : area;
    }

    private static String tabArea(Minecraft mc) {
        for (String line : TabListText.allLines(mc)) {
            String text = line.trim();
            if (text.length() > 5 && text.regionMatches(true, 0, "Area:", 0, 5)) {
                String area = text.substring(5).trim();
                if (!area.isEmpty()) {
                    return area;
                }
            }
        }
        return null;
    }

    private static String normalize(String text) {
        return text.trim().toLowerCase(Locale.ROOT);
    }

    private static Set<String> lowerSet(String... values) {
        java.util.HashSet<String> out = new java.util.HashSet<>();
        for (String value : values) {
            out.add(normalize(value));
        }
        return Set.copyOf(out);
    }
}
