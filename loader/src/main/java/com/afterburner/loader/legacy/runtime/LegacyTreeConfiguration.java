package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.featuresize.FeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.rootplacers.RootPlacer;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;

public class LegacyTreeConfiguration implements LegacyFeatureConfiguration {
    public static final Codec<LegacyTreeConfiguration> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            BlockStateProvider.DIRECT_CODEC.fieldOf("trunk_provider").forGetter(config -> config.trunkProvider),
            TrunkPlacer.CODEC.fieldOf("trunk_placer").forGetter(config -> config.trunkPlacer),
            BlockStateProvider.DIRECT_CODEC.fieldOf("foliage_provider").forGetter(config -> config.foliageProvider),
            FoliagePlacer.CODEC.fieldOf("foliage_placer").forGetter(config -> config.foliagePlacer),
            RootPlacer.CODEC.optionalFieldOf("root_placer").forGetter(config -> config.rootPlacer),
            BlockStateProvider.DIRECT_CODEC.fieldOf("dirt_provider").forGetter(config -> config.dirtProvider),
            FeatureSize.CODEC.fieldOf("minimum_size").forGetter(config -> config.minimumSize),
            TreeDecorator.CODEC.listOf().fieldOf("decorators").forGetter(config -> config.decorators),
            Codec.BOOL.fieldOf("ignore_vines").orElse(false).forGetter(config -> config.ignoreVines),
            Codec.BOOL.fieldOf("force_dirt").orElse(false).forGetter(config -> config.forceDirt))
            .apply(instance, LegacyTreeConfiguration::new));

    static final ThreadLocal<LegacyTreeConfiguration> PLACING = new ThreadLocal<>();

    public final BlockStateProvider trunkProvider;
    public final BlockStateProvider dirtProvider;
    public final TrunkPlacer trunkPlacer;
    public final BlockStateProvider foliageProvider;
    public final FoliagePlacer foliagePlacer;
    public final Optional<RootPlacer> rootPlacer;
    public final FeatureSize minimumSize;
    public final List<TreeDecorator> decorators;
    public final boolean ignoreVines;
    public final boolean forceDirt;
    private volatile TreeFeature feature;

    protected LegacyTreeConfiguration(final BlockStateProvider trunkProvider, final TrunkPlacer trunkPlacer,
            final BlockStateProvider foliageProvider, final FoliagePlacer foliagePlacer, final Optional<RootPlacer> rootPlacer,
            final BlockStateProvider dirtProvider, final FeatureSize minimumSize, final List<TreeDecorator> decorators,
            final boolean ignoreVines, final boolean forceDirt) {
        this.trunkProvider = trunkProvider;
        this.trunkPlacer = trunkPlacer;
        this.foliageProvider = foliageProvider;
        this.foliagePlacer = foliagePlacer;
        this.rootPlacer = rootPlacer;
        this.dirtProvider = dirtProvider;
        this.minimumSize = minimumSize;
        this.decorators = decorators;
        this.ignoreVines = ignoreVines;
        this.forceDirt = forceDirt;
    }

    public TreeFeature feature() {
        TreeFeature made = this.feature;
        if (made == null) {
            made = new TreeFeature(Holder.direct(this.trunkProvider), this.trunkPlacer, Holder.direct(this.foliageProvider),
                    this.foliagePlacer, this.rootPlacer, this.minimumSize, this.decorators, this.ignoreVines,
                    Holder.direct(this.dirtProvider));
            this.feature = made;
        }
        return made;
    }

    public static LegacyTreeConfiguration of(final TreeFeature tree) {
        final LegacyTreeConfiguration placing = PLACING.get();
        if (placing != null && placing.feature == tree) {
            return placing;
        }
        final LegacyTreeConfiguration config = new LegacyTreeConfiguration(tree.trunkProvider().value(), tree.trunkPlacer(),
                tree.foliageProvider().value(), tree.foliagePlacer(), tree.rootPlacer(), tree.belowTrunkProvider().value(),
                tree.minimumSize(), tree.decorators(), tree.ignoreVines(), false);
        config.feature = tree;
        return config;
    }

    public static class TreeConfigurationBuilder {
        public final BlockStateProvider trunkProvider;
        private final TrunkPlacer trunkPlacer;
        public final BlockStateProvider foliageProvider;
        private final FoliagePlacer foliagePlacer;
        private final Optional<RootPlacer> rootPlacer;
        private BlockStateProvider dirtProvider;
        private final FeatureSize minimumSize;
        private List<TreeDecorator> decorators = List.of();
        private boolean ignoreVines;
        private boolean forceDirt;

        public TreeConfigurationBuilder(final BlockStateProvider trunkProvider, final TrunkPlacer trunkPlacer,
                final BlockStateProvider foliageProvider, final FoliagePlacer foliagePlacer,
                final Optional<RootPlacer> rootPlacer, final FeatureSize minimumSize) {
            this.trunkProvider = trunkProvider;
            this.trunkPlacer = trunkPlacer;
            this.foliageProvider = foliageProvider;
            this.foliagePlacer = foliagePlacer;
            this.rootPlacer = rootPlacer;
            this.dirtProvider = BlockStateProvider.of(net.minecraft.world.level.block.Blocks.DIRT);
            this.minimumSize = minimumSize;
        }

        public TreeConfigurationBuilder(final BlockStateProvider trunkProvider, final TrunkPlacer trunkPlacer,
                final BlockStateProvider foliageProvider, final FoliagePlacer foliagePlacer, final FeatureSize minimumSize) {
            this(trunkProvider, trunkPlacer, foliageProvider, foliagePlacer, Optional.empty(), minimumSize);
        }

        public TreeConfigurationBuilder dirt(final BlockStateProvider dirtProvider) {
            this.dirtProvider = dirtProvider;
            return this;
        }

        public TreeConfigurationBuilder decorators(final List<TreeDecorator> decorators) {
            this.decorators = decorators;
            return this;
        }

        public TreeConfigurationBuilder ignoreVines() {
            this.ignoreVines = true;
            return this;
        }

        public TreeConfigurationBuilder forceDirt() {
            this.forceDirt = true;
            return this;
        }

        public LegacyTreeConfiguration build() {
            return new LegacyTreeConfiguration(this.trunkProvider, this.trunkPlacer, this.foliageProvider, this.foliagePlacer,
                    this.rootPlacer, this.dirtProvider, this.minimumSize, this.decorators, this.ignoreVines, this.forceDirt);
        }
    }
}
