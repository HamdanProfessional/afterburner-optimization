package com.afterburner.loader.api.content;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;

public interface MachineData {
    BlockPos pos();

    Level level();

    CompoundTag data();

    Container inventory();

    void markDirty();

    boolean isActive();

    void setActive(boolean active);
}
