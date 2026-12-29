package dev.skypocket.mixin;

import com.mojang.blaze3d.audio.Channel;
import dev.skypocket.sound.SoundGain;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.SOFTGainClampEx;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Probe: 提醒音量。Channel 只服务一次播放，音量更新仍沿用当前声源的增益。 */
@Mixin(Channel.class)
public abstract class ChannelGainMixin implements SoundGain.ChannelGain {
    @Shadow @Final private int source;
    @Unique private float sky$extraGain = 1f;

    @Override public void sky$setExtraGain(float gain) {
        if (AL10.alIsExtensionPresent("AL_SOFT_gain_clamp_ex")) {
            float limit = AL10.alGetFloat(SOFTGainClampEx.AL_GAIN_LIMIT_SOFT);
            AL10.alSourcef(source, AL10.AL_MAX_GAIN, Math.min(limit, gain));
        }
        sky$extraGain = gain;
    }

    @ModifyVariable(method = "setVolume(F)V", at = @At("HEAD"), argsOnly = true, index = 1, require = 0)
    private float sky$applyGain(float volume) {
        return volume * sky$extraGain;
    }
}
