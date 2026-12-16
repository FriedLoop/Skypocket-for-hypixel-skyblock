package dev.skypocket.mixin;

import dev.skypocket.render.world.GrassHider;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Reports the grass family as {@link RenderShape#INVISIBLE} while the feature is on, so it
 * contributes no geometry to the chunk mesh. Client-side only: the block still exists, still
 * collides as before (grass has no collision), still drops, still lights.
 *
 * <h2>Why here and not on the block renderer</h2>
 *
 * <p>{@code RenderShape} is vanilla's own mechanism for "this block draws nothing" - barriers,
 * structure voids and light blocks all return {@code INVISIBLE} for exactly this reason, so every
 * downstream consumer already handles it.
 *
 * <p>Both chunk compilers gate on it: vanilla {@code SectionCompiler} and Sodium's
 * {@code ChunkBuilderMeshingTask} both read {@code blockState.getRenderShape() == MODEL} before
 * asking for the model. Hooking {@code ModelBlockRenderer.tesselateBlock} would cover only the
 * vanilla one - Sodium never calls it, so that hook would inject cleanly, never run, and leave the
 * toggle looking broken with Sodium installed.
 *
 * <p>{@code BlockStateBase} is the forwarder ({@code getBlock().getRenderShape(asState())}), so
 * catching it here also covers blocks that override the method.
 *
 * <p><b>Deliberately {@code require = 1}.</b> A nested target class cannot be resolved by the
 * build-time probe manifest ({@code generateMixinTargetManifest} matches imports by simple name and
 * a nested binary name needs {@code $}), so a {@code require = 0} entry here would log a false
 * "target not found" on every launch. The repository's rule for the level is "use require = 1 when
 * a missing hook looks like a bug rather than like a disabled feature" - a toggle that does nothing
 * is exactly that.
 *
 * <p>Probe: 隐藏草
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {

    @Inject(method = "getRenderShape", at = @At("HEAD"), cancellable = true, require = 1)
    private void sky$hideGrass(CallbackInfoReturnable<RenderShape> cir) {
        // `this` is a BlockStateBase; BlockState is its only concrete subclass.
        if (GrassHider.hides((BlockState) (Object) this)) {
            cir.setReturnValue(RenderShape.INVISIBLE);
        }
    }
}
