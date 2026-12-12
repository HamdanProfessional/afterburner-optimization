package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class LegacyItemInHandRenderer extends FirstPersonHandsAndItemsRenderer {
    public LegacyItemInHandRenderer(final Minecraft minecraft, final EntityRenderDispatcher dispatcher,
            final LegacyItemRenderer itemRenderer) {
        super(minecraft);
    }

    public ItemStack mainHandItem = ItemStack.EMPTY;
    public ItemStack offHandItem = ItemStack.EMPTY;
    public float mainHandHeight = 1.0F;
    public float oMainHandHeight = 1.0F;
    public float offHandHeight = 1.0F;
    public float oOffHandHeight = 1.0F;

    public static LegacyItemInHandRenderer instance() {
        final LegacyItemInHandRenderer shared = Shared.INSTANCE;
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            shared.mainHandItem = player.getMainHandItem();
            shared.offHandItem = player.getOffhandItem();
        }
        return shared;
    }

    public void renderItem(final LivingEntity entity, final ItemStack stack, final ItemDisplayContext context,
            final boolean leftHand, final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight) {
    }

    public void renderHandsWithItems(final float partialTick, final PoseStack pose,
            final LegacyMultiBufferSource.BufferSource buffers, final LocalPlayer player, final int packedLight) {
    }

    public void tick() {
    }

    public void itemUsed(final InteractionHand hand) {
    }

    private static final class Shared {
        private static final LegacyItemInHandRenderer INSTANCE =
                new LegacyItemInHandRenderer(Minecraft.getInstance(), null, null);
    }
}
