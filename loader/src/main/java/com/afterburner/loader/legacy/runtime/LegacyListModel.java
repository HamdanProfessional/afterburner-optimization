package com.afterburner.loader.legacy.runtime;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;

public abstract class LegacyListModel<E> extends EntityModel<EntityRenderState> {
    protected LegacyListModel() {
        super(emptyRoot());
    }

    protected LegacyListModel(final Function<Identifier, RenderType> renderType) {
        super(emptyRoot(), renderType);
    }

    public abstract Iterable<ModelPart> parts();

    public void setupAnim(final Entity entity, final float limbSwing, final float limbSwingAmount,
            final float ageInTicks, final float netHeadYaw, final float headPitch) {
    }

    private static ModelPart emptyRoot() {
        return new ModelPart(List.of(), Map.of());
    }
}
