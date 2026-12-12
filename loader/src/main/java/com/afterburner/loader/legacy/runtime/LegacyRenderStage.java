package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

public enum LegacyRenderStage {
    AFTER_SKY("after_sky"),
    AFTER_SOLID_BLOCKS("after_solid_blocks"),
    AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS("after_cutout_mipped_blocks"),
    AFTER_CUTOUT_BLOCKS("after_cutout_blocks"),
    AFTER_ENTITIES("after_entities"),
    AFTER_BLOCK_ENTITIES("after_block_entities"),
    AFTER_TRANSLUCENT_BLOCKS("after_translucent_blocks"),
    AFTER_TRIPWIRE_BLOCKS("after_tripwire_blocks"),
    AFTER_PARTICLES("after_particles"),
    AFTER_WEATHER("after_weather"),
    AFTER_LEVEL("after_level");

    private final String name;

    LegacyRenderStage(final String name) {
        this.name = name;
    }

    public static LegacyRenderStage fromRenderType(final RenderType type) {
        if (type == null) {
            return null;
        }
        if (type == RenderTypes.solidMovingBlock()) {
            return AFTER_SOLID_BLOCKS;
        }
        if (type == RenderTypes.cutoutMovingBlock()) {
            return AFTER_CUTOUT_MIPPED_BLOCKS_BLOCKS;
        }
        if (type == RenderTypes.translucentMovingBlock()) {
            return AFTER_TRANSLUCENT_BLOCKS;
        }
        return null;
    }

    @Override
    public String toString() {
        return name;
    }
}
