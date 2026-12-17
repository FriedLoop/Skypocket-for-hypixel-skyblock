package dev.skypocket.skyblock.mining;

import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SidebarSnapshot;
import dev.skypocket.net.SkyBlockDetector;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import dev.skypocket.skyblock.TabListText;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Answers "is the player currently in one of the mining islands?" from the server text.
 *
 * <p>The sidebar is authoritative but only carries the specific area (for example
 * {@code Dwarven Village}), never the island name. Known mining sub-areas are therefore kept in
 * the sets below. When the sidebar gives no mining match - including a missing or
 * unreadable sidebar - the tab list's {@code Info} widget ({@code Area: Dwarven Mines}) is used as
 * a fallback. If neither source names a mining area, the player is treated as not mining.
 *
 * <p>Sidebar lines are located by the area glyph Hypixel sends ({@code \uE067}; the Rift uses
 * {@code \uE020}), and the text after it is the specific area.
 */
public final class MiningAreaTracker implements ClientSession.SessionScoped {
    private static final long POLL_INTERVAL_MS = 500;
    private static final long ARRIVAL_PROBE_MS = 10000;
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
    private static final ArrivalProbe ARRIVAL = new ArrivalProbe();

    @FunctionalInterface
    public interface EnterMining {
        void onEnterMining(Minecraft client);
    }

    /** Fired once per arrival, after the new location is confirmed. */
    public static final Event<EnterMining> ENTER_MINING = EventFactory.createArrayBacked(
            EnterMining.class, listeners -> client -> {
                for (EnterMining listener : listeners) {
                    listener.onEnterMining(client);
                }
            });

    private MiningAreaTracker() {
    }

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    @Override
    public void resetSession() {
        lastCheckMs = 0;
        inMiningArea = false;
        ARRIVAL.begin();
    }

    public static void tick(Minecraft mc) {
        if (mc.getConnection() == null || mc.level == null || mc.player == null) {
            return;
        }
        if (ARRIVAL.poll(System.currentTimeMillis(), () -> arrivalArea(mc))) {
            ENTER_MINING.invoker().onEnterMining(mc);
        }
    }

    static boolean isAwaitingArrival() {
        return ARRIVAL.pending;
    }

    private static Area arrivalArea(Minecraft mc) {
        String sidebar = sidebarArea(SidebarSnapshot.read(mc), true);
        Area area = classify(sidebar, tabArea(TabListText.snapshot(mc).freshLines()));
        return area == Area.MINING && !SkyBlockDetector.isActive() ? Area.UNKNOWN : area;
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
        return classify(sidebarArea(SidebarSnapshot.read(mc), false), tabArea(TabListText.allLines(mc))) == Area.MINING;
    }

    enum Area { UNKNOWN, MINING, NON_MINING }

    static Area classify(String sidebar, String tab) {
        if (sidebar != null && isMiningSubArea(sidebar)) {
            return Area.MINING;
        }
        if (tab == null) {
            // An unfamiliar sidebar sub-area could still belong to a mining island.
            return Area.UNKNOWN;
        }
        return MINING_MAIN_AREAS.contains(normalize(tab)) ? Area.MINING : Area.NON_MINING;
    }

    static final class ArrivalProbe {
        private boolean pending;
        private long deadline;
        private long nextCheck;

        void begin() {
            pending = true;
            deadline = 0;
            nextCheck = 0;
        }

        boolean poll(long now, Supplier<Area> detect) {
            if (!pending || now < nextCheck) return false;
            if (deadline == 0) deadline = now + ARRIVAL_PROBE_MS;
            if (now >= deadline) {
                pending = false;
                return false;
            }
            Area area = detect.get();
            pending = area == Area.UNKNOWN;
            nextCheck = now + POLL_INTERVAL_MS;
            return area == Area.MINING;
        }
    }

    private static boolean isMiningSubArea(String area) {
        String normalized = normalize(area);
        return DWARVEN_MINES.contains(normalized)
                || CRYSTAL_HOLLOWS.contains(normalized)
                || MINESHAFT.contains(normalized)
                || GOLEMFORGE.contains(normalized);
    }

    static String sidebarArea(SidebarSnapshot sidebar, boolean freshOnly) {
        for (SidebarSnapshot.Row row : sidebar.rows()) {
            String area = !freshOnly || row.freshDisplay() ? areaFromLine(row.display()) : null;
            if (area != null) {
                return area;
            }
            // Some servers keep the visible line in the team prefix/suffix around the score
            // holder's name; check that form as a fallback too.
            area = !freshOnly || row.freshTeam() ? areaFromLine(row.teamText()) : null;
            if (area != null) {
                return area;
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

    private static String tabArea(List<String> lines) {
        for (String line : lines) {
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
