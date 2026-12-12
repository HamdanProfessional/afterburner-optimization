package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

public interface LegacyDensityFunctionVisitor {
    DensityFunction apply(DensityFunction function);
}
