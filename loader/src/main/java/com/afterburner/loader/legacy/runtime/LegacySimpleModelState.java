package com.afterburner.loader.legacy.runtime;

import com.mojang.math.Transformation;

import net.minecraft.client.renderer.block.dispatch.ModelState;

public final class LegacySimpleModelState implements ModelState {
    private final Transformation transformation;
    private final boolean uvLocked;

    public LegacySimpleModelState(final Transformation transformation, final boolean uvLocked) {
        this.transformation = transformation == null ? Transformation.IDENTITY : transformation;
        this.uvLocked = uvLocked;
    }

    public LegacySimpleModelState(final Transformation transformation) {
        this(transformation, false);
    }

    @Override
    public Transformation transformation() {
        return transformation;
    }

    public Transformation getRotation() {
        return transformation;
    }

    public boolean isUvLocked() {
        return false;
    }
}
