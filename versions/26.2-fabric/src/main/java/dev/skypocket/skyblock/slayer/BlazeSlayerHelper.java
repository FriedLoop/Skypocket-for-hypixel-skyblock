package dev.skypocket.skyblock.slayer;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.feature.BlazeSlayerHelperConfig;
import dev.skypocket.net.ClientSession;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.config.AlertSoundConfig;
import dev.skypocket.sound.SoundManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.regex.Pattern;

/** Local fight only. Body, health label and timer are distinct entities and can despawn separately. */
public final class BlazeSlayerHelper implements ClientSession.SessionScoped {
    private static final BlazeSlayerHelper INSTANCE = new BlazeSlayerHelper();
    private static final Pattern CLOCK = Pattern.compile("^(?:(ASHEN|AURIC|SPIRIT|CRYSTAL)\\s+♨(\\d{1,3})|IMMUNE)\\s+(\\d{1,2}):(\\d{2})$");
    private static final Pattern PILLAR = Pattern.compile("^(\\d{1,2})s\\s+(\\d{1,3})\\s+hits?$", Pattern.CASE_INSENSITIVE);
    private static final String BOSS = "Inferno Demonlord";
    static final String QUAZII = "ⓆⓊⒶⓏⒾⒾ", TYPHOEUS = "ⓉⓎⓅⒽⓄⒺⓊⓈ";
    private static final Map<Entity, Entity> demons = new IdentityHashMap<>();
    private static final Set<Entity> candidates = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<Entity, Pillar> pillars = new IdentityHashMap<>();
    private static final FirePits pits = new FirePits();
    private static List<SlayerRadarTarget> radar = List.of();
    private static List<Pit> tiles = List.of();
    private static Vec3 anchor;
    private static int tick, lastSeen, immuneUntil;
    private static Entity immune;
    private static Target target;
    private static Pillar urgent;
    private static boolean danger;

    private BlazeSlayerHelper() {}
    public static void init() { ClientSession.registerLevelScoped(INSTANCE); }

    public record Shield(String mode, int hits) {
        public boolean immune() { return mode == null; }
        public String label() { return immune() ? "IMMUNE" : mode + " ♨" + hits; }
    }
    public record Target(Entity body, Entity label, Shield shield) {}
    public record Pillar(Entity label, int seconds, int hits, int since, int bottom, int top, boolean warned) {
        public float remaining() { return Math.max(0, seconds - (tick - since) / 20f); }
    }
    public record Pit(BlockPos pos, boolean predicted, boolean hot, int ticksLeft,
                      boolean west, boolean east, boolean north, boolean south, boolean center) {}
    public static Target target() { return target; }
    /** Quazii keeps firing even while Typhoeus is the attack target. */
    public static Entity quazii() {
        Entity result = null;
        for (Entity body : demons.values()) {
            if (!"wither_skeleton".equals(EntityType.getKey(body.getType()).getPath())) continue;
            if (result != null) return null;
            result = body;
        }
        return result;
    }
    public static Pillar urgent() { return urgent; }
    public static Collection<Pillar> pillars() { return pillars.values(); }
    public static boolean danger() { return danger; }
    public static boolean immuneWarning() { return tick < immuneUntil; }
    public static List<SlayerRadarTarget> radarTargets() { return radar; }
    public static List<Pit> pitTiles() { return tiles; }

    static Shield parse(String text) {
        var clock = parseClock(text);
        return clock == null ? null : clock.shield();
    }

    record BlazeClock(Shield shield, int seconds) {}

    static BlazeClock parseClock(String text) {
        if (text == null) return null;
        var m = CLOCK.matcher(text.trim());
        if (!m.matches()) return null;
        Shield shield = new Shield(m.group(1), m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
        return new BlazeClock(shield, Integer.parseInt(m.group(3)) * 60 + Integer.parseInt(m.group(4)));
    }

    static int[] pillarLine(String text) {
        if (text == null) return null;
        var m = PILLAR.matcher(text.trim());
        return m.matches() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))} : null;
    }

    static boolean isSplit(String name) {
        return QUAZII.equals(name) || TYPHOEUS.equals(name);
    }

    static boolean matchesSplitBody(Entity body, String label) {
        String type = label.contains(QUAZII) ? "wither_skeleton" : "zombified_piglin";
        return type.equals(EntityType.getKey(body.getType()).getPath());
    }

    static void discover(Entity label, String text) {
        if (text.contains(QUAZII) || text.contains(TYPHOEUS)) candidates.add(label);
        else if (text.contains(" hit") && pillarLine(text) != null) candidates.add(label);
    }

    private static Shield clock(Entity label) {
        var level = Minecraft.getInstance().level;
        Entity next = level.getEntity(label.getId() + 1);
        if (next != null && label.distanceToSqr(next) < 4) {
            String text = SlayerLabelBinding.textOf(next);
            Shield result = parse(text);
            if (result != null) return result;
            if ("Danger!".equals(text)) return null;
        }
        Shield unique = null;
        for (Entity line : level.getEntities(label, label.getBoundingBox().inflate(0.35, 1.2, 0.35))) {
            Shield result = parse(SlayerLabelBinding.textOf(line));
            if (result == null) continue;
            if (unique != null) return null;
            unique = result;
        }
        return unique;
    }

    public static void scan() {
        var cfg = ConfigManager.get().blazeSlayerHelperBlock;
        var mc = Minecraft.getInstance();
        if (!cfg.enabled || mc.player == null || mc.level == null || !SkyBlockDetector.isActive()) {
            if (tick != 0 || !candidates.isEmpty()) INSTANCE.resetSession();
            return;
        }
        tick++;
        // Discovery normally piggybacks on the 32-block scan. Cover the far side of a
        // retained fight too when the player moves out of that discovery radius.
        if (anchor != null && mc.player.distanceToSqr(anchor) > 100) {
            for (Entity line : mc.level.getEntities(mc.player, new AABB(anchor, anchor).inflate(22),
                    e -> e instanceof ArmorStand || e instanceof Display.TextDisplay)) {
                String text = SlayerLabelBinding.textOf(line);
                if (text != null) discover(line, text);
            }
        }
        if (anchor == null && !SlayerBossTracker.bosses().iterator().hasNext()
                && candidates.isEmpty() && demons.isEmpty() && pillars.isEmpty() && radar.isEmpty()
                && tiles.isEmpty() && pits.empty()) return;
        String player = mc.player.getName().getString();
        Target boss = null;
        List<Entity> labels = new ArrayList<>(demons.keySet());
        for (var b : SlayerBossTracker.bosses()) {
            if (!BOSS.equals(b.name())) continue;
            labels.add(b.stand());
            if (b.local(player)) boss = new Target(b.boss(), b.stand(), clock(b.stand()));
        }
        List<Entity> pillarLabels = new ArrayList<>();
        for (Entity label : candidates) {
            String text = SlayerLabelBinding.textOf(label);
            if (pillarLine(text) != null) pillarLabels.add(label);
            else if (!labels.contains(label)) labels.add(label);
        }
        for (Entity label : candidates) {
            if (demons.containsKey(label) || pillarLabels.contains(label)) continue;
            String text = SlayerLabelBinding.textOf(label);
            if (text == null) continue;
            Entity body = SlayerLabelBinding.resolveBody(label, e -> matchesSplitBody(e, text));
            if (body != null && SlayerLabelBinding.isOwnedBy(SlayerLabelBinding.ownerNear(mc.level, label, labels), player))
                demons.put(label, body);
        }
        candidates.clear();
        demons.entrySet().removeIf(e -> e.getKey().isRemoved() || SlayerBossTracker.gone(e.getValue()));
        immune = null;
        if (boss != null) {
            anchor = boss.body.position();
            lastSeen = tick;
        }
        var split = new ArrayList<Target>(demons.size());
        for (var entry : demons.entrySet()) {
            lastSeen = tick;
            if (anchor == null) anchor = entry.getValue().position();
            Shield shield = clock(entry.getKey());
            if (shield != null && shield.immune()) immune = entry.getValue();
            split.add(new Target(entry.getValue(), entry.getKey(), shield));
        }
        target = select(boss, split);
        if (tick - lastSeen > 60) anchor = null;
        updatePillars(cfg, pillarLabels);
        updateFloor(cfg, mc);
        if (target == null && immune == null && pillars.isEmpty()) {
            radar = List.of();
            return;
        }
        var points = new ArrayList<SlayerRadarTarget>();
        if (cfg.radar) {
            if (target != null && cfg.bossRadar) points.add(point(target.body, false));
            if (immune != null && cfg.immuneRadar) points.add(point(immune, true));
            if (cfg.pillarRadar) for (Pillar p : pillars.values()) {
                points.add(new SlayerRadarTarget(p.label.getId(), p.label.getX(), p.label.getZ(), "blaze:pillar", 4));
            }
        }
        radar = List.copyOf(points);
    }

    static Target select(Target boss, List<Target> split) {
        if (split.isEmpty()) return boss != null && boss.shield != null && boss.shield.immune() ? null : boss;
        Target result = null;
        for (Target demon : split) {
            if (demon.shield == null || demon.shield.immune()) continue;
            if (result != null) return null;
            result = demon;
        }
        return result;
    }

    private static SlayerRadarTarget point(Entity body, boolean immune) {
        String key = immune ? "immune" : EntityType.getKey(body.getType()).getPath();
        return new SlayerRadarTarget(body.getId(), body.getX(), body.getZ(), "blaze:" + key, immune ? 1 : 3);
    }

    private static void updatePillars(BlazeSlayerHelperConfig cfg, List<Entity> found) {
        urgent = null;
        if (!cfg.pillar && !(cfg.radar && cfg.pillarRadar)) {
            pillars.clear();
            return;
        }
        if (pillars.isEmpty() && found.isEmpty()) return;
        pillars.keySet().removeIf(e -> e.isRemoved() || pillarLine(SlayerLabelBinding.textOf(e)) == null);
        for (Entity label : pillars.keySet()) if (!found.contains(label)) found.add(label);
        for (Entity label : found) {
            Pillar old = pillars.get(label);
            if (old == null && !nearFight(label.position(), 22)) continue;
            int[] line = pillarLine(SlayerLabelBinding.textOf(label));
            if (line == null || line[0] == 0 || line[1] == 0) {
                pillars.remove(label);
                continue;
            }
            int since = old == null || old.seconds != line[0] ? tick : old.since;
            boolean warned = old != null && old.warned;
            var audio = pillarAlert(cfg, line[0], warned);
            if (audio != null) {
                warned = true; // Consume the event even if playback is muted or the file is missing.
                SoundManager.play(audio);
            }
            BlockPos pos = label.blockPosition();
            int bottom = pillarBase(pos, old);
            int height = pillarHeight(bottom, y -> material(new BlockPos(pos.getX(), y, pos.getZ())));
            Pillar p = new Pillar(label, line[0], line[1], since, bottom, bottom + height, warned);
            pillars.put(label, p);
            if (urgent == null || p.remaining() < urgent.remaining()) urgent = p;
        }
    }

    private static int material(BlockPos pos) {
        var state = Minecraft.getInstance().level.getBlockState(pos);
        var clay = Blocks.DYED_TERRACOTTA;
        if (state.is(clay.brown())) return 1;
        if (state.is(clay.red())) return 2;
        if (state.is(clay.orange())) return 3;
        return state.is(clay.yellow()) ? 4 : 0;
    }

    private static int pillarBase(BlockPos pos, Pillar old) {
        if (old != null && old.top > old.bottom) return old.bottom;
        for (int i = 0; i <= 4; i++) if (material(pos.below(i)) == 1) return pos.getY() - i;
        return pos.getY();
    }

    static int pillarHeight(int base, java.util.function.IntUnaryOperator material) {
        int height = 0;
        while (height < 4 && material.applyAsInt(base + height) == height + 1) height++;
        return height;
    }

    private static boolean nearFight(Vec3 pos, int range) {
        if (anchor == null || Minecraft.getInstance().player == null) return false;
        double distance = anchor.distanceToSqr(pos);
        for (Entity demon : demons.values()) distance = Math.min(distance, demon.distanceToSqr(pos));
        if (distance > range * range) return false;
        String name = Minecraft.getInstance().player.getName().getString();
        for (var b : SlayerBossTracker.bosses()) {
            if (BOSS.equals(b.name()) && !b.local(name) && b.boss().distanceToSqr(pos) <= distance + 1) return false;
        }
        return true;
    }

    public static void block(BlockPos pos, BlockState state) {
        if (tick == 0 || (anchor == null && pits.empty()) || !ConfigManager.get().blazeSlayerHelperBlock.pits) return;
        FirePits.Stage stage;
        if (state.is(Blocks.DYED_TERRACOTTA.red())) {
            if (!nearFight(Vec3.atCenterOf(pos), 13)) return;
            stage = FirePits.Stage.RED;
        } else if (state.is(Blocks.DYED_TERRACOTTA.yellow())) stage = FirePits.Stage.YELLOW;
        else if (state.is(Blocks.DYED_TERRACOTTA.black())) stage = FirePits.Stage.BLACK;
        else if (state.is(Blocks.FIRE)) stage = FirePits.Stage.FIRE;
        else if (state.isAir()) stage = null;
        else return;
        pits.change(pos, stage, tick, ConfigManager.get().blazeSlayerHelperBlock.predict);
    }

    private static void updateFloor(BlazeSlayerHelperConfig cfg, Minecraft mc) {
        if (!cfg.pits) pits.reset();
        if (pits.empty()) {
            tiles = List.of();
            danger = false;
            return;
        }
        var floor = pits.snapshot(tick, cfg.predict);
        tiles = floor.entrySet().stream().map(e -> {
            BlockPos p = e.getKey();
            var tile = e.getValue();
            boolean center = cfg.pitTimer && adjacent(floor, p.west()) && adjacent(floor, p.east())
                    && adjacent(floor, p.north()) && adjacent(floor, p.south());
            return new Pit(p, tile.stage() == FirePits.Stage.PREDICTED,
                    tile.stage() == FirePits.Stage.BLACK || tile.stage() == FirePits.Stage.FIRE,
                    tile.stage() == FirePits.Stage.FIRE ? 0 : Math.max(0, tile.start() + 31 - tick),
                    !floor.containsKey(p.west()), !floor.containsKey(p.east()),
                    !floor.containsKey(p.north()), !floor.containsKey(p.south()), center);
        }).toList();
        var box = mc.player.getBoundingBox();
        boolean inside = floor.entrySet().stream().anyMatch(e -> {
            BlockPos p = e.getKey();
            return e.getValue().stage() != FirePits.Stage.PREDICTED &&
                    box.intersects(p.getX(), p.getY() + 0.8, p.getZ(), p.getX() + 1, p.getY() + 2, p.getZ() + 1);
        });
        var audio = pitAlert(cfg, danger, inside);
        if (audio != null) SoundManager.play(audio);
        danger = inside;
    }

    static AlertSoundConfig pillarAlert(BlazeSlayerHelperConfig cfg, int seconds, boolean warned) {
        return !warned && seconds > 0 && seconds <= 3 && cfg.pillar && cfg.urgent && cfg.pillarSound
                ? cfg.pillarAudio : null;
    }

    static AlertSoundConfig pitAlert(BlazeSlayerHelperConfig cfg, boolean wasInside, boolean inside) {
        // The text warning has its own switch. The floor excludes predicted tiles.
        return !wasInside && inside && cfg.pitSound ? cfg.pitAudio : null;
    }

    private static boolean adjacent(Map<BlockPos, FirePits.Tile> floor, BlockPos p) {
        return floor.containsKey(p) || floor.containsKey(p.above()) || floor.containsKey(p.below());
    }

    public static void attack() {
        if (immune != null && Minecraft.getInstance().hitResult instanceof EntityHitResult hit && hit.getEntity() == immune)
            immuneUntil = tick + 10;
    }

    @Override public void resetSession() {
        QuaziiLaser.reset();
        tick = lastSeen = immuneUntil = 0;
        target = null;
        urgent = null;
        immune = null;
        anchor = null;
        danger = false;
        candidates.clear();
        demons.clear();
        pillars.clear();
        pits.reset();
        tiles = List.of();
        radar = List.of();
    }
}
