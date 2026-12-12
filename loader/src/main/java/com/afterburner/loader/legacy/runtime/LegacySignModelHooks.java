package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.world.level.block.state.properties.WoodType;

public final class LegacySignModelHooks {
    private LegacySignModelHooks() {
    }

    public static ModelLayerLocation signModelName(final WoodType woodType) {
        return ModelLayers.BOAT_WATER_PATCH;
    }

    public static ModelLayerLocation hangingSignModelName(final WoodType woodType) {
        return ModelLayers.BOAT_WATER_PATCH;
    }
}
