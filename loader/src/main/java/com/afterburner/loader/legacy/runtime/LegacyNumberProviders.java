package com.afterburner.loader.legacy.runtime;

import net.minecraft.core.Holder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.providers.number.floats.ContextFloatProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProvider;
import net.minecraft.world.level.storage.loot.providers.number.ints.FromFloat;

public final class LegacyNumberProviders {
    private LegacyNumberProviders() {
    }

    public static net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue exactly(final float value) {
        return new net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue(value);
    }

    public static net.minecraft.world.level.storage.loot.providers.number.floats.UniformGenerator between(final float min,
            final float max) {
        return new net.minecraft.world.level.storage.loot.providers.number.floats.UniformGenerator(Holder.direct(exactly(min)),
                Holder.direct(exactly(max)));
    }

    public static int getInt(final ContextFloatProvider provider, final LootContext context) {
        if (provider instanceof net.minecraft.world.level.storage.loot.providers.number.floats.UniformGenerator uniform) {
            return Mth.nextInt(context.getRandom(), Math.round(uniform.min().value().getFloat(context)),
                    Math.round(uniform.max().value().getFloat(context)));
        }
        return Math.round(provider.getFloat(context));
    }

    public static LootPool.Builder setRolls(final LootPool.Builder builder, final ContextFloatProvider rolls) {
        return builder.setRolls(Holder.direct(toInt(rolls)));
    }

    public static LootPool.Builder setBonusRolls(final LootPool.Builder builder, final ContextFloatProvider bonusRolls) {
        return builder.setBonusRolls(Holder.direct(bonusRolls));
    }

    private static ContextIntProvider toInt(final ContextFloatProvider provider) {
        if (provider instanceof net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue constant) {
            return new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(Math.round(constant.value()));
        }
        if (provider instanceof net.minecraft.world.level.storage.loot.providers.number.floats.UniformGenerator uniform
                && uniform.min().value() instanceof net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue min
                && uniform.max().value() instanceof net.minecraft.world.level.storage.loot.providers.number.floats.ConstantValue max) {
            return new net.minecraft.world.level.storage.loot.providers.number.ints.UniformGenerator(
                    Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(Math.round(min.value()))),
                    Holder.direct(new net.minecraft.world.level.storage.loot.providers.number.ints.ConstantValue(Math.round(max.value()))));
        }
        return new FromFloat(Holder.direct(provider));
    }

    public static net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.Builder<?> setCount(
            final ContextFloatProvider count) {
        return net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(Holder.direct(toInt(count)));
    }

    public static net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction.Builder<?> setCount(
            final ContextFloatProvider count, final boolean add) {
        return net.minecraft.world.level.storage.loot.functions.SetItemCountFunction.setCount(Holder.direct(toInt(count)), add);
    }
}
