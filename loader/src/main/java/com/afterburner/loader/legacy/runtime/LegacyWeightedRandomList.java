package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Optional;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Codec;

import net.minecraft.util.RandomSource;

public class LegacyWeightedRandomList<E extends LegacyWeightedEntry> {
    private final int totalWeight;
    private final ImmutableList<E> items;

    private LegacyWeightedRandomList(final List<? extends E> items) {
        this.items = ImmutableList.copyOf(items);
        this.totalWeight = this.items.stream().mapToInt(entry -> entry.getWeight().asInt()).sum();
    }

    public static <E extends LegacyWeightedEntry> LegacyWeightedRandomList<E> create() {
        return new LegacyWeightedRandomList<>(List.of());
    }

    @SafeVarargs
    public static <E extends LegacyWeightedEntry> LegacyWeightedRandomList<E> create(final E... items) {
        return new LegacyWeightedRandomList<>(List.of(items));
    }

    public static <E extends LegacyWeightedEntry> LegacyWeightedRandomList<E> create(final List<E> items) {
        return new LegacyWeightedRandomList<>(items);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public Optional<E> getRandom(final RandomSource random) {
        if (totalWeight == 0) {
            return Optional.empty();
        }
        int remaining = random.nextInt(totalWeight);
        for (final E item : items) {
            remaining -= item.getWeight().asInt();
            if (remaining < 0) {
                return Optional.of(item);
            }
        }
        return Optional.empty();
    }

    public List<E> unwrap() {
        return items;
    }

    public static <E extends LegacyWeightedEntry> Codec<LegacyWeightedRandomList<E>> codec(final Codec<E> codec) {
        return Codec.list(codec).xmap(list -> new LegacyWeightedRandomList<>(list), LegacyWeightedRandomList::unwrap);
    }
}
