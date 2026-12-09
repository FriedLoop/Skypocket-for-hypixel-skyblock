package dev.skypocket.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.animal.wolf.WolfVariant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes a wolf's coat variant.
 *
 * <p>The variant lives in {@code SynchedEntityData} behind a private getter, not on a data component,
 * so there is no public way to read it - {@code Wolf#get} covers components only.
 *
 * <p>Hypixel gives each of the Sven T5 summons its own coat, which makes the variant a reliable way to
 * say which of the four a given entity is. That matters because the four stand close together, and
 * matching a nametag to its wolf by distance alone can pick the wrong one.
 */
@Mixin(Wolf.class)
public interface WolfVariantAccessor {

    /** The wolf's variant holder, as the client received it. */
    @Invoker("getVariant")
    Holder<WolfVariant> sky$getVariant();
}
