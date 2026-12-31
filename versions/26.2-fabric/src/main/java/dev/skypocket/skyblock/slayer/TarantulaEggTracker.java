package dev.skypocket.skyblock.slayer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** One named top head per sac. Capture the source at spawn, never follow the nearest moving boss. */
final class TarantulaEggTracker {
    static final String SKIN = "4ceb0ed8fc2272b3d3d820676d52a38e7b2e8da8c687a233e0dabaa16c0e96df";
    static final int LIMIT = 128, WAIT = 10;
    private static final int EXPIRY = 400;
    private final Map<ArmorStand, Candidate> candidates = new IdentityHashMap<>();

    private final EggBatch<Entity> batches = new EggBatch<>();
    private record Spawn(ArmorStand stand, Vec3 point) {}
    private final List<Spawn> early = new ArrayList<>();
    private long tick;

    // All packets between successive shared scans have the same birth tick.
    void spawn(ArmorStand stand, Vec3 point) {
        if (SlayerBossTracker.spiderLabels().isEmpty()) {
            if (early.size() + candidates.size() < LIMIT) early.add(new Spawn(stand, point));
            else batches.overflow(tick);
        } else {
            watch(stand, point, true);
        }
    }

    void afterBossScan() {
        batches.expire(tick);
        if (!SlayerBossTracker.spiderLabels().isEmpty()) {
            for (var spawn : early) watch(spawn.stand, spawn.point, true);
        }
        early.clear();
        tick++;
    }

    static boolean near(Vec3 point, Vec3 label) {
        double dx = point.x - label.x, dz = point.z - label.z, dy = point.y - label.y;
        return dy >= 7.5 && dy <= 8.5 && dx * dx + dz * dz <= 4.5 * 4.5;
    }

    static boolean top(boolean invisible, boolean small, boolean marker, boolean named) {
        return invisible && small && !marker && named;
    }

    static boolean localSource(String name, String text, String owner, String player) {
        return "Tarantula Broodfather".equals(name) && SlayerLabelBinding.isOwnedBy(owner, player)
                && SlayerBossTracker.tierOf(name, text) == 5;
    }

    private static final class Candidate {
        final Vec3 point;
        final EggBatch.Head<Entity> head;
        int age;
        boolean confirmed;
        boolean guessed;
        boolean provisional;
        boolean complement;
        ItemStack icon;

        Candidate(int id, long tick, Vec3 point) {
            this.point = point;
            head = new EggBatch.Head<>(id, tick, point.y);
            capture();
        }

        void capture() {
            for (Entity label : SlayerBossTracker.spiderLabels()) {
                Vec3 pos = label.getPositionCodec().getBase();
                if (!label.isRemoved() && near(point, pos)) {
                    double x = point.x - pos.x, z = point.z - pos.z;
                    head.include(label, x * x + z * z);
                }
            }
        }

        boolean refresh(ArmorStand stand) {
            head.ready = false;
            boolean visible = confirmed || guessed || provisional;
            int limit = visible ? EXPIRY : head.grouped ? EggBatch.GROUP_WAIT : WAIT;
            if (stand.isRemoved() || !stand.isAlive() || ++age > limit) return false;
            if (age == 1) capture();
            if (!top(stand.isInvisible(), stand.isSmall(), stand.isMarker(), stand.hasCustomName()))
                return !visible;
            ItemStack helmet = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (!helmet.is(Items.PLAYER_HEAD) || !helmet.has(DataComponents.PROFILE)) return !visible;
            if (icon == null || !ItemStack.isSameItemSameComponents(icon, helmet)) {
                if (!SlayerHead.hasSkin(helmet, SKIN)) return false;
                icon = helmet.copy();
            }
            head.ready = true;
            return true;
        }
    }

    void catchUp(ArmorStand stand) {
        // A mid-fight query has no packet timestamp. Never manufacture a wave from it.
        watch(stand, stand.getPositionCodec().getBase(), false);
    }

    private void watch(ArmorStand stand, Vec3 point, boolean fromPacket) {
        if (candidates.containsKey(stand)) return;
        if (candidates.size() >= LIMIT) {
            if (fromPacket) batches.overflow(tick);
            return;
        }
        var c = new Candidate(stand.getId(), tick, point);
        if (fromPacket) batches.remember(c.head);
        if (c.head.unique() != null || (fromPacket && c.head.ambiguous())) candidates.put(stand, c);
    }

    private static EggBatch.Side side(Entity label, String player) {
        var boss = SlayerBossTracker.binding(label);
        if (boss == null || boss.owner() == null || label.isRemoved()) return EggBatch.Side.UNKNOWN;
        return localSource(boss.name(), boss.text(), boss.owner(), player)
                ? EggBatch.Side.LOCAL : EggBatch.Side.OTHER;
    }

    void update(String player, List<SpiderSlayerHelper.Box> boxes, List<SlayerRadarTarget> radar, boolean eggRadar) {
        // Validate all heads before resolving any one of them, independent of map iteration order.
        candidates.entrySet().removeIf(e -> !e.getValue().refresh(e.getKey()));
        if (candidates.size() >= 4) {
            java.util.function.Function<Entity, EggBatch.Side> ownership = label -> side(label, player);
            java.util.function.Predicate<Entity> localLine = label -> SlayerLabelBinding.localLineNear(label, player);
            for (var c : candidates.values()) {
                if (!c.head.ready || c.age > WAIT || c.head.grouped || c.head.mark != null) continue;
                if (candidates.size() >= 8)
                    batches.pair(c.head, tick - 1, ownership, localLine);
                batches.collect(c.head, tick - 1);
            }
            batches.match(tick - 1, ownership, localLine);
        } else {
            batches.discardPending();
        }
        for (var entry : candidates.entrySet()) {
            var stand = entry.getKey();
            var c = entry.getValue();
            if (!c.head.ready) continue;
            if (!c.confirmed && !c.guessed) {
                var mark = c.head.mark;
                // A late name or equipment packet must not turn a proven single into a guess.
                Entity single = c.head.unique();
                if (single != null && side(single, player) == EggBatch.Side.LOCAL) mark = null;
                if (mark == EggBatch.Mark.OTHER) continue;
                if (mark == null && c.head.provisional) {
                    c.provisional = true;
                } else if (mark != null && mark != EggBatch.Mark.LOCAL) {
                    c.guessed = true;
                    c.complement = mark == EggBatch.Mark.GUESS_OTHER || mark == EggBatch.Mark.TIE_OTHER;
                } else {
                    Entity label = mark == null ? batches.resolve(c.head, tick - 1) : c.head.assigned;
                    if (label == null || side(label, player) != EggBatch.Side.LOCAL) continue;
                    c.confirmed = true;
                }
            }
            Vec3 pos = stand.getPositionCodec().getBase();
            boxes.add(new SpiderSlayerHelper.Box(pos, c.complement));
            if (eggRadar && c.confirmed) radar.add(new SlayerRadarTarget(stand.getId(), pos.x, pos.z,
                    "minecraft:player_head", 1, c.icon));
        }
    }

    boolean isEmpty() { return candidates.isEmpty() && early.isEmpty(); }

    void clear() {
        candidates.clear();
        early.clear();
        batches.clear();
        tick = 0;
    }
}
