package dev.skypocket.mixin;

import dev.skypocket.skyblock.slayer.SlayerNametagTracker;
import dev.skypocket.skyblock.slayer.WolfSlayerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Suppresses the original floating text of the slayer bosses this mod redraws.
 *
 * <h2>Why this hook, out of the three that looked plausible</h2>
 *
 * <p>{@code ArmorStandRenderer.shouldShowName} was the first attempt: it is a one-line
 * {@code return stand.isCustomNameVisible()}, the narrowest possible decision. It did not hide
 * anything in practice.
 *
 * <p>Clearing {@code EntityRenderState.nameTag} in {@code extractNameTags} was the second, and it
 * appeared to do nothing - but that attempt cleared the field before vanilla wrote it, so the value was
 * overwritten a few instructions later. Done at {@code RETURN} it works, and that is what
 * {@link EntityRendererBlankNameTagMixin} does.
 *
 * <p>{@code getNameTag} is where the text itself comes from, and it is defined once on
 * {@code EntityRenderer} (armour stands do not override it), so returning an empty component removes
 * the text for any carrier while leaving the entity and everything else about it alone.
 *
 * <p>Empty rather than null, though null would also stop the draw: an empty component is what every
 * other mod hooking this method expects to be able to read. The visible half - the background plate
 * that an empty component still paints - is handled separately by
 * {@link EntityRendererBlankNameTagMixin}, which drops the emptied field so vanilla skips the
 * submission outright.
 *
 * <p>{@code require = 0}: a renamed target has to disable the hiding rather than abort mixin
 * application, which would stop the game loading.
 *
 * <p>Probe: 猎手名牌
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererNameTagMixin {

    /**
     * Blanks the floating text of a stand whose name this mod redraws as its own card.
     */
    @Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true, require = 0)
    private void sky$hideSlayerNametag(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (Minecraft.getInstance().level == null) {
            return;
        }
        if (SlayerNametagTracker.shouldHide(entity)) {
            cir.setReturnValue(Component.empty());
            return;
        }
        // A summon's label is its own armour stand, so hiding the wolf body alone left the name
        // floating in mid-air. Both go together - see WolfSlayerHelper#shouldHideLabel.
        if (WolfSlayerHelper.shouldHideLabel(entity)) {
            cir.setReturnValue(Component.empty());
        }
    }
}
