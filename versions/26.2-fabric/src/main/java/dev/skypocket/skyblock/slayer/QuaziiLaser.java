package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.PingMonitor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Guardian;

import java.util.List;

/** One rotating column of six beam endpoints, independent of the demon's Hellion Shield. */
public final class QuaziiLaser {
    private static final int ROWS = 6;
    private static final double STEP = Math.toRadians(3);
    private static final Rotation rotation = new Rotation();
    private static Entity source;
    private static ArmorStand bottom;
    private static int searchDelay;
    private static List<VoidgloomLaserPredictor.PredictedLaser> snapshot = List.of();

    private QuaziiLaser() {}

    public static List<VoidgloomLaserPredictor.PredictedLaser> snapshots() { return snapshot; }

    static void reset() {
        source = null;
        bottom = null;
        searchDelay = 0;
        rotation.clear();
        snapshot = List.of();
    }

    public static void tick(Entity quazii) {
        if (source != quazii) reset();
        if (quazii == null) return;
        var level = Minecraft.getInstance().level;
        if (level == null || SlayerBossTracker.gone(quazii)) {
            reset();
            return;
        }
        source = quazii;
        if (bottom != null && !column(level, quazii, bottom)) {
            bottom = null;
            snapshot = List.of();
            rotation.clear();
        }
        if (bottom == null) {
            if (searchDelay-- > 0) return;
            searchDelay = 2;
            bottom = find(level, quazii);
            if (bottom == null) return;
            searchDelay = 0;
        }
        double dx = bottom.getX() - quazii.getX(), dz = bottom.getZ() - quazii.getZ();
        double angle = Math.atan2(dz, dx);
        double predicted = rotation.advance(angle, System.nanoTime(), PingMonitor.latency());
        if (!Double.isFinite(predicted)) {
            snapshot = List.of();
            return;
        }
        double previous = snapshot.isEmpty() ? predicted : snapshot.getFirst().angle();
        if (Math.abs(VoidgloomLaserPredictor.angularDelta(previous, predicted)) > .5) previous = predicted;
        snapshot = List.of(new VoidgloomLaserPredictor.PredictedLaser(quazii.getX(), quazii.getZ(),
                bottom.getY(), level.getEntity(bottom.getId() + ROWS - 1).getY(), previous, predicted, Math.hypot(dx, dz)));
    }

    private static ArmorStand find(ClientLevel level, Entity quazii) {
        ArmorStand found = null;
        for (Entity entity : level.getEntities(quazii, quazii.getBoundingBox().inflate(11, 1, 11),
                e -> e instanceof ArmorStand)) {
            ArmorStand stand = (ArmorStand) entity;
            if (!column(level, quazii, stand)) continue;
            if (found != null) return null;
            found = stand;
        }
        return found;
    }

    // In the trace the six target stands were spawned in order, spaced 0.6 blocks apart.
    // Reject a partial or unrelated stack instead of projecting a phantom laser.
    private static boolean column(ClientLevel level, Entity boss, ArmorStand base) {
        if (base.isRemoved() || !nearBase(Math.hypot(base.getX() - boss.getX(), base.getZ() - boss.getZ()),
                base.getY() - boss.getY())) return false;
        for (int i = 0; i < ROWS; i++) {
            Entity row = level.getEntity(base.getId() + i);
            if (!(row instanceof ArmorStand) || row.isRemoved()
                    || (row.getCustomName() != null && !row.getCustomName().getString().isBlank())
                    || !aligned(i, row.getX() - base.getX(), row.getY() - base.getY(),
                            row.getZ() - base.getZ())) return false;
        }
        return true;
    }

    static boolean nearBase(double distance, double dy) {
        return Math.abs(distance - 9.5) <= .65 && Math.abs(dy) <= .75;
    }

    static boolean aligned(int row, double dx, double dy, double dz) {
        return dx * dx + dz * dz <= .16 && Math.abs(dy - row * .6) <= .2;
    }

    public static boolean hide(Guardian guardian) {
        if (snapshot.isEmpty() || bottom == null || source == null || source.isRemoved() || bottom.isRemoved()) return false;
        var cfg = ConfigManager.get().blazeSlayerHelperBlock;
        if (!cfg.enabled || !cfg.quaziiLaser || !cfg.hideQuaziiBeam || (cfg.quaziiLaserColor >>> 24) == 0
                || !guardian.hasActiveAttackTarget()) return false;
        Entity target = guardian.getActiveAttackTarget();
        return target instanceof ArmorStand && target.getId() >= bottom.getId()
                && target.getId() < bottom.getId() + ROWS;
    }

    /** Estimate speed across several ticks so a delayed packet does not double the lead. */
    static final class Rotation {
        private long start;
        private double last, swept, speed;
        private int still;

        void clear() {
            start = 0;
            swept = 0;
            speed = 0;
            still = 0;
        }

        double advance(double angle, long now, int latency) {
            double delta = VoidgloomLaserPredictor.angularDelta(last, angle);
            last = angle;
            if (start == 0 || now <= start || now - start > 1_000_000_000L || delta < -.025 || delta > STEP * 5) {
                clear();
                start = now;
                return Double.NaN;
            }
            if (delta < .002) {
                if (++still >= 4) {
                    clear();
                    return Double.NaN;
                }
            } else still = 0;
            swept += delta;
            double seconds = (now - start) / 1e9;
            if (seconds >= .15 && swept > STEP) {
                double sample = Math.min(STEP * 25, swept / seconds);
                speed = speed == 0 ? sample : speed * .7 + sample * .3;
                start = now;
                swept = 0;
            }
            if (speed == 0 || latency < 0) return Double.NaN;
            return VoidgloomLaserPredictor.predictAngle(angle, speed, latency);
        }
    }
}
