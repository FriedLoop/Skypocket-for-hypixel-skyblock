package dev.skypocket.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.audio.Channel;
import dev.skypocket.sound.SoundGain;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Consumer;

/** Probe: 提醒音量。将额外增益随原版初始化任务交给音频线程。 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineGainMixin {
    @ModifyArg(method = "play", require = 0, index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/ChannelAccess$ChannelHandle;execute(Ljava/util/function/Consumer;)V"))
    private Consumer<Channel> sky$configureGain(Consumer<Channel> setup,
                                                @Local(argsOnly = true) SoundInstance sound) {
        if (!(sound instanceof SoundGain boosted) || boosted.extraGain() <= 1f) return setup;
        float gain = boosted.extraGain();
        return channel -> {
            if (channel instanceof SoundGain.ChannelGain target) target.sky$setExtraGain(gain);
            setup.accept(channel);
        };
    }
}
