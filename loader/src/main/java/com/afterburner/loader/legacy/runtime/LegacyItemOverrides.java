package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

public class LegacyItemOverrides {
    public static final LegacyItemOverrides EMPTY = new LegacyItemOverrides();
    public static final float NO_OVERRIDE = Float.NEGATIVE_INFINITY;

    public LegacyItemOverrides() {
    }

    public LegacyItemOverrides(final ModelBaker baker, final BlockModel model, final List<?> overrides) {
    }

    public LegacyBakedModel resolve(final LegacyBakedModel model, final ItemStack stack, final ClientLevel level,
            final LivingEntity entity, final int seed) {
        return model;
    }
}
