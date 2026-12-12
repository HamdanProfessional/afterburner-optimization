package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.MapCodec;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

public final class LegacyWorldgenHooks {
    private static final ThreadLocal<WorldGenLevel> LEVEL = new ThreadLocal<>();

    private LegacyWorldgenHooks() {
    }

    static WorldGenLevel enterLevel(final WorldGenLevel level) {
        final WorldGenLevel previous = LEVEL.get();
        LEVEL.set(level);
        return previous;
    }

    static void exitLevel(final WorldGenLevel previous) {
        if (previous == null) {
            LEVEL.remove();
        } else {
            LEVEL.set(previous);
        }
    }

    static WorldGenLevel currentLevel() {
        return LEVEL.get();
    }

    public static Object registeredValue(final Object value) {
        if (value instanceof LegacyPlacementModifierType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyBlockStateProviderType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyStructureProcessorType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyStructurePlacementType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyIntProviderType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyLootItemFunctionType<?> type) {
            return type.codec();
        }
        if (value instanceof LegacyLootItemConditionType type) {
            return type.codec();
        }
        if (value instanceof LegacyLootPoolEntryType type) {
            return type.codec();
        }
        return value;
    }

    public static LegacyFeature<?> feature(final Object configured) {
        return configured instanceof LegacyConfiguredFeature<?> legacy ? legacy.legacyFeature() : null;
    }

    public static LegacyFeatureConfiguration config(final Object configured) {
        return configured instanceof LegacyConfiguredFeature<?> legacy ? legacy.legacyConfig() : null;
    }

    public static Stream<Feature> getFeatures(final Object configured) {
        return configured instanceof LegacyConfiguredFeature<?> legacy
                ? legacy.legacyConfig().getFeatures()
                : Stream.empty();
    }

    public static BlockReplacement oreTarget(final RuleTest target, final BlockState state) {
        return BlockReplacement.replace(target, state);
    }

    public static <FC extends LegacyFeatureConfiguration> LegacyConfiguredFeature<FC> newConfiguredFeature(
            final LegacyFeature<FC> feature, final FC config) {
        return new LegacyConfiguredFeature<>(feature, config);
    }

    public static BlockState getState(final BlockStateProvider provider, final RandomSource random, final BlockPos pos) {
        return provider.getState(LEVEL.get(), random, pos);
    }

    public static LeavesBlock newLeavesBlock(final BlockBehaviour.Properties properties) {
        return new LeavesBlock(AmbientLeavesBlockSoundPlayer.noAmbientSound(), properties);
    }

    public static AmbientLeavesBlockSoundPlayer ambientLeavesSoundPlayer() {
        return AmbientLeavesBlockSoundPlayer.noAmbientSound();
    }

    public static int maxBuildHeight(final LevelHeightAccessor level) {
        return level.getMaxY() + 1;
    }

    public static Stream<BlockPos> positions(final PlacementModifier modifier, final PlacementContext context,
            final RandomSource random, final BlockPos pos) {
        if (modifier instanceof LegacyPlacementModifier legacy) {
            return legacy.getPositions(context, random, pos);
        }
        final Stream.Builder<BlockPos> out = Stream.builder();
        modifier.modify(context, random, pos, out);
        return out.build();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LegacyPlacementModifierType<?> placementType(final PlacementModifier modifier) {
        if (modifier instanceof LegacyPlacementModifier legacy) {
            return legacy.type();
        }
        return LegacyPlacementModifierType.fixed((MapCodec) modifier.codec());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static LegacyBlockStateProviderType<?> providerType(final BlockStateProvider provider) {
        if (provider instanceof LegacyBlockStateProvider legacy) {
            return legacy.type();
        }
        return new LegacyBlockStateProviderType<>((MapCodec) provider.codec());
    }
}
