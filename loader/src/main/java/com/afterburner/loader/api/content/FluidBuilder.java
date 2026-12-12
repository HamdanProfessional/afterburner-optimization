package com.afterburner.loader.api.content;

import java.util.Objects;
import java.util.function.Function;

public final class FluidBuilder {
    private final String name;
    private final FluidSpec spec = new FluidSpec();
    private final FluidBehaviors behaviors = new FluidBehaviors();
    private final Function<FluidBuilder, HotFluid> registrar;

    public FluidBuilder(final String name, final Function<FluidBuilder, HotFluid> registrar) {
        this.name = name;
        this.registrar = Objects.requireNonNull(registrar, "registrar");
    }

    public String id() {
        return name;
    }

    public FluidSpec spec() {
        return spec;
    }

    public FluidBehaviors behaviors() {
        return behaviors;
    }

    public FluidBuilder name(final String displayName) {
        spec.name = displayName;
        return this;
    }

    public FluidBuilder bucketName(final String displayName) {
        spec.bucketName = displayName;
        return this;
    }

    public FluidBuilder color(final int argb) {
        spec.color = (argb >>> 24) == 0 ? 0xFF000000 | argb : argb;
        return this;
    }

    public FluidBuilder textures(final String still, final String flowing) {
        spec.stillTexture = still;
        spec.flowingTexture = flowing;
        return this;
    }

    public FluidBuilder lavaTextures() {
        spec.stillTexture = "minecraft:block/lava_still";
        spec.flowingTexture = "minecraft:block/lava_flow";
        spec.overlayTexture = null;
        spec.screenOverlay = null;
        spec.fogDistance = 3.0F;
        return this;
    }

    public FluidBuilder fog(final int rgb, final float distance) {
        spec.fogColor = rgb & 0xFFFFFF;
        spec.fogDistance = distance;
        return this;
    }

    public FluidBuilder fogDistance(final float distance) {
        spec.fogDistance = distance;
        return this;
    }

    public FluidBuilder screenOverlay(final String texture) {
        spec.screenOverlay = texture;
        return this;
    }

    public FluidBuilder bucketTexture(final String texture) {
        spec.bucketTexture = texture;
        return this;
    }

    public FluidBuilder fogColor(final int rgb) {
        spec.fogColor = rgb & 0xFFFFFF;
        return this;
    }

    public FluidBuilder density(final int density) {
        spec.density = density;
        return this;
    }

    public FluidBuilder viscosity(final int viscosity) {
        spec.viscosity = viscosity;
        return this;
    }

    public FluidBuilder temperature(final int kelvin) {
        spec.temperature = kelvin;
        return this;
    }

    public FluidBuilder light(final int level) {
        spec.light = Math.max(0, Math.min(15, level));
        return this;
    }

    public FluidBuilder tickDelay(final int ticks) {
        spec.tickDelay = Math.max(1, ticks);
        return this;
    }

    public FluidBuilder slopeFindDistance(final int distance) {
        spec.slopeFindDistance = Math.max(1, Math.min(8, distance));
        return this;
    }

    public FluidBuilder levelDecreasePerBlock(final int decrease) {
        spec.levelDecreasePerBlock = Math.max(1, Math.min(7, decrease));
        return this;
    }

    public FluidBuilder notInfinite() {
        spec.infinite = false;
        return this;
    }

    public FluidBuilder burning() {
        spec.burnsEntities = true;
        spec.canExtinguish = false;
        spec.canHydrate = false;
        return this;
    }

    public FluidBuilder hydrates() {
        spec.canHydrate = true;
        return this;
    }

    public FluidBuilder fallDamage(final float multiplier) {
        spec.fallDistanceModifier = Math.max(0.0F, Math.min(1.0F, multiplier));
        return this;
    }

    public FluidBuilder swimmable(final boolean canSwim, final boolean canDrown) {
        spec.canSwim = canSwim;
        spec.canDrown = canDrown;
        return this;
    }

    public FluidBuilder supportsBoating(final boolean boats) {
        spec.supportsBoating = boats;
        return this;
    }

    public FluidBuilder motionScale(final double scale) {
        spec.motionScale = scale;
        return this;
    }

    public FluidBuilder noBucket() {
        spec.hasBucket = false;
        return this;
    }

    public FluidBuilder onEntityInside(final FluidBehaviors.EntityInside callback) {
        behaviors.onEntityInside = callback;
        return this;
    }

    public FluidBuilder onRandomTick(final FluidBehaviors.RandomTick callback) {
        behaviors.onRandomTick = callback;
        return this;
    }

    public HotFluid register() {
        return registrar.apply(this);
    }
}
