package com.afterburner.loader.legacy.runtime;

import java.util.List;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;

public interface LegacyDynamicBakedModel extends LegacyBakedModel {
    @Override
    default List<BakedQuad> getQuads(final BlockState state, final Direction face, final RandomSource random,
            final ModelData data, final RenderType type) {
        return List.of();
    }
}
