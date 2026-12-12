package com.afterburner.loader.api.content;

public final class FluidSpec {
    public String name;
    public String bucketName;
    public int color = 0xFF3F76E4;
    public String stillTexture = "minecraft:block/water_still";
    public String flowingTexture = "minecraft:block/water_flow";
    public String overlayTexture = "minecraft:block/water_overlay";
    public String bucketTexture;
    public int fogColor = -1;
    public float fogDistance = 24.0F;
    public String screenOverlay = "minecraft:textures/misc/underwater.png";

    public int density = 1000;
    public int viscosity = 1000;
    public int temperature = 300;
    public int light;
    public int tickDelay = 5;
    public int slopeFindDistance = 4;
    public int levelDecreasePerBlock = 1;
    public boolean infinite = true;
    public float explosionResistance = 100.0F;

    public boolean canSwim = true;
    public boolean canDrown = true;
    public boolean canExtinguish = true;
    public boolean supportsBoating = true;
    public boolean canHydrate = false;
    public boolean burnsEntities = false;
    public double motionScale = 0.014D;
    public float fallDistanceModifier = 0.0F;

    public boolean hasBucket = true;

    public FluidSpec() {}
}
