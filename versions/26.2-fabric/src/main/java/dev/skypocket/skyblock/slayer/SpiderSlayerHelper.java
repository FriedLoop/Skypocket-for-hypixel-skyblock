package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class SpiderSlayerHelper implements ClientSession.SessionScoped {
    private static final SpiderSlayerHelper INSTANCE = new SpiderSlayerHelper();
    private final TarantulaEggTracker eggs = new TarantulaEggTracker();
    private boolean watching;
    public record Box(Vec3 position, boolean complement) {}
    private List<Box> boxes = List.of();
    private List<SlayerRadarTarget> targets = List.of();

    private SpiderSlayerHelper() {}

    public static void init() { ClientSession.registerLevelScoped(INSTANCE); }
    public static List<Box> boxes() { return INSTANCE.boxes; }
    public static List<SlayerRadarTarget> radarTargets() { return INSTANCE.targets; }

    @Override public void resetSession() {
        eggs.clear();
        watching = false;
        boxes = List.of();
        targets = List.of();
    }

    public static void onStandSpawn(ClientboundAddEntityPacket packet) {
        if (!ConfigManager.get().spiderSlayerHelperBlock.needsEggs() || !SkyBlockDetector.isActive()) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(packet.getId()) instanceof ArmorStand stand)) return;
        INSTANCE.eggs.spawn(stand, new Vec3(packet.getX(), packet.getY(), packet.getZ()));
    }

    public static void scan() {
        INSTANCE.update(Minecraft.getInstance());
    }

    private void update(Minecraft mc) {
        var cfg = ConfigManager.get().spiderSlayerHelperBlock;
        if (!cfg.active() || mc.level == null || mc.player == null || !SkyBlockDetector.isActive()) {
            if (watching || !targets.isEmpty() || !eggs.isEmpty()) resetSession();
            return;
        }
        boolean track = cfg.needsEggs();
        if (track) eggs.afterBossScan();
        else if (watching || !eggs.isEmpty()) eggs.clear();
        if (eggs.isEmpty() && SlayerBossTracker.spiderLabels().isEmpty()
                && (!cfg.radar || !cfg.bossRadar || SlayerBossTracker.bosses().isEmpty())) {
            boxes = List.of();
            targets = List.of();
            watching = track;
            return;
        }
        String player = mc.player.getName().getString();
        var radar = new ArrayList<SlayerRadarTarget>();
        for (var boss : SlayerBossTracker.bosses()) {
            if (!SlayerBossTracker.isSpider(boss.name()) || !boss.local(player)) continue;
            if (cfg.radar && cfg.bossRadar) {
                Vec3 pos = boss.boss().getPositionCodec().getBase();
                radar.add(new SlayerRadarTarget(boss.boss().getId(), pos.x, pos.z, "minecraft:spider", 0));
            }
            // One catch-up query per local boss only when enabling in the middle of a fight.
            if (track && !watching && SlayerBossTracker.spiderLabels().contains(boss.stand())) {
                Vec3 center = boss.stand().getPositionCodec().getBase().add(0, 8, 0);
                var region = new AABB(center, center).inflate(4.6, 1.0, 4.6);
                for (var stand : mc.level.getEntitiesOfClass(ArmorStand.class, region))
                    eggs.catchUp(stand);
            }
        }
        watching = track;
        var positions = new ArrayList<Box>();
        if (track) eggs.update(player, positions, radar, cfg.radar && cfg.eggRadar);
        boxes = List.copyOf(positions);
        targets = List.copyOf(radar);
    }
}
