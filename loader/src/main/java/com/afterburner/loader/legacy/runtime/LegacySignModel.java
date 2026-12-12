package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;

public class LegacySignModel extends Model<Object> {
    public final ModelPart root;
    public final ModelPart stick;

    public LegacySignModel(final ModelPart root) {
        super(root, identifier -> RenderTypes.LINES);
        this.root = root;
        this.stick = root.hasChild("stick") ? root.getChild("stick") : root;
    }
}
