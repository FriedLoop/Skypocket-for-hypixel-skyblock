package dev.skypocket.mixin;

import dev.skypocket.render.world.EntityStateDuck;
import dev.skypocket.skyblock.slayer.WolfSlayerHelper;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hides a Sven T5's summons while the boss is not riding them.
 *
 * <h2>Why the submission is cancelled rather than the entity marked invisible</h2>
 *
 * <p>Setting {@code Entity#setInvisible} would be visible to the server-side simulation and to every
 * other feature that asks whether an entity can be seen - it is a state change, not a drawing one.
 * Cancelling the submission here stops this client from drawing the mob and leaves the entity exactly
 * as it is: it still ticks, still takes damage, and still has its label for
 * {@link WolfSlayerHelper} to read.
 *
 * <h2>The entity is carried on the state</h2>
 *
 * <p>{@code submit} only receives the render state, so the source entity is stored on it in
 * {@code extractEntity} - see {@link EntityStateDuck}. Without that, the hook would have nothing to
 * ask about.
 *
 * <p>{@code require = 0} on both: a renamed target has to disable this rather than abort mixin
 * application, which would stop the game loading.
 *
 * <p>Probe: 狼猎手帮手
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

    /** Records the entity its state was built from, for the submission hook below. */
    @Inject(method = "extractEntity", at = @At("RETURN"), require = 0)
    private <E extends Entity> void sky$rememberEntity(E entity, float partialTick,
                                                       CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (state instanceof EntityStateDuck duck) {
            duck.sky$setSourceEntity(entity);
        }
    }

    /** Skips drawing a summon the boss is not currently riding. */
    @Inject(method = "submit", at = @At("HEAD"), cancellable = true, require = 0)
    private <S extends EntityRenderState> void sky$hideSummon(S state, CameraRenderState camera,
                                                              double x, double y, double z,
                                                              PoseStack poseStack,
                                                              SubmitNodeCollector collector,
                                                              CallbackInfo ci) {
        if (!(state instanceof EntityStateDuck duck)) {
            return;
        }
        Entity entity = duck.sky$sourceEntity();
        if (entity != null && WolfSlayerHelper.shouldHide(entity)) {
            ci.cancel();
        }
    }
}
