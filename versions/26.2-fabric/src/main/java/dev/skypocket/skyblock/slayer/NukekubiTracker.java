package dev.skypocket.skyblock.slayer;

import dev.skypocket.skyblock.slayer.EndermanSlayerHelper.BossSnapshot;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Classify the launch once. The stand can then cross other bosses without changing owner. */
final class NukekubiTracker {
    private static final String SKIN = "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3";
    private static final int EQUIPMENT_WAIT_TICKS = 10;
    private final Map<ArmorStand, Head> heads = new IdentityHashMap<>();

    private static final class Head {
        int waitTicks;
        ItemStack icon;
    }

    static boolean nearSource(Vec3 spawn, Vec3 pos) {
        double dx = spawn.x - pos.x;
        double dy = spawn.y - pos.y;
        double dz = spawn.z - pos.z;
        return dy >= 1.8 && dy <= 2.6 && dx * dx + dz * dz <= 1.0;
    }

    static boolean uniqueLocalSource(Vec3 spawn, List<BossSnapshot> bosses) {
        boolean found = false;
        for (BossSnapshot boss : bosses) {
            if (!nearSource(spawn, boss.position())) continue;
            if (found || !"local".equals(boss.owner())) return false;
            found = true;
        }
        return found;
    }

    static boolean isHead(ItemStack stack) {
        return SlayerHead.hasSkin(stack, SKIN);
    }

    static boolean matchesTexture(String encoded) {
        return SlayerHead.matchesTexture(encoded, SKIN);
    }

    void watch(ArmorStand stand) {
        heads.put(stand, new Head());
    }

    void update(List<SlayerRadarTarget> targets) {
        var entries = heads.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            ArmorStand stand = entry.getKey();
            Head head = entry.getValue();
            if (stand.isRemoved() || !stand.isAlive()) {
                entries.remove();
                continue;
            }
            ItemStack helmet = stand.getItemBySlot(EquipmentSlot.HEAD);
            if (head.icon == null) {
                // Equipment and marker metadata may arrive after the add-entity packet.
                if (!stand.isMarker() || helmet.isEmpty()) {
                    if (++head.waitTicks >= EQUIPMENT_WAIT_TICKS) entries.remove();
                    continue;
                }
                if (!isHead(helmet)) {
                    entries.remove();
                    continue;
                }
                head.icon = helmet.copy();
            } else if (!stand.isMarker() || !ItemStack.isSameItemSameComponents(head.icon, helmet)) {
                entries.remove();
                continue;
            }
            Vec3 pos = stand.getPositionCodec().getBase();
            targets.add(new SlayerRadarTarget(stand.getId(), pos.x, pos.z, "minecraft:player_head", 1, head.icon));
        }
    }

    void clear() {
        heads.clear();
    }
}
