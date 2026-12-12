package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyRenderStateAccess;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockEntityRenderState.class)
abstract class LegacyBlockEntityRenderStateMixin implements LegacyRenderStateAccess {
    @Unique
    private BlockEntity afterburner$legacySource;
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
        this.afterburner$legacySource = (BlockEntity) source;
        this.afterburner$legacyPartialTick = partialTick;
    }
}
