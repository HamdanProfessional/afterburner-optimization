package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.block.state.BlockState;

public class LegacyHangingSignModel extends Model<Object> {
    public final ModelPart root;

    public LegacyHangingSignModel(final ModelPart root) {
        super(root, identifier -> RenderTypes.LINES);
        this.root = root;
    }

    public void evaluateVisibleParts(final BlockState state) {
    }
}
