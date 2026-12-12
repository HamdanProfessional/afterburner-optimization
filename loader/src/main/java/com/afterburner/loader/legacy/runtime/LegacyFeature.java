package com.afterburner.loader.legacy.runtime;

import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.KeyCompressor;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.LevelWriter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public abstract class LegacyFeature<FC extends LegacyFeatureConfiguration> extends MapCodec<Feature> {
    private final Codec<FC> codec;

    public LegacyFeature(final Codec<FC> codec) {
        this.codec = codec;
    }

    public abstract boolean place(LegacyFeaturePlaceContext<FC> context);

    public boolean place(final FC config, final WorldGenLevel level, final ChunkGenerator chunkGenerator,
            final RandomSource random, final BlockPos origin) {
        if (!level.ensureCanWrite(origin)) {
            return false;
        }
        final WorldGenLevel previous = LegacyWorldgenHooks.enterLevel(level);
        try {
            return place(new LegacyFeaturePlaceContext<>(Optional.empty(), level, chunkGenerator, random, origin, config));
        } catch (final LinkageError e) {
            if (BROKEN.add(getClass())) {
                LOGGER.warn("1.21 feature {} uses something 26.3 lacks and is skipped: {}", getClass().getName(), e.toString());
            }
            return false;
        } finally {
            LegacyWorldgenHooks.exitLevel(previous);
        }
    }

    private static final java.util.Set<Class<?>> BROKEN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Afterburner/Legacy");

    protected void setBlock(final LevelWriter level, final BlockPos pos, final BlockState state) {
        level.setBlock(pos, state, 3);
    }

    protected void safeSetBlock(final WorldGenLevel level, final BlockPos pos, final BlockState state,
            final Predicate<BlockState> allowed) {
        if (allowed.test(level.getBlockState(pos))) {
            level.setBlock(pos, state, 2);
        }
    }

    protected void markAboveForPostProcessing(final WorldGenLevel level, final BlockPos pos) {
        final BlockPos.MutableBlockPos above = pos.mutable();
        for (int i = 0; i < 2; i++) {
            above.move(Direction.UP);
            if (level.getBlockState(above).isAir()) {
                return;
            }
            level.getChunk(above).markPosForPostProcessing(above);
        }
    }

    protected static boolean isStone(final BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    public static boolean isDirt(final BlockState state) {
        return state.is(BlockTags.DIRT);
    }

    public static boolean isGrassOrDirt(final LevelSimulatedReader reader, final BlockPos pos) {
        return reader.isStateAtPosition(pos, state -> isDirt(state) || state.is(Blocks.GRASS_BLOCK));
    }

    public static boolean checkNeighbors(final Function<BlockPos, BlockState> stateAt, final BlockPos pos,
            final Predicate<BlockState> wanted) {
        for (final Direction direction : Direction.values()) {
            if (wanted.test(stateAt.apply(pos.relative(direction)))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isAdjacentToAir(final Function<BlockPos, BlockState> stateAt, final BlockPos pos) {
        return checkNeighbors(stateAt, pos, BlockState::isAir);
    }

    public static Predicate<BlockState> isReplaceable(final TagKey<Block> tag) {
        return state -> !state.is(tag);
    }

    public MapCodec<Feature> configuredCodec() {
        return this;
    }

    @Override
    public <T> DataResult<Feature> decode(final DynamicOps<T> ops, final MapLike<T> input) {
        try {
            final T config = input.get("config");
            final DataResult<FC> parsed = config != null
                    ? codec.parse(ops, config)
                    : codec.parse(ops, ops.createMap(input.entries().filter(entry -> !"type".equals(
                            ops.getStringValue(entry.getFirst()).result().orElse(null)))));
            return parsed.map(value -> new LegacyConfiguredFeature<>(this, value));
        } catch (final RuntimeException e) {
            return DataResult.error(() -> "could not read the configuration of " + this + ": " + e);
        }
    }

    @Override
    public <T> RecordBuilder<T> encode(final Feature input, final DynamicOps<T> ops, final RecordBuilder<T> prefix) {
        try {
            if (!(input instanceof LegacyConfiguredFeature<?> configured) || configured.legacyFeature() != this) {
                return prefix.mapError(message -> "a configured feature of another type: " + message);
            }
            @SuppressWarnings("unchecked")
            final FC value = (FC) configured.legacyConfig();
            final DataResult<T> encoded = codec.encodeStart(ops, value);
            final Optional<T> result = encoded.result();
            if (result.isEmpty()) {
                return prefix.withErrorsFrom(encoded);
            }
            final Optional<MapLike<T>> map = ops.getMap(result.get()).result();
            if (map.isPresent()) {
                map.get().entries().forEach(entry -> prefix.add(entry.getFirst(), entry.getSecond()));
                return prefix;
            }
            return prefix.add("config", result.get());
        } catch (final RuntimeException e) {
            return prefix.withErrorsFrom(DataResult.error(() -> "could not write the configuration of " + this + ": " + e));
        }
    }

    @Override
    public <T> Stream<T> keys(final DynamicOps<T> ops) {
        return Stream.empty();
    }

    @Override
    public <T> KeyCompressor<T> compressor(final DynamicOps<T> ops) {
        return new KeyCompressor<>(ops, keys(ops));
    }
}
