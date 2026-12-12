package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.ItemLike;

public final class LegacyFood {
    private static final Map<FoodProperties.Builder, Extras> BUILDING = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Map<FoodProperties, Extras> BUILT = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Extras NONE = new Extras();

    private LegacyFood() {
    }

    private static final class Extras {
        final List<PossibleEffect> effects = new ArrayList<>();
        boolean fast;
        ItemLike convertsTo;
    }

    private static Extras building(final FoodProperties.Builder builder) {
        return BUILDING.computeIfAbsent(builder, b -> new Extras());
    }

    private static Extras of(final FoodProperties food) {
        final Extras extras = BUILT.get(food);
        return extras == null ? NONE : extras;
    }

    public static FoodProperties.Builder effect(final FoodProperties.Builder builder, final MobEffectInstance effect, final float probability) {
        building(builder).effects.add(new PossibleEffect(effect, probability));
        return builder;
    }

    public static FoodProperties.Builder effect(final FoodProperties.Builder builder, final Supplier<MobEffectInstance> effect,
            final float probability) {
        building(builder).effects.add(new PossibleEffect(effect, probability));
        return builder;
    }

    public static FoodProperties.Builder fast(final FoodProperties.Builder builder) {
        building(builder).fast = true;
        return builder;
    }

    public static FoodProperties.Builder usingConvertsTo(final FoodProperties.Builder builder, final ItemLike item) {
        building(builder).convertsTo = item;
        return builder;
    }

    public static FoodProperties build(final FoodProperties.Builder builder) {
        final FoodProperties food = builder.build();
        final Extras extras = BUILDING.get(builder);
        if (extras != null) {
            BUILT.put(food, extras);
        }
        return food;
    }

    public static Item.Properties food(final Item.Properties properties, final FoodProperties food) {
        final Extras extras = BUILT.get(food);
        if (extras == null) {
            return properties.food(food);
        }
        properties.component(DataComponents.FOOD, food);
        properties.delayedComponent(DataComponents.CONSUMABLE, lookup -> consumable(extras));
        if (extras.convertsTo != null) {
            properties.usingConvertsTo(extras.convertsTo.asItem());
        }
        return properties;
    }

    private static Consumable consumable(final Extras extras) {
        final Consumable.Builder consumable = Consumables.defaultFood();
        if (extras.fast) {
            consumable.consumeSeconds(0.8f);
        }
        for (final PossibleEffect effect : extras.effects) {
            try {
                consumable.onConsume(new ApplyStatusEffectsConsumeEffect(effect.effect(), effect.probability()));
            } catch (final RuntimeException | LinkageError e) {
                LegacyEvents.LOGGER.warn("A 1.21 food effect is left out: {}", e.toString());
            }
        }
        return consumable.build();
    }

    public static List<PossibleEffect> effects(final FoodProperties food) {
        return List.copyOf(of(food).effects);
    }

    public static float eatSeconds(final FoodProperties food) {
        return of(food).fast ? 0.8f : 1.6f;
    }

    public static int eatDurationTicks(final FoodProperties food) {
        return (int) (eatSeconds(food) * 20.0f);
    }

    public static Optional<ItemStack> usingConvertsTo(final FoodProperties food) {
        final ItemLike item = of(food).convertsTo;
        return item == null ? Optional.empty() : Optional.of(new ItemStack(item));
    }

    public static final class PossibleEffect {
        private final Supplier<MobEffectInstance> effect;
        private final float probability;

        public PossibleEffect(final MobEffectInstance effect, final float probability) {
            this(() -> effect, probability);
        }

        PossibleEffect(final Supplier<MobEffectInstance> effect, final float probability) {
            this.effect = effect;
            this.probability = probability;
        }

        public MobEffectInstance effect() {
            return new MobEffectInstance(effect.get());
        }

        public float probability() {
            return probability;
        }
    }
}
