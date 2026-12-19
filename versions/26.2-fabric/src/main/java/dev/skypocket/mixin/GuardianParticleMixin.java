package dev.skypocket.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.skypocket.skyblock.slayer.EndermanSlayerHelper;
import dev.skypocket.skyblock.slayer.VoidgloomLaserPredictor;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Suppresses the bubble particles a Guardian emits at its laser target.
 *
 * <p>{@code Guardian.aiStep} has two {@code addParticle} calls; the second is the beam-target loop
 * guarded by the active attack target. The first call is ordinary bubble trail noise and is left
 * alone.
 *
 * <p>Probe: 末影猎手帮手
 */
@Mixin(Guardian.class)
public abstract class GuardianParticleMixin {

    @WrapOperation(
            method = "aiStep",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V",
                    ordinal = 1),
            require = 0)
    private void sky$hideVoidgloomLaserParticles(Level level, ParticleOptions particle,
                                                  double x, double y, double z,
                                                  double xSpeed, double ySpeed, double zSpeed,
                                                  Operation<Void> original) {
        Guardian guardian = (Guardian) (Object) this;
        if (EndermanSlayerHelper.shouldHideLaser(guardian)
                || dev.skypocket.skyblock.slayer.QuaziiLaser.hide(guardian)
                || VoidgloomLaserPredictor.shouldHideVanillaParticles(guardian)) {
            return;
        }
        original.call(level, particle, x, y, z, xSpeed, ySpeed, zSpeed);
    }
}
