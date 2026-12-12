package com.afterburner.loader.content;

import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

public abstract class ContentSlot<S, B> {
    private final String pool;
    private final int index;
    private final Identifier id;

    private volatile @Nullable Identifier hotId;
    private volatile @Nullable String owner;
    private volatile S spec;
    private volatile B behaviors;

    protected ContentSlot(final String pool, final int index, final Identifier id) {
        this.pool = pool;
        this.index = index;
        this.id = id;
        this.spec = defaultSpec();
        this.behaviors = defaultBehaviors();
    }

    protected abstract S defaultSpec();

    protected abstract B defaultBehaviors();

    public final String pool() {
        return pool;
    }

    public final int index() {
        return index;
    }

    public final Identifier id() {
        return id;
    }

    public final @Nullable Identifier hotId() {
        return hotId;
    }

    public final @Nullable String owner() {
        return owner;
    }

    public final boolean isBound() {
        return hotId != null;
    }

    public final S spec() {
        return spec;
    }

    public final B behaviors() {
        return behaviors;
    }

    public void bind(final Identifier hotId, final @Nullable String owner, final S spec, final B behaviors) {
        this.hotId = hotId;
        this.owner = owner;
        this.spec = spec;
        this.behaviors = behaviors;
        onBindingChanged();
    }

    public void attachBehaviors(final B behaviors) {
        this.behaviors = behaviors;
    }

    public void detachBehaviors() {
        this.behaviors = defaultBehaviors();
    }

    public void unbind() {
        this.hotId = null;
        this.owner = null;
        this.spec = defaultSpec();
        this.behaviors = defaultBehaviors();
        onBindingChanged();
    }

    protected void onBindingChanged() {
    }

    @Override
    public String toString() {
        return id + (hotId != null ? " -> " + hotId : " (free)");
    }
}
