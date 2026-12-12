package com.afterburner.loader.legacy.runtime;

public interface LegacyVariantHolder<T> {
    void setVariant(T variant);

    T getVariant();
}
