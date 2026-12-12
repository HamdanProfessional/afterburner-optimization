package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.SingleEntryContainerBase;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public abstract class LegacyLootPoolSingletonContainer extends SingleEntryContainerBase {
    public static final int DEFAULT_WEIGHT = 1;
    public static final int DEFAULT_QUALITY = 1;
    protected final List<LootItemFunction> functions;

    protected LegacyLootPoolSingletonContainer(final int weight, final int quality,
            final List<LootItemCondition> conditions, final List<LootItemFunction> functions) {
        super(weight, quality, first(conditions), first(functions));
        this.functions = List.copyOf(functions);
    }

    private static <T> Optional<Holder<T>> first(final List<T> values) {
        return values.isEmpty() ? Optional.empty() : Optional.of(Holder.direct(values.get(0)));
    }

    protected List<LootItemFunction> getFunctions() {
        return functions;
    }

    public static Builder simpleBuilder(final EntryConstructor constructor) {
        return new Builder() {
            @Override
            public LootPoolEntryContainer build() {
                return constructor.build(weight, quality, getConditions(), getFunctions());
            }
        };
    }

    public abstract static class Builder extends LootPoolEntryContainer.Builder<Builder> {
        protected int weight = DEFAULT_WEIGHT;
        protected int quality = DEFAULT_QUALITY;
        private final List<LootItemCondition> conditions = new ArrayList<>();
        private final List<LootItemFunction> functions = new ArrayList<>();

        public Builder when(final LootItemCondition.Builder condition) {
            conditions.add(condition.build());
            return this;
        }

        public Builder apply(final LootItemFunction.Builder function) {
            functions.add(function.build());
            return this;
        }

        @Override
        public Builder when(final Holder<LootItemCondition> condition) {
            conditions.add(condition.value());
            return this;
        }

        @Override
        public Builder apply(final Holder<LootItemFunction> function) {
            functions.add(function.value());
            return this;
        }

        public Builder setWeight(final int weight) {
            this.weight = weight;
            return this;
        }

        public Builder setQuality(final int quality) {
            this.quality = quality;
            return this;
        }

        protected List<LootItemCondition> getConditions() {
            return conditions;
        }

        @Override
        protected Builder getThis() {
            return this;
        }

        protected List<LootItemFunction> getFunctions() {
            return functions;
        }

        public abstract LootPoolEntryContainer build();
    }

    public interface EntryConstructor {
        LegacyLootPoolSingletonContainer build(int weight, int quality, List<LootItemCondition> conditions,
                List<LootItemFunction> functions);
    }
}
