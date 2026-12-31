package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.SlayerRadarConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.render.gui.FilteredHudTexture;
import dev.skypocket.skyblock.slayer.SlayerRadar;
import dev.skypocket.skyblock.slayer.SlayerRadarTarget;
import dev.skypocket.util.RadarMath;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Circular boss radar for locally owned slayer targets.
 *
 * <p>The track itself is invisible: only the 72-degree arc (one fifth of the circumference), its
 * outward-pointing Lucide triangle and the mob head beyond the triangle tip are drawn. Markers
 * whose triangle areas overlap by more than 50% merge into one marker; the tracked-content
 * priority (with entity id as a deterministic tie-break) selects the
 * representative and therefore the colour/icon.
 */
public final class SlayerRadarHudElement {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "enderman_slayer_radar");
    private static final Identifier TRIANGLE_TEX = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/radar/radar_triangle.png");
    private static final Identifier ENTITY_SHEET = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/radar/entity_icons_16.png");

    private static final int SHEET_WIDTH = 208;
    private static final int SHEET_HEIGHT = 240;
    private static final int CELL_SIZE = 16;
    private static final int ENDERMAN_U = 32;
    private static final int ENDERMAN_V = 160;

    private static boolean triangleRegistered;
    private static final float HALF_PI = (float) (Math.PI / 2.0);
    private static final double MERGE_OVERLAP_THRESHOLD = 0.5;

    private SlayerRadarHudElement() {
    }

    // Keep the original editor target and Fabric ID stable across the config migration.
    public static HudSpec spec() {
        return HudSpec.builder()
                .label("Boss 雷达")
                .moduleId(() -> SlayerRadar.preferSpider(ConfigManager.get()) ? "spider_slayer_helper"
                        : SlayerRadar.preferBlaze(ConfigManager.get()) ? "blaze_slayer_helper"
                        : SlayerRadar.preferWolf(ConfigManager.get())
                        ? "wolf_slayer_helper" : "enderman_slayer_helper")
                .target("ENDERMAN_SLAYER_RADAR")
                .positionLockedWhen(c -> ((ModConfig) c).slayerRadarBlock.autoCenter)
                .lines(List::of)
                .x(c -> ((ModConfig) c).slayerRadarBlock.x, (c, v) -> ((ModConfig) c).slayerRadarBlock.x = v)
                .y(c -> ((ModConfig) c).slayerRadarBlock.y, (c, v) -> ((ModConfig) c).slayerRadarBlock.y = v)
                .scale(c -> ((ModConfig) c).slayerRadarBlock.scale,
                        (c, v) -> ((ModConfig) c).slayerRadarBlock.scale = (float) v)
                .defaults(10, 10)
                .visibleWhen(c -> SlayerRadar.enabled((ModConfig) c))
                .bounds((c, ox, oy, lines, scale, out) ->
                        measure((ModConfig) c, ox, oy, scale, out))
                .preview((graphics, c) ->
                        preview(graphics, (ModConfig) c))
                .build();
    }

    public static void prepareTextures(Minecraft mc) {
        if (!SlayerRadar.enabled(ConfigManager.get())) return;
        if (!triangleRegistered && mc.getResourceManager() != null) {
            mc.getTextureManager().registerAndLoad(TRIANGLE_TEX, new FilteredHudTexture(TRIANGLE_TEX, true));
            triangleRegistered = true;
        }
        RadarArc.prepare(mc, ConfigManager.get().slayerRadarBlock);
    }

    public static void register() {
        HudSpec radar = spec();
        HudSpecRegistry.register(radar.targetName(), radar);
        HudElementRegistry.addLast(ID, (graphics, delta) -> render(graphics));
    }

    private static void render(GuiGraphicsExtractor graphics) {
        ModConfig all = ConfigManager.get();
        HudPositionSync.sync(Minecraft.getInstance(), all);
        SlayerRadarConfig cfg = all.slayerRadarBlock;
        if (!SlayerRadar.enabled(all) || !SkyBlockDetector.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        List<SlayerRadarTarget> targets = SlayerRadar.targets(all);
        if (targets.isEmpty()) {
            return;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        if (cfg.autoCenter) {
            double extent = outerExtent(cfg);
            double side = extent * 2.0 * cfg.scale;
            pose.translate((float) ((graphics.guiWidth() - side) / 2.0),
                    (float) ((graphics.guiHeight() - side) / 2.0));
        } else {
            pose.translate(cfg.x, cfg.y);
        }
        pose.scale(cfg.scale, cfg.scale);
        try {
            drawTargets(graphics, all, targets, player.getX(), player.getZ(), player.getYRot());
        } finally {
            pose.popMatrix();
        }
    }

    /** Size of the square bounding box enclosing the track and the outermost icon/head. */
    public static double outerExtent(SlayerRadarConfig cfg) {
        double arcOuter = cfg.radius + cfg.arcWidth / 2.0;
        double triangleApex = arcOuter + cfg.triangleGap
                + cfg.triangleSize * (2.0 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR);
        double outer = triangleApex + cfg.headGap
                + Math.max(1, cfg.headSize);
        return Math.max(1.0, outer);
    }

    /** Fills {@code out} with the scaled square bounds used by the HUD position editor. */
    public static void measure(ModConfig config, int originX, int originY, float scale, int[] out) {
        SlayerRadarConfig cfg = config.slayerRadarBlock;
        double extent = outerExtent(cfg) * scale;
        int side = Math.max(1, (int) Math.ceil(extent * 2.0));
        Minecraft mc = Minecraft.getInstance();
        if (cfg.autoCenter && mc.getWindow() != null) {
            int guiWidth = mc.getWindow().getGuiScaledWidth();
            int guiHeight = mc.getWindow().getGuiScaledHeight();
            out[0] = Math.round((guiWidth - side) / 2.0f);
            out[1] = Math.round((guiHeight - side) / 2.0f);
        } else {
            out[0] = originX;
            out[1] = originY;
        }
        out[2] = side;
        out[3] = side;
    }

    /** Draws a sample marker in the editor when no real local boss is present. */
    public static void preview(GuiGraphicsExtractor graphics, ModConfig config) {
        SlayerRadarConfig cfg = config.slayerRadarBlock;
        double extent = outerExtent(cfg);
        double angle = -Math.PI / 4.0;
        double distance = cfg.midDistance;
        int color = RadarMath.distanceColor(distance,
                cfg.nearDistance, cfg.midDistance,
                cfg.farDistance,
                cfg.nearColor, cfg.midColor,
                cfg.farColor);
        String icon = SlayerRadar.preferSpider(config) ? "minecraft:spider"
                : SlayerRadar.preferBlaze(config) ? "blaze:blaze"
                : SlayerRadar.preferWolf(config) ? "minecraft:wolf" : "minecraft:enderman";
        drawMarker(graphics, cfg, extent, angle, icon, null, color);
    }

    static int markerColor(ModConfig all, String key, double distance) {
        // Immunity has its own icon. Only fire pillars use a fixed radar colour.
        if ("blaze:pillar".equals(key)) return all.blazeSlayerHelperBlock.pillarColor;
        SlayerRadarConfig cfg = all.slayerRadarBlock;
        return RadarMath.distanceColor(distance, cfg.nearDistance, cfg.midDistance,
                cfg.farDistance, cfg.nearColor, cfg.midColor, cfg.farColor);
    }

    private static void drawTargets(GuiGraphicsExtractor graphics, ModConfig all,
                                    List<SlayerRadarTarget> targets, double playerX, double playerZ,
                                    float playerYaw) {
        SlayerRadarConfig cfg = all.slayerRadarBlock;
        double extent = outerExtent(cfg);
        double arcOuter = cfg.radius + cfg.arcWidth / 2.0;
        double triangleCenterRadius = arcOuter + cfg.triangleGap
                + cfg.triangleSize * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR;

        List<Marker> markers = new ArrayList<>();
        for (SlayerRadarTarget target : targets) {
            double dx = target.x() - playerX;
            double dz = target.z() - playerZ;
            double angle = RadarMath.relativeBearing(dx, dz, playerYaw);
            double distance = Math.hypot(dx, dz);
            double centerX = Math.cos(angle) * triangleCenterRadius;
            double centerY = Math.sin(angle) * triangleCenterRadius;
            double[] triangle = RadarMath.trianglePolygon(centerX, centerY, angle,
                    cfg.triangleSize);
            markers.add(new Marker(target, angle, distance, triangle));
        }

        // Keep the true bearing for the pointer. Fan out only the icons when a pillar and boss align.
        List<Double> heads = new ArrayList<>();
        for (Marker marker : merge(markers)) {
            String key = marker.target.iconKey();
            int color = markerColor(all, key, marker.distance);
            double headAngle = marker.angle;
            if (key.startsWith("blaze:")) {
                double gap = (cfg.headSize + 2) / Math.max(1.0, extent - cfg.headSize / 2.0);
                for (int i = 0; i < heads.size() * 2 + 1; i++) {
                    boolean free = true;
                    for (double other : heads) if (Math.cos(other - headAngle) > Math.cos(gap)) free = false;
                    if (free) break;
                    headAngle = marker.angle + (i % 2 == 0 ? 1 : -1) * (1 + i / 2) * gap;
                }
                heads.add(headAngle);
            }
            drawMarker(graphics, cfg, extent, marker.angle, headAngle, key, marker.target.itemIcon(), color);
        }
    }

    private static List<Marker> merge(List<Marker> markers) {
        int size = markers.size();
        if (size <= 1) {
            return markers;
        }
        int[] parent = new int[size];
        for (int i = 0; i < size; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < size; i++) {
            for (int j = i + 1; j < size; j++) {
                if (markers.get(i).target.iconKey().startsWith("blaze:")
                        || markers.get(j).target.iconKey().startsWith("blaze:")) continue;
                if (RadarMath.triangleOverlapRatio(markers.get(i).triangle,
                        markers.get(j).triangle) > MERGE_OVERLAP_THRESHOLD) {
                    union(parent, i, j);
                }
            }
        }
        Map<Integer, Marker> representatives = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            Marker candidate = markers.get(i);
            int root = find(parent, i);
            Marker current = representatives.get(root);
            if (current == null || preferred(candidate, current)) {
                representatives.put(root, candidate);
            }
        }
        return new ArrayList<>(representatives.values());
    }

    /** Higher tracked-content priority wins; equal priority keeps the lower entity id. */
    private static boolean preferred(Marker candidate, Marker current) {
        int priorityCompare = Integer.compare(candidate.target.priority(), current.target.priority());
        if (priorityCompare != 0) {
            return priorityCompare > 0;
        }
        return candidate.target.entityId() < current.target.entityId();
    }

    private static int find(int[] parent, int index) {
        int root = index;
        while (parent[root] != root) {
            root = parent[root];
        }
        while (parent[index] != index) {
            int next = parent[index];
            parent[index] = root;
            index = next;
        }
        return root;
    }

    private static void union(int[] parent, int a, int b) {
        int rootA = find(parent, a);
        int rootB = find(parent, b);
        if (rootA != rootB) {
            parent[rootB] = rootA;
        }
    }

    private static void drawMarker(GuiGraphicsExtractor graphics, SlayerRadarConfig cfg,
                                   double center, double angle, String iconKey, ItemStack itemIcon, int color) {
        drawMarker(graphics, cfg, center, angle, angle, iconKey, itemIcon, color);
    }

    private static void drawMarker(GuiGraphicsExtractor graphics, SlayerRadarConfig cfg,
                                   double center, double angle, double headAngle, String iconKey, ItemStack itemIcon, int color) {
        Matrix3x2fStack pose = graphics.pose();
        double arcOuter = cfg.radius + cfg.arcWidth / 2.0;
        double triangleCenterRadius = arcOuter + cfg.triangleGap
                + cfg.triangleSize * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR;

        pose.pushMatrix();
        pose.translate((float) center, (float) center);
        pose.rotate((float) angle);
        RadarArc.draw(graphics, color);
        pose.pushMatrix();
        pose.translate((float) triangleCenterRadius, 0.0f);
        pose.rotate(HALF_PI);
        drawCentered(graphics, TRIANGLE_TEX, cfg.triangleSize, color, 96, 96);
        pose.popMatrix();
        pose.popMatrix();

        int headSize = Math.max(1, cfg.headSize);
        double apexRadius = arcOuter + cfg.triangleGap
                + cfg.triangleSize * (2.0 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR);
        double headCenterRadius = apexRadius + cfg.headGap + headSize / 2.0;
        int x = (int) Math.round(center + Math.cos(headAngle) * headCenterRadius - headSize / 2.0);
        int y = (int) Math.round(center + Math.sin(headAngle) * headCenterRadius - headSize / 2.0);
        if ("blaze:pillar".equals(iconKey)) itemIcon = BlazeIcons.FIRE;
        if ("blaze:immune".equals(iconKey)) itemIcon = BlazeIcons.IMMUNE;
        if ("minecraft:beacon".equals(iconKey)) itemIcon = BeaconIcon.STACK;
        if (itemIcon != null) {
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(headSize / 16f, headSize / 16f);
            graphics.item(itemIcon, 0, 0);
            pose.popMatrix();
            return;
        }
        int[] uv = iconUv(iconKey);
        if (uv == null) return;
        graphics.blit(RenderPipelines.GUI_TEXTURED, ENTITY_SHEET, x, y,
                uv[0], uv[1], headSize, headSize, CELL_SIZE, CELL_SIZE,
                SHEET_WIDTH, SHEET_HEIGHT, 0xFFFFFFFF);
    }

    private static void drawCentered(GuiGraphicsExtractor graphics, Identifier texture,
                                     double size, int color, int texWidth, int texHeight) {
        int side = Math.max(1, (int) Math.round(size));
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture,
                -(side / 2), -(side / 2), 0.0f, 0.0f,
                side, side, texWidth, texHeight, texWidth, texHeight, color);
    }

    /** Entity-Icons 16x16 sheet cell for a tracked mob key. */
    private static int[] iconUv(String iconKey) {
        if ("blaze:blaze".equals(iconKey)) return new int[]{192, 0};
        if ("blaze:wither_skeleton".equals(iconKey)) return new int[]{48, 32};
        if ("blaze:zombified_piglin".equals(iconKey)) return new int[]{0, 0};
        if ("minecraft:spider".equals(iconKey)) return new int[]{6 * CELL_SIZE, 3 * CELL_SIZE};
        // Entity-Icons row 1, column 4 (pale wolf).
        if ("minecraft:wolf".equals(iconKey)) return new int[]{3 * CELL_SIZE, 0};
        if ("minecraft:enderman".equals(iconKey)) {
            return new int[]{ENDERMAN_U, ENDERMAN_V};
        }
        return null;
    }

    private static final class BlazeIcons {
        static final ItemStack FIRE = new ItemStack(Items.FIRE_CHARGE);
        static final ItemStack IMMUNE = new ItemStack(Items.BARRIER);
    }

    private static final class BeaconIcon {
        static final ItemStack STACK = new ItemStack(Items.BEACON);
    }

    private record Marker(SlayerRadarTarget target, double angle, double distance,
                          double[] triangle) {
    }
}
