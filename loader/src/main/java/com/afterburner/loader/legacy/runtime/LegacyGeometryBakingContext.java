package com.afterburner.loader.legacy.runtime;

import com.mojang.math.Transformation;

import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;

public interface LegacyGeometryBakingContext {
    default String getModelName() {
        return "";
    }

    default boolean hasMaterial(final String name) {
        return false;
    }

    default Material getMaterial(final String name) {
        return null;
    }

    default boolean isGui3d() {
        return false;
    }

    default boolean useBlockLight() {
        return true;
    }

    default boolean useAmbientOcclusion() {
        return true;
    }

    default ItemTransforms getTransforms() {
        return ItemTransforms.NO_TRANSFORMS;
    }

    default Transformation getRootTransform() {
        return Transformation.IDENTITY;
    }

    default Identifier getRenderTypeHint() {
        return null;
    }

    default boolean isComponentVisible(final String component, final boolean fallback) {
        return fallback;
    }
}
