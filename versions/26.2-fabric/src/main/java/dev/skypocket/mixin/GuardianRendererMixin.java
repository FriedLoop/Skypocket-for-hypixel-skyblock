package dev.skypocket.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skypocket.render.world.EntityStateDuck;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.skyblock.slayer.VoidgloomLaserPredictor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.GuardianRenderer;
import net.minecraft.client.renderer.entity.state.GuardianRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Guardian;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cancels rendering of a Voidgloom laser's Guardian, removing the beam and the invisible body
 * together.
 *
 * <p>{@code submit} only receives the render state, so the source entity is read through the duck
 * interface populated by {@code EntityRenderDispatcherMixin}.
 *
 * <p>Probe: 末影猎手帮手
 */
@Mixin(GuardianRenderer.class)
public abstract class GuardianRendererMixin {

    @Inject(
            method = "submit(Lnet/minecraft/client/renderer/entity/state/GuardianRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void sky$hideVoidgloomLaser(GuardianRenderState state, PoseStack poseStack,
                                        SubmitNodeCollector collector, CameraRenderState camera,
                                        CallbackInfo ci) {
        if (!(state instanceof EntityStateDuck duck)) {
            return;
        }
        Entity entity = duck.sky$sourceEntity();
        if (entity instanceof Guardian guardian
                && (EndermanSlayerHelper.shouldHideLaser(guardian)
                || dev.skypocket.skyblock.slayer.QuaziiLaser.hide(guardian)
                || VoidgloomLaserPredictor.shouldHideVanillaParticles(guardian))) {
            ci.cancel();
        }
    }
}
