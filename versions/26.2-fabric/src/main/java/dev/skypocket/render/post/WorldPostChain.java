package dev.skypocket.render.post;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import dev.skypocket.mixin.GameRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;

/**
 * Runs one of our post-effect chains over the finished world image.
 *
 * <p>Mirror vanilla's standalone post pass: each effect finishes on the main target
 * before the next one starts. {@link LivePostChain} manages the chain itself.
 */
final class WorldPostChain {
    private WorldPostChain() {
    }

    /**
     * Runs {@code chain} over the finished world image; a null chain (not built yet, or failed to
     * load - {@link LivePostChain} logs why) does nothing.
     */
    static void process(PostChain chain) {
        if (chain == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GameRenderer renderer = mc.gameRenderer;
        var target = renderer.mainRenderTarget();
        var pool = ((GameRendererAccessor) renderer).sky$resourcePool();
        var frame = new FrameGraphBuilder();
        var targets = PostChain.TargetBundle.of(PostChain.MAIN_TARGET_ID, frame.importExternal("main", target));
        chain.addToFrame(frame, target.width, target.height, targets);
        frame.execute(pool);
    }
}
