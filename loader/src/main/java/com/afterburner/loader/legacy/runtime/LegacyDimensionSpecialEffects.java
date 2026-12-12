package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

public abstract class LegacyDimensionSpecialEffects {
    private final float cloudLevel;
    private final boolean hasGround;
    private final SkyType skyType;
    private final boolean forceBrightLightmap;
    private final boolean constantAmbientLight;

    public LegacyDimensionSpecialEffects(final float cloudLevel, final boolean hasGround, final SkyType skyType,
            final boolean forceBrightLightmap, final boolean constantAmbientLight) {
        this.cloudLevel = cloudLevel;
        this.hasGround = hasGround;
        this.skyType = skyType;
        this.forceBrightLightmap = forceBrightLightmap;
        this.constantAmbientLight = constantAmbientLight;
    }

    public static LegacyDimensionSpecialEffects forType(final DimensionType type) {
        return null;
    }

    public float[] getSunriseColor(final float timeOfDay, final float partialTick) {
        return null;
    }

    public float getCloudHeight() {
        return cloudLevel;
    }

    public boolean hasGround() {
        return hasGround;
    }

    public Vec3 getBrightnessDependentFogColor(final Vec3 color, final float brightness) {
        return color;
    }

    public boolean isFoggyAt(final int x, final int z) {
        return false;
    }

    public SkyType skyType() {
        return skyType;
    }

    public boolean forceBrightLightmap() {
        return forceBrightLightmap;
    }

    public boolean constantAmbientLight() {
        return constantAmbientLight;
    }

    public enum SkyType {
        NONE,
        NORMAL,
        END
    }
}
