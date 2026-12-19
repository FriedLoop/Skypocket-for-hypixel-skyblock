package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Guardian;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Tracks Voidgloom Seraph bosses and decides which Guardian lasers belong to other players.
 *
 * <p>Reads all Voidgloom bindings from {@link SlayerBossTracker}, including unknown owners.
 *
 * <h2>Guarding the local boss</h2>
 *
 * <p>Every tracked Voidgloom is kept, including the local player's and those whose owner is not
 * known yet. A Guardian is hidden when any tracked boss near it is known to belong to another
 * player. Multiple nearby bosses are allowed; owner-unknown bosses never trigger hiding.
 */
public final class EndermanSlayerHelper implements ClientSession.SessionScoped {

    private static final double GUARDIAN_HORIZONTAL_REACH = 0.5;
    private static final double GUARDIAN_VERTICAL_REACH = 5.0;
    private static final String VOIDGLOOM = "Voidgloom Seraph";

    private static final EndermanSlayerHelper INSTANCE = new EndermanSlayerHelper();

    private static volatile List<SlayerRadarTarget> RADAR_TARGETS = List.of();

    private static final YangGlyphTracker GLYPHS = new YangGlyphTracker();
    private static final NukekubiTracker HEADS = new NukekubiTracker();
    private static long alertUntil;

    private EndermanSlayerHelper() {
    }

    public static void init() {
        ClientSession.registerLevelScoped(INSTANCE);
    }

    @Override
    public void resetSession() {
        reset();
    }

    public static void reset() {
        GLYPHS.clear();
        HEADS.clear();
        alertUntil = 0;
        RADAR_TARGETS = List.of();
    }

    private static boolean trackGlyphs(ModConfig config) {
        var cfg = config.endermanSlayerHelperBlock;
        return cfg.endermanHelperEnabled && cfg.endermanHelperRadarEnabled && cfg.radarTrackYangGlyph;
    }

    public static void onBeaconThrown(EnderMan boss) {
        var config = ConfigManager.get();
        var cfg = config.endermanSlayerHelperBlock;
        var player = Minecraft.getInstance().player;
        if (player == null || !cfg.endermanHelperEnabled || !SkyBlockDetector.isActive()) return;
        boolean local = false;
        for (var tracked : SlayerBossTracker.voidglooms()) {
            if (tracked.boss() == boss && !boss.isRemoved() && boss.isAlive()
                    && !tracked.stand().isRemoved() && tracked.owner() != null) {
                local = tracked.local(player.getName().getString());
                break;
            }
        }
        if (local && cfg.yangGlyphAlert) alertUntil = Util.getMillis() + 3000;
        // Marker stands have zero eye height. Compare both server bases, never interpolated eyes.
        if (trackGlyphs(config)) GLYPHS.thrown(boss.getId(), boss.getPositionCodec().getBase(), local);
    }

    record BossSnapshot(int id, String owner, Vec3 position) {}

    public static void onStandSpawn(ClientboundAddEntityPacket packet) {
        var helper = ConfigManager.get().endermanSlayerHelperBlock;
        if (!helper.endermanHelperEnabled || !helper.endermanHelperRadarEnabled || !helper.radarTrackNukekubi
                || SlayerBossTracker.voidglooms().isEmpty() || !SkyBlockDetector.isActive()) return;
        var bosses = bossSnapshots();
        if (bosses.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(packet.getId()) instanceof ArmorStand stand
                && packet.getUUID().equals(stand.getUUID())) {
            Vec3 origin = new Vec3(packet.getX(), packet.getY(), packet.getZ());
            if (!NukekubiTracker.uniqueLocalSource(origin, bosses)) return;
            // A second boss may already exist before its name stand has been paired on the next scan.
            var nearby = stand.getBoundingBox().inflate(2, 4, 2);
            boolean unbound = !level.getEntities(stand, nearby, entity -> SlayerBossTracker.matchesBody(entity, VOIDGLOOM)
                    && NukekubiTracker.nearSource(origin, entity.getPositionCodec().getBase())
                    && bosses.stream().noneMatch(snapshot -> snapshot.id() == entity.getId())).isEmpty();
            if (!unbound) HEADS.watch(stand);
        }
    }

    private static List<BossSnapshot> bossSnapshots() {
        var player = Minecraft.getInstance().player;
        if (player == null) return List.of();
        String name = player.getName().getString();
        List<BossSnapshot> bosses = new ArrayList<>();
        for (var tracked : SlayerBossTracker.voidglooms()) {
            Entity boss = tracked.boss();
            if (!boss.isAlive() || boss.isRemoved() || tracked.stand().isRemoved()) continue;
            String owner = tracked.owner() == null ? "unknown"
                    : tracked.local(name) ? "local" : "other";
            bosses.add(new BossSnapshot(boss.getId(), owner, boss.getPositionCodec().getBase()));
        }
        return bosses;
    }

    public static long glyphAlertRemainingMs() {
        return Math.max(0, alertUntil - Util.getMillis());
    }

    public static void onBeaconEquipped(ArmorStand stand) {
        if (!trackGlyphs(ConfigManager.get()) || !SkyBlockDetector.isActive() || stand.tickCount > 10) return;
        GLYPHS.equipped(stand.getId(), stand.getPositionCodec().getBase(), () ->
                stand.isRemoved() || !stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.BEACON)
                        ? null : stand.getPositionCodec().getBase().add(0, stand.getEyeHeight(), 0));
    }

    public static void onBlockChange(BlockPos pos, BlockState state) {
        GLYPHS.blockChanged(pos, state.is(Blocks.BEACON));
    }

    /** Latest local-player-owned Voidgloom bosses, glyphs and heads, snapshotted during {@link #scan()}. */
    public static List<SlayerRadarTarget> radarTargets() {
        return RADAR_TARGETS;
    }

    public static void scan() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            reset();
            return;
        }
        ModConfig cfg = ConfigManager.get();
        boolean radar = cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled;
        boolean alert = cfg.endermanSlayerHelperBlock.yangGlyphAlert;
        if (!alert) alertUntil = 0;
        if (!trackGlyphs(cfg)) GLYPHS.clear();
        boolean heads = radar && cfg.endermanSlayerHelperBlock.radarTrackNukekubi;
        if (!heads) HEADS.clear();
        if (!SlayerBossTracker.needsVoidgloom(cfg)
                || !SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        if (mc.player == null) {
            reset();
            return;
        }

        if (!radar) {
            RADAR_TARGETS = List.of();
            return;
        }
        String localName = mc.player.getName().getString();
        List<SlayerRadarTarget> targets = new ArrayList<>();
        for (var tracked : SlayerBossTracker.voidglooms()) {
            if (tracked.boss().isRemoved() || !tracked.boss().isAlive() || tracked.owner() == null) {
                continue;
            }
            if (!tracked.local(localName)) {
                continue;
            }
            targets.add(new SlayerRadarTarget(tracked.boss().getId(), tracked.boss().getX(),
                    tracked.boss().getZ(), "minecraft:enderman", 0));
        }
        if (trackGlyphs(cfg)) {
            GLYPHS.update(targets, pos -> level.getBlockState(pos).is(Blocks.BEACON));
        }
        if (heads) HEADS.update(targets);
        targets.sort(java.util.Comparator.comparingInt(SlayerRadarTarget::entityId));
        RADAR_TARGETS = List.copyOf(targets);
    }

    /** Hides a Guardian when it is near a tracked boss known to belong to another player. */
    public static boolean shouldHideLaser(Guardian guardian) {
        if (guardian == null) {
            return false;
        }
        ModConfig cfg = ConfigManager.get();
        if (!cfg.endermanSlayerHelperBlock.endermanHelperEnabled
                || !cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers
                || !SkyBlockDetector.isActive()) {
            return false;
        }
        if (SlayerBossTracker.voidglooms().isEmpty()) {
            return false;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        String localName = player.getName().getString();
        for (var tracked : SlayerBossTracker.voidglooms()) {
            if (tracked.boss().isRemoved() || !tracked.boss().isAlive()) {
                continue;
            }
            if (nearBoss(guardian, tracked.boss())
                    && shouldHideLaserFor(tracked.owner(), localName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bosses that should receive prediction planes and are currently visible under the
     * hide-other-lasers setting.
     */
    static List<Entity> trackedBossesForPrediction(ModConfig cfg) {
        if (!cfg.endermanSlayerHelperBlock.endermanHelperEnabled
                || !cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser
                || !SkyBlockDetector.isActive()) {
            return List.of();
        }
        boolean drawOthers = cfg.endermanSlayerHelperBlock.endermanHelperZeroPingOthers
                && !cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers;
        var player = Minecraft.getInstance().player;
        String localName = player == null ? null : player.getName().getString();
        Set<Entity> bosses = new LinkedHashSet<>();
        for (var tracked : SlayerBossTracker.voidglooms()) {
            if (tracked.boss().isRemoved() || !tracked.boss().isAlive() || tracked.owner() == null) {
                continue;
            }
            boolean localBoss = localName != null
                    && tracked.local(localName);
            if (localBoss || drawOthers) {
                bosses.add(tracked.boss());
            }
        }
        return new ArrayList<>(bosses);
    }

    static boolean shouldHideLaserFor(String owner, String localName) {
        return owner != null && localName != null && !SlayerLabelBinding.isOwnedBy(owner, localName);
    }

    static boolean nearBoss(double guardianX, double guardianY, double guardianZ,
                            double bossX, double bossY, double bossZ) {
        return Math.abs(guardianX - bossX) <= GUARDIAN_HORIZONTAL_REACH
                && Math.abs(guardianZ - bossZ) <= GUARDIAN_HORIZONTAL_REACH
                && Math.abs(guardianY - bossY) <= GUARDIAN_VERTICAL_REACH;
    }

    private static boolean nearBoss(Entity guardian, Entity boss) {
        return nearBoss(guardian.getX(), guardian.getY(), guardian.getZ(),
                boss.getX(), boss.getY(), boss.getZ());
    }

}
