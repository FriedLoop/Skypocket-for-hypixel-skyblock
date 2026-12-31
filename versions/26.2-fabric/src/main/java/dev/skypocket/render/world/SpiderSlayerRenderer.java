package dev.skypocket.render.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.skyblock.slayer.SpiderSlayerHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** One batched submission for all highlighted sacs. No per-entity glow or render-state overrides. */
public final class SpiderSlayerRenderer {
    private static final Identifier SOLID = Identifier.fromNamespaceAndPath("skypocket",
            "textures/gui/sprites/ui/solid.png");
    // Approximate skin bounds relative to the top small stand's feet, not its nameplate.
    private static final float HALF = .245f, BOTTOM = -.16f, TOP = 1.09f, EDGE = .026f;
    private SpiderSlayerRenderer() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(SpiderSlayerRenderer::draw);
    }

    // Rotate hue by 180 degrees, preserving saturation, value and alpha.
    static int complement(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int hi = Math.max(r, Math.max(g, b)), lo = Math.min(r, Math.min(g, b));
        int alpha = color & 0xff000000;
        if (hi - lo < 24) return alpha | (hi < 128 ? 0xffffff : 0x303030);
        int sum = hi + lo;
        return alpha | ((sum - r) << 16) | ((sum - g) << 8) | (sum - b);
    }

    private static void draw(LevelRenderContext ctx) {
        var cfg = ConfigManager.get().spiderSlayerHelperBlock;
        var boxes = SpiderSlayerHelper.boxes();
        if (!cfg.enabled || !cfg.highlight || boxes.isEmpty()) return;
        int primary = cfg.color, secondary = complement(primary);
        boolean filled = cfg.fill;
        var type = cfg.throughWalls ? RenderTypes.textSeeThrough(SOLID) : RenderTypes.text(SOLID);
        Vec3 camera = ctx.levelState().cameraRenderState.pos;
        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), type, (pose, v) -> {
            for (var box : boxes) {
                Vec3 pos = box.position();
                int color = box.complement() ? secondary : primary;
                int fill = filled ? ((color >>> 24) / 5 << 24) | (color & 0xffffff) : 0;
                // Two opposing eggs may occupy exactly the same block.
                float pad = box.complement() ? .045f : 0;
                float half = HALF + pad;
                float x = (float) (pos.x - camera.x), y = (float) (pos.y - camera.y), z = (float) (pos.z - camera.z);
                for (int face = 0; face < 6; face++) {
                    float bottom = face < 4 ? (BOTTOM - pad) : -half;
                    float top = face < 4 ? (TOP + pad) : half;
                    panel(v, pose, x, y, z, pad, half, face, -half, bottom, half, bottom + EDGE, color);
                    panel(v, pose, x, y, z, pad, half, face, -half, top - EDGE, half, top, color);
                    panel(v, pose, x, y, z, pad, half, face, -half, bottom + EDGE, -half + EDGE, top - EDGE, color);
                    panel(v, pose, x, y, z, pad, half, face, half - EDGE, bottom + EDGE, half, top - EDGE, color);
                    if (fill != 0) panel(v, pose, x, y, z, pad, half, face, -half + EDGE, bottom + EDGE, half - EDGE, top - EDGE, fill);
                }
            }
        });
    }

    private static void panel(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, float pad, float half, int face,
                              float left, float bottom, float right, float top, int color) {
        vertex(v, p, x, y, z, pad, half, face, left, bottom, color);
        vertex(v, p, x, y, z, pad, half, face, right, bottom, color);
        vertex(v, p, x, y, z, pad, half, face, right, top, color);
        vertex(v, p, x, y, z, pad, half, face, left, top, color);
    }

    private static void vertex(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, float pad, float half,
                               int face, float u, float w, int color) {
        switch (face) {
            case 0 -> v.addVertex(p, x + u, y + w, z + half);
            case 1 -> v.addVertex(p, x - u, y + w, z - half);
            case 2 -> v.addVertex(p, x + half, y + w, z - u);
            case 3 -> v.addVertex(p, x - half, y + w, z + u);
            case 4 -> v.addVertex(p, x + u, y + (TOP + pad), z - w);
            default -> v.addVertex(p, x + u, y + (BOTTOM - pad), z + w);
        }
        v.setColor(color).setUv(.5f, .5f).setLight(0xf000f0);
    }
}
