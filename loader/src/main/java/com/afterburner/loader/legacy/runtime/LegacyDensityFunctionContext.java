package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.level.levelgen.blending.Blender;

public interface LegacyDensityFunctionContext {
    int blockX();

    int blockY();

    int blockZ();

    default Blender getBlender() {
        return null;
    }
}
