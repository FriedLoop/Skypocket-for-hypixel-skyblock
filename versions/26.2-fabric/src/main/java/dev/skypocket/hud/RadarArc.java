package dev.skypocket.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.skypocket.config.feature.SlayerRadarConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** One antialiased 72-degree arc, cropped to its bounds and rotated for every marker. */
final class RadarArc extends DynamicTexture {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("skypocket", "radar_arc");
    private static final double COS = Math.cos(Math.PI / 5);
    private static final double SIN = Math.sin(Math.PI / 5);
    private static RadarArc cached;

    private final double radius, thickness, density;
    private final int left, width, height;

    private RadarArc(double radius, double thickness, double density, int left, NativeImage image) {
        super(() -> "SkyPocket radar arc", image);
        sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        this.radius = radius;
        this.thickness = thickness;
        this.density = density;
        this.left = left;
        width = image.getWidth();
        height = image.getHeight();
    }

    // Run on tick, never replace a texture while GUI draw commands are being extracted.
    static void prepare(Minecraft mc, SlayerRadarConfig cfg) {
        double density = Math.clamp(mc.getWindow().getGuiScale() * cfg.scale, 0.5, 6.0);
        if (cached != null && cached.radius == cfg.radius && cached.thickness == cfg.arcWidth
                && cached.density == density && cached.texture != null && !cached.texture.isClosed()) return;
        double radius = cfg.radius * density;
        double half = cfg.arcWidth * density / 2;
        int left = (int) Math.floor((radius - half) * COS) - 2;
        int width = (int) Math.ceil(radius + half) + 2 - left;
        int height = 2 * ((int) Math.ceil((radius + half) * SIN) + 2);
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int alpha = coverage(left + x + 0.5, y + 0.5 - height / 2.0, radius, half);
                image.setPixel(x, y, (alpha << 24) | 0xFFFFFF);
            }
        }
        cached = new RadarArc(cfg.radius, cfg.arcWidth, density, left, image);
        mc.getTextureManager().register(ID, cached);
    }

    static int coverage(double x, double y, double radius, double half) {
        // Signed distances to the annulus and the two radial end caps, in texture pixels.
        double edge = Math.abs(Math.sqrt(x * x + y * y) - radius) - half;
        double cap = Math.abs(y) * COS - x * SIN;
        return (int) Math.round(255 * Math.clamp(0.5 - Math.max(edge, cap), 0.0, Math.min(1, 2 * half)));
    }

    static void draw(GuiGraphicsExtractor graphics, int color) {
        RadarArc arc = cached;
        if (arc == null || arc.texture == null) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        float scale = (float) (1 / arc.density);
        pose.scale(scale, scale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, ID, arc.left, -arc.height / 2, 0f, 0f,
                arc.width, arc.height, arc.width, arc.height, arc.width, arc.height, color);
        pose.popMatrix();
    }
}
