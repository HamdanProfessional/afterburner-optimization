package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.storage.loot.LootContextArg;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.functions.CopyNameFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class LegacyLootBuilders {
    private LegacyLootBuilders() {
    }

    public enum NameSource {
        THIS(LootContextParams.THIS_ENTITY),
        ATTACKING_ENTITY(LootContextParams.ATTACKING_ENTITY),
        LAST_DAMAGE_PLAYER(LootContextParams.LAST_DAMAGE_PLAYER),
        BLOCK_ENTITY(LootContextParams.BLOCK_ENTITY);

        public final ContextKey<?> param;

        NameSource(final ContextKey<?> param) {
            this.param = param;
        }
    }

    public enum ComponentSource {
        BLOCK_ENTITY
    }

    public static LootItemConditionalFunction.Builder<?> copyName(final NameSource source) {
        return CopyNameFunction.copyName(LootContextArg.of(source.param));
    }

    public static CopyComponentsFunction.Builder copyComponents(final ComponentSource source) {
        return CopyComponentsFunction.copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static LootItemConditionalFunction.Builder when(final LootItemConditionalFunction.Builder builder,
            final LootItemCondition.Builder condition) {
        return (LootItemConditionalFunction.Builder) builder.when(Holder.direct(condition.build()));
    }
}
