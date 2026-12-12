package com.afterburner.loader.content.item;

import com.google.common.collect.Sets;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import org.jspecify.annotations.Nullable;

import java.util.Set;

public final class LiveComponentMap implements DataComponentMap {
    private volatile DataComponentMap base = DataComponentMap.EMPTY;
    private volatile DataComponentMap overrides = DataComponentMap.EMPTY;
    private volatile Set<DataComponentType<?>> managed = Set.of();
    private volatile Set<DataComponentType<?>> keys = Set.of();

    public void setBase(final DataComponentMap base) {
        if (base == this) {
            return;
        }
        this.base = base;
        recomputeKeys();
    }

    public void setOverrides(final DataComponentMap overrides, final Set<DataComponentType<?>> managed) {
        this.overrides = overrides;
        this.managed = Set.copyOf(managed);
        recomputeKeys();
    }

    public void clearOverrides() {
        setOverrides(DataComponentMap.EMPTY, Set.of());
    }

    private void recomputeKeys() {
        final Set<DataComponentType<?>> result = Sets.newIdentityHashSet();
        for (final DataComponentType<?> type : base.keySet()) {
            if (!managed.contains(type)) {
                result.add(type);
            }
        }
        result.addAll(overrides.keySet());
        this.keys = Set.copyOf(result);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T get(final DataComponentType<? extends T> type) {
        final T override = overrides.get(type);
        if (override != null) {
            return override;
        }
        if (managed.contains(type)) {
            return null;
        }
        return base.get(type);
    }

    @Override
    public Set<DataComponentType<?>> keySet() {
        return keys;
    }

    @Override
    public String toString() {
        return "LiveComponentMap" + keys;
    }
}
