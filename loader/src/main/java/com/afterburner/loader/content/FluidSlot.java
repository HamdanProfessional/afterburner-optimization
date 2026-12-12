package com.afterburner.loader.content;

import com.afterburner.loader.api.content.FluidBehaviors;
import com.afterburner.loader.api.content.FluidSpec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraftforge.fluids.FluidType;

public final class FluidSlot extends ContentSlot<FluidSpec, FluidBehaviors> {
    private final ItemSlot bucket;
    private FluidType type;
    private FlowingFluid source;
    private FlowingFluid flowing;
    private LiquidBlock block;

    public FluidSlot(final int index, final Identifier id, final Identifier bucketId) {
        super("fluid", index, id);
        this.bucket = new ItemSlot("bucket", index, bucketId);
    }

    @Override
    protected FluidSpec defaultSpec() {
        final FluidSpec spec = new FluidSpec();
        spec.name = "Unused Afterburner Fluid";
        spec.hasBucket = false;
        return spec;
    }

    @Override
    protected FluidBehaviors defaultBehaviors() {
        return new FluidBehaviors();
    }

    public ItemSlot bucket() {
        return bucket;
    }

    public FluidType type() {
        return type;
    }

    public FlowingFluid source() {
        return source;
    }

    public FlowingFluid flowing() {
        return flowing;
    }

    public LiquidBlock block() {
        return block;
    }

    void setObjects(final FluidType type, final FlowingFluid source, final FlowingFluid flowing, final LiquidBlock block) {
        this.type = type;
        this.source = source;
        this.flowing = flowing;
        this.block = block;
    }

    @Override
    protected void onBindingChanged() {
        if (block != null) {
            StateMutator.applyFluid(this);
        }
    }
}
