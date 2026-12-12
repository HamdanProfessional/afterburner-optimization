package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class LegacyItemInHandLayer<S extends ArmedEntityRenderState, M extends EntityModel<S> & ArmedModel<S>>
        extends ItemInHandLayer<S, M> {
    public LegacyItemInHandLayer(final RenderLayerParent<S, M> parent, final LegacyItemInHandRenderer handRenderer) {
        super(parent);
    }

    public void render(final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight,
            final LivingEntity entity, final float limbSwing, final float limbSwingAmount, final float partialTick,
            final float ageInTicks, final float netHeadYaw, final float headPitch) {
    }

    protected void renderArmWithItem(final LivingEntity entity, final ItemStack stack, final ItemDisplayContext context,
            final HumanoidArm arm, final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight) {
    }
}
