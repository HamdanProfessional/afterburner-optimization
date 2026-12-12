package com.afterburner.loader.legacy.runtime;

import com.google.common.base.Suppliers;
import java.util.function.Supplier;

public class LegacyLazyLoadedValue<T> {
    private final Supplier<T> factory;

    public LegacyLazyLoadedValue(final Supplier<T> factory) {
        this.factory = Suppliers.memoize(factory::get);
    }

    public T get() {
        return this.factory.get();
    }
}
