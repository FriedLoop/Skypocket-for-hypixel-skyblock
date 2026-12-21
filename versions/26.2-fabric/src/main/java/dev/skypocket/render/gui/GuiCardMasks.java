package dev.skypocket.render.gui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skypocket.SkyPocketMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** One white mask atlas for the current grid. Position, hover and theme colours stay live. */
public final class GuiCardMasks {
    private static final int[] SHADOW = {0, 0x18000000, 0x12000000, 0x0E000000, 0x0A000000};
    public static final int SHADOW_LAYERS = SHADOW.length - 1;
    private static final Identifier ID = Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "gui_card_masks");
    private static Geometry active, pending;
    private static boolean settled;
    private static DynamicTexture texture;
    private static boolean disabled;

    private GuiCardMasks() {}

    public static int shadowColor(int layer) {
        return SHADOW[layer];
    }

    // At fractional scales, snapping both edges independently gives two possible widths
    // and heights. Store all four combinations so scrolling never stretches a corner.
    record Geometry(int width, int height, int radius, float step) {
        boolean matches(int w, int h, int r, float scale) {
            return width == w && height == h && radius == r && step == scale;
        }

        int columns() { return step == Math.floor(step) ? 1 : 4; }
        int cellWidth() { return (int) ((width + 2 * SHADOW_LAYERS) * step) + 1; }
        int cellHeight() { return (int) ((height + SHADOW_LAYERS) * step) + 1; }
        int atlasWidth() { return cellWidth() * columns(); }
        int atlasHeight() { return cellHeight() * (SHADOW_LAYERS + 1); }
        int baseWidth(int i) { return (int) ((width + 2 * i) * step); }
        int baseHeight(int i) { return (int) ((height + i) * step); }

        boolean supported() {
            return baseWidth(0) > 1 && baseHeight(0) > 1 && atlasWidth() <= 4096
                    && atlasHeight() <= 4096 && (long) atlasWidth() * atlasHeight() <= 4_194_304;
        }

        int variant(int i, int x, int y) {
            int extraX = GuiPixels.snapSize(x - i, width + 2 * i, step) - baseWidth(i);
            int extraY = GuiPixels.snapSize(y + i, height + i, step) - baseHeight(i);
            // Floating point rounding very near an integer can fall outside floor/ceil.
            if ((extraX | extraY) < 0 || extraX > 1 || extraY > 1) return -1;
            return extraX + 2 * extraY;
        }

        void rasterize(NativeImage image) {
            image.fillRect(0, 0, atlasWidth(), atlasHeight(), 0xFFFFFFFF);
            for (int i = 0; i <= SHADOW_LAYERS; i++) {
                int r = Math.round((i == 0 ? radius : Math.max(1, radius) + i) * step);
                for (int v = 0; v < columns(); v++) {
                    int w = baseWidth(i) + (v & 1), h = baseHeight(i) + (v >> 1);
                    int rr = Math.min(r, Math.min(w, h) / 2 - 1);
                    int left = v * cellWidth(), top = i * cellHeight();
                    for (int y = 0; y < rr; y++) {
                        for (int x = 0; x < rr; x++) {
                            int pixel = (GuiCornerTextures.coverage(rr, x, y) << 24) | 0xFFFFFF;
                            image.setPixelABGR(left + x, top + y, pixel);
                            image.setPixelABGR(left + w - 1 - x, top + y, pixel);
                            image.setPixelABGR(left + x, top + h - 1 - y, pixel);
                            image.setPixelABGR(left + w - 1 - x, top + h - 1 - y, pixel);
                        }
                    }
                }
            }
        }
    }

    public static boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
        if (disabled) return false;
        float step = GuiPixels.deviceStep();
        Geometry a = active;
        if (pending != null && pending.matches(w, h, radius, step)) return false;
        pending = null;
        if (a == null || !a.matches(w, h, radius, step)
                || Minecraft.getInstance().getTextureManager().getTexture(ID) != texture) {
            pending = new Geometry(w, h, radius, step);
            settled = false;
            return false;
        }
        // Validate the entire stack before emitting any translucent layers.
        int variants = 0;
        for (int i = 0; i <= SHADOW_LAYERS; i++) {
            int v = a.variant(i, x, y);
            if (v < 0 || v >= a.columns()) return false;
            variants = (variants << 2) | v;
        }
        GuiPixels.pushDeviceSpace(g);
        for (int i = SHADOW_LAYERS; i >= 0; i--) {
            int v = variants & 3;
            variants >>= 2;
            int dx = Math.round((x - i) * step), dy = Math.round((y + i) * step);
            int dw = a.baseWidth(i) + (v & 1), dh = a.baseHeight(i) + (v >> 1);
            // Preserve the original double fill at the antialiased edge.
            for (int n = 0; n < (i == 0 ? 2 : 1); n++) {
                g.blit(RenderPipelines.GUI_TEXTURED, ID, dx, dy, v * a.cellWidth(), i * a.cellHeight(),
                        dw, dh, a.atlasWidth(), a.atlasHeight(), i == 0 ? color : SHADOW[i]);
            }
        }
        GuiPixels.popDeviceSpace(g);
        return true;
    }

    /** Texture uploads must happen outside GUI extraction. */
    public static void tick() {
        Geometry next = pending;
        if (next == null || !next.supported()) return;
        // Ignore transient sizes while dragging a scale or corner-radius slider.
        if (!settled) {
            settled = true;
            return;
        }
        release();
        NativeImage image = null;
        try {
            image = new NativeImage(NativeImage.Format.RGBA, next.atlasWidth(), next.atlasHeight(), false);
            next.rasterize(image);
            texture = new DynamicTexture(() -> "SkyPocket card masks", image);
            image = null; // owned by the texture
            Minecraft.getInstance().getTextureManager().register(ID, texture);
            active = next;
        } catch (Throwable failure) {
            if (image != null) image.close();
            if (texture != null) texture.close();
            texture = null;
            disabled = true;
            dev.skypocket.SkyPocketLog.of("cardMask").warn("Drawing cards without masks", failure);
        }
    }

    public static void release() {
        pending = null;
        active = null;
        if (texture != null) {
            try {
                Minecraft.getInstance().getTextureManager().release(ID);
            } catch (RuntimeException failure) {
                dev.skypocket.SkyPocketLog.of("cardMask").debug("Card mask release failed", failure);
            }
            texture = null;
        }
    }
}
