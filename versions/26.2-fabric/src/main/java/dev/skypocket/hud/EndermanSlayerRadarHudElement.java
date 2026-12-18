package dev.skypocket.hud;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.config.feature.EndermanSlayerHelperConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.skyblock.slayer.SlayerRadarTarget;
import dev.skypocket.util.RadarMath;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Circular boss radar for locally owned Voidgloom Seraph bosses.
 *
 * <p>The track itself is invisible: only the 72-degree arc (one fifth of the circumference), its
 * outward-pointing Lucide triangle and the mob head beyond the triangle tip are drawn. Markers
 * whose triangle areas overlap by more than 50% merge into one marker; the tracked-content
 * priority (currently equal, with entity id as a deterministic tie-break) selects the
 * representative and therefore the colour/icon.
 */
public final class EndermanSlayerRadarHudElement {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "enderman_slayer_radar");
    private static final Identifier TRIANGLE_TEX = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/radar/radar_triangle.png");
    private static final Identifier ARC_SEGMENT_TEX = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/radar/radar_arc_segment.png");
    private static final Identifier ENTITY_SHEET = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/radar/entity_icons_16.png");

    private static final int SHEET_WIDTH = 208;
    private static final int SHEET_HEIGHT = 240;
    private static final int CELL_SIZE = 16;
    private static final int ENDERMAN_U = 32;
    private static final int ENDERMAN_V = 160;

    /** One fifth of a full circle, split around the marker bearing. */
    private static final double ARC_HALF_ANGLE = Math.PI / 5.0;
    private static final int ARC_SEGMENTS = 32;
    private static final float HALF_PI = (float) (Math.PI / 2.0);
    private static final double MERGE_OVERLAP_THRESHOLD = 0.5;

    private EndermanSlayerRadarHudElement() {
    }

    public static void register() {
        HudElementRegistry.addLast(ID, EndermanSlayerRadarHudElement::render);
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        ModConfig all = ConfigManager.get();
        HudPositionSync.sync(Minecraft.getInstance(), all);
        EndermanSlayerHelperConfig cfg = all.endermanSlayerHelperBlock;
        if (!cfg.endermanHelperEnabled || !cfg.endermanHelperRadarEnabled
                || !SkyBlockDetector.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        List<SlayerRadarTarget> targets = EndermanSlayerHelper.radarTargets();
        if (targets.isEmpty()) {
            return;
        }

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        if (cfg.endermanHelperRadarAutoCenter) {
            double extent = outerExtent(cfg);
            double side = extent * 2.0 * cfg.endermanHelperRadarScale;
            pose.translate((float) ((graphics.guiWidth() - side) / 2.0),
                    (float) ((graphics.guiHeight() - side) / 2.0));
        } else {
            pose.translate(cfg.endermanHelperRadarX, cfg.endermanHelperRadarY);
        }
        pose.scale(cfg.endermanHelperRadarScale, cfg.endermanHelperRadarScale);
        try {
            drawTargets(graphics, cfg, targets, player.getX(), player.getZ(), player.getYRot());
        } finally {
            pose.popMatrix();
        }
    }

    /** Size of the square bounding box enclosing the track and the outermost icon/head. */
    public static double outerExtent(EndermanSlayerHelperConfig cfg) {
        double arcOuter = cfg.endermanHelperRadarRadius + cfg.endermanHelperRadarArcWidth / 2.0;
        double triangleApex = arcOuter + cfg.endermanHelperRadarTriangleGap
                + cfg.endermanHelperRadarTriangleSize * (2.0 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR);
        double outer = triangleApex + cfg.endermanHelperRadarHeadGap
                + Math.max(1, cfg.endermanHelperRadarHeadSize);
        return Math.max(1.0, outer);
    }

    /** Fills {@code out} with the scaled square bounds used by the HUD position editor. */
    public static void measure(ModConfig config, int originX, int originY, float scale, int[] out) {
        EndermanSlayerHelperConfig cfg = config.endermanSlayerHelperBlock;
        double extent = outerExtent(cfg) * scale;
        int side = Math.max(1, (int) Math.ceil(extent * 2.0));
        Minecraft mc = Minecraft.getInstance();
        if (cfg.endermanHelperRadarAutoCenter && mc.getWindow() != null) {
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
        EndermanSlayerHelperConfig cfg = config.endermanSlayerHelperBlock;
        double extent = outerExtent(cfg);
        double angle = -Math.PI / 4.0;
        double distance = cfg.endermanHelperRadarMidDistance;
        int color = RadarMath.distanceColor(distance,
                cfg.endermanHelperRadarNearDistance, cfg.endermanHelperRadarMidDistance,
                cfg.endermanHelperRadarFarDistance,
                cfg.endermanHelperRadarNearColor, cfg.endermanHelperRadarMidColor,
                cfg.endermanHelperRadarFarColor);
        drawMarker(graphics, cfg, extent, angle, "minecraft:enderman", color);
    }

    private static void drawTargets(GuiGraphicsExtractor graphics, EndermanSlayerHelperConfig cfg,
                                    List<SlayerRadarTarget> targets, double playerX, double playerZ,
                                    float playerYaw) {
        double extent = outerExtent(cfg);
        double arcOuter = cfg.endermanHelperRadarRadius + cfg.endermanHelperRadarArcWidth / 2.0;
        double triangleCenterRadius = arcOuter + cfg.endermanHelperRadarTriangleGap
                + cfg.endermanHelperRadarTriangleSize * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR;

        List<Marker> markers = new ArrayList<>();
        for (SlayerRadarTarget target : targets) {
            double dx = target.x() - playerX;
            double dz = target.z() - playerZ;
            double angle = RadarMath.relativeBearing(dx, dz, playerYaw);
            double distance = Math.hypot(dx, dz);
            double centerX = Math.cos(angle) * triangleCenterRadius;
            double centerY = Math.sin(angle) * triangleCenterRadius;
            double[] triangle = RadarMath.trianglePolygon(centerX, centerY, angle,
                    cfg.endermanHelperRadarTriangleSize);
            markers.add(new Marker(target, angle, distance, triangle));
        }

        for (Marker marker : merge(markers)) {
            int color = RadarMath.distanceColor(marker.distance,
                    cfg.endermanHelperRadarNearDistance, cfg.endermanHelperRadarMidDistance,
                    cfg.endermanHelperRadarFarDistance,
                    cfg.endermanHelperRadarNearColor, cfg.endermanHelperRadarMidColor,
                    cfg.endermanHelperRadarFarColor);
            drawMarker(graphics, cfg, extent, marker.angle, marker.target.iconKey(), color);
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

    private static void drawMarker(GuiGraphicsExtractor graphics, EndermanSlayerHelperConfig cfg,
                                   double center, double angle, String iconKey, int color) {
        Matrix3x2fStack pose = graphics.pose();
        double arcOuter = cfg.endermanHelperRadarRadius + cfg.endermanHelperRadarArcWidth / 2.0;
        double triangleCenterRadius = arcOuter + cfg.endermanHelperRadarTriangleGap
                + cfg.endermanHelperRadarTriangleSize * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR;

        pose.pushMatrix();
        pose.translate((float) center, (float) center);
        pose.rotate((float) angle);
        drawArc(graphics, cfg.endermanHelperRadarRadius, cfg.endermanHelperRadarArcWidth, color);
        pose.pushMatrix();
        pose.translate((float) triangleCenterRadius, 0.0f);
        pose.rotate(HALF_PI);
        drawCentered(graphics, TRIANGLE_TEX, cfg.endermanHelperRadarTriangleSize, color, 96, 96);
        pose.popMatrix();
        pose.popMatrix();

        int headSize = Math.max(1, cfg.endermanHelperRadarHeadSize);
        double apexRadius = arcOuter + cfg.endermanHelperRadarTriangleGap
                + cfg.endermanHelperRadarTriangleSize * (2.0 * RadarMath.TRIANGLE_HALF_HEIGHT_FACTOR);
        double headCenterRadius = apexRadius + cfg.endermanHelperRadarHeadGap + headSize / 2.0;
        int[] uv = iconUv(iconKey);
        if (uv == null) {
            return;
        }
        int x = (int) Math.round(center + Math.cos(angle) * headCenterRadius - headSize / 2.0);
        int y = (int) Math.round(center + Math.sin(angle) * headCenterRadius - headSize / 2.0);
        graphics.blit(RenderPipelines.GUI_TEXTURED, ENTITY_SHEET, x, y,
                uv[0], uv[1], headSize, headSize, CELL_SIZE, CELL_SIZE,
                SHEET_WIDTH, SHEET_HEIGHT, 0xFFFFFFFF);
    }

    private static void drawArc(GuiGraphicsExtractor graphics, double radius, double width, int color) {
        int thickness = Math.max(1, (int) Math.round(width));
        double step = ARC_HALF_ANGLE * 2.0 / ARC_SEGMENTS;
        double midRadius = radius * Math.cos(step / 2.0);
        int segmentLength = Math.max(1, (int) Math.round(2.0 * radius * Math.sin(step / 2.0) + 0.5));
        Matrix3x2fStack pose = graphics.pose();
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            double phi = -ARC_HALF_ANGLE + (i + 0.5) * step;
            pose.pushMatrix();
            pose.translate((float) (midRadius * Math.cos(phi)),
                    (float) (midRadius * Math.sin(phi)));
            pose.rotate((float) (phi + Math.PI / 2.0));
            graphics.blit(RenderPipelines.GUI_TEXTURED, ARC_SEGMENT_TEX,
                    -(segmentLength / 2), -(thickness / 2), 0.0f, 0.0f,
                    segmentLength, thickness, 128, 16, 128, 16, color);
            pose.popMatrix();
        }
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
        if ("minecraft:enderman".equals(iconKey)) {
            return new int[]{ENDERMAN_U, ENDERMAN_V};
        }
        return null;
    }

    private record Marker(SlayerRadarTarget target, double angle, double distance,
                          double[] triangle) {
    }
}
