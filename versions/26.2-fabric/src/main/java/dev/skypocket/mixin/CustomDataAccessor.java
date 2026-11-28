package dev.skypocket.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the {@code custom_data} payload without copying it.
 *
 * <p>{@link CustomData#copyTag()} deep-copies the whole compound - a fresh {@code HashMap} plus every
 * nested tag - and it is the only reader the public API offers. SkyBlock feature code calls it on
 * <em>every non-empty inventory slot every tick</em> to read one string field ({@code id}), so the
 * copy is pure garbage: at 35 occupied slots and 20 ticks/s that is ~700 deep compound copies a
 * second, for values that are discarded immediately.
 *
 * <p>Every caller in {@code skyblock/} only reads from the returned tag ({@code getStringOr},
 * {@code getIntOr}, {@code contains}), so handing out the live instance is safe and allocation-free.
 * Anything that needs to <em>modify</em> the payload must keep using {@code copyTag()}.
 */
@Mixin(CustomData.class)
public interface CustomDataAccessor {

    /** The backing compound, not a copy. Must be treated as read-only. */
    @Accessor("tag")
    CompoundTag sky$tag();
}
