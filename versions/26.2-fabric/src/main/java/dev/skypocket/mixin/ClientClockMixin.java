package dev.skypocket.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skypocket.config.ConfigManager;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Probe: 时间调整。只替换读取结果，网络同步和后台走时照常进行。 */
//#if MC>=260300
@Mixin(ClientClockManager.ClientClockInstance.class)
//#else
@Mixin(ClientClockManager.class)
//#endif
public abstract class ClientClockMixin {
//#if MC>=260300
    @ModifyReturnValue(method = "totalTicks()J", at = @At("RETURN"), require = 0)
//#else
    @ModifyReturnValue(method = "getTotalTicks(Lnet/minecraft/core/Holder;)J", at = @At("RETURN"), require = 0)
//#endif
    private long sky$clientTicks(long original) {
        return ConfigManager.get().timeChangerBlock.clientTicks(original);
    }
}
