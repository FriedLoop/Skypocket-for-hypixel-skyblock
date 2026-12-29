package dev.skypocket.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.skypocket.config.ConfigManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Probe: 天气调整。Level 也用于单人内置服务器，必须先判断逻辑端。 */
@Mixin(Level.class)
public abstract class LevelWeatherMixin {
    @Shadow public abstract boolean isClientSide();
    @Shadow protected float oRainLevel;
    @Shadow protected float rainLevel;
    @Shadow protected float oThunderLevel;
    @Shadow protected float thunderLevel;

    @ModifyReturnValue(method = "getRainLevel(F)F", at = @At("RETURN"), require = 0)
    private float sky$clientRain(float original) {
        return isClientSide() ? ConfigManager.get().weatherChangerBlock.rain(original) : original;
    }

    @ModifyReturnValue(method = "getThunderLevel(F)F", at = @At("RETURN"), require = 0)
    private float sky$clientThunder(float original) {
        return isClientSide() ? ConfigManager.get().weatherChangerBlock.thunder(original) : original;
    }

    // Keep vanilla dimension checks and thresholds. Only these two queries need raw values.
    @WrapOperation(method = "isRaining", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getRainLevel(F)F"))
    private float sky$realRain(Level level, float delta, Operation<Float> original) {
        if (!isClientSide() || !ConfigManager.get().weatherChangerBlock.enabled) return original.call(level, delta);
        return Mth.lerp(delta, oRainLevel, rainLevel);
    }

    @WrapOperation(method = "isThundering", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getThunderLevel(F)F"))
    private float sky$realThunder(Level level, float delta, Operation<Float> original) {
        if (!isClientSide() || !ConfigManager.get().weatherChangerBlock.enabled) return original.call(level, delta);
        // Vanilla getThunderLevel multiplies by getRainLevel, which now holds the client override.
        return Mth.lerp(delta, oThunderLevel, thunderLevel) * Mth.lerp(delta, oRainLevel, rainLevel);
    }
}
