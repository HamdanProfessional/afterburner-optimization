package com.afterburner.loader.api.content;

import java.util.Objects;
import java.util.function.Function;

public final class EffectBuilder {
    private final String name;
    private final EffectSpec spec = new EffectSpec();
    private final EffectBehaviors behaviors = new EffectBehaviors();
    private final Function<EffectBuilder, HotEffect> registrar;

    public EffectBuilder(final String name, final Function<EffectBuilder, HotEffect> registrar) {
        this.name = name;
        this.registrar = Objects.requireNonNull(registrar, "registrar");
    }

    public String id() {
        return name;
    }

    public EffectSpec spec() {
        return spec;
    }

    public EffectBehaviors behaviors() {
        return behaviors;
    }

    public EffectBuilder name(final String displayName) {
        spec.name = displayName;
        return this;
    }

    public EffectBuilder beneficial() {
        spec.category = "beneficial";
        return this;
    }

    public EffectBuilder harmful() {
        spec.category = "harmful";
        return this;
    }

    public EffectBuilder neutral() {
        spec.category = "neutral";
        return this;
    }

    public EffectBuilder color(final int rgb) {
        spec.color = rgb & 0xFFFFFF;
        return this;
    }

    public EffectBuilder icon(final String texture) {
        spec.icon = texture;
        return this;
    }

    public EffectBuilder interval(final int ticks) {
        spec.interval = Math.max(1, ticks);
        return this;
    }

    public EffectBuilder instant() {
        spec.instant = true;
        return this;
    }

    public EffectBuilder attribute(final String attributeId, final double amount, final String operation) {
        spec.attributes.add(new EffectSpec.AttributeEntry(attributeId, amount, operation));
        return this;
    }

    public EffectBuilder onTick(final EffectBehaviors.Tick callback) {
        behaviors.onTick = callback;
        return this;
    }

    public EffectBuilder onApplied(final EffectBehaviors.Applied callback) {
        behaviors.onApplied = callback;
        return this;
    }

    public EffectBuilder onHurt(final EffectBehaviors.Hurt callback) {
        behaviors.onHurt = callback;
        return this;
    }

    public EffectBuilder onInstant(final EffectBehaviors.Instant callback) {
        behaviors.onInstant = callback;
        spec.instant = true;
        return this;
    }

    public HotEffect register() {
        return registrar.apply(this);
    }
}
