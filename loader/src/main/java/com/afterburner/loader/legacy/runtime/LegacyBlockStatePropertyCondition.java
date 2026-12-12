package com.afterburner.loader.legacy.runtime;

import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.MatchBlock;

public final class LegacyBlockStatePropertyCondition {
    private LegacyBlockStatePropertyCondition() {
    }

    public static Builder hasBlockStateProperties(final Block block) {
        return new Builder(block);
    }

    public static final class Builder implements LootItemCondition.Builder {
        private final Block block;
        private StatePropertiesPredicate.Builder properties;

        Builder(final Block block) {
            this.block = block;
        }

        public Builder setProperties(final StatePropertiesPredicate.Builder properties) {
            this.properties = properties;
            return this;
        }

        @Override
        public LootItemCondition build() {
            return (properties == null ? MatchBlock.blockMatches(BuiltInRegistries.BLOCK, block)
                    : MatchBlock.blockMatches(BuiltInRegistries.BLOCK, block, properties)).build();
        }
    }
}
