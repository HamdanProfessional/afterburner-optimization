package com.afterburner.loader.legacy.runtime;

import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Quaternionf;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LegacyEntityRenderers {
    private LegacyEntityRenderers() {
    }

    public static void render(final EntityRenderer<?, ?> renderer, final Entity entity, final float yaw, final float partialTick,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight) {
    }

    public static void render(final LivingEntityRenderer<?, ?, ?> renderer, final LivingEntity entity, final float yaw,
            final float partialTick, final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight) {
    }

    public static void renderNameTag(final EntityRenderer<?, ?> renderer, final Entity entity, final Component name,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight, final float partialTick) {
    }

    public static void render(final EntityRenderDispatcher dispatcher, final Entity entity, final double x, final double y,
            final double z, final float yaw, final float partialTick, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int packedLight) {
    }

    public static void setRenderShadow(final EntityRenderDispatcher dispatcher, final boolean shadow) {
    }

    public static Quaternionf cameraOrientation(final EntityRenderDispatcher dispatcher) {
        return new Quaternionf();
    }

    public static void overrideCameraOrientation(final EntityRenderDispatcher dispatcher, final Quaternionf orientation) {
    }

    public static Map<?, ?> getSkinMap(final EntityRenderDispatcher dispatcher) {
        return Map.of();
    }

    public static boolean shouldRenderHitBoxes(final EntityRenderDispatcher dispatcher) {
        return false;
    }

    public static boolean shouldRender(final EntityRenderDispatcher dispatcher, final Entity entity, final Frustum frustum,
            final double x, final double y, final double z) {
        try {
            return dispatcher.shouldRender(entity, frustum, x, y, z, 0.0f);
        } catch (final RuntimeException | LinkageError e) {
            return true;
        }
    }

    public static double distanceToSqr(final EntityRenderDispatcher dispatcher, final double x, final double y, final double z) {
        return 0.0;
    }

    public static void render(final BlockEntityRenderer<?, ?> renderer, final BlockEntity blockEntity, final float partialTick,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight, final int packedOverlay) {
    }

    public static void render(final BlockEntityRenderDispatcher dispatcher, final BlockEntity blockEntity,
            final float partialTick, final PoseStack pose, final LegacyMultiBufferSource buffers) {
    }

    public static boolean renderItem(final BlockEntityRenderDispatcher dispatcher, final BlockEntity blockEntity,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight, final int packedOverlay) {
        return false;
    }

    public static void prepare(final BlockEntityRenderDispatcher dispatcher, final net.minecraft.world.level.Level level,
            final net.minecraft.client.Camera camera, final net.minecraft.world.phys.HitResult target) {
    }

    public static LegacyBlockRenderDispatcher getBlockRenderDispatcher(final EntityRendererProvider.Context context) {
        return LegacyModels.blockRenderer(Minecraft.getInstance());
    }

    public static LegacyItemRenderer getItemRenderer(final EntityRendererProvider.Context context) {
        return LegacyItemRenderer.INSTANCE;
    }

    public static net.minecraft.client.resources.model.ModelManager getModelManager(final EntityRendererProvider.Context context) {
        final Minecraft minecraft = Minecraft.getInstance();
        return minecraft == null ? null : minecraft.getModelManager();
    }

    public static LegacyBlockRenderDispatcher getBlockRenderDispatcher(final BlockEntityRendererProvider.Context context) {
        return LegacyModels.blockRenderer(Minecraft.getInstance());
    }

    public static BlockEntityRenderDispatcher getBlockEntityRenderDispatcher(final BlockEntityRendererProvider.Context context) {
        return context.blockEntityRenderDispatcher();
    }

    public static EntityRenderDispatcher getEntityRenderer(final BlockEntityRendererProvider.Context context) {
        return context.entityRenderer();
    }

    public static LegacyItemRenderer getItemRenderer(final BlockEntityRendererProvider.Context context) {
        return LegacyItemRenderer.INSTANCE;
    }

    public static EntityModelSet getModelSet(final BlockEntityRendererProvider.Context context) {
        return context.entityModelSet();
    }

    public static LegacyItemInHandRenderer itemInHandRenderer(final net.minecraft.client.renderer.GameRenderer renderer) {
        return LegacyItemInHandRenderer.instance();
    }

    public static LegacyItemInHandRenderer getItemInHandRenderer(final EntityRenderDispatcher dispatcher) {
        return LegacyItemInHandRenderer.instance();
    }

    public static LegacyItemInHandRenderer getItemInHandRenderer(final EntityRendererProvider.Context context) {
        return LegacyItemInHandRenderer.instance();
    }

    public static void renderWhiteSolidBlock(final LegacyBlockRenderDispatcher dispatcher, final BlockState state,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final int packedLight, final boolean white) {
    }

    public static EntityRendererProvider.Context context(final EntityRenderDispatcher dispatcher,
            final LegacyItemRenderer itemRenderer, final LegacyBlockRenderDispatcher blockRenderer,
            final LegacyItemInHandRenderer handRenderer, final net.minecraft.server.packs.resources.ResourceManager resources,
            final EntityModelSet models, final net.minecraft.client.gui.Font font) {
        return null;
    }

    public static BlockEntityRendererProvider.Context blockEntityContext(final BlockEntityRenderDispatcher dispatcher,
            final LegacyBlockRenderDispatcher blockRenderer, final LegacyItemRenderer itemRenderer,
            final EntityRenderDispatcher entityRenderer, final EntityModelSet models, final net.minecraft.client.gui.Font font) {
        return null;
    }

    public static net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer<?, ?> crossedArmsItemLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent,
            final LegacyItemInHandRenderer handRenderer) {
        return new net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer(parent);
    }

    public static net.minecraft.client.renderer.entity.layers.CustomHeadLayer<?, ?> customHeadLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent, final EntityModelSet models,
            final LegacyItemInHandRenderer handRenderer) {
        return new net.minecraft.client.renderer.entity.layers.CustomHeadLayer(parent, models, Minecraft.getInstance().playerSkinRenderCache());
    }

    public static net.minecraft.client.renderer.entity.layers.CustomHeadLayer<?, ?> customHeadLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent, final EntityModelSet models,
            final float scaleX, final float scaleY, final float scaleZ, final LegacyItemInHandRenderer handRenderer) {
        return new net.minecraft.client.renderer.entity.layers.CustomHeadLayer(parent, models, Minecraft.getInstance().playerSkinRenderCache());
    }

    public static net.minecraft.client.renderer.entity.layers.ItemInHandLayer<?, ?> itemInHandLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent,
            final LegacyItemInHandRenderer handRenderer) {
        return new net.minecraft.client.renderer.entity.layers.ItemInHandLayer(parent);
    }

    public static net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer<?, ?> playerItemInHandLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent,
            final LegacyItemInHandRenderer handRenderer) {
        return new net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer(parent);
    }

    public static net.minecraft.client.renderer.entity.layers.IronGolemFlowerLayer ironGolemFlowerLayer(
            final net.minecraft.client.renderer.entity.RenderLayerParent<?, ?> parent,
            final LegacyBlockRenderDispatcher dispatcher) {
        return new net.minecraft.client.renderer.entity.layers.IronGolemFlowerLayer(
                (net.minecraft.client.renderer.entity.RenderLayerParent) parent);
    }

    public static net.minecraft.client.renderer.chunk.SectionRenderDispatcher sectionRenderDispatcher(
            final net.minecraft.client.multiplayer.ClientLevel level, final net.minecraft.client.renderer.LevelRenderer renderer,
            final java.util.concurrent.Executor executor, final net.minecraft.client.renderer.RenderBuffers buffers,
            final LegacyBlockRenderDispatcher blockRenderer, final BlockEntityRenderDispatcher blockEntityRenderer) {
        return null;
    }
}
