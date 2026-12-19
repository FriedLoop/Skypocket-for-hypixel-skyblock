package dev.skypocket.render.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.slayer.VoidgloomLaserPredictor;
import dev.skypocket.skyblock.slayer.QuaziiLaser;
import dev.skypocket.util.ColorUtil;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Shared prediction planes: four directions for Voidgloom and one for Quazii.
 *
 * <p>This renderer only consumes the snapshots produced by {@link VoidgloomLaserPredictor}; it
 * never modifies vanilla Guardian particles. The geometry follows the hotspot overlay's quad
 * submission path.
 */
public final class VoidgloomLaserPredictionRenderer {

    private VoidgloomLaserPredictionRenderer() {
    }

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(VoidgloomLaserPredictionRenderer::collectSubmits);
    }

    private static void collectSubmits(LevelRenderContext context) {
        ModConfig cfg = ConfigManager.get();
        if (!SkyBlockDetector.isActive()) return;
        var blaze = cfg.blazeSlayerHelperBlock;
        if (blaze.enabled && blaze.quaziiLaser) {
            draw(context, QuaziiLaser.snapshots(), blaze.quaziiLaserColor, 1);
        }
        var enderman = cfg.endermanSlayerHelperBlock;
        if (enderman.endermanHelperEnabled && enderman.endermanHelperZeroPingLaser) {
            draw(context, VoidgloomLaserPredictor.snapshots(), enderman.endermanHelperZeroPingColor, 4);
        }
    }

    private static void draw(LevelRenderContext context, List<VoidgloomLaserPredictor.PredictedLaser> lasers,
                             int argb, int directions) {
        if (lasers.isEmpty()) {
            return;
        }

        float[] color = rgba(argb);
        SubmitNodeCollector collector = context.submitNodeCollector();
        PoseStack poseStack = context.poseStack();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double interpolation = Math.max(0.0, Math.min(1.0, partialTick));

        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        for (VoidgloomLaserPredictor.PredictedLaser laser : lasers) {
            collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vertexConsumer) -> {
                double renderedAngle = lerpAngle(laser.previousAngle(), laser.angle(),
                        interpolation);
                for (int direction = 0; direction < directions; direction++) {
                    double angle = renderedAngle + direction * (Math.PI / 2.0);
                    double dx = Math.cos(angle);
                    double dz = Math.sin(angle);
                    double x0 = laser.centerX();
                    double z0 = laser.centerZ();
                    double x1 = x0 + dx * laser.length();
                    double z1 = z0 + dz * laser.length();
                    quad(vertexConsumer, pose, x0, z0, x1, z1,
                            laser.minY(), laser.maxY(), color);
                }
            });
        }
        poseStack.popPose();
    }

    private static double lerpAngle(double from, double to, double t) {
        double delta = to - from;
        while (delta > Math.PI) {
            delta -= Math.PI * 2.0;
        }
        while (delta < -Math.PI) {
            delta += Math.PI * 2.0;
        }
        return from + delta * t;
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose pose,
                             double x0, double z0, double x1, double z1,
                             double y0, double y1, float[] color) {
        vertices.addVertex(pose, (float) x0, (float) y0, (float) z0)
                .setColor(color[0], color[1], color[2], color[3]);
        vertices.addVertex(pose, (float) x1, (float) y0, (float) z1)
                .setColor(color[0], color[1], color[2], color[3]);
        vertices.addVertex(pose, (float) x1, (float) y1, (float) z1)
                .setColor(color[0], color[1], color[2], color[3]);
        vertices.addVertex(pose, (float) x0, (float) y1, (float) z0)
                .setColor(color[0], color[1], color[2], color[3]);
    }

    private static float[] rgba(int argb) {
        return new float[]{
                ColorUtil.red(argb) / 255f,
                ColorUtil.green(argb) / 255f,
                ColorUtil.blue(argb) / 255f,
                ColorUtil.alpha(argb) / 255f
        };
    }
}
