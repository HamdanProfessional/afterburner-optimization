package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.LivingEntity;

public class LegacyElytraLayer<S extends EntityRenderState, M extends EntityModel<? super S>> extends RenderLayer<S, M> {
    public LegacyElytraLayer(final RenderLayerParent<S, M> parent, final EntityModelSet models) {
        super(parent);
    }

    @Override
    public void submit(final PoseStack pose, final SubmitNodeCollector collector, final int light, final S state,
            final float limbSwing, final float partialTick) {
    }

    public void render(final PoseStack pose, final LegacyMultiBufferSource buffers, final int light,
            final LivingEntity entity, final float limbSwing, final float limbSwingAmount, final float partialTick,
            final float ageInTicks, final float netHeadYaw, final float headPitch) {
    }
}
