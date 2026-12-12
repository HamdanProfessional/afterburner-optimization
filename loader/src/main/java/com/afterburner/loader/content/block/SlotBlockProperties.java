package com.afterburner.loader.content.block;

import com.afterburner.loader.api.content.BlockKind;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public final class SlotBlockProperties {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    static final ThreadLocal<BlockKind> CONSTRUCTING = new ThreadLocal<>();

    private SlotBlockProperties() {}

    public static boolean isActive(final BlockState state) {
        return state.hasProperty(ACTIVE) && state.getValue(ACTIVE);
    }

    public static boolean hasActive(final BlockKind kind) {
        return kind == BlockKind.CUBE || kind == BlockKind.HORIZONTAL || kind == BlockKind.DIRECTIONAL
                || kind == BlockKind.MACHINE;
    }

    static {
        BlockStateProperties.HORIZONTAL_FACING.getName();
    }
}
