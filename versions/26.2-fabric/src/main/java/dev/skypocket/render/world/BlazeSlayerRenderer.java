package dev.skypocket.render.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper.Pillar;
import dev.skypocket.skyblock.slayer.BlazeSlayerHelper.Pit;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/** Adds a marker above the selected label. Entity render state and server glow stay untouched. */
public final class BlazeSlayerRenderer {
    private BlazeSlayerRenderer() {}

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(BlazeSlayerRenderer::draw);
    }

    private static void draw(LevelRenderContext ctx) {
        var cfg = ConfigManager.get().blazeSlayerHelperBlock;
        if (!cfg.enabled) return;
        var target = BlazeSlayerHelper.target();
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (cfg.marker && target != null && !target.label().isRemoved()) {
            Vec3 pos = target.label().getPosition(partial).add(0, 1.55, 0);
            billboard(ctx, pos);
            WolfSlayerMarkerRenderer.chevron(ctx, cfg.throughWalls, cfg.markerColor);
            ctx.poseStack().popPose();
            if (cfg.markerMode && target.shield() != null) {
                text(ctx, pos.add(0, 0.62, 0), target.shield().mode() + " ♨" + target.shield().hits(),
                        cfg.markerColor, cfg.throughWalls);
            }
        }
        if (cfg.pillar) for (Pillar pillar : BlazeSlayerHelper.pillars()) {
            if (pillar.label().isRemoved()) continue;
            Vec3 pos = pillar.label().getPosition(partial);
            int color = pillarColor(pillar, cfg.pillarColor);
            if (cfg.pillarBox && pillar.top() > pillar.bottom()) {
                float x = pillar.label().blockPosition().getX() + .5f, z = pillar.label().blockPosition().getZ() + .5f;
                float y = pillar.bottom(), top = pillar.top();
                geometry(ctx, (p, v) -> {
                    for (int i = 0; i < 4; i++) {
                        float x1 = x + (i < 2 ? -.52f : .52f), z1 = z + (i == 0 || i == 3 ? -.52f : .52f);
                        float x2 = x + (i == 0 || i == 3 ? -.52f : .52f), z2 = z + (i < 2 ? .52f : -.52f);
                        side(v, p, x1, z1, x2, z2, y, top, 0x48000000 | (color & 0xffffff));
                        side(v, p, x1, z1, x2, z2, y, y + .05f, color);
                        side(v, p, x1, z1, x2, z2, top - .05f, top, color);
                        side(v, p, x1, z1, x1 + (x2 - x1) * .05f, z1 + (z2 - z1) * .05f, y, top, color);
                    }
                });
            }
            if (cfg.pillarTimer) text(ctx, pos.add(0, Math.max(.95, pillar.top() + .6 - pos.y), 0),
                    pillarText(pillar, cfg.pillarHits), color, cfg.throughWalls);
        }
        List<Pit> tiles = BlazeSlayerHelper.pitTiles();
        if (!cfg.pits || tiles.isEmpty()) return;
        int warning = cfg.warningColor, danger = cfg.dangerColor;
        geometry(ctx, (pose, v) -> {
            for (Pit tile : tiles) {
                BlockPos b = tile.pos();
                float x = b.getX(), y = b.getY() + 1.016f, z = b.getZ();
                int color = tile.hot() ? danger : warning;
                if (tile.predicted()) color = (color & 0xffffff) | 0x30000000;
                plane(v, pose, x, z, x + 1, z + 1, y, color);
                int edge = (color & 0xffffff) | (tile.predicted() ? 0x88000000 : 0xff000000);
                y += .009f;
                if (tile.west()) plane(v, pose, x, z, x + .045f, z + 1, y, edge);
                if (tile.east()) plane(v, pose, x + .955f, z, x + 1, z + 1, y, edge);
                if (tile.north()) plane(v, pose, x, z, x + 1, z + .045f, y, edge);
                if (tile.south()) plane(v, pose, x, z + .955f, x + 1, z + 1, y, edge);
            }
        });
        if (cfg.pitTimer) for (Pit tile : tiles) {
            BlockPos b = tile.pos();
            if (!tile.predicted() && tile.ticksLeft() > 0 && tile.center()) {
                text(ctx, Vec3.atCenterOf(b).add(0, 1, 0), String.format(Locale.ROOT, "%.1fs", tile.ticksLeft() / 20f),
                        0xffffffff, false);
            }
        }
    }

    public static String pillarText(Pillar p, boolean hits) {
        return String.format(Locale.ROOT, "%.1fs", p.remaining()) + (hits ? " · " + p.hits() + " hits" : "");
    }

    public static int pillarColor(Pillar p, int normal) {
        return pillarColor(p.remaining(), normal);
    }

    public static int pillarColor(float t, int normal) {
        if (t <= 1.5f && System.currentTimeMillis() / 180 % 2 == 0) return 0xffffffff;
        return t <= 3 ? 0xffff4848 : t <= 5 ? normal : 0xffffda48;
    }

    private static void billboard(LevelRenderContext ctx, Vec3 pos) {
        var camera = ctx.levelState().cameraRenderState;
        var stack = ctx.poseStack();
        stack.pushPose();
        stack.translate(pos.x - camera.pos.x, pos.y - camera.pos.y, pos.z - camera.pos.z);
//#if MC>=260300
        stack.rotate(camera.orientation);
//#else
        stack.mulPose(camera.orientation);
//#endif
    }

    private static void text(LevelRenderContext ctx, Vec3 pos, String value, int color, boolean through) {
        billboard(ctx, pos);
        var stack = ctx.poseStack();
        stack.scale(.033f, -.033f, .033f);
        float x = -Minecraft.getInstance().font.width(value) / 2f;
        ctx.submitNodeCollector().submitText(stack, x, 0, Component.literal(value).getVisualOrderText(), true,
                through ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.NORMAL, 0xf000f0, color, 0, 0);
        stack.popPose();
    }

    private static void geometry(LevelRenderContext ctx, java.util.function.BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
        Vec3 camera = ctx.levelState().cameraRenderState.pos;
        var stack = ctx.poseStack();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        ctx.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.debugQuads(), draw::accept);
        stack.popPose();
    }

    private static void plane(VertexConsumer v, PoseStack.Pose p, float x, float z, float xx, float zz, float y, int c) {
        v.addVertex(p, x, y, z).setColor(c);
        v.addVertex(p, x, y, zz).setColor(c);
        v.addVertex(p, xx, y, zz).setColor(c);
        v.addVertex(p, xx, y, z).setColor(c);
    }

    private static void side(VertexConsumer v, PoseStack.Pose p, float x, float z, float xx, float zz,
                             float y, float top, int c) {
        v.addVertex(p, x, y, z).setColor(c);
        v.addVertex(p, xx, y, zz).setColor(c);
        v.addVertex(p, xx, top, zz).setColor(c);
        v.addVertex(p, x, top, z).setColor(c);
    }
}
