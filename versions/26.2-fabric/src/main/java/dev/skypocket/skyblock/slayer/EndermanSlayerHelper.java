package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Guardian;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Tracks Voidgloom Seraph bosses and decides which Guardian lasers belong to other players.
 *
 * <h2>Binding</h2>
 *
 * <p>The name stand names the entity at {@code stand.id - 1}; health is never used to select an
 * entity because a freshly spawned boss still carries a placeholder health value. Owner lines are
 * separate stands and are resolved through {@link SlayerLabelBinding}, including its ordered pairing
 * for two bosses spawned at the same place.
 *
 * <h2>Guarding the local boss</h2>
 *
 * <p>Every tracked Voidgloom is kept, including the local player's and those whose owner is not
 * known yet. A Guardian is hidden when any tracked boss near it is known to belong to another
 * player. Multiple nearby bosses are allowed; owner-unknown bosses never trigger hiding.
 */
public final class EndermanSlayerHelper implements ClientSession.SessionScoped {

    private static final double SCAN_RANGE = 32.0;
    private static final double SLAYER_SCALE = 1.1;
    private static final double GUARDIAN_HORIZONTAL_REACH = 0.5;
    private static final double GUARDIAN_VERTICAL_REACH = 5.0;
    private static final String VOIDGLOOM = "Voidgloom Seraph";

    private static final EndermanSlayerHelper INSTANCE = new EndermanSlayerHelper();

    /** Name stand -> the boss and owner it names. */
    private static final Map<Entity, Tracked> TRACKED = new WeakHashMap<>();
    private static volatile List<SlayerRadarTarget> RADAR_TARGETS = List.of();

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
        TRACKED.clear();
        RADAR_TARGETS = List.of();
    }

    /** Latest local-player-owned Voidgloom bosses, snapshotted during {@link #scan()}. */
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
        boolean hideOthers = cfg.endermanSlayerHelperBlock.endermanHelperHideOtherLasers;
        boolean zeroPing = cfg.endermanSlayerHelperBlock.endermanHelperZeroPingLaser;
        boolean radar = cfg.endermanSlayerHelperBlock.endermanHelperRadarEnabled;
        if (!cfg.endermanSlayerHelperBlock.endermanHelperEnabled
                || (!hideOthers && !zeroPing && !radar)
                || !SkyBlockDetector.isActive()) {
            reset();
            return;
        }

        TRACKED.entrySet().removeIf(entry ->
                entry.getKey().isRemoved() || entry.getValue().boss.isRemoved());

        if (mc.player == null) {
            RADAR_TARGETS = List.of();
            return;
        }

        List<Entity> candidates = level.getEntities(mc.player,
                mc.player.getBoundingBox().inflate(SCAN_RANGE),
                e -> e instanceof ArmorStand || e instanceof Display.TextDisplay);
        List<Entity> nameStands = new ArrayList<>();
        for (Entity stand : candidates) {
            String stripped = SlayerLabelBinding.textOf(stand);
            if (!isVoidgloomText(stripped)) {
                continue;
            }
            nameStands.add(stand);
        }

        Set<Entity> standsForOwner = new LinkedHashSet<>(nameStands);
        for (Entity stand : TRACKED.keySet()) {
            if (!stand.isRemoved()) {
                standsForOwner.add(stand);
            }
        }
        Map<Entity, String> owners = SlayerLabelBinding.resolveOwners(level, standsForOwner);

        for (Entity stand : nameStands) {
            Tracked tracked = TRACKED.get(stand);
            if (tracked == null) {
                Entity boss = SlayerLabelBinding.resolveBody(stand,
                        entity -> isBossCandidate(entity) && !isTrackedBoss(entity, stand));
                if (boss == null) {
                    continue;
                }
                tracked = new Tracked(boss, stand);
                TRACKED.put(stand, tracked);
            }
            if (tracked.owner == null) {
                tracked.owner = owners.get(stand);
            }
        }

        if (!radar) {
            RADAR_TARGETS = List.of();
            return;
        }
        String localName = mc.player.getName().getString();
        List<SlayerRadarTarget> targets = new ArrayList<>();
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss.isRemoved() || !tracked.boss.isAlive() || tracked.owner == null) {
                continue;
            }
            if (!SlayerLabelBinding.isOwnedBy(tracked.owner, localName)) {
                continue;
            }
            targets.add(new SlayerRadarTarget(tracked.boss.getId(), tracked.boss.getX(),
                    tracked.boss.getZ(), "minecraft:enderman", 0));
        }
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
        if (TRACKED.isEmpty()) {
            return false;
        }
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        String localName = player.getName().getString();
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss.isRemoved() || !tracked.boss.isAlive()) {
                continue;
            }
            if (nearBoss(guardian, tracked.boss)
                    && tracked.owner != null
                    && !SlayerLabelBinding.isOwnedBy(tracked.owner, localName)) {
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
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss.isRemoved() || !tracked.boss.isAlive() || tracked.owner == null) {
                continue;
            }
            boolean localBoss = localName != null
                    && SlayerLabelBinding.isOwnedBy(tracked.owner, localName);
            if (localBoss || drawOthers) {
                bosses.add(tracked.boss);
            }
        }
        return new ArrayList<>(bosses);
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

    static boolean isVoidgloomText(String stripped) {
        if (stripped == null) {
            return false;
        }
        String text = stripped.trim();
        if (!text.contains(VOIDGLOOM)) {
            return false;
        }
        return text.endsWith("\u2764")
                || text.endsWith("\u2764 \uE01A")
                || text.endsWith(" Hits");
    }

    static String ownerInLine(String stripped) {
        return SlayerLabelBinding.ownerInLine(stripped);
    }

    static boolean isOwnedBy(String owner, String localPlayerName) {
        return SlayerLabelBinding.isOwnedBy(owner, localPlayerName);
    }

    private static boolean isTrackedBoss(Entity candidate, Entity stand) {
        for (Tracked tracked : TRACKED.values()) {
            if (tracked.boss == candidate && tracked.stand != stand) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBossCandidate(Entity entity) {
        if (!(entity instanceof EnderMan enderman)) {
            return false;
        }
        if (!enderman.isAlive() || enderman.isRemoved()) {
            return false;
        }
        if (enderman.isInvisible() && !wearsArmour(enderman)) {
            return false;
        }
        return enderman.getAttributeValue(Attributes.SCALE) >= SLAYER_SCALE;
    }

    private static boolean wearsArmour(LivingEntity living) {
        return !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty()
                || !living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isEmpty();
    }

    private static final class Tracked {
        private final Entity boss;
        private final Entity stand;
        private String owner;

        private Tracked(Entity boss, Entity stand) {
            this.boss = boss;
            this.stand = stand;
        }
    }
}
