package dev.skypocket.diagnostics;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.skypocket.chat.ChatText;
import dev.skypocket.mixin.BlockDisplayAccessor;
import dev.skypocket.mixin.ItemDisplayAccessor;
import dev.skypocket.mixin.TextDisplayAccessor;
import dev.skypocket.net.ClientSession;
import dev.skypocket.skyblock.SkyBlockItem;
import dev.skypocket.skyblock.slayer.SlayerBossTracker;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Opt-in raw observations. Keep unknown labels and effects so a trace can disprove our assumptions. */
public final class BlazeCapture {
    private static final Pattern PILLAR = Pattern.compile("\\d+s\\s+\\d+\\s+hits?", Pattern.CASE_INSENSITIVE);
    private static BlazeCapture current;

    private final BlazeTrace log;
    private final Map<Integer, Observation> entities = new HashMap<>();
    private final Map<Integer, Dagger> daggers = new HashMap<>();
    private final Set<BlockPos> terrain = new HashSet<>();
    private Vec3 anchor;
    private int localBody = -1;
    private int selected = -1;

    private BlazeCapture(BlazeTrace log) {
        this.log = log;
    }

    public static boolean active() {
        return current != null;
    }

    public static void init() {
        ClientSession.registerLevelScoped(new Session());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!active()) return;
            if (mc.level == null || mc.player == null) {
                stop("left world");
                return;
            }
            current.sample(mc);
            String reason = current.log.advance();
            if (reason != null) mc.player.sendSystemMessage(Component.literal(stop(reason)));
        });
    }

    private static final class Session implements ClientSession.SessionScoped {
        @Override public void resetSession() {
            stop("world change");
        }
    }

    public static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        var root = ClientCommands.literal("blaze");
        for (String action : List.of("start", "stop", "status", "mark")) {
            root.then(ClientCommands.literal(action).executes(ctx -> {
                ctx.getSource().sendFeedback(Component.literal("[SkyPocket] " + run(action)));
                return 1;
            }));
        }
        return root;
    }

    private static String run(String action) {
        if (action.equals("stop")) return stop("manual");
        if (!active()) {
            if (!action.equals("start")) return "Blaze capture off";
            try {
                var dir = FabricLoader.getInstance().getGameDir().resolve("logs/skypocket");
                current = new BlazeCapture(new BlazeTrace(dir));
                SlayerBossTracker.observeInferno(current::binding);
                return "Recording locally (10 min / 64 MiB) " + current.log.file;
            } catch (IOException e) {
                return "Cannot start capture " + e;
            }
        }
        BlazeTrace log = current.log;
        if (action.equals("mark")) {
            log.event("mark");
            return "Marked tick " + log.tick;
        }
        return "Recording tick " + log.tick + " (" + log.bytes / 1024 + " KiB) " + log.file;
    }

    private void binding(Entity body, Entity stand) {
        anchor = body.position();
        localBody = body.getId();
        log.event("binding", localBody, stand.getId());
    }

    private static String stop(String reason) {
        if (!active()) return "Blaze capture off";
        SlayerBossTracker.observeInferno(null);
        BlazeTrace log = current.log;
        current = null;
        return log.finish(reason);
    }

    private boolean nearby(double x, double y, double z) {
        var player = Minecraft.getInstance().player;
        return (anchor != null && anchor.distanceToSqr(x, y, z) <= 32 * 32)
                || (player != null && player.distanceToSqr(x, y, z) <= 32 * 32);
    }

    public static void particle(String type, double x, double y, double z, int count,
                                float dx, float dy, float dz, ParticleOptions options) {
        if (active() && current.nearby(x, y, z) && current.log.acceptParticle()) {
            Object detail = null;
            if (options instanceof DustParticleOptions dust) {
                var rgb = dust.getColor();
                detail = new float[]{rgb.x, rgb.y, rgb.z};
            } else if (options instanceof BlockParticleOption block) {
                detail = block.getState().toString();
            }
            current.log.event("particle", type, x, y, z, count, dx, dy, dz, detail);
            // Ground context for pit outlines, including effects sent without a block update.
            var level = Minecraft.getInstance().level;
            BlockPos pos = BlockPos.containing(x, y, z);
            if (level != null && current.terrain.add(pos)) {
                current.log.event("terrain", pos.getX(), pos.getY(), pos.getZ(),
                        level.getBlockState(pos).toString(), level.getBlockState(pos.below()).toString());
            }
        }
    }

    public static void block(BlockPos pos, BlockState state) {
        if (active() && current.nearby(pos.getX(), pos.getY(), pos.getZ())) {
            current.log.event("block", pos.getX(), pos.getY(), pos.getZ(), state.toString());
        }
    }

    public static void title(String type, Component text) {
        if (active()) current.log.event(type, ChatText.formatted(text));
    }

    public static void sound(net.minecraft.network.protocol.game.ClientboundSoundPacket packet) {
        if (active() && current.nearby(packet.getX(), packet.getY(), packet.getZ())) {
            current.log.event("sound", packet.getSound().value().location().toString(),
                    packet.getX(), packet.getY(), packet.getZ(), packet.getVolume(), packet.getPitch());
        }
    }

    public static void click(String type) {
        if (!active()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        var hit = mc.hitResult;
        current.log.event(type, mc.player.getInventory().getSelectedSlot() + 1,
                SkyBlockItem.id(mc.player.getMainHandItem()),
                hit instanceof EntityHitResult target ? target.getEntity().getId() : null,
                hit == null ? null : hit.getType().name(), hit == null ? null : xyz(hit.getLocation()));
    }

    private static double[] xyz(Vec3 p) {
        return new double[]{p.x, p.y, p.z};
    }

    private void sample(Minecraft mc) {
        var player = mc.player;
        var inventory = player.getInventory();
        if (selected != inventory.getSelectedSlot()) {
            selected = inventory.getSelectedSlot();
            log.event("slot", selected + 1);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);
            Dagger dagger = dagger(stack);
            if (dagger == null) {
                if (daggers.remove(i) != null) log.event("clearSlot", i + 1);
            } else if (!dagger.equals(daggers.put(i, dagger))) {
                log.event("dagger", i + 1, dagger);
            }
        }
        log.event("player", xyz(player.position()), player.getHealth());
        // Keep the last position through the demon phase, even if the body vanishes.
        Set<Integer> seen = new HashSet<>();
        scan(mc, player.position(), seen);
        if (anchor != null) scan(mc, anchor, seen);
        localBody = -1;
        entities.keySet().removeIf(id -> {
            if (seen.contains(id)) return false;
            log.event("lost", id, mc.level.getEntity(id) == null ? "removed" : "outOfRange");
            return true;
        });
    }

    private record Dagger(String id, String name, List<String> lore, Map<String, String> attributes) {}

    private static String item(ItemStack stack) {
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static Dagger dagger(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = SkyBlockItem.id(stack);
        String name = stack.getHoverName().getString();
        if (!(id != null && id.contains("DAGGER")) && !name.contains("Dagger")) return null;
        var extra = SkyBlockItem.extra(stack);
        Map<String, String> values = new TreeMap<>();
        if (extra != null) {
            for (String key : extra.keySet()) {
                if (key.contains("attun") || key.contains("mode") || key.contains("dagger")) {
                    values.put(key, String.valueOf(extra.get(key)));
                }
            }
        }
        return new Dagger(id, name, SkyBlockItem.lore(stack), values);
    }

    private record Observation(String type, Vec3 pos, String text, String visual, float health,
                               float maxHealth, int vehicle, boolean local) {}

    private void scan(Minecraft mc, Vec3 center, Set<Integer> seen) {
        for (Entity entity : mc.level.getEntities(mc.player, new AABB(center, center).inflate(32))) {
            int id = entity.getId();
            if (!seen.add(id)) continue;
            String type = EntityType.getKey(entity.getType()).getPath();
            if (!candidate(type)) continue;
            Component label = entity instanceof Display.TextDisplay display
                    ? ((TextDisplayAccessor) display).sky$getText() : entity.getCustomName();
            String text = label == null ? "" : ChatText.formatted(label);
            String visual = "";
            if (entity instanceof net.minecraft.world.entity.monster.Guardian guardian) {
                var endpoint = guardian.getActiveAttackTarget();
                if (endpoint != null) visual = "beam:" + endpoint.getId();
            } else if (entity instanceof ArmorStand stand) {
                visual = item(stand.getItemBySlot(EquipmentSlot.HEAD)) + "/" + item(stand.getMainHandItem());
            } else if (entity instanceof Display.BlockDisplay block) {
                visual = ((BlockDisplayAccessor) block).sky$getBlockState().toString();
            } else if (entity instanceof Display.ItemDisplay display) {
                visual = item(((ItemDisplayAccessor) display).sky$getItemStack());
            } else if (entity instanceof FallingBlockEntity falling) {
                visual = falling.getBlockState().toString();
            }
            LivingEntity mob = entity instanceof LivingEntity living ? living : null;
            var obs = new Observation(type, entity.position(), text, visual, mob == null ? 0 : mob.getHealth(),
                    mob == null ? 0 : mob.getMaxHealth(), entity.isPassenger() ? entity.getVehicle().getId() : -1,
                    localBody == id);
            Observation prev = entities.put(id, obs);
            if (obs.equals(prev)) continue;
            log.event("entity", id, type, xyz(obs.pos), text, visual, obs.health, obs.maxHealth, obs.vehicle, obs.local);
            if (label != null && (prev == null || !prev.text.equals(text)) && pillar(label.getString())) {
                BlockPos pos = entity.blockPosition();
                for (int dy = -8; dy <= 1; dy++) {
                    BlockPos p = pos.above(dy);
                    log.event("pillarColumn", id, p.getX(), p.getY(), p.getZ(), mc.level.getBlockState(p).toString());
                }
            }
        }
    }

    static boolean candidate(String type) {
        return switch (type) {
            case "blaze", "wither_skeleton", "skeleton", "zombified_piglin", "guardian", "armor_stand", "text_display",
                 "block_display", "item_display", "falling_block", "area_effect_cloud", "interaction",
                 "fireball", "small_fireball", "magma_cube" -> true;
            default -> false;
        };
    }

    static boolean pillar(String text) {
        return PILLAR.matcher(text.replaceAll("§.", "")).find();
    }
}
