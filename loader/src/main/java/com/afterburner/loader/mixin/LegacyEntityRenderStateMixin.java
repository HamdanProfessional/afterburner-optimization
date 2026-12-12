package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyRenderStateAccess;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
abstract class LegacyEntityRenderStateMixin implements LegacyRenderStateAccess {
    @Unique
    private Entity afterburner$legacySource;
    @Unique
    private float afterburner$legacyPartialTick;

    @Override
    public Object afterburner$source() {
        return this.afterburner$legacySource;
    }

    @Override
    public float afterburner$partialTick() {
        return this.afterburner$legacyPartialTick;
    }

    @Override
    public void afterburner$capture(final Object source, final float partialTick) {
        this.afterburner$legacySource = (Entity) source;
        this.afterburner$legacyPartialTick = partialTick;
    }
}
