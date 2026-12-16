package dev.skypocket.render.world;

import dev.skypocket.util.ColorUtil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Custom block outline for the targeted block.
 *
 * <p>26.2 fires {@code LevelRenderEvents.BEFORE_BLOCK_OUTLINE} before the vanilla
 * outline submits; returning {@code false} cancels it. We replicate vanilla's
 * camera translate and then submit our own outline via {@code submitShapeOutline}
 * (which handles vertex elements, alpha and line width correctly) plus an optional
 * face tint via {@code submitCustomGeometry}.
 */
public final class BlockOutlineRenderer {

    /**
     * Whether vanilla has been allowed to submit the outline once since the client started.
     *
     * <p>Lunar Client keeps two fields that this feature can tear apart. Its
     * {@code submitBlockOutline} hook stores the {@link BlockOutlineRenderState} every frame, but the
     * matrix it uses later, {@code lunar$blockOutlineTransforms}, is only assigned from inside
     * {@code submitHitOutline}. Cancelling vanilla on the very first aimed frame therefore leaves the
     * state non-null while that matrix is still null, and Lunar's {@code beginPrepare} then calls
     * {@code PoseStack.mulPose(null)} and crashes the render thread. Because the matrix is never
     * written back to null, letting vanilla run one frame is enough to make the rest of the session
     * safe - which is also why toggling this feature off and on again "fixes" it.
     *
     * <p>Deliberately not reset on config changes or dimension changes: the field it protects is a
     * client-lifetime field on Lunar's side, so priming once is the correct granularity.
     */
    private static boolean vanillaPrimed;

    private BlockOutlineRenderer() {
    }

    public static void init() {
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(BlockOutlineRenderer::beforeBlockOutline);
    }

    private static boolean beforeBlockOutline(LevelRenderContext context, BlockOutlineRenderState outline) {
        ModConfig config = ConfigManager.get();
        if (!config.blockOutlineBlock.blockOutlineEnabled) {
            return true; // keep vanilla behaviour
        }
        // The event is injected at the head of {@code LevelRenderer.submitBlockOutline}, which vanilla
        // calls from {@code submitFeatures} guarded only by its boolean argument - not by whether an
        // outline exists. The mixin also passes {@code blockOutlineRenderState} through without a null
        // check, so {@code outline} is null on every frame where no block is targeted: the vanilla
        // method's own {@code ifnonnull} only runs after the injection point.
        //
        // That makes the null test here load-bearing. Priming on a null outline would spend the single
        // priming frame on a frame that draws nothing, so Lunar's {@code submitHitOutline} would not
        // run and its matrix would stay null for the first real outline - the crash would merely be
        // postponed to whenever the player finally aims at a block. Priming therefore waits for a
        // frame that actually has an outline to hand over.
        if (!vanillaPrimed && outline != null) {
            // First frame with a real outline: hand it to vanilla so Lunar's matrix gets initialised.
            // Our own outline takes over from the next frame, which is imperceptible - the player has
            // only just started looking at a block.
            vanillaPrimed = true;
            return true;
        }

        SubmitNodeCollector collector = context.submitNodeCollector();
        PoseStack poseStack = context.poseStack();
        Vec3 camera = context.levelState().cameraRenderState.pos;
        BlockPos pos = outline.pos();

        // The pose stack is already camera-relative; the outline shape is in
        // block-local coordinates. Vanilla translates by (blockPos - camera) so
        // the local shape lands on the targeted block.
        poseStack.pushPose();
        poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);

        if (config.blockOutlineBlock.blockOutlineFaceTint) {
            float[] faceColor = rgb(config.getBlockOutlineFaceColorARGB());
            for (AABB box : outline.shape().toAabbs()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.debugFilledBox(),
                        (pose, vertexConsumer) -> renderBoxFaces(vertexConsumer, pose, box, faceColor));
            }
        }

        collector.submitShapeOutline(poseStack, outline.shape(), RenderTypes.secondaryBlockOutline(),
                config.getBlockOutlineColorARGB(), config.blockOutlineBlock.blockOutlineThickness, outline.isTranslucent());

        poseStack.popPose();
        return false; // cancel the vanilla outline
    }

    private static float[] rgb(int argb) {
        return new float[]{
                ColorUtil.red(argb) / 255f,
                ColorUtil.green(argb) / 255f,
                ColorUtil.blue(argb) / 255f,
                ColorUtil.alpha(argb) / 255f
        };
    }

    /** Emits the 6 faces of the box as untextured quads (debugFilledBox = position + color). */
    private static void renderBoxFaces(VertexConsumer vc, PoseStack.Pose pose, AABB box, float[] color) {
        double x0 = box.minX, x1 = box.maxX;
        double y0 = box.minY, y1 = box.maxY;
        double z0 = box.minZ, z1 = box.maxZ;

        // +X
        quad(vc, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, color);
        // -X
        quad(vc, pose, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, color);
        // +Y
        quad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, color);
        // -Y
        quad(vc, pose, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, color);
        // +Z
        quad(vc, pose, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, color);
        // -Z
        quad(vc, pose, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, color);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             double ax, double ay, double az,
                             double bx, double by, double bz,
                             double cx, double cy, double cz,
                             double dx, double dy, double dz, float[] color) {
        vc.addVertex(pose, (float) ax, (float) ay, (float) az).setColor(color[0], color[1], color[2], color[3]);
        vc.addVertex(pose, (float) bx, (float) by, (float) bz).setColor(color[0], color[1], color[2], color[3]);
        vc.addVertex(pose, (float) cx, (float) cy, (float) cz).setColor(color[0], color[1], color[2], color[3]);
        vc.addVertex(pose, (float) dx, (float) dy, (float) dz).setColor(color[0], color[1], color[2], color[3]);
    }
}
