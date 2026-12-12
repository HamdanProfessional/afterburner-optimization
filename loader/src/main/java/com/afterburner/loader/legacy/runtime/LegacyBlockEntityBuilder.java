package com.afterburner.loader.legacy.runtime;

import java.util.Arrays;
import java.util.LinkedHashSet;

import com.mojang.datafixers.types.Type;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class LegacyBlockEntityBuilder<T extends BlockEntity> {
    private final BlockEntityType.BlockEntitySupplier<? extends T> supplier;
    private final Block[] blocks;

    private LegacyBlockEntityBuilder(final BlockEntityType.BlockEntitySupplier<? extends T> supplier, final Block[] blocks) {
        this.supplier = supplier;
        this.blocks = blocks;
    }

    public static <T extends BlockEntity> LegacyBlockEntityBuilder<T> of(
            final BlockEntityType.BlockEntitySupplier<? extends T> supplier, final Block... blocks) {
        return new LegacyBlockEntityBuilder<>(supplier, blocks);
    }

    public BlockEntityType<T> build(final Type<?> fixer) {
        return new BlockEntityType<>(supplier, new LinkedHashSet<>(Arrays.asList(blocks)));
    }
}
