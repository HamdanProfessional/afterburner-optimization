package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;

import net.minecraft.util.Interval;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

public interface LegacyDensityFunctionSimpleFunction extends DensityFunction {
    double compute(LegacyDensityFunctionContext context);

    double minValue();

    double maxValue();

    default DensityFunction mapAll(final LegacyDensityFunctionVisitor visitor) {
        return this;
    }

    @Override
    default DensitySampler compileSampler(final DensityFunction.CompileContext context) {
        return new DensitySampler() {
            @Override
            public void sampleVolume(final SamplerContext samplerContext, final DensityBuffer buffer, final DensityVolume volume) {
                DensitySampler.sampleVolumeNaive(samplerContext, buffer, volume, this);
            }

            @Override
            public float sampleValue(final SamplerContext samplerContext, final int x, final int y, final int z) {
                return (float) LegacyDensityFunctionSimpleFunction.this.compute(new Context(x, y, z));
            }
        };
    }

    @Override
    default DensityFunction rewriteChildren(final DfRewriteRule rule) {
        return this;
    }

    @Override
    default Interval range() {
        return Interval.of((float) minValue(), (float) maxValue());
    }

    @Override
    default int domainAxes() {
        return 0;
    }

    @Override
    default MapCodec<? extends DensityFunction> codec() {
        return MapCodec.unit(this);
    }

    record Context(int x, int y, int z) implements LegacyDensityFunctionContext {
        @Override
        public int blockX() {
            return x;
        }

        @Override
        public int blockY() {
            return y;
        }

        @Override
        public int blockZ() {
            return z;
        }
    }
}
