package dev.skypocket.render.world;

import dev.skypocket.SkyPocketMod;
import dev.skypocket.render.gui.FilteredHudTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * StatsBar's PNGs are small, authored for a 20 px bar, and frequently minified. A plain
 * NEAREST sampler makes them blocky, while bilinear alone produces a dark fringe where
 * transparent pixels interpolate against RGB zero. This texture:
 *
 * <ul>
 *   <li>bleeds the RGB of nearby opaque pixels into fully transparent pixels, so linear
 *       filtering cannot blend toward black;</li>
 *   <li>builds a real mip chain, so minification uses a stable prefiltered level instead of
 *       aliasing the 20 px source;</li>
 *   <li>uses clamped linear filtering for both magnification and minification.</li>
 * </ul>
 *
 * It is registered only for the StatsBar assets and leaves every other GUI/world texture alone.
 */
public final class StatsBarTexture {
    private static final Identifier BAR_FRAME =
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/bars/bar_frame.png");
    private static final Identifier BAR_FILL =
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/bars/bar_fill.png");
    private static final Identifier[] ICONS = {
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/health.png"),
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/mana.png"),
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/defense.png"),
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/speed.png"),
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/vitality.png"),
            Identifier.fromNamespaceAndPath(SkyPocketMod.MOD_ID, "textures/gui/sprites/icons/air.png")
    };

    private static boolean registered;

    private StatsBarTexture() {
    }

    /**
     * Registers the specialised loader on the first HUD draw. Client initializers run before
     * the client's ResourceManager exists, so registering there crashes at startup.
     */
    public static void ensureRegistered() {
        if (registered) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ResourceManager resources = mc.getResourceManager();
        if (resources == null) {
            return;
        }
        TextureManager textures = mc.getTextureManager();
        // Nine-sliced bars must stay on one mip level: their middle slice is minified
        // while the caps can be magnified, and per-primitive LOD selection made the
        // middle look like a translucent layer. Icons keep the mip chain.
        for (Identifier id : new Identifier[]{BAR_FRAME, BAR_FILL}) {
            if (resources.getResource(id).isPresent()) {
                textures.registerAndLoad(id, new FilteredHudTexture(id, false));
            }
        }
        for (Identifier id : ICONS) {
            if (resources.getResource(id).isPresent()) {
                textures.registerAndLoad(id, new FilteredHudTexture(id, true));
            }
        }
        registered = true;
    }
}
