package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class LegacyBlockEntityWithoutLevelRenderer implements ResourceManagerReloadListener {
    private static final LegacyBlockEntityWithoutLevelRenderer EMPTY = new LegacyBlockEntityWithoutLevelRenderer(null, null);

    public static LegacyBlockEntityWithoutLevelRenderer get() {
        return EMPTY;
    }

    public LegacyBlockEntityWithoutLevelRenderer(final BlockEntityRenderDispatcher dispatcher,
            final EntityModelSet models) {
    }

    @Override
    public void onResourceManagerReload(final ResourceManager manager) {
    }

    public void renderByItem(final ItemStack stack, final ItemDisplayContext context, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final int overlay) {
    }
}
