package com.afterburner.loader.content;

import com.afterburner.loader.api.content.BlockBehaviors;
import com.afterburner.loader.api.content.BlockKind;
import com.afterburner.loader.api.content.BlockSpec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

public final class BlockSlot extends ContentSlot<BlockSpec, BlockBehaviors> {
    private final BlockKind kind;
    private final ItemSlot item;
    private Block block;

    public BlockSlot(final BlockKind kind, final int index, final Identifier id) {
        super(kind.id(), index, id);
        this.kind = kind;
        this.item = new ItemSlot("block_item", index, id);
    }

    @Override
    protected BlockSpec defaultSpec() {
        final BlockSpec spec = new BlockSpec();
        spec.name = "Unused Afterburner Slot";
        spec.drops = "none";
        spec.hasItem = false;
        return spec;
    }

    @Override
    protected BlockBehaviors defaultBehaviors() {
        return new BlockBehaviors();
    }

    public BlockKind kind() {
        return kind;
    }

    public ItemSlot item() {
        return item;
    }

    public Block block() {
        return block;
    }

    void setBlock(final Block block) {
        this.block = block;
    }

    @Override
    protected void onBindingChanged() {
        if (block != null) {
            StateMutator.apply(this);
        }
    }
}
