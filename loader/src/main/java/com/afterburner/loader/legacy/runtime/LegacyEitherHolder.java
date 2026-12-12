package com.afterburner.loader.legacy.runtime;

import java.util.Optional;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;

public final class LegacyEitherHolder<T> {
    private final Either<Holder<T>, ResourceKey<T>> contents;

    public LegacyEitherHolder(final Either<Holder<T>, ResourceKey<T>> contents) {
        this.contents = contents;
    }

    public LegacyEitherHolder(final Holder<T> holder) {
        this(Either.left(holder));
    }

    public LegacyEitherHolder(final ResourceKey<T> key) {
        this(Either.right(key));
    }

    public Either<Holder<T>, ResourceKey<T>> contents() {
        return contents;
    }

    public Optional<Holder<T>> unwrap(final HolderLookup.Provider registries) {
        return contents.map(Optional::of, key -> registries.get(key).map(holder -> (Holder<T>) holder));
    }

    public Optional<ResourceKey<T>> key() {
        return contents.map(Holder::unwrapKey, Optional::of);
    }
}
