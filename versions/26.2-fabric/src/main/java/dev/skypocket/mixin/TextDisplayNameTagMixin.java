package dev.skypocket.mixin;

import dev.skypocket.config.ConfigManager;
import dev.skypocket.skyblock.slayer.SlayerNametagTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.DisplayEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Suppresses the floating text of slayer bosses whose label is a {@code TextDisplay}.
 *
 * <h2>Why both carriers are handled</h2>
 *
 * <p>Hypixel's world text is not always an armour stand. This mod's own fishing marker is a
 * {@code TextDisplay}, and the hotspot tracker has to look at both for that reason. A single observed
 * boss using an armour stand says nothing about how the next one will be built - the server is free to
 * change carrier, and a missing hook would then silently stop hiding anything.
 *
 * <p>So the armour-stand path ({@link EntityRendererNameTagMixin}, via {@code getNameTag}) and this one
 * both run. Whichever carrier a boss uses, one of them applies.
 *
 * <p>A {@code TextDisplay} exists only to draw its text, so cancelling its submission cannot take
 * anything else with it.
 *
 * <p>{@code require = 0}: a renamed target has to disable this half rather than abort mixin
 * application, which would stop the game loading.
 *
 * <p>Probe: 猎手名牌
 */
@Mixin(DisplayRenderer.class)
public abstract class TextDisplayNameTagMixin {

    /**
     * Skips drawing a display whose text this mod redraws.
     *
     * <p>The render state does not carry the entity, so the decision is made from the state's own copy
     * of the text - see {@link SlayerNametagTracker#shouldHideDisplay}.
     */
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true, require = 0)
    private void sky$hideSlayerDisplay(DisplayEntityRenderState state, PoseStack poseStack,
                                       SubmitNodeCollector collector, CameraRenderState camera,
                                       CallbackInfo ci) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        var cfg = ConfigManager.get();
        if (!cfg.slayerNametagBlock.slayerNametagEnabled
                || !cfg.slayerNametagBlock.slayerNametagHideOriginal) {
            return;
        }
        if (SlayerNametagTracker.shouldHideDisplay(state)) {
            ci.cancel();
        }
    }
}
