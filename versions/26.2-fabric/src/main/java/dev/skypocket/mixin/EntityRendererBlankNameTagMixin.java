package dev.skypocket.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns a blanked name tag into no name tag at all.
 *
 * <h2>The background that outlived the text</h2>
 *
 * <p>{@link EntityRendererNameTagMixin} returns {@code Component.empty()} to remove a label this mod
 * redraws. The text goes, but a small plate stays on screen: {@code EntityRenderer.submitNameDisplay}
 * guards the draw with {@code ifnull} on {@code state.nameTag}, and an empty component is not null, so
 * the submission proceeds and {@code submitNameTag} paints a background around zero-width text.
 *
 * <p>Nulling the field lets vanilla's own {@code ifnull} skip the submission - no control flow of ours
 * runs during rendering, and {@code scoreText} (the score line drawn below) is untouched.
 *
 * <h2>Why the five-argument overload, and not the three-argument one</h2>
 *
 * <p>This hook was first written against {@code extractNameTags(Entity, S, float)} and had no visible
 * effect, because that method is not on the path a mob takes. The call chain is:
 *
 * <pre>
 * EntityRenderer.extractRenderState
 *   -> extractNameTags(Entity, S, float)          virtual, so subclasses may replace it
 *        LivingEntityRenderer replaces it, and calls the five-argument overload directly
 *   -> extractNameTags(Entity, S, float, double, double)   final, writes the field
 * </pre>
 *
 * <p>{@code LivingEntityRenderer} is one of those subclasses, so for a living entity the
 * three-argument version on {@code EntityRenderer} is never entered at all. The five-argument overload
 * is {@code final} and every path reaches it, which makes it the only place this can be done once for
 * all carriers.
 *
 * <h2>Timing</h2>
 *
 * <p>{@code RETURN} rather than {@code HEAD}: the field is assigned partway through the method, so
 * anything clearing it earlier is overwritten a few instructions later. That was the mistake in the
 * first attempt - the write happens at the point where the label is known to be shown, not on entry.
 *
 * <p>{@code require = 0}: a renamed target has to disable this rather than abort mixin application,
 * which would stop the game loading.
 *
 * <p>Probe: 猎手名牌
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererBlankNameTagMixin {

    /** Clears a name tag that was blanked to empty, so vanilla skips drawing its plate. */
    @Inject(
            method = "extractNameTags(Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
            at = @At("RETURN"),
            require = 0)
    private void sky$dropBlankNameTag(Entity entity, EntityRenderState state, float partialTick,
                                      double distanceToCameraSq, double range,
                                      CallbackInfo ci) {
        Component nameTag = state.nameTag;
        if (nameTag != null && nameTag.getString().isEmpty()) {
            state.nameTag = null;
        }
    }
}
