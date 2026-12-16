package dev.skypocket.render.world;

import net.minecraft.world.entity.Entity;

/**
 * Remembers which entity a render state came from.
 *
 * <p>{@code EntityRenderDispatcher.submit} receives only the state, and the state carries no back
 * reference - so a render-time decision that depends on the entity has no way to reach it.
 *
 * <p>Lives here rather than next to the mixin that implements it: everything under
 * {@code dev.skypocket.mixin} belongs to the mixin config package, and classes in that package cannot
 * be referenced by ordinary code - doing so fails at class load with
 * {@code IllegalClassLoadError}. A plain interface has to sit outside.
 */
public interface EntityStateDuck {

    /** The entity this state was built from, or null before it is set. */
    Entity sky$sourceEntity();

    /** Records the entity this state was built from. */
    void sky$setSourceEntity(Entity entity);
}
