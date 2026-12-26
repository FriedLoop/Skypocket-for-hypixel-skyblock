package dev.skypocket.mixin;

import dev.skypocket.ClientUpdates;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ChatScreen.handleComponentClicked(Style, boolean) at HEAD, before vanilla handles SuggestCommand.
 * Consume only the exact local notification marker. Leave insertion and unrelated chat clicks to vanilla.
 * If the optional hook disappears, vanilla can only suggest a plain label.
 * <p>Probe: 更新聊天通知
 */
@Mixin(ChatScreen.class)
public abstract class UpdateChatScreenMixin {
    @Inject(method = "handleComponentClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void sky$updateAction(Style style, boolean inserting, CallbackInfoReturnable<Boolean> result) {
        if (!inserting && style != null && ClientUpdates.handleClick(style.getClickEvent())) {
            result.setReturnValue(true);
        }
    }
}
