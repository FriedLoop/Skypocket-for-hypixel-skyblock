package dev.skypocket.skyblock.mining;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.feature.MiningAbilityReminderConfig;
import dev.skypocket.i18n.Localization;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SidebarSnapshot;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.ParseWatchdog;
import dev.skypocket.skyblock.TabListText;
import dev.skypocket.sound.SoundManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Polls the Pickaxe Ability widget and alerts on chat-reported readiness. */
public final class MiningAbilityTracker implements ClientSession.SessionScoped {
    private static final long STALE_TTL_MS = 30000;
    private static final Pattern COUNTDOWN = Pattern.compile("(\\d{1,9})\\s*s");
    private static final ParseWatchdog WATCHDOG =
            ParseWatchdog.of("The pickaxe-ability entry of the tab list", "miningAbility");
    private static final MiningAbilityCooldown COOLDOWN = new MiningAbilityCooldown();
    private static final MiningCooldownPolling POLLING = new MiningCooldownPolling();
    private static final MiningAbilityReminder REMINDER = new MiningAbilityReminder();
    private static final MiningAbilityTracker INSTANCE = new MiningAbilityTracker();

    private static long lastSeenMs;

    private MiningAbilityTracker() {}

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> REMINDER.resetConnection());
        MiningAbilityEvents.CHAT_TRANSITION.register(MiningAbilityTracker::onTransition);
        MiningAreaTracker.ENTER_MINING.register(client -> {
            POLLING.start(System.currentTimeMillis(), false);
            tick(client);
        });
    }

    public static void tick(Minecraft mc) {
        MiningAbilityReminderConfig config = ConfigManager.get().miningAbilityReminderBlock;
        long now = System.currentTimeMillis();
        boolean allowed = refreshReminder(mc, config, now);
        if (mc.player == null || !config.miningAbilityReminderEnabled || !allowed) {
            clearCooldown();
            return;
        }
        if (!config.miningAbilityCooldownEnabled) {
            lastSeenMs = 0;
            POLLING.reset();
            return;
        }
        if (MiningAreaTracker.isAwaitingArrival()) {
            return;
        }
        if (!POLLING.isDue(now)) {
            return;
        }
        for (String line : TabListText.snapshot(mc).freshLines()) {
            MiningCooldownPolling.Sample sample = readTabLine(line, now);
            if (sample != MiningCooldownPolling.Sample.MISSING) {
                POLLING.finishPoll(now, sample);
                WATCHDOG.succeeded();
                lastSeenMs = now;
                return;
            }
        }
        POLLING.finishPoll(now, MiningCooldownPolling.Sample.MISSING);
        WATCHDOG.failed(null);
        if (!POLLING.isRetrying(now) && now - lastSeenMs > STALE_TTL_MS) {
            COOLDOWN.clearDisplay();
        }
    }

    private static void onTransition(MiningAbilityEvents.Transition transition) {
        MiningAbilityReminderConfig config = ConfigManager.get().miningAbilityReminderBlock;
        if (!config.miningAbilityReminderEnabled
                || (!config.miningAbilityAlertEnabled && !config.miningAbilityCooldownEnabled)) {
            return;
        }
        long now = transition.receivedAtMs();
        MiningAbility ability = transition.ability();
        switch (transition.kind()) {
            case USED -> {
                if (!SkyBlockDetector.isActive()) return;
                COOLDOWN.used(ability, now);
                POLLING.start(now, true);
                REMINDER.used(ability);
            }
            case READY -> {
                boolean allowed = refreshReminder(Minecraft.getInstance(), config, now);
                if (allowed) COOLDOWN.readyMessage(ability, now);
                if (config.miningAbilityAlertEnabled) {
                    playReminder(REMINDER.ready(ability, transition.source(), allowed, now), config);
                }
            }
            case EXPIRED -> {}
        }
    }

    private static boolean refreshReminder(Minecraft mc, MiningAbilityReminderConfig config, long now) {
        boolean skyBlock = SkyBlockDetector.isOnSkyBlock();
        boolean allowed = skyBlock || !ConfigManager.get().skyBlockModulesOnly;
        boolean awaitingArea = MiningAreaTracker.isAwaitingArrival();
        boolean outside = !allowed && !awaitingArea && SidebarSnapshot.read(mc).rows().stream()
                .anyMatch(row -> row.freshDisplay() || row.freshTeam());
        if (!config.miningAbilityReminderEnabled || !config.miningAbilityAlertEnabled) {
            REMINDER.clearNotifications();
        }
        playReminder(REMINDER.observe(skyBlock, allowed, awaitingArea, outside, now), config);
        return allowed;
    }

    private static void playReminder(MiningAbility ready, MiningAbilityReminderConfig config) {
        if (ready != null) {
            SoundManager.play(config.miningAbilityReminderSound,
                    config.miningAbilityReminderVolume, config.miningAbilityReminderPitch);
        }
    }

    private static MiningCooldownPolling.Sample readTabLine(String line, long now) {
        String widgetLabel = "Pickaxe Ability:";
        line = line.strip();
        if (line.startsWith(widgetLabel)) {
            line = line.substring(widgetLabel.length()).stripLeading();
        }
        int colon = line.indexOf(':');
        if (colon < 0) return MiningCooldownPolling.Sample.MISSING;
        String label = line.substring(0, colon).strip();
        for (MiningAbility ability : MiningAbility.values()) {
            if (!label.endsWith(ability.matchName)) continue;
            String value = line.substring(colon + 1).strip();
            if (value.equalsIgnoreCase("Available")) {
                COOLDOWN.tabAvailable(ability, now);
                return MiningCooldownPolling.Sample.AVAILABLE;
            }
            Matcher countdown = COUNTDOWN.matcher(value);
            if (countdown.matches()) {
                return COOLDOWN.tabCountdown(ability, Integer.parseInt(countdown.group(1)), now)
                        ? MiningCooldownPolling.Sample.COUNTDOWN : MiningCooldownPolling.Sample.UNCHANGED_COUNTDOWN;
            }
        }
        return MiningCooldownPolling.Sample.MISSING;
    }

    public static long reminderRemainingMs() {
        return REMINDER.remainingMs(System.currentTimeMillis());
    }

    public static MiningAbility reminderAbility() {
        return REMINDER.visibleAbility(System.currentTimeMillis());
    }

    public static boolean needsWidgetHint() {
        MiningAbilityReminderConfig config = ConfigManager.get().miningAbilityReminderBlock;
        return config.miningAbilityReminderEnabled && config.miningAbilityCooldownEnabled
                && SkyBlockDetector.isActive() && MiningAreaTracker.isInMiningArea()
                && (lastSeenMs == 0 || System.currentTimeMillis() - lastSeenMs > STALE_TTL_MS);
    }

    private static void clearCooldown() {
        COOLDOWN.reset();
        POLLING.reset();
        lastSeenMs = 0;
    }

    @Override
    public void resetSession() {
        WATCHDOG.resetSession();
        clearCooldown();
        REMINDER.beginArrival(System.currentTimeMillis());
    }

    public static String hudLine() {
        long now = System.currentTimeMillis();
        MiningAbility ability = COOLDOWN.visibleAbility(now);
        if (ability == null) return null;
        if (COOLDOWN.state() == MiningAbilityCooldown.State.AVAILABLE) {
            return ability.matchName + ": " + Localization.tr("可用!");
        }
        int seconds = COOLDOWN.remainingSeconds(now);
        return ability.matchName + ": " + (seconds <= 0 ? "..." : seconds + "s");
    }

    public static int hudColor() {
        long now = System.currentTimeMillis();
        // A hidden, expired ready state must not turn the editor's 60s cooldown sample green.
        if (COOLDOWN.visibleAbility(now) == null) return 0xFFFF5555;
        if (COOLDOWN.state() == MiningAbilityCooldown.State.AVAILABLE) return 0xFF55FF55;
        long duration = COOLDOWN.learnedDurationMs();
        int remaining = COOLDOWN.remainingSeconds(now);
        return duration > 0 && remaining >= 0 && remaining * 2000L <= duration ? 0xFFFFAA00 : 0xFFFF5555;
    }
}
