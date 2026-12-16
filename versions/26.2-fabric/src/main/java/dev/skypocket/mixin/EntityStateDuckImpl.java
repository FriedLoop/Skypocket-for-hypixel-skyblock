package dev.skypocket.mixin;

import dev.skypocket.render.world.EntityStateDuck;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Carries the source entity on its render state - see {@link EntityStateDuck}. */
@Mixin(EntityRenderState.class)
public abstract class EntityStateDuckImpl implements EntityStateDuck {

    @Unique
    private Entity sky$source;

    @Override
    public Entity sky$sourceEntity() {
        return sky$source;
    }

    @Override
    public void sky$setSourceEntity(Entity entity) {
        this.sky$source = entity;
    }
}
