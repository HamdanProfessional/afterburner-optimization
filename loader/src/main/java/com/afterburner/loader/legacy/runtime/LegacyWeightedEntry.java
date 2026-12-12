package com.afterburner.loader.legacy.runtime;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public interface LegacyWeightedEntry {
    LegacyWeight getWeight();

    static <T> Wrapper<T> wrap(final T data, final int weight) {
        return new Wrapper<>(data, LegacyWeight.of(weight));
    }

    class IntrusiveBase implements LegacyWeightedEntry {
        private final LegacyWeight weight;

        public IntrusiveBase(final int weight) {
            this(LegacyWeight.of(weight));
        }

        public IntrusiveBase(final LegacyWeight weight) {
            this.weight = weight;
        }

        @Override
        public LegacyWeight getWeight() {
            return weight;
        }
    }

    record Wrapper<T>(T data, LegacyWeight weight) implements LegacyWeightedEntry {
        @Override
        public LegacyWeight getWeight() {
            return weight;
        }

        public static <E> Codec<Wrapper<E>> codec(final Codec<E> codec) {
            return RecordCodecBuilder.create(instance -> instance.group(
                    codec.fieldOf("data").forGetter(Wrapper::data),
                    LegacyWeight.CODEC.fieldOf("weight").forGetter(Wrapper::weight))
                    .apply(instance, Wrapper::new));
        }
    }
}
