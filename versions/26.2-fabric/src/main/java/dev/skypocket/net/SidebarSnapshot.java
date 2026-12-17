package dev.skypocket.net;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Client-thread snapshot shared by the SkyBlock gate and mining-area detection. */
public record SidebarSnapshot(String name, String title, List<Row> rows) {
    public record Row(String display, String teamText, boolean freshDisplay, boolean freshTeam) {}

    public SidebarSnapshot {
        rows = List.copyOf(rows);
    }

    private static final SidebarSnapshot EMPTY = new SidebarSnapshot("", "", List.of());
    private static SidebarSnapshot cached;
    private static ClientLevel cachedLevel;
    private record ScoreRow(String objective, String owner) {}
    private static final Set<ScoreRow> UPDATED_SCORES = new HashSet<>();
    private static final Set<String> UPDATED_TEAMS = new HashSet<>();

    public static void init() {
        ClientTickEvents.START_CLIENT_TICK.register(client -> invalidate());
        ClientSession.registerLevelScoped(SidebarSnapshot::reset);
    }

    private static void reset() {
        UPDATED_SCORES.clear();
        UPDATED_TEAMS.clear();
        invalidate();
    }

    public static void onScoreUpdated(String objective, String owner) {
        UPDATED_SCORES.add(new ScoreRow(objective, owner));
        invalidate();
    }

    public static void onTeamUpdated(String team) {
        UPDATED_TEAMS.add(team);
        invalidate();
    }

    private static void invalidate() {
        cached = null;
        cachedLevel = null;
    }

    public static SidebarSnapshot read(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) return EMPTY;
        if (cached == null || cachedLevel != level) {
            cached = capture(level.getScoreboard());
            cachedLevel = level;
        }
        return cached;
    }

    private static SidebarSnapshot capture(Scoreboard scoreboard) {
        Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return EMPTY;
        List<Row> rows = new ArrayList<>();
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
            String display = entry.display() != null ? entry.display().getString()
                    : entry.ownerName() != null ? entry.ownerName().getString() : "";
            String owner = entry.owner();
            PlayerTeam team = owner == null ? null : scoreboard.getPlayersTeam(owner);
            String teamText = team == null ? "" : text(team.getPlayerPrefix()) + owner + text(team.getPlayerSuffix());
            boolean freshDisplay = UPDATED_SCORES.contains(new ScoreRow(objective.getName(), owner));
            boolean freshTeam = team != null && UPDATED_TEAMS.contains(team.getName());
            rows.add(new Row(display, teamText, freshDisplay, freshTeam));
        }
        return new SidebarSnapshot(objective.getName(), objective.getDisplayName().getString(), rows);
    }

    private static String text(Component component) {
        return component == null ? "" : component.getString();
    }
}
