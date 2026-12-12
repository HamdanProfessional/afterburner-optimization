package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.util.Optional;
import java.util.function.Supplier;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.ConditionEvaluator;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.placement.CaveSurface;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

public final class LegacySurfaceRuleHooks {
    private LegacySurfaceRuleHooks() {
    }

    public static MaterialCondition onFloor() {
        return MaterialRules.stoneDepthCheck(0, false, CaveSurface.FLOOR);
    }

    public static MaterialCondition underFloor() {
        return MaterialRules.stoneDepthCheck(0, true, CaveSurface.FLOOR);
    }

    public static MaterialCondition deepUnderFloor() {
        return MaterialRules.stoneDepthCheck(0, true, 6, CaveSurface.FLOOR);
    }

    public static MaterialCondition veryDeepUnderFloor() {
        return MaterialRules.stoneDepthCheck(0, true, 30, CaveSurface.FLOOR);
    }

    public static MaterialCondition onCeiling() {
        return MaterialRules.stoneDepthCheck(0, false, CaveSurface.CEILING);
    }

    public static MaterialCondition underCeiling() {
        return MaterialRules.stoneDepthCheck(0, true, CaveSurface.CEILING);
    }

    @SafeVarargs
    public static MaterialCondition isBiome(final ResourceKey<Biome>... biomes) {
        return new BiomeKeys(biomes == null ? new ResourceKey[0] : biomes.clone());
    }

    public static MaterialCondition noiseCondition(final ResourceKey<?> noise, final double min) {
        return noiseCondition(noise, min, Double.MAX_VALUE);
    }

    public static MaterialCondition noiseCondition(final ResourceKey<?> noise, final double min, final double max) {
        if (noise == null) {
            return new Constant(false);
        }
        final ResourceKey<NormalNoise> key = ResourceKey.create(Registries.NOISE, noise.identifier());
        return MaterialRules.noiseCondition2d(key, min, max);
    }

    public static Supplier<Holder<Biome>> biome(final MaterialRuleContext context) {
        return context::getBiome;
    }

    public static Object ruleApply(final MaterialRule self, final Object context) {
        return self.compile((MaterialRuleContext) context);
    }

    public static Object conditionApply(final MaterialCondition self, final Object context) {
        return self.compile((MaterialRuleContext) context);
    }

    public static MapCodec<? extends MaterialRule> ruleCodec(final MaterialRule self, final MethodHandle old) {
        final MapCodec<? extends MaterialRule> codec = unwrap(self, old);
        return codec != null ? codec : MapCodec.unit(self);
    }

    public static MapCodec<? extends MaterialCondition> conditionCodec(final MaterialCondition self, final MethodHandle old) {
        final MapCodec<? extends MaterialCondition> codec = unwrap(self, old);
        return codec != null ? codec : MapCodec.unit(self);
    }

    @SuppressWarnings("unchecked")
    private static <T> MapCodec<? extends T> unwrap(final Object self, final MethodHandle old) {
        try {
            final Object wrapped = old.invoke(self);
            return wrapped instanceof LegacyKeyDispatchDataCodec<?> dispatch ? (MapCodec<? extends T>) dispatch.codec() : null;
        } catch (final Throwable e) {
            return null;
        }
    }

    private record Constant(boolean value) implements MaterialCondition {
        @Override
        public ConditionEvaluator compile(final MaterialRuleContext context) {
            return () -> value;
        }

        @Override
        public MapCodec<? extends MaterialCondition> codec() {
            return MapCodec.unit(this);
        }
    }

    private record BiomeKeys(ResourceKey<Biome>[] keys) implements MaterialCondition {
        @Override
        public ConditionEvaluator compile(final MaterialRuleContext context) {
            return new Evaluator(context, keys);
        }

        @Override
        public MapCodec<? extends MaterialCondition> codec() {
            return MapCodec.unit(this);
        }
    }

    private static final class Evaluator implements ConditionEvaluator {
        private final MaterialRuleContext context;
        private final ResourceKey<Biome>[] keys;
        private Holder<Biome> last;
        private boolean matches;

        private Evaluator(final MaterialRuleContext context, final ResourceKey<Biome>[] keys) {
            this.context = context;
            this.keys = keys;
        }

        @Override
        public boolean test() {
            final Holder<Biome> biome = this.context.getBiome();
            if (biome != this.last) {
                this.last = biome;
                this.matches = matches(biome);
            }
            return this.matches;
        }

        private boolean matches(final Holder<Biome> biome) {
            if (biome == null) {
                return false;
            }
            final Optional<ResourceKey<Biome>> key = biome.unwrapKey();
            if (key.isEmpty()) {
                return false;
            }
            for (final ResourceKey<Biome> wanted : this.keys) {
                if (wanted != null && wanted.equals(key.get())) {
                    return true;
                }
            }
            return false;
        }
    }
}
