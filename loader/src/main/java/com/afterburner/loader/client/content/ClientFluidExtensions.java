package com.afterburner.loader.client.content;

import com.afterburner.loader.api.content.FluidSpec;
import com.afterburner.loader.content.fluid.SlotFluidType;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class ClientFluidExtensions implements IClientFluidTypeExtensions {
    private static final Identifier WATER_STILL = Identifier.withDefaultNamespace("block/water_still");
    private static final Identifier WATER_FLOW = Identifier.withDefaultNamespace("block/water_flow");

    private final SlotFluidType type;

    private ClientFluidExtensions(final SlotFluidType type) {
        this.type = type;
    }

    public static IClientFluidTypeExtensions create(final SlotFluidType type) {
        return new ClientFluidExtensions(type);
    }

    private FluidSpec spec() {
        return type.slot().spec();
    }

    @Override
    public int getTintColor() {
        return spec().color;
    }

    @Override
    public Identifier getStillTexture() {
        return parse(spec().stillTexture, WATER_STILL);
    }

    @Override
    public Identifier getFlowingTexture() {
        return parse(spec().flowingTexture, WATER_FLOW);
    }

    @Override
    public Identifier getOverlayTexture() {
        final String overlay = spec().overlayTexture;
        return overlay == null ? null : parse(overlay, null);
    }

    @Override
    public Vector3f modifyFogColor(final Camera camera, final float partialTick, final ClientLevel level,
                                   final int renderDistance, final float darkenWorldAmount, final Vector3f fluidFogColor) {
        final FluidSpec spec = spec();
        final int rgb = spec.fogColor >= 0 ? spec.fogColor : spec.color & 0xFFFFFF;
        return new Vector3f(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F);
    }

    @Override
    public void modifyFogRender(final Camera camera, final FogType fogType, final float partialTick,
                                final FogData data, final Vector4f color) {
        final float distance = spec().fogDistance;
        if (distance <= 0.0F) {
            return;
        }
        data.environmentalStart = Math.min(data.environmentalStart, distance <= 4.0F ? 0.0F : -8.0F);
        data.environmentalEnd = Math.min(data.environmentalEnd, distance);
        data.skyEnd = Math.min(data.skyEnd, distance);
        data.cloudEnd = Math.min(data.cloudEnd, distance);
    }

    @Override
    public Identifier getRenderOverlayTexture(final Minecraft minecraft) {
        final String overlay = spec().screenOverlay;
        return overlay == null ? null : parse(overlay, null);
    }

    public static Identifier parse(final String value, final Identifier fallback) {
        if (value == null) {
            return fallback;
        }
        final Identifier id = Identifier.tryParse(value);
        return id != null ? id : fallback;
    }
}
