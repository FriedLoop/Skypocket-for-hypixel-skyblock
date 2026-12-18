package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.PingMonitor;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Guardian;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Measures the Voidgloom laser rotation and produces predicted directions for the current RTT.
 *
 * <p>The 24 Guardians form four directions 90 degrees apart. A reference Guardian's target
 * ArmorStand gives the current horizontal direction; the signed angular velocity is measured from
 * consecutive client ticks and extrapolated by the full round-trip time reported by
 * {@link PingMonitor}. The renderer draws the four prediction planes from the immutable per-tick
 * snapshots without touching vanilla particles or reading entities itself.
 */
public final class VoidgloomLaserPredictor implements ClientSession.SessionScoped {

    private static final double MAX_LATENCY_MS = 1000.0;
    private static final double OMEGA_ALPHA = 0.25;
    private static final double MAX_ANGLE_STEP = Math.PI / 2.0;
    private static final double MAX_SAMPLE_SECONDS = 1.0;
    /**
     * Voidgloom lasers always rotate clockwise when viewed from above. On Minecraft's x/z axes
     * clockwise increases atan2(dz, dx), so negative angular deltas are noise and are ignored.
     */
    private static final int LOCKED_DIRECTION = 1;
    private static final double HORIZONTAL_REACH = 0.5;
    private static final double VERTICAL_REACH = 5.0;
    private static final double GUARDIAN_QUERY_HORIZONTAL = 1.5;
    private static final double GUARDIAN_QUERY_VERTICAL = 6.0;

    private static final VoidgloomLaserPredictor INSTANCE = new VoidgloomLaserPredictor();
    private static final Map<Entity, BossState> STATES = new WeakHashMap<>();
    private static volatile List<PredictedLaser> snapshots = List.of();
    private static volatile Set<Integer> predictedGuardianIds = Set.of();

    private VoidgloomLaserPredictor() {
    }

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    @Override
    public void resetSession() {
        reset();
    }

    public static void reset() {
        STATES.clear();
        snapshots = List.of();
        predictedGuardianIds = Set.of();
    }

    /** Immutable per-tick prediction data for the world renderer. */
    public record PredictedLaser(double centerX, double centerZ, double minY, double maxY,
                                 double previousAngle, double angle, double length) {
    }

    /** Current prediction snapshots, empty when disabled or no laser is active. */
    public static List<PredictedLaser> snapshots() {
        return snapshots;
    }

    /**
     * Whether vanilla Guardian particle emission should be suppressed because this Guardian has
     * prediction planes and the hide-vanilla-particles sub-option is enabled.
     */
    public static boolean shouldHideVanillaParticles(Guardian guardian) {
        if (guardian == null) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        return cfg.endermanSlayerHelperBlock.endermanHelperEnabled
                && cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser
                && cfg.endermanSlayerHelperBlock.endermanHelperZeroPingHideParticles
                && SkyBlockDetector.isActive()
                && predictedGuardianIds.contains(guardian.getId());
    }

    /** Updates angular estimates and snapshots once per client tick. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            reset();
            return;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.endermanSlayerHelperBlock.endermanHelperEnabled
                || !cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser
                || !SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        List<Entity> bosses = EndermanSlayerHelper.trackedBossesForPrediction(cfg);
        if (bosses.isEmpty()) {
            reset();
            return;
        }
        Set<Entity> activeBosses = new HashSet<>(bosses);
        STATES.keySet().removeIf(entity -> entity.isRemoved() || !activeBosses.contains(entity));

        int rawLatency = PingMonitor.latency();
        boolean latencyKnown = rawLatency >= 0;
        double latencyMs = Math.min(MAX_LATENCY_MS, Math.max(0, rawLatency));
        long now = System.nanoTime();
        List<PredictedLaser> next = new ArrayList<>();
        Set<Integer> nextGuardianIds = new HashSet<>();

        for (Entity boss : bosses) {
            if (boss.isRemoved() || !boss.isAlive()) {
                STATES.remove(boss);
                continue;
            }
            List<Guardian> guardians = guardiansNear(level, boss);
            if (guardians.isEmpty()) {
                STATES.remove(boss);
                continue;
            }

            BossState state = STATES.get(boss);
            Guardian reference = null;
            Entity target = null;
            if (state != null && state.reference != null && !state.reference.isRemoved()
                    && guardians.contains(state.reference) && state.reference.hasActiveAttackTarget()) {
                Entity currentTarget = state.reference.getActiveAttackTarget();
                if (currentTarget != null) {
                    reference = state.reference;
                    target = currentTarget;
                }
            }
            if (reference == null) {
                for (Guardian guardian : guardians) {
                    if (guardian.hasActiveAttackTarget()) {
                        Entity currentTarget = guardian.getActiveAttackTarget();
                        if (currentTarget != null) {
                            reference = guardian;
                            target = currentTarget;
                            break;
                        }
                    }
                }
            }
            if (reference == null || target == null) {
                STATES.remove(boss);
                continue;
            }

            double angle = Math.atan2(target.getZ() - boss.getZ(), target.getX() - boss.getX());
            if (state == null) {
                state = new BossState();
                STATES.put(boss, state);
            }
            double omega = updateOmega(state, reference, target, angle, now);
            if (!latencyKnown) {
                state.hasLastPredictedAngle = false;
                continue;
            }

            double minY = Double.MAX_VALUE;
            double maxY = -Double.MAX_VALUE;
            for (Guardian guardian : guardians) {
                minY = Math.min(minY, guardian.getY());
                maxY = Math.max(maxY, guardian.getY());
            }
            double length = Math.hypot(target.getX() - boss.getX(), target.getZ() - boss.getZ());
            if (maxY <= minY || length < 0.5) {
                state.hasLastPredictedAngle = false;
                continue;
            }
            double predicted = predictAngle(angle, omega, latencyMs);
            double previous = state.hasLastPredictedAngle ? state.lastPredictedAngle : predicted;
            if (state.hasLastPredictedAngle
                    && Math.abs(angularDelta(previous, predicted)) > 0.5) {
                previous = predicted;
            }
            state.lastPredictedAngle = predicted;
            state.hasLastPredictedAngle = true;
            next.add(new PredictedLaser(boss.getX(), boss.getZ(), minY, maxY,
                    previous, predicted, length));
            for (Guardian guardian : guardians) {
                nextGuardianIds.add(guardian.getId());
            }
        }
        snapshots = List.copyOf(next);
        predictedGuardianIds = Set.copyOf(nextGuardianIds);
    }

    private static List<Guardian> guardiansNear(ClientLevel level, Entity boss) {
        List<Guardian> out = new ArrayList<>();
        for (Entity entity : level.getEntities(boss,
                boss.getBoundingBox().inflate(GUARDIAN_QUERY_HORIZONTAL,
                        GUARDIAN_QUERY_VERTICAL, GUARDIAN_QUERY_HORIZONTAL),
                candidate -> candidate instanceof Guardian)) {
            Guardian guardian = (Guardian) entity;
            if (Math.abs(guardian.getX() - boss.getX()) <= HORIZONTAL_REACH
                    && Math.abs(guardian.getZ() - boss.getZ()) <= HORIZONTAL_REACH
                    && Math.abs(guardian.getY() - boss.getY()) <= VERTICAL_REACH) {
                out.add(guardian);
            }
        }
        return out;
    }

    private static double updateOmega(BossState state, Guardian reference, Entity target,
                                      double angle, long now) {
        if (state.reference != reference || state.target != target) {
            state.reference = reference;
            state.target = target;
            state.lastAngle = angle;
            state.lastNanos = now;
            state.omega = 0.0;
            state.omegaReady = false;
            state.hasLastPredictedAngle = false;
            return 0.0;
        }
        double delta = angularDelta(state.lastAngle, angle);
        double elapsed = (now - state.lastNanos) / 1_000_000_000.0;
        if (elapsed > 0.0 && elapsed <= MAX_SAMPLE_SECONDS
                && Math.abs(delta) <= MAX_ANGLE_STEP
                && isForwardStep(delta)) {
            double sample = delta / elapsed;
            state.omega = state.omegaReady
                    ? state.omega * (1.0 - OMEGA_ALPHA) + sample * OMEGA_ALPHA
                    : sample;
            state.omegaReady = true;
        }
        state.lastAngle = angle;
        state.lastNanos = now;
        return state.omegaReady ? state.omega : 0.0;
    }

    /** Whether an angular delta agrees with the locked clockwise rotation direction. */
    static boolean isForwardStep(double delta) {
        return delta * LOCKED_DIRECTION >= 0.0;
    }

    static double normalizeAngle(double angle) {
        double normalized = angle % (Math.PI * 2.0);
        if (normalized > Math.PI) {
            normalized -= Math.PI * 2.0;
        } else if (normalized <= -Math.PI) {
            normalized += Math.PI * 2.0;
        }
        return normalized;
    }

    static double angularDelta(double previousAngle, double currentAngle) {
        return normalizeAngle(currentAngle - previousAngle);
    }

    static double predictAngle(double angle, double omega, double latencyMs) {
        double clamped = Math.min(MAX_LATENCY_MS, Math.max(0.0, latencyMs));
        return normalizeAngle(angle + omega * clamped / 1000.0);
    }

    private static final class BossState {
        private Guardian reference;
        private Entity target;
        private double lastAngle = Double.NaN;
        private long lastNanos;
        private double omega;
        private boolean omegaReady;
        private double lastPredictedAngle;
        private boolean hasLastPredictedAngle;
    }
}
