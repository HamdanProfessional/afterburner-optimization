package com.afterburner.loader.legacy.runtime;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

public class LegacyItemRenderer {
    public static final LegacyModelResourceLocation TRIDENT_MODEL = LegacyModelResourceLocation.inventory(Identifier.withDefaultNamespace("trident"));
    public static final LegacyModelResourceLocation TRIDENT_IN_HAND_MODEL =
            LegacyModelResourceLocation.inventory(Identifier.withDefaultNamespace("trident_in_hand"));
    public static final LegacyModelResourceLocation SPYGLASS_MODEL = LegacyModelResourceLocation.inventory(Identifier.withDefaultNamespace("spyglass"));
    public static final LegacyModelResourceLocation SPYGLASS_IN_HAND_MODEL =
            LegacyModelResourceLocation.inventory(Identifier.withDefaultNamespace("spyglass_in_hand"));

    public static final LegacyItemRenderer INSTANCE = new LegacyItemRenderer();

    public final LegacyBlockEntityWithoutLevelRenderer blockEntityRenderer;

    protected LegacyItemRenderer() {
        this.blockEntityRenderer = LegacyBlockEntityWithoutLevelRenderer.get();
    }

    public LegacyItemRenderer(final Minecraft minecraft, final net.minecraft.client.renderer.texture.TextureManager textures,
            final net.minecraft.client.resources.model.ModelManager models, final LegacyItemColors colors,
            final LegacyBlockEntityWithoutLevelRenderer blockEntityRenderer) {
        this.blockEntityRenderer = blockEntityRenderer == null ? LegacyBlockEntityWithoutLevelRenderer.get() : blockEntityRenderer;
    }

    public LegacyBakedModel getModel(final ItemStack stack, final @Nullable Level level, final @Nullable LivingEntity entity, final int seed) {
        final ItemStackRenderState state = new ItemStackRenderState();
        try {
            Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, level, entity, seed);
        } catch (final RuntimeException e) {
            return new Model(false);
        }
        return new Model(!state.isEmpty() && state.usesBlockLight());
    }

    public static LegacyItemRenderer of(final Minecraft minecraft) {
        return INSTANCE;
    }

    public void renderStatic(final ItemStack stack, final ItemDisplayContext context, final int light, final int overlay, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final @Nullable Level level, final int seed) {
        submit(null, stack, context, pose, buffers, level, light, overlay, seed);
    }

    public void renderStatic(final @Nullable LivingEntity entity, final ItemStack stack, final ItemDisplayContext context, final boolean leftHand,
            final PoseStack pose, final LegacyMultiBufferSource buffers, final @Nullable Level level, final int light, final int overlay,
            final int seed) {
        submit(entity, stack, context, pose, buffers, level, light, overlay, seed);
    }

    public void render(final ItemStack stack, final ItemDisplayContext context, final boolean leftHand, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final int light, final int overlay, final LegacyBakedModel model) {
        submit(null, stack, context, pose, buffers, Minecraft.getInstance().level, light, overlay, 0);
    }

    private static void submit(final @Nullable LivingEntity entity, final ItemStack stack, final ItemDisplayContext context, final PoseStack pose,
            final LegacyMultiBufferSource buffers, final @Nullable Level level, final int light, final int overlay, final int seed) {
        if (stack == null || stack.isEmpty() || !(buffers instanceof final LegacyRecordingBufferSource recording)) {
            return;
        }
        final ItemStackRenderState state = new ItemStackRenderState();
        try {
            final ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();
            if (entity != null) {
                resolver.updateForLiving(state, stack, context, entity);
            } else {
                resolver.updateForTopItem(state, stack, context, level, null, seed);
            }
        } catch (final RuntimeException e) {
            return;
        }
        if (!state.isEmpty()) {
            recording.submitItem(state, pose.last(), light, overlay);
        }
    }

    public void renderModelLists(final LegacyBakedModel model, final ItemStack stack, final int light, final int overlay, final PoseStack pose,
            final VertexConsumer consumer) {
        if (model == null) {
            return;
        }
        final RandomSource random = RandomSource.create();
        for (final Direction face : Direction.values()) {
            random.setSeed(42L);
            renderQuadList(pose, consumer, model.getQuads(null, face, random), stack, light, overlay);
        }
        random.setSeed(42L);
        renderQuadList(pose, consumer, model.getQuads(null, null, random), stack, light, overlay);
    }

    public void renderQuadList(final PoseStack pose, final VertexConsumer consumer, final List<BakedQuad> quads, final ItemStack stack,
            final int light, final int overlay) {
        if (quads == null || quads.isEmpty()) {
            return;
        }
        final QuadInstance instance = new QuadInstance();
        instance.setColor(-1);
        instance.setLightCoords(light);
        instance.setOverlayCoords(overlay);
        final PoseStack.Pose last = pose.last();
        for (final BakedQuad quad : quads) {
            consumer.putBakedQuad(last, quad, instance);
        }
    }

    public ItemModelResolver getItemModelShaper() {
        return Minecraft.getInstance().getItemModelResolver();
    }

    public LegacyBlockEntityWithoutLevelRenderer getBlockEntityRenderer() {
        return this.blockEntityRenderer;
    }

    public void onResourceManagerReload(final ResourceManager manager) {
    }

    public static VertexConsumer getFoilBuffer(final LegacyMultiBufferSource buffers, final RenderType type, final boolean isItem,
            final boolean glint) {
        return buffers.getBuffer(type);
    }

    public static VertexConsumer getFoilBufferDirect(final LegacyMultiBufferSource buffers, final RenderType type, final boolean noEntity,
            final boolean glint) {
        return buffers.getBuffer(type);
    }

    public static VertexConsumer getArmorFoilBuffer(final LegacyMultiBufferSource buffers, final RenderType type, final boolean glint) {
        return buffers.getBuffer(type);
    }

    private record Model(boolean usesBlockLight) implements LegacyBakedModel {
    }
}
