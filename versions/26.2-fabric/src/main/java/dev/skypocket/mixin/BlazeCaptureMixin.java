package dev.skypocket.mixin;

import dev.skypocket.diagnostics.BlazeCapture;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Probe: 烈焰人猎手采集。Record attempted inputs, including misses. */
@Mixin(Minecraft.class)
public abstract class BlazeCaptureMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), require = 0)
    private void sky$captureUse(CallbackInfo ci) {
        BlazeCapture.click("use");
        dev.skypocket.skyblock.BlazeDaggers.use();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), require = 0)
    private void sky$captureAttack(CallbackInfoReturnable<Boolean> cir) {
        BlazeCapture.click("attack");
        dev.skypocket.skyblock.slayer.BlazeSlayerHelper.attack();
    }
}
