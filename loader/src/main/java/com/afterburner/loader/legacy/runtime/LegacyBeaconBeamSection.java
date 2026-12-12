package com.afterburner.loader.legacy.runtime;

import net.minecraft.world.level.block.entity.BeaconBeamOwner;

public class LegacyBeaconBeamSection extends BeaconBeamOwner.Section {
    protected int height;

    public LegacyBeaconBeamSection(final int color) {
        super(color);
    }

    @Override
    public void increaseHeight() {
        height++;
    }

    @Override
    public int getHeight() {
        return height;
    }

    public void setHeight(final int height) {
        this.height = height;
    }
}
