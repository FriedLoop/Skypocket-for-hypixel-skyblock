package dev.skypocket.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skypocket.config.ConfigManager;
import dev.skypocket.render.post.AntialiasingRenderer;
import dev.skypocket.render.post.BloomRenderer;
import dev.skypocket.render.post.ColorGradeRenderer;
import dev.skypocket.render.post.MotionBlurRenderer;
import dev.skypocket.render.gui.GuiPanelCache;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Disables the camera shake applied when the player takes damage. {@code bobHurt}
 * also handles the death camera tilt, so it is only cancelled while the camera
 * entity is alive — the death tilt is left intact.
 *
 * <p>Probe: 后处理与摄像机
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    /** Cosmetic toggle: a missing {@code bobHurt} only loses "no hurt camera". */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void sky$disableHurtShake(CameraRenderState state, PoseStack poseStack, CallbackInfo ci) {
        if (ConfigManager.get().noHurtCameraBlock.noHurtCameraEnabled && !state.entityRenderState.isDeadOrDying) {
            ci.cancel();
        }
    }

    /**
     * Frames start here, so this is the last point where no render pass is open: the Click
     * GUI panel cache can open its own pass and bake the panel it recorded last frame.
     * (See {@code GuiPanelCache}: the GUI pass itself cannot be nested inside.)
     *
     * <p>Deliberately left at the default {@code require = 1}: unlike the cosmetic injections in
     * this package, losing this one would silently disable the panel cache's bake step and leave it
     * depending on the 600-frame backstop. A failure here is worth reporting loudly at startup.
     */
    @Inject(method = "render", at = @At("HEAD"))
    private void sky$bakePanelCache(
//#if MC>=260300
            CallbackInfo ci) {
//#else
            DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
//#endif
        GuiPanelCache.bakePending();
    }

    /**
     * The world post-processing effects, at the only point where they can be correct: the level is
     * finished, vanilla's menu blur has not run yet and the HUD/GUI have not been drawn. Injecting
     * after the GUI instead would soften text, the crosshair and the Click GUI; injecting any earlier
     * (or into vanilla's own post-effect slot, which belongs to the creeper/spider vision effects)
     * would either miss the level or clash with it.
     *
     * <p>All of them live in one injection so their order is fixed: anti-aliasing first (its edge
     * detection wants the ungraded, unglowing image), then motion blur, then the colour grade, then bloom
     * - which is why it is last: its bright pass should see the finished image, so raising the grade's
     * exposure makes things glow.
     */
     @Inject(method = "renderLevel", at = @At("TAIL"), require = 0)
     private void sky$worldPostEffects(
//#if MC>=260300
            CallbackInfo ci) {
//#else
            DeltaTracker delta, CallbackInfo ci) {
//#endif
        AntialiasingRenderer.process();
        MotionBlurRenderer.process();
        ColorGradeRenderer.process();
        BloomRenderer.process();
     }
}
