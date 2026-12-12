package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.object.boat.BoatModel;

public class LegacyChestBoatModel extends BoatModel {
    public LegacyChestBoatModel(final ModelPart root) {
        super(root);
    }

    public static LayerDefinition createBodyModel() {
        return BoatModel.createBoatModel();
    }
}
