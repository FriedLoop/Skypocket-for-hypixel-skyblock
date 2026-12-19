package dev.skypocket.render.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.config.ModConfig;
import dev.skypocket.net.SkyBlockDetector;
import dev.skypocket.skyblock.slayer.WolfSlayerHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;

/**
 * Draws a floating chevron over a Sven T5's boss.
 *
 * <h2>Why a marker rather than an outline</h2>
 *
 * <p>The obvious way to point at an entity is to make it glow, which this mod already does elsewhere.
 * That fails here: the boss is hidden while it rides a summon, and a glow on an invisible entity shows
 * nothing. A marker drawn at the boss's position works in both states, and it also says <em>which</em>
 * mob is the boss once it steps out - the four summons look alike.
 *
 * <h2>Drawing</h2>
 *
 * <p>A textured quad facing the camera, submitted through {@code submitCustomGeometry} with
 * {@code textSeeThrough}: the marker is meant to be found through walls, which is the whole point of
 * having it. The texture is the dedicated marker atlas - not the GUI one, whose layout is looked up by
 * enum ordinal and would have to be re-laid-out for every icon added here.
 */
public final class WolfSlayerMarkerRenderer {

    /** The marker atlas written by {@code tools/render-icons.mjs}. */
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            dev.skypocket.SkyPocketMod.MOD_ID, "textures/gui/sprites/ui/marker.png");

    /** The icon occupies the middle of the atlas, which is one cell plus a transparent margin. */
    private static final float UV_MIN = 4f / 120f;
    private static final float UV_MAX = 116f / 120f;

    /** Base size in blocks, before the player's scale. */
    private static final float BASE_SIZE = 0.6f;

    /** Full-bright, so the marker does not go dark in a cave. */
    private static final int FULL_BRIGHT = 0xF000F0;

    /** One full bob cycle, in milliseconds. */
    private static final double BOB_PERIOD_MS = 1800.0;

    private WolfSlayerMarkerRenderer() {
    }

    /** Registers the collect-phase hook. Called once from the client initializer. */
    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(WolfSlayerMarkerRenderer::collectSubmits);
    }

    private static void collectSubmits(LevelRenderContext context) {
        ModConfig cfg = ConfigManager.get();
        if (!cfg.wolfSlayerHelperBlock.wolfHelperEnabled
                || !cfg.wolfSlayerHelperBlock.wolfHelperMarkerEnabled
                || !SkyBlockDetector.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<Entity> bosses = WolfSlayerHelper.markedBosses();
        if (bosses.isEmpty()) {
            return;
        }

        Vec3 camera = context.levelState().cameraRenderState.pos;
        Quaternionf rotation = context.levelState().cameraRenderState.orientation;
        PoseStack poseStack = context.poseStack();
        RenderType type = RenderTypes.textSeeThrough(TEXTURE);
        float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        // One phase for every marker, so several bosses bob together instead of out of step.
        double phase = (System.currentTimeMillis() % (long) BOB_PERIOD_MS) / BOB_PERIOD_MS;
        float bob = cfg.wolfSlayerHelperBlock.wolfHelperMarkerBob
                * (float) Math.sin(phase * Math.PI * 2.0);

        for (Entity boss : bosses) {
            if (boss.isRemoved()) {
                continue;
            }
            Vec3 anchor = boss.getPosition(partialTick)
                    .add(0, boss.getBbHeight() + cfg.wolfSlayerHelperBlock.wolfHelperMarkerHeightOffset + bob, 0);
            float size = BASE_SIZE * cfg.wolfSlayerHelperBlock.wolfHelperMarkerScale;
            int argb = cfg.wolfSlayerHelperBlock.wolfHelperMarkerColor;

            poseStack.pushPose();
            poseStack.translate(anchor.x - camera.x, anchor.y - camera.y, anchor.z - camera.z);
//#if MC>=260300
            // 26.3 moved the quaternion helper from mulPose to rotate.
            poseStack.rotate(rotation);
//#else
            poseStack.mulPose(rotation);
//#endif
            context.submitNodeCollector().submitCustomGeometry(poseStack, type, (pose, vc) ->
                    quad(vc, pose, size, argb));
            poseStack.popPose();
        }
    }

    /**
     * One camera-facing quad, centred on the pose origin.
     *
     * <p>Written in the pose's own space, which the caller has already rotated to face the camera and
     * translated to the anchor - so this is a flat rectangle in x/y and nothing in z.
     */
    static void chevron(LevelRenderContext context, boolean through, int color) {
        var type = through ? RenderTypes.textSeeThrough(TEXTURE) : RenderTypes.text(TEXTURE);
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), type,
                (pose, vc) -> quad(vc, pose, BASE_SIZE, color));
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float size, int argb) {
        float h = size / 2f;
        int a = (argb >> 24) & 0xFF;
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;

        // Counter-clockwise as seen from the camera, so the quad is not back-face culled.
        vertex(vc, pose, -h, -h, 0, UV_MIN, UV_MAX, r, g, b, a);
        vertex(vc, pose, h, -h, 0, UV_MAX, UV_MAX, r, g, b, a);
        vertex(vc, pose, h, h, 0, UV_MAX, UV_MIN, r, g, b, a);
        vertex(vc, pose, -h, h, 0, UV_MIN, UV_MIN, r, g, b, a);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                               float u, float v, int r, int g, int b, int a) {
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setLight(FULL_BRIGHT);
    }
}
